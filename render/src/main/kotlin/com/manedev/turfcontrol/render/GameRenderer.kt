package com.manedev.turfcontrol.render

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.manedev.turfcontrol.core.BotProfile
import com.manedev.turfcontrol.core.CityLayout
import com.manedev.turfcontrol.core.CrowdWorld
import com.manedev.turfcontrol.core.Difficulty
import com.manedev.turfcontrol.core.FixedStepper
import com.manedev.turfcontrol.core.FollowCamera
import com.manedev.turfcontrol.core.Logger
import com.manedev.turfcontrol.core.LootSource
import com.manedev.turfcontrol.core.MatchResult
import com.manedev.turfcontrol.core.WorldConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.min
import kotlin.math.sqrt

data class PlayerScore(
    val player: Int,
    val size: Int,
    val alive: Boolean,
    val reputation: Float = 0f,
    val cash: Int = 0,
)

/**
 * Stato pubblicato sul thread principale circa due volte al secondo, e subito quando
 * la partita finisce.
 */
data class FrameStats(
    val fps: Float = 0f,
    val simMs: Float = 0f,
    val cpuFrameMs: Float = 0f,
    val entities: Int = 0,
    val playerCrowd: Int = 0,
    val neutrals: Int = 0,
    val remainingSeconds: Float = 0f,
    /** Classifica corrente, dal primo all'ultimo. */
    val scores: List<PlayerScore> = emptyList(),
    val result: MatchResult? = null,
    /** Agenti della polizia in partita (0 = niente polizia). */
    val policeAgents: Int = 0,
    /** Giocatore inseguito dalla polizia, -1 se nessuno. */
    val policeTarget: Int = -1,
    /** Secondi in cui la polizia resta inoffensiva (0 = è operativa). */
    val graceRemaining: Float = 0f,
    /** Denaro ancora a terra. */
    val lootRemaining: Int = 0,
    /** true mentre la polizia si ritira per raggrupparsi. */
    val policeRetreating: Boolean = false,
    /** Agenti attivi del corpo speciale (0 = non schierato). */
    val specialAgents: Int = 0,
    /** Giocatore inseguito dal corpo speciale, -1 se nessuno. */
    val specialTarget: Int = -1,
)

/** Dati dei badge sopra i capi gang: posizione normalizzata (0..1) sullo schermo e membri della folla. */
class LeaderBadgeData(players: Int) {
    val visible = BooleanArray(players)
    val screen = FloatArray(players * 2)
    val size = IntArray(players)

    /** Gang in gioco più numerosa, -1 se nessuna. */
    var largest = -1
        internal set
}

/** Colore sRGB (0xRRGGBB) della polizia. */
fun policeColorRgb(): Int = Palette.POLICE_BODY

/** Colore sRGB (0xRRGGBB) del corpo speciale. */
fun specialColorRgb(): Int = Palette.SPECIAL_BODY

/**
 * Renderer Filament dello spike. Possiede l'Engine e tutte le risorse GPU; gira sul thread
 * principale tramite Choreographer. La simulazione avanza a timestep fisso in [doFrame].
 */
class GameRenderer(
    private val context: Context,
    private val onStats: (FrameStats) -> Unit,
) : Choreographer.FrameCallback {

    companion object {
        private const val TAG = "GameRenderer"
        const val MAX_ENTITIES = 4096
        private const val MAX_LOOT_MARKERS = 32
        private const val LEADER_FLAG = 100f
        /** Deve coincidere con la scala dei capi nello shader character.mat. */
        private const val LEADER_SCALE = 1.6f
        /** Altezza da terra della punta dei badge, appena sopra la testa dei capi. */
        private const val BADGE_HEIGHT = 2.3f
        private const val SIREN_LIGHT_INTENSITY = 250_000f
        private const val SIREN_LIGHT_FALLOFF = 10f
        private val HIDDEN = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, -100f, 0f, 1f)
        private const val DATA_WIDTH = 64
        private const val DATA_HEIGHT = MAX_ENTITIES / DATA_WIDTH
        private const val UPLOAD_BUFFERS = 3

        init {
            Filament.init()
        }
    }

    /** Aggiornato a ogni fotogramma sul thread principale. */
    val leaderBadges = LeaderBadgeData(WorldConfig.MAX_PLAYERS)
    private val followCamera = FollowCamera()
    private var viewAspect = 0.5f

    private val choreographer = Choreographer.getInstance()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)

    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private var swapChain: SwapChain? = null

    private val solidMaterial: Material
    private val characterMaterial: Material
    private val propsMaterial: Material
    private val characterInstance: MaterialInstance
    private val solidInstances = HashMap<Int, MaterialInstance>()

    private val boxMesh: Mesh
    private val characterMesh: Mesh
    private val propsMesh: Mesh
    private val staticEntities = ArrayList<Int>()
    private val characterEntity = EntityManager.get().create()
    private val sunEntity = EntityManager.get().create()

    // Lampeggiante della polizia: due luci sulla testa del leader e una luce puntiforme.
    private val lampMaterial: Material
    private val lampRed: MaterialInstance
    private val lampBlue: MaterialInstance
    private val regularSiren: SirenRig
    private val specialSiren: SirenRig

    // Segnalini del bottino: mazzette verdi sopra auto, ombrelloni e denaro a terra.
    private val moneyMaterial: MaterialInstance
    private val lootMarkers = IntArray(MAX_LOOT_MARKERS) { EntityManager.get().create() }
    private val lootBeams = IntArray(MAX_LOOT_MARKERS) { EntityManager.get().create() }
    private val moneyBeamMaterial: MaterialInstance

    private val dataTexture: Texture
    private val uploadBuffers = Array(UPLOAD_BUFFERS) {
        ByteBuffer.allocateDirect(MAX_ENTITIES * 16).order(ByteOrder.nativeOrder())
    }
    private val uploadFloats: Array<FloatBuffer> = Array(UPLOAD_BUFFERS) { uploadBuffers[it].asFloatBuffer() }
    private var uploadIndex = 0

    private val skybox: Skybox
    private val indirectLight: IndirectLight

    private val city = CityLayout.spikeDistrict()
    private var world = CrowdWorld(city, WorldConfig(entityCount = 1000, seed = System.nanoTime()))
    private val stepper = FixedStepper()

    private var running = false
    private var lastFrameNanos = 0L

    /** true: la scena resta disegnata ma la partita è ferma (menu aperti sopra il gioco). */
    @Volatile
    var simulationPaused: Boolean = false
    private var timeSeconds = 0f
    private var aspect = 1.0

    // Statistiche
    private var statFrames = 0
    private var statSimNanos = 0L
    private var statCpuNanos = 0L
    private var statWindowStart = 0L
    private var resultPublished = false
    private var drawnInstances = 0

    init {
        Logger.i(TAG, "Filament engine creato, backend=${engine.backend}")
        solidMaterial = loadMaterial("materials/solid.filamat")
        characterMaterial = loadMaterial("materials/character.filamat")
        lampMaterial = loadMaterial("materials/lamp.filamat")
        lampRed = lampMaterial.createInstance()
        lampBlue = lampMaterial.createInstance()
        moneyMaterial = lampMaterial.createInstance().apply {
            val g = Palette.linear(Palette.MONEY_GREEN)
            setParameter("color", g[0] * 2.2f, g[1] * 2.2f, g[2] * 2.2f)
        }
        moneyBeamMaterial = lampMaterial.createInstance().apply {
            val g = Palette.linear(Palette.MONEY_GREEN)
            setParameter("color", g[0] * 1.2f, g[1] * 1.2f, g[2] * 1.2f)
        }
        propsMaterial = loadMaterial("materials/props.filamat")

        boxMesh = Meshes.unitBox(engine)
        characterMesh = Meshes.character(engine)
        propsMesh = PropMeshes.build(engine, city)

        dataTexture = Texture.Builder()
            .width(DATA_WIDTH)
            .height(DATA_HEIGHT)
            .levels(1)
            .sampler(Texture.Sampler.SAMPLER_2D)
            .format(Texture.InternalFormat.RGBA32F)
            .build(engine)

        characterInstance = characterMaterial.createInstance().apply {
            setParameter(
                "instanceData", dataTexture,
                TextureSampler(
                    TextureSampler.MinFilter.NEAREST,
                    TextureSampler.MagFilter.NEAREST,
                    TextureSampler.WrapMode.CLAMP_TO_EDGE,
                ),
            )
            setParameter("dataWidth", DATA_WIDTH)
            setParameter("time", 0f)
        }

        skybox = Skybox.Builder().color(Palette.linear(Palette.SKY).let { floatArrayOf(it[0], it[1], it[2], 1f) }).build(engine)
        indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(0.75f, 0.70f, 0.80f))
            .intensity(32_000f)
            .build(engine)
        scene.skybox = skybox
        scene.indirectLight = indirectLight

        buildSun()
        regularSiren = SirenRig()
        specialSiren = SirenRig()
        buildLootMarkers()
        buildCity()
        buildProps()
        buildCharacters()

        view.scene = scene
        view.camera = camera
        view.antiAliasing = View.AntiAliasing.FXAA
        view.isShadowingEnabled = true

        setGangs(Gangs.forMatch(playerGang = 0, players = WorldConfig.MAX_PLAYERS))
        uiHelper.renderCallback = SurfaceCallback()
    }

    // ---------------------------------------------------------------- API pubblica

    fun attach(surfaceView: SurfaceView) {
        uiHelper.attachTo(surfaceView)
    }

    fun resume() {
        if (running) return
        running = true
        lastFrameNanos = 0L
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    /** Ricrea la simulazione con un numero diverso di entità (stesso layout di città). */
    /** Colori delle gang in partita: indice 0 = giocatore umano, poi i rivali. */
    fun setGangs(gangs: List<Gang>) {
        val (body, head) = Palette.teamPalettesLinearRgba(gangs)
        characterInstance.setParameter("palette", MaterialInstance.FloatElement.FLOAT4, body, 0, Palette.PALETTE_SIZE)
        characterInstance.setParameter("paletteHead", MaterialInstance.FloatElement.FLOAT4, head, 0, Palette.PALETTE_SIZE)
    }

    fun newMatch(entityCount: Int, durationSeconds: Float, difficulty: Difficulty, gangs: List<Gang>, botFactor: Float = 1f) {
        setGangs(gangs)
        val n = entityCount.coerceIn(WorldConfig.MAX_PLAYERS, MAX_ENTITIES)
        world = CrowdWorld(
            city,
            WorldConfig(
                entityCount = n,
                maxEntities = min(n * 2, MAX_ENTITIES),
                durationSeconds = durationSeconds,
                seed = System.nanoTime(),
                bots = BotProfile.of(difficulty).adapted(botFactor),
            ),
        )
        resultPublished = false
        Logger.i(TAG, "Nuova partita: $n entità, ${durationSeconds.toInt()} s, difficoltà $difficulty, forza bot ×$botFactor")
    }

    fun setInput(x: Float, z: Float) {
        world.inputX = x
        world.inputZ = z
    }

    fun setShadowsEnabled(enabled: Boolean) {
        val lm = engine.lightManager
        lm.setShadowCaster(lm.getInstance(sunEntity), enabled)
    }

    fun destroy() {
        pause()
        uiHelper.detach()
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = null

        val rm = engine.renderableManager
        val tm = engine.transformManager
        (staticEntities + characterEntity).forEach { e ->
            scene.remove(e)
            rm.destroy(e)
            tm.destroy(e)
            engine.destroyEntity(e)
        }
        regularSiren.destroy()
        specialSiren.destroy()
        for (e in lootMarkers + lootBeams) { scene.remove(e); rm.destroy(e); tm.destroy(e); engine.destroyEntity(e) }
        engine.destroyMaterialInstance(moneyMaterial)
        engine.destroyMaterialInstance(moneyBeamMaterial)
        engine.destroyMaterialInstance(lampRed)
        engine.destroyMaterialInstance(lampBlue)
        engine.destroyMaterial(lampMaterial)
        scene.remove(sunEntity)
        engine.lightManager.destroy(sunEntity)
        engine.destroyEntity(sunEntity)

        solidInstances.values.forEach { engine.destroyMaterialInstance(it) }
        engine.destroyMaterialInstance(characterInstance)
        engine.destroyMaterial(solidMaterial)
        engine.destroyMaterial(characterMaterial)
        engine.destroyMaterial(propsMaterial)
        boxMesh.destroy(engine)
        characterMesh.destroy(engine)
        propsMesh.destroy(engine)
        engine.destroyTexture(dataTexture)
        engine.destroySkybox(skybox)
        engine.destroyIndirectLight(indirectLight)

        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
        Logger.i(TAG, "Filament engine distrutto")
    }

    // ---------------------------------------------------------------- frame loop

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        choreographer.postFrameCallback(this)
        // Un'eccezione qui arriva al crash handler dell'app, che la scrive nel log con lo stack trace.
        renderFrame(frameTimeNanos)
    }

    private fun renderFrame(frameTimeNanos: Long) {
        val cpuStart = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0f else min((frameTimeNanos - lastFrameNanos) / 1e9f, 0.1f)
        lastFrameNanos = frameTimeNanos
        timeSeconds += dt

        val simStart = System.nanoTime()
        if (!simulationPaused) stepper.advance(dt) { world.step(it) }
        val simNanos = System.nanoTime() - simStart

        uploadInstanceData()
        updateCamera(dt)
        characterInstance.setParameter("time", timeSeconds)
        updateSirens()
        updateLootMarkers()

        val chain = swapChain
        if (chain != null && uiHelper.isReadyToRender && renderer.beginFrame(chain, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }

        accumulateStats(frameTimeNanos, simNanos, System.nanoTime() - cpuStart)
    }

    // Filament 1.82: setImage accetta solo Texture.PixelBufferDescriptor, il cui costruttore è deprecato.
    @Suppress("DEPRECATION")
    private fun uploadInstanceData() {
        val w = world
        val bytes = uploadBuffers[uploadIndex]
        val floats = uploadFloats[uploadIndex]
        uploadIndex = (uploadIndex + 1) % UPLOAD_BUFFERS

        floats.clear()
        for (i in 0 until w.count) {
            floats.put(w.posX[i])
            floats.put(w.posZ[i])
            floats.put(w.heading[i])
            val ci = colorIndexOf(w.owner[i])
            // Capi delle gang e della polizia: +100 = disegnati più grandi dallo shader.
            floats.put(if (ci >= 0f && (w.isLeader(i) || w.isForceLeader(i))) ci + LEADER_FLAG else ci)
        }
        // Il numero di entità cambia durante la partita (respawn dei neutrali).
        if (w.count != drawnInstances) {
            val rm = engine.renderableManager
            rm.setInstanceCount(rm.getInstance(characterEntity), w.count)
            drawnInstances = w.count
        }
        val rows = (w.count + DATA_WIDTH - 1) / DATA_WIDTH
        bytes.position(0)
        bytes.limit(rows * DATA_WIDTH * 16)
        dataTexture.setImage(
            engine, 0, 0, 0, DATA_WIDTH, rows,
            Texture.PixelBufferDescriptor(bytes, Texture.Format.RGBA, Texture.Type.FLOAT),
        )
    }

    private fun updateCamera(dt: Float) {
        val w = world
        val c = followCamera
        c.follow(w.posX[0], w.posZ[0], w.crowdSize[0], dt)
        camera.lookAt(
            c.x.toDouble(), c.eyeY.toDouble(), c.eyeZ.toDouble(),
            c.x.toDouble(), 0.0, c.targetZ.toDouble(),
        )
        updateLeaderBadges()
    }

    /** Posizione sullo schermo e dimensione della folla dei capi inquadrati, per i badge dell'HUD. */
    private fun updateLeaderBadges() {
        val w = world
        val b = leaderBadges
        b.largest = -1
        for (p in b.visible.indices) {
            val inGame = p < w.config.playerCount && w.alive[p]
            b.visible[p] = inGame &&
                followCamera.project(w.posX[p], BADGE_HEIGHT, w.posZ[p], viewAspect, b.screen, p * 2) &&
                b.screen[p * 2] in -0.1f..1.1f && b.screen[p * 2 + 1] in 0f..1.1f
            if (!inGame) continue
            b.size[p] = w.crowdSize[p]
            if (b.largest < 0 || b.size[p] > b.size[b.largest]) b.largest = p
        }
    }

    private fun accumulateStats(frameTimeNanos: Long, simNanos: Long, cpuNanos: Long) {
        if (statWindowStart == 0L) statWindowStart = frameTimeNanos
        statFrames++
        statSimNanos += simNanos
        statCpuNanos += cpuNanos
        val window = frameTimeNanos - statWindowStart
        val w = world
        val justFinished = w.isFinished && !resultPublished
        if (window >= 500_000_000L || justFinished) {
            resultPublished = w.isFinished
            onStats(
                FrameStats(
                    fps = statFrames * 1e9f / window.coerceAtLeast(1L),
                    simMs = statSimNanos / 1e6f / statFrames,
                    cpuFrameMs = statCpuNanos / 1e6f / statFrames,
                    entities = w.count,
                    playerCrowd = w.crowdSize[0],
                    neutrals = w.neutralCount,
                    remainingSeconds = w.remainingSeconds,
                    scores = w.ranking().map { PlayerScore(it, w.crowdSize[it], w.alive[it], w.reputation[it], w.cash[it]) },
                    result = w.result,
                    policeAgents = w.policeActive,
                    policeTarget = w.policeTarget,
                    graceRemaining = w.policeGraceRemaining,
                    lootRemaining = w.lootRemaining,
                    policeRetreating = w.policeRetreating,
                    specialAgents = w.specialActive,
                    specialTarget = w.specialTarget,
                ),
            )
            statFrames = 0; statSimNanos = 0; statCpuNanos = 0
            statWindowStart = frameTimeNanos
        }
    }

    // ---------------------------------------------------------------- costruzione scena

    private fun loadMaterial(asset: String): Material {
        val bytes = context.assets.open(asset).use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes).flip()
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    private fun solid(rgb: Int, roughness: Float = 0.8f): MaterialInstance =
        solidInstances.getOrPut(rgb) {
            solidMaterial.createInstance().apply {
                val c = Palette.linear(rgb)
                setParameter("baseColor", c[0], c[1], c[2])
                setParameter("roughness", roughness)
            }
        }

    private fun colorIndexOf(owner: Int): Float = when (owner) {
        CrowdWorld.NEUTRAL -> 0f
        CrowdWorld.POLICE -> Palette.POLICE_COLOR.toFloat()
        CrowdWorld.SPECIAL -> Palette.SPECIAL_COLOR.toFloat()
        CrowdWorld.DESTROYED, CrowdWorld.POLICE_DOWN, CrowdWorld.SPECIAL_DOWN -> -1f
        else -> (owner + 1).toFloat()
    }

    private fun buildLootMarkers() {
        for ((pool, material, shadows) in listOf(Triple(lootMarkers, moneyMaterial, true), Triple(lootBeams, moneyBeamMaterial, false))) {
            for (e in pool) {
                RenderableManager.Builder(1)
                    .boundingBox(boxMesh.bounds)
                    .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, boxMesh.vertexBuffer, boxMesh.indexBuffer, 0, boxMesh.indexCount)
                    .material(0, material)
                    .castShadows(shadows)
                    .receiveShadows(false)
                    .build(engine, e)
                engine.transformManager.create(e, 0, HIDDEN)
                scene.addEntity(e)
            }
        }
    }

    /**
     * Bottini disponibili: una mazzetta grande che ruota, ondeggia e pulsa, più un fascio verde
     * verticale ben visibile dalla camera alta.
     */
    private fun updateLootMarkers() {
        val tm = engine.transformManager
        val loot = world.loot
        for (k in lootMarkers.indices) {
            val inst = tm.getInstance(lootMarkers[k])
            val beamInst = tm.getInstance(lootBeams[k])
            val l = loot.getOrNull(k)
            if (l == null || !l.isAvailable) {
                tm.setTransform(inst, HIDDEN)
                tm.setTransform(beamInst, HIDDEN)
                continue
            }
            // fascio: dal terreno fino a 4.5 m, sottile
            tm.setTransform(
                beamInst,
                floatArrayOf(0.16f, 0f, 0f, 0f, 0f, 4.5f, 0f, 0f, 0f, 0f, 0.16f, 0f, l.x, 0f, l.z, 1f),
            )
            val base = when (l.source) {
                LootSource.CAR -> 2.4f
                LootSource.UMBRELLA -> 3.1f
                LootSource.DROP -> 1.0f
            }
            val y = base + kotlin.math.sin(timeSeconds * 2.5f + k) * 0.12f
            val a = timeSeconds * 1.6f + k
            val c = kotlin.math.cos(a)
            val s = kotlin.math.sin(a)
            val pulse = 1f + 0.12f * kotlin.math.sin(timeSeconds * 5f + k)
            val sx = 1.0f * pulse; val sy = 0.42f * pulse; val sz = 0.55f * pulse
            // centro della scatola unitaria a y = 0.5: la portiamo all'altezza voluta
            tm.setTransform(
                inst,
                floatArrayOf(c * sx, 0f, -s * sx, 0f, 0f, sy, 0f, 0f, s * sz, 0f, c * sz, 0f, l.x, y - sy / 2f, l.z, 1f),
            )
        }
    }

    /**
     * Lampeggiante sulla testa del capo di un corpo di polizia: due luci (rossa e blu) e una
     * luce puntiforme che colora il terreno. Le luci alternano quattro volte al secondo.
     */
    private inner class SirenRig {
        private val red = EntityManager.get().create()
        private val blue = EntityManager.get().create()
        private val beam = EntityManager.get().create()
        private val light = EntityManager.get().create()

        /** Materiale del fascio: cambia colore insieme alla luce accesa. */
        private val beamMaterial: MaterialInstance = lampMaterial.createInstance()

        init {
            for ((e, mi) in listOf(red to lampRed, blue to lampBlue, beam to beamMaterial)) {
                RenderableManager.Builder(1)
                    .boundingBox(boxMesh.bounds)
                    .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, boxMesh.vertexBuffer, boxMesh.indexBuffer, 0, boxMesh.indexCount)
                    .material(0, mi)
                    .castShadows(false)
                    .receiveShadows(false)
                    .build(engine, e)
                engine.transformManager.create(e, 0, HIDDEN)
                scene.addEntity(e)
            }
            LightManager.Builder(LightManager.Type.POINT)
                .color(1f, 0.1f, 0.1f)
                .intensity(0f)
                .falloff(SIREN_LIGHT_FALLOFF)
                .position(0f, -100f, 0f)
                .castShadows(false)
                .build(engine, light)
            scene.addEntity(light)
        }

        /**
         * Posiziona il lampeggiante sull'entità [leader]; -1 lo nasconde. Barra luminosa sulla
         * testa (rossa e blu) più un fascio verticale ben visibile dalla camera alta.
         */
        fun update(leader: Int, redOn: Boolean) {
            val w = world
            val tm = engine.transformManager
            val lm = engine.lightManager
            val li = lm.getInstance(light)
            if (leader < 0) {
                lm.setIntensity(li, 0f)
                for (e in intArrayOf(red, blue, beam)) tm.setTransform(tm.getInstance(e), HIDDEN)
                return
            }
            val x = w.posX[leader]
            val z = w.posZ[leader]
            val c = kotlin.math.cos(w.heading[leader])
            val s = kotlin.math.sin(w.heading[leader])
            fun place(e: Int, side: Float, y: Float, sx: Float, sy: Float, sz: Float) {
                // asse X locale = destra del personaggio (c, 0, -s), Z locale = avanti (s, 0, c)
                val px = x + c * side
                val pz = z - s * side
                tm.setTransform(
                    tm.getInstance(e),
                    floatArrayOf(c * sx, 0f, -s * sx, 0f, 0f, sy, 0f, 0f, s * sz, 0f, c * sz, 0f, px, y, pz, 1f),
                )
            }
            val headTop = 1.06f * LEADER_SCALE
            place(red, -0.14f, headTop, 0.26f, 0.16f, 0.24f)
            place(blue, 0.14f, headTop, 0.26f, 0.16f, 0.24f)
            place(beam, 0f, headTop + 0.3f, 0.12f, 2.6f, 0.12f)

            val lc = Palette.linear(if (redOn) Palette.LAMP_RED else Palette.LAMP_BLUE)
            beamMaterial.setParameter("color", lc[0] * 3f, lc[1] * 3f, lc[2] * 3f)
            lm.setColor(li, lc[0], lc[1], lc[2])
            lm.setIntensity(li, SIREN_LIGHT_INTENSITY)
            lm.setPosition(li, x, 2.5f, z)
        }

        fun destroy() {
            val rm = engine.renderableManager
            val tm = engine.transformManager
            for (e in intArrayOf(red, blue, beam)) { scene.remove(e); rm.destroy(e); tm.destroy(e); engine.destroyEntity(e) }
            scene.remove(light)
            engine.lightManager.destroy(light)
            engine.destroyEntity(light)
            engine.destroyMaterialInstance(beamMaterial)
        }
    }

    /** Aggiorna i lampeggianti di polizia ordinaria e corpo speciale (se schierato). */
    private fun updateSirens() {
        val redOn = ((timeSeconds * 4f).toInt() and 1) == 0
        val red = Palette.linear(Palette.LAMP_RED)
        val blue = Palette.linear(Palette.LAMP_BLUE)
        val bright = 4f
        val dim = 0.15f
        val rk = if (redOn) bright else dim
        val bk = if (redOn) dim else bright
        lampRed.setParameter("color", red[0] * rk, red[1] * rk, red[2] * rk)
        lampBlue.setParameter("color", blue[0] * bk, blue[1] * bk, blue[2] * bk)
        val w = world
        regularSiren.update(w.policeLeader, redOn)
        val special = w.specialPolice
        specialSiren.update(if (special != null && special.active) special.leader else -1, !redOn)
    }

    private fun buildSun() {
        val dir = floatArrayOf(0.45f, -1f, -0.35f)
        val l = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        val sunColor = Palette.linear(Palette.SUN)
        LightManager.Builder(LightManager.Type.SUN)
            .color(sunColor[0], sunColor[1], sunColor[2])
            .intensity(105_000f)
            .direction(dir[0] / l, dir[1] / l, dir[2] / l)
            .sunAngularRadius(1.9f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 1024
                shadowCascades = 2
                shadowFar = 70f
            })
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)
    }

    /** Box scalato: base a quota [y], dimensioni sx × sy × sz, centrato in (x, z). */
    private fun addBox(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, material: MaterialInstance, shadows: Boolean) {
        val e = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(boxMesh.bounds)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, boxMesh.vertexBuffer, boxMesh.indexBuffer, 0, boxMesh.indexCount)
            .material(0, material)
            .castShadows(shadows)
            .receiveShadows(true)
            .build(engine, e)
        val m = floatArrayOf(
            sx, 0f, 0f, 0f,
            0f, sy, 0f, 0f,
            0f, 0f, sz, 0f,
            x, y, z, 1f,
        )
        engine.transformManager.create(e, 0, m)
        scene.addEntity(e)
        staticEntities += e
    }

    /** Auto, palme, sdraio e ombrelloni: un'unica mesh, una sola draw call. */
    private fun buildProps() {
        val e = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(propsMesh.bounds)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, propsMesh.vertexBuffer, propsMesh.indexBuffer, 0, propsMesh.indexCount)
            .material(0, propsMaterial.defaultInstance)
            .castShadows(true)
            .receiveShadows(true)
            .build(engine, e)
        engine.transformManager.create(e, 0, floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
        scene.addEntity(e)
        staticEntities += e
        Logger.i(TAG, "Oggetti di scena: ${city.props.size} (${propsMesh.indexCount / 3} triangoli)")
    }

    private fun buildCity() {
        val half = city.halfSize
        val beach = city.beachStartX
        // Oceano: piano grande sotto la città, visibile oltre i bordi.
        addBox(0f, -0.6f, 0f, 600f, 0.1f, 600f, solid(Palette.OCEAN, 0.25f), shadows = false)
        // Asfalto (città) e sabbia (spiaggia ad est).
        val cityW = beach + half
        addBox((beach - half) / 2f, -0.1f, 0f, cityW, 0.1f, 2 * half, solid(Palette.ASPHALT), shadows = false)
        addBox((beach + half) / 2f, -0.1f, 0f, half - beach, 0.1f, 2 * half, solid(Palette.SAND, 0.95f), shadows = false)

        for (b in city.buildings) {
            val cx = (b.minX + b.maxX) / 2f
            val cz = (b.minZ + b.maxZ) / 2f
            val w = b.maxX - b.minX
            val d = b.maxZ - b.minZ
            // Marciapiede attorno all'edificio
            addBox(cx, 0f, cz, w + 1.2f, 0.08f, d + 1.2f, solid(Palette.SIDEWALK), shadows = false)
            addBox(cx, 0f, cz, w, b.height, d, solid(Palette.buildings[b.colorIndex % Palette.buildings.size], 0.7f), shadows = true)
        }
    }

    private fun buildCharacters() {
        RenderableManager.Builder(1)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, characterMesh.vertexBuffer, characterMesh.indexBuffer, 0, characterMesh.indexCount)
            .material(0, characterInstance)
            .instances(MAX_ENTITIES)
            // Tutte le istanze condividono un bounding box: copre l'intera mappa.
            .boundingBox(Box(0f, 1f, 0f, city.halfSize + 2f, 2f, city.halfSize + 2f))
            .culling(false)
            .castShadows(true)
            .receiveShadows(true)
            .build(engine, characterEntity)
        val rm = engine.renderableManager
        rm.setInstanceCount(rm.getInstance(characterEntity), world.count)
        drawnInstances = world.count
        scene.addEntity(characterEntity)
    }

    // ---------------------------------------------------------------- surface

    private inner class SurfaceCallback : UiHelper.RendererCallback {
        override fun onNativeWindowChanged(surface: Surface) {
            swapChain?.let { engine.destroySwapChain(it) }
            swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
            Logger.i(TAG, "SwapChain creata")
        }

        override fun onDetachedFromSurface() {
            swapChain?.let {
                engine.destroySwapChain(it)
                // La surface sta per essere distrutta: aspettiamo che la GPU abbia finito.
                engine.flushAndWait()
                swapChain = null
            }
        }

        override fun onResized(width: Int, height: Int) {
            view.viewport = Viewport(0, 0, width, height)
            aspect = width.toDouble() / height.toDouble()
            camera.setProjection(FollowCamera.FOV_DEGREES, aspect, FollowCamera.NEAR.toDouble(), 400.0, Camera.Fov.VERTICAL)
            viewAspect = aspect.toFloat()
            Logger.i(TAG, "Viewport ${width}x$height")
        }
    }
}

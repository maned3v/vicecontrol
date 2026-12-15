package com.manedev.npccontrol.render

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
import com.manedev.npccontrol.core.BotProfile
import com.manedev.npccontrol.core.CityLayout
import com.manedev.npccontrol.core.CrowdWorld
import com.manedev.npccontrol.core.Difficulty
import com.manedev.npccontrol.core.FixedStepper
import com.manedev.npccontrol.core.Logger
import com.manedev.npccontrol.core.MatchResult
import com.manedev.npccontrol.core.WorldConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.min
import kotlin.math.sqrt

data class PlayerScore(val player: Int, val size: Int, val alive: Boolean)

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
)

/** Colore sRGB (0xRRGGBB) del giocatore [player], uguale a quello della sua folla. */
fun playerColorRgb(player: Int): Int = Palette.crowd[player + 1]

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
        private const val DATA_WIDTH = 64
        private const val DATA_HEIGHT = MAX_ENTITIES / DATA_WIDTH
        private const val UPLOAD_BUFFERS = 3

        init {
            Filament.init()
        }
    }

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
    private var timeSeconds = 0f
    private var camX = 0f
    private var camZ = 0f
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
            val palette = Palette.crowdPaletteLinearRgba()
            setParameter("palette", MaterialInstance.FloatElement.FLOAT4, palette, 0, palette.size / 4)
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
        buildCity()
        buildProps()
        buildCharacters()

        view.scene = scene
        view.camera = camera
        view.antiAliasing = View.AntiAliasing.FXAA
        view.isShadowingEnabled = true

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
    fun newMatch(entityCount: Int, durationSeconds: Float, difficulty: Difficulty) {
        val n = entityCount.coerceIn(WorldConfig.MAX_PLAYERS, MAX_ENTITIES)
        world = CrowdWorld(
            city,
            WorldConfig(
                entityCount = n,
                maxEntities = min(n * 2, MAX_ENTITIES),
                durationSeconds = durationSeconds,
                seed = System.nanoTime(),
                bots = BotProfile.of(difficulty),
            ),
        )
        resultPublished = false
        Logger.i(TAG, "Nuova partita: $n entità, ${durationSeconds.toInt()} s, difficoltà $difficulty")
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
        stepper.advance(dt) { world.step(it) }
        val simNanos = System.nanoTime() - simStart

        uploadInstanceData()
        updateCamera(dt)
        characterInstance.setParameter("time", timeSeconds)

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
            floats.put((w.owner[i] + 1).toFloat())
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
        val follow = min(1f, dt * 5f)
        camX += (w.posX[0] - camX) * follow
        camZ += (w.posZ[0] - camZ) * follow
        // Più la folla cresce, più la camera si allontana.
        val zoom = 1f + sqrt(w.crowdSize[0].toFloat()) * 0.04f
        val height = 22.0 * zoom
        val back = 17.0 * zoom
        camera.lookAt(camX.toDouble(), height, camZ + back, camX.toDouble(), 0.0, camZ - 1.0)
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
                    scores = w.ranking().map { PlayerScore(it, w.crowdSize[it], w.alive[it]) },
                    result = w.result,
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
            camera.setProjection(45.0, aspect, 1.0, 400.0, Camera.Fov.VERTICAL)
            Logger.i(TAG, "Viewport ${width}x$height")
        }
    }
}

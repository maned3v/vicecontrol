package com.manedev.npccontrol.core

import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

data class WorldConfig(
    val playerCount: Int = 8,
    /** Entità presenti all'avvio (leader + seguaci + neutrali). */
    val entityCount: Int = 1000,
    /** Tetto massimo di entità, inclusi i neutrali che ricompaiono durante la partita. */
    val maxEntities: Int = entityCount * 2,
    val initialFollowers: Int = 5,
    val seed: Long = 1L,
    val durationSeconds: Float = 300f,
    val leaderSpeed: Float = 7.2f,
    val followerSpeed: Float = 9f,
    val neutralSpeed: Float = 1.44f,
    val bodyRadius: Float = 0.28f,
    val captureRadius: Float = 0.6f,
    /** Ogni membro della folla più grande può rubare un avversario al massimo ogni [stealInterval] secondi. */
    val stealInterval: Float = 0.3f,
    val neutralRespawnPerSecond: Float = 6f,
    /** I neutrali ricompaiono finché sono meno di questa frazione di quelli iniziali. */
    val neutralTargetFraction: Float = 0.5f,
    /**
     * Probabilità che un neutrale ricompaia vicino al leader di una folla in svantaggio
     * (meno della metà della folla più grande), per permettere di recuperare.
     */
    val catchUpSpawnChance: Float = 0.6f,
    /** Comportamento e vantaggi dei bot (livello di difficoltà). */
    val bots: BotProfile = BotProfile.NORMAL,
) {
    init {
        require(playerCount in 1..MAX_PLAYERS) { "playerCount deve essere tra 1 e $MAX_PLAYERS" }
        require(entityCount >= playerCount) { "entityCount deve essere >= playerCount" }
        require(maxEntities >= entityCount) { "maxEntities deve essere >= entityCount" }
        require(durationSeconds > 0f) { "durationSeconds deve essere > 0" }
    }

    companion object {
        const val MAX_PLAYERS = 8
    }
}

enum class EndReason {
    /** Tempo scaduto: vince la folla più numerosa (a pari merito vincono tutte). */
    TIMEOUT,
    /** È rimasto un solo giocatore in gioco. */
    LAST_STANDING,
    /** Il giocatore umano è stato eliminato. */
    PLAYER_ELIMINATED,
}

data class MatchResult(
    val winners: List<Int>,
    val reason: EndReason,
    /** Classifica finale: indici dei giocatori dal primo all'ultimo. */
    val ranking: List<Int>,
    /** Folla più grande raggiunta da ciascun giocatore durante la partita. */
    val peakSizes: List<Int>,
)

/**
 * Stato e regole della partita, in layout SoA (array paralleli) per evitare allocazioni e
 * permettere al renderer di leggere direttamente i dati.
 *
 * Le entità 0 until playerCount nascono come leader; il leader 0 è il giocatore umano.
 * owner = NEUTRAL per gli NPC bianchi, altrimenti l'indice del giocatore. Un leader eliminato
 * resta in gioco come seguace della folla che lo ha catturato.
 *
 * Regole:
 * - un neutrale che tocca un membro qualsiasi di una folla entra in quella folla;
 * - al contatto tra membri di folle diverse, la folla più numerosa ruba il membro avversario
 *   (a pari numero non succede niente); ogni membro ruba al massimo uno ogni stealInterval;
 * - un leader si può catturare solo quando è rimasto senza folla: il giocatore è eliminato;
 * - la partita finisce allo scadere del tempo, quando resta un solo giocatore o quando
 *   viene eliminato il giocatore umano.
 */
class CrowdWorld(val city: CityLayout, val config: WorldConfig) {
    val capacity: Int = config.maxEntities
    val playerCount: Int = config.playerCount

    var count: Int = config.entityCount
        private set

    val posX = FloatArray(capacity)
    val posZ = FloatArray(capacity)
    val velX = FloatArray(capacity)
    val velZ = FloatArray(capacity)
    val heading = FloatArray(capacity)
    val owner = IntArray(capacity)
    val crowdSize = IntArray(playerCount)
    val peakCrowdSize = IntArray(playerCount)
    val alive = BooleanArray(playerCount) { true }

    /** Giocatori nell'ordine in cui sono stati eliminati. */
    val eliminationOrder = ArrayList<Int>()

    /** Input del giocatore umano, componenti in [-1, 1]. */
    var inputX = 0f
    var inputZ = 0f

    var elapsedSeconds = 0f
        private set

    var result: MatchResult? = null
        private set

    val isFinished: Boolean get() = result != null
    val remainingSeconds: Float get() = max(0f, config.durationSeconds - elapsedSeconds)
    val neutralCount: Int get() = count - crowdSize.sum()

    internal val rnd = Random(config.seed)
    private val hash = SpatialHash(city.halfSize, cellSize = 1f, capacity = capacity)
    private val obstacleGrid = ObstacleGrid(city.obstacles, city.halfSize, margin = config.bodyRadius)
    private val wanderTimer = FloatArray(capacity)
    private val stealCooldown = FloatArray(capacity)
    private val neutralTarget: Int
    private var respawnAccumulator = 0f
    private val bots: BotController

    init {
        spawn()
        crowdSize.copyInto(peakCrowdSize)
        neutralTarget = (neutralCount * config.neutralTargetFraction).toInt()
        bots = BotController(this)
    }

    /** true se l'entità è il leader (vivo) della propria folla. */
    fun isLeader(i: Int) = i < playerCount && owner[i] == i

    /** Giocatori in gioco per dimensione decrescente, poi gli eliminati dall'ultimo al primo. */
    fun ranking(): List<Int> {
        val living = (0 until playerCount).filter { alive[it] }.sortedWith(
            compareByDescending<Int> { crowdSize[it] }.thenBy { it },
        )
        return living + eliminationOrder.asReversed()
    }

    // ------------------------------------------------------------------ spawn

    private fun spawn() {
        owner.fill(NEUTRAL)
        val order = (0 until city.intersectionCount).shuffled(rnd)
        for (p in 0 until playerCount) {
            val k = order[p % order.size]
            posX[p] = city.intersections[k * 2]
            posZ[p] = city.intersections[k * 2 + 1]
            owner[p] = p
            crowdSize[p] = 1
        }

        val maxFollowers = (count - playerCount) / playerCount
        val followers = min(config.initialFollowers, maxFollowers)
        var next = playerCount
        for (p in 0 until playerCount) {
            repeat(followers) {
                placeNear(next, posX[p], posZ[p], 2f)
                owner[next] = p
                crowdSize[p]++
                next++
            }
        }
        while (next < count) {
            placeRandomFree(next)
            wanderTimer[next] = rnd.nextFloat() * 2f
            next++
        }
    }

    private fun placeNear(i: Int, x: Float, z: Float, spread: Float) {
        repeat(20) {
            val px = x + (rnd.nextFloat() * 2 - 1) * spread
            val pz = z + (rnd.nextFloat() * 2 - 1) * spread
            if (city.isInside(px, pz) && !city.isBlocked(px, pz, config.bodyRadius)) {
                posX[i] = px; posZ[i] = pz
                return
            }
        }
        posX[i] = x; posZ[i] = z
    }

    internal fun placeRandomFree(i: Int) {
        val h = city.halfSize - 1f
        while (true) {
            val px = (rnd.nextFloat() * 2 - 1) * h
            val pz = (rnd.nextFloat() * 2 - 1) * h
            if (!city.isBlocked(px, pz, config.bodyRadius)) {
                posX[i] = px; posZ[i] = pz
                return
            }
        }
    }

    // ------------------------------------------------------------------ step

    fun step(dt: Float) {
        if (isFinished) return
        steerHuman()
        bots.update(dt)
        steerFollowersAndNeutrals(dt)
        integrate(dt)
        for (i in 0 until count) if (stealCooldown[i] > 0f) stealCooldown[i] -= dt
        resolveContacts()
        resolveStatic()
        respawnNeutrals(dt)
        elapsedSeconds += dt
        checkEnd()
    }

    private fun steerHuman() {
        if (!alive[0]) return
        var ix = inputX
        var iz = inputZ
        val len = sqrt(ix * ix + iz * iz)
        if (len > 1f) { ix /= len; iz /= len }
        velX[0] = ix * config.leaderSpeed
        velZ[0] = iz * config.leaderSpeed
    }

    private fun steerFollowersAndNeutrals(dt: Float) {
        val blend = min(1f, dt * 8f)
        for (i in 0 until count) {
            if (isLeader(i)) continue
            val o = owner[i]
            if (o == NEUTRAL) {
                wanderTimer[i] -= dt
                if (wanderTimer[i] <= 0f) {
                    wanderTimer[i] = 1f + rnd.nextFloat() * 2f
                    if (rnd.nextFloat() < 0.3f) {
                        velX[i] = 0f; velZ[i] = 0f
                    } else {
                        val a = rnd.nextFloat() * TWO_PI
                        velX[i] = kotlin.math.sin(a) * config.neutralSpeed
                        velZ[i] = kotlin.math.cos(a) * config.neutralSpeed
                    }
                }
            } else {
                val dx = posX[o] - posX[i]
                val dz = posZ[o] - posZ[i]
                val d = sqrt(dx * dx + dz * dz)
                var tx = 0f
                var tz = 0f
                if (d > 0.001f) {
                    val s = min(config.followerSpeed, d * 2.5f)
                    tx = dx / d * s
                    tz = dz / d * s
                }
                velX[i] += (tx - velX[i]) * blend
                velZ[i] += (tz - velZ[i]) * blend
            }
        }
    }

    private fun integrate(dt: Float) {
        for (i in 0 until count) {
            posX[i] += velX[i] * dt
            posZ[i] += velZ[i] * dt
            val vx = velX[i]
            val vz = velZ[i]
            if (vx * vx + vz * vz > 0.01f) heading[i] = atan2(vx, vz)
        }
    }

    private fun resolveContacts() {
        hash.rebuild(posX, posZ, count)
        val minDist = config.bodyRadius * 2f
        val minDist2 = minDist * minDist
        val maxCapture = config.captureRadius * maxOf(1f, config.bots.eatBoost)
        val maxCapture2 = maxCapture * maxCapture
        val radius = maxOf(minDist, maxCapture)
        for (i in 0 until count) {
            val xi = posX[i]
            val zi = posZ[i]
            hash.forEachCandidate(xi, zi, radius) { j ->
                if (j > i) {
                    val dx = posX[j] - xi
                    val dz = posZ[j] - zi
                    val d2 = dx * dx + dz * dz
                    if (d2 < maxCapture2) interact(i, j, d2)
                    if (d2 < minDist2 && d2 > 1e-8f) {
                        val d = sqrt(d2)
                        val push = (minDist - d) / d
                        // I leader si spostano poco: è la folla che si apre attorno a loro.
                        val wi = if (isLeader(i)) 0.1f else 0.5f
                        val wj = if (isLeader(j)) 0.1f else 0.5f
                        posX[i] -= dx * push * wi
                        posZ[i] -= dz * push * wi
                        posX[j] += dx * push * wj
                        posZ[j] += dz * push * wj
                    }
                }
            }
        }
    }

    /** Distanza a cui le entità della folla [player] catturano e rubano. */
    private fun reach2(player: Int): Float {
        val r = if (player == 0) config.captureRadius else config.captureRadius * config.bots.eatBoost
        return r * r
    }

    private fun interact(a: Int, b: Int, d2: Float) {
        val oa = owner[a]
        val ob = owner[b]
        if (oa == ob) return
        when {
            oa == NEUTRAL -> if (d2 < reach2(ob)) convert(a, ob)
            ob == NEUTRAL -> if (d2 < reach2(oa)) convert(b, oa)
            crowdSize[oa] > crowdSize[ob] -> if (d2 < reach2(oa)) trySteal(attacker = a, victim = b)
            crowdSize[ob] > crowdSize[oa] -> if (d2 < reach2(ob)) trySteal(attacker = b, victim = a)
            // pari numero: nessun furto
        }
    }

    private fun trySteal(attacker: Int, victim: Int) {
        if (stealCooldown[attacker] > 0f) return
        // Il leader si cattura solo quando è rimasto senza folla.
        if (isLeader(victim) && crowdSize[victim] > 1) return
        val thief = owner[attacker]
        convert(victim, thief)
        val interval = if (thief == 0) config.stealInterval else config.stealInterval / config.bots.eatBoost
        stealCooldown[attacker] = interval
        stealCooldown[victim] = interval
    }

    private fun convert(i: Int, newOwner: Int) {
        val old = owner[i]
        val wasLeader = isLeader(i)
        if (old != NEUTRAL) crowdSize[old]--
        owner[i] = newOwner
        crowdSize[newOwner]++
        if (crowdSize[newOwner] > peakCrowdSize[newOwner]) peakCrowdSize[newOwner] = crowdSize[newOwner]
        if (wasLeader) {
            alive[old] = false
            eliminationOrder += old
            Logger.i(TAG, "Giocatore $old eliminato dal giocatore $newOwner a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s")
        }
    }

    private fun resolveStatic() {
        val r = config.bodyRadius
        val h = city.halfSize - r
        for (i in 0 until count) {
            var x = posX[i].coerceIn(-h, h)
            var z = posZ[i].coerceIn(-h, h)
            for (k in obstacleGrid.near(x, z)) {
                val b = obstacleGrid.obstacles[k]
                val minX = b.minX - r
                val maxX = b.maxX + r
                val minZ = b.minZ - r
                val maxZ = b.maxZ + r
                if (x > minX && x < maxX && z > minZ && z < maxZ) {
                    val pl = x - minX
                    val pr = maxX - x
                    val pd = z - minZ
                    val pu = maxZ - z
                    val m = minOf(minOf(pl, pr), minOf(pd, pu))
                    when (m) {
                        pl -> { x = minX; velX[i] = 0f }
                        pr -> { x = maxX; velX[i] = 0f }
                        pd -> { z = minZ; velZ[i] = 0f }
                        else -> { z = maxZ; velZ[i] = 0f }
                    }
                }
            }
            posX[i] = x
            posZ[i] = z
        }
    }

    /**
     * Moltiplicatore del respawn dei neutrali (1..3): cresce quando restano pochi giocatori
     * e quando una sola folla possiede gran parte delle entità.
     */
    fun respawnMultiplier(): Float {
        val living = alive.count { it }
        val fewPlayers = if (playerCount > 1) 1f + (playerCount - living).toFloat() / (playerCount - 1) else 1f
        val owned = crowdSize.sum().coerceAtLeast(1)
        val dominance = crowdSize.max().toFloat() / owned
        val dominant = 1f + max(0f, dominance - 0.3f) * 2.5f
        return min(fewPlayers * dominant, 3f)
    }

    private fun respawnNeutrals(dt: Float) {
        val multiplier = respawnMultiplier()
        val target = (neutralTarget * multiplier).toInt()
        respawnAccumulator += dt * config.neutralRespawnPerSecond * multiplier
        while (respawnAccumulator >= 1f) {
            respawnAccumulator -= 1f
            if (count >= capacity || neutralCount >= target) {
                respawnAccumulator = 0f
                return
            }
            val i = count++
            owner[i] = NEUTRAL
            velX[i] = 0f; velZ[i] = 0f
            stealCooldown[i] = 0f
            wanderTimer[i] = rnd.nextFloat() * 2f
            if (rnd.nextFloat() >= config.catchUpSpawnChance || !placeNearUnderdog(i)) placeRandomFree(i)
        }
    }

    /** Posiziona l'entità a 6..18 m dal leader di una folla in svantaggio; false se non ce ne sono. */
    private fun placeNearUnderdog(i: Int): Boolean {
        val biggest = crowdSize.max()
        var candidates = 0
        for (p in 0 until playerCount) if (alive[p] && crowdSize[p] * 2 < biggest) candidates++
        if (candidates == 0) return false
        var pick = rnd.nextInt(candidates)
        var leader = -1
        for (p in 0 until playerCount) {
            if (alive[p] && crowdSize[p] * 2 < biggest) {
                if (pick == 0) { leader = p; break }
                pick--
            }
        }
        val h = city.halfSize - 1f
        repeat(12) {
            val a = rnd.nextFloat() * TWO_PI
            val d = 6f + rnd.nextFloat() * 12f
            val px = posX[leader] + kotlin.math.sin(a) * d
            val pz = posZ[leader] + kotlin.math.cos(a) * d
            if (px > -h && px < h && pz > -h && pz < h && !city.isBlocked(px, pz, config.bodyRadius)) {
                posX[i] = px; posZ[i] = pz
                return true
            }
        }
        return false
    }

    private fun checkEnd() {
        val reason = when {
            !alive[0] -> EndReason.PLAYER_ELIMINATED
            alive.count { it } <= 1 -> EndReason.LAST_STANDING
            elapsedSeconds >= config.durationSeconds -> EndReason.TIMEOUT
            else -> return
        }
        val ranking = ranking()
        val best = (0 until playerCount).filter { alive[it] }.maxOfOrNull { crowdSize[it] } ?: 0
        val winners = (0 until playerCount).filter { alive[it] && crowdSize[it] == best }
        result = MatchResult(winners, reason, ranking, peakCrowdSize.toList())
        Logger.i(TAG, "Fine partita ($reason) a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s, vincitori $winners, classifica $ranking")
    }

    companion object {
        const val NEUTRAL = -1
        private const val TAG = "CrowdWorld"
        private const val TWO_PI = (2.0 * Math.PI).toFloat()
    }
}

/** Accumulatore a timestep fisso: la simulazione avanza sempre a passi di [stepSeconds]. */
class FixedStepper(val stepSeconds: Float = 1f / 60f, private val maxStepsPerFrame: Int = 4) {
    private var accumulator = 0f

    /** Restituisce il numero di passi eseguiti. */
    inline fun advance(frameSeconds: Float, step: (Float) -> Unit): Int {
        var steps = 0
        addTime(frameSeconds)
        while (canStep(steps)) {
            step(stepSeconds)
            consume()
            steps++
        }
        return steps
    }

    fun addTime(seconds: Float) {
        // Dopo una pausa lunga non vogliamo una raffica di passi: si scarta il tempo in eccesso.
        accumulator = min(accumulator + seconds, stepSeconds * maxStepsPerFrame)
    }

    fun canStep(stepsDone: Int): Boolean = accumulator >= stepSeconds && stepsDone < maxStepsPerFrame
    fun consume() { accumulator -= stepSeconds }
}

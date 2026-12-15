package com.manedev.npccontrol.core

import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

data class WorldConfig(
    val playerCount: Int = 8,
    val entityCount: Int = 1000,
    val initialFollowers: Int = 5,
    val seed: Long = 1L,
    val leaderSpeed: Float = 6f,
    val followerSpeed: Float = 7.5f,
    val neutralSpeed: Float = 1.2f,
    val bodyRadius: Float = 0.28f,
    val captureRadius: Float = 0.6f,
) {
    init {
        require(playerCount in 1..MAX_PLAYERS) { "playerCount deve essere tra 1 e $MAX_PLAYERS" }
        require(entityCount >= playerCount) { "entityCount deve essere >= playerCount" }
    }

    companion object {
        const val MAX_PLAYERS = 8
    }
}

/**
 * Stato della simulazione in layout SoA (array paralleli) per evitare allocazioni e
 * permettere al renderer di leggere direttamente i dati.
 *
 * Le entità 0 until playerCount sono i leader; il leader 0 è il giocatore umano.
 * owner = NEUTRAL per gli NPC bianchi, altrimenti l'indice del giocatore.
 *
 * Questa è la versione dello spike: movimento, separazione, collisioni e cattura dei neutrali.
 * Furto tra folle, eliminazione e timer arrivano nella milestone "core".
 */
class CrowdWorld(val city: CityLayout, val config: WorldConfig) {
    val count: Int = config.entityCount
    val playerCount: Int = config.playerCount

    val posX = FloatArray(count)
    val posZ = FloatArray(count)
    val velX = FloatArray(count)
    val velZ = FloatArray(count)
    val heading = FloatArray(count)
    val owner = IntArray(count)
    val crowdSize = IntArray(playerCount)

    /** Input del giocatore umano, componenti in [-1, 1]. */
    var inputX = 0f
    var inputZ = 0f

    var elapsedSeconds = 0f
        private set

    private val rnd = Random(config.seed)
    private val hash = SpatialHash(city.halfSize, cellSize = 1f, capacity = count)
    private val wanderTimer = FloatArray(count)
    private val waypointX = FloatArray(playerCount)
    private val waypointZ = FloatArray(playerCount)
    private val waypointTimer = FloatArray(playerCount)

    init {
        spawn()
    }

    fun isLeader(i: Int) = i < playerCount

    private fun spawn() {
        owner.fill(NEUTRAL)
        val roads = city.roadLines
        val intersections = ArrayList<Pair<Float, Float>>()
        for (x in roads) for (z in roads) intersections += x to z
        intersections.shuffle(rnd)

        for (p in 0 until playerCount) {
            val (x, z) = intersections[p % intersections.size]
            posX[p] = x
            posZ[p] = z
            owner[p] = p
            crowdSize[p] = 1
            pickWaypoint(p)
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

    private fun placeRandomFree(i: Int) {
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

    private fun pickWaypoint(p: Int) {
        val roads = city.roadLines
        waypointX[p] = roads[rnd.nextInt(roads.size)]
        waypointZ[p] = roads[rnd.nextInt(roads.size)]
        waypointTimer[p] = 4f + rnd.nextFloat() * 4f
    }

    fun step(dt: Float) {
        steerLeaders(dt)
        steerFollowersAndNeutrals(dt)
        integrate(dt)
        resolveContacts()
        resolveStatic()
        elapsedSeconds += dt
    }

    private fun steerLeaders(dt: Float) {
        // Giocatore umano
        var ix = inputX
        var iz = inputZ
        val len = sqrt(ix * ix + iz * iz)
        if (len > 1f) { ix /= len; iz /= len }
        velX[0] = ix * config.leaderSpeed
        velZ[0] = iz * config.leaderSpeed

        // Bot: inseguono waypoint sugli incroci stradali
        for (p in 1 until playerCount) {
            waypointTimer[p] -= dt
            val dx = waypointX[p] - posX[p]
            val dz = waypointZ[p] - posZ[p]
            val d = sqrt(dx * dx + dz * dz)
            if (d < 1.5f || waypointTimer[p] <= 0f) pickWaypoint(p)
            if (d > 0.001f) {
                val s = config.leaderSpeed * 0.85f
                velX[p] = dx / d * s
                velZ[p] = dz / d * s
            }
        }
    }

    private fun steerFollowersAndNeutrals(dt: Float) {
        val blend = min(1f, dt * 8f)
        for (i in playerCount until count) {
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
        val capture2 = config.captureRadius * config.captureRadius
        val radius = maxOf(minDist, config.captureRadius)
        for (i in 0 until count) {
            val xi = posX[i]
            val zi = posZ[i]
            hash.forEachCandidate(xi, zi, radius) { j ->
                if (j > i) {
                    val dx = posX[j] - xi
                    val dz = posZ[j] - zi
                    val d2 = dx * dx + dz * dz
                    if (d2 < capture2) tryCapture(i, j)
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

    private fun tryCapture(a: Int, b: Int) {
        val oa = owner[a]
        val ob = owner[b]
        if (oa != NEUTRAL && ob == NEUTRAL) {
            owner[b] = oa; crowdSize[oa]++
        } else if (ob != NEUTRAL && oa == NEUTRAL) {
            owner[a] = ob; crowdSize[ob]++
        }
    }

    private fun resolveStatic() {
        val r = config.bodyRadius
        val h = city.halfSize - r
        for (i in 0 until count) {
            var x = posX[i].coerceIn(-h, h)
            var z = posZ[i].coerceIn(-h, h)
            for (b in city.buildings) {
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

    companion object {
        const val NEUTRAL = -1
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

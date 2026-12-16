package com.manedev.turfcontrol.core

import kotlin.math.sqrt

enum class BotMode { COLLECT, LOOT, CHASE, FLEE, WANDER }

/**
 * Intelligenza dei leader controllati dal computer (giocatori 1 until playerCount).
 *
 * Ogni [BotProfile.replanSeconds] circa il bot sceglie un obiettivo:
 * 1. FLEE: una folla molto più grande è vicina → scappa nella direzione opposta;
 * 2. CHASE: una folla più piccola è a portata → insegue il suo leader;
 * 3. COLLECT: va verso il neutrale più vicino tra un campione casuale;
 * 4. WANDER: nessun neutrale trovato → incrocio casuale.
 *
 * Navigazione: se un edificio blocca la vista dell'obiettivo, passa per l'incrocio visibile
 * che minimizza la distanza totale (bot → incrocio → obiettivo).
 */
class BotController(private val world: CrowdWorld) {

    private val n = world.playerCount
    private val profile = world.config.bots
    val mode = Array(n) { BotMode.WANDER }
    private val targetX = FloatArray(n)
    private val targetZ = FloatArray(n)
    private val goalX = FloatArray(n)
    private val goalZ = FloatArray(n)
    private val replanTimer = FloatArray(n) { it * 0.05f }

    fun update(dt: Float) {
        val city = world.city
        for (p in 1 until n) {
            if (!world.alive[p]) continue
            replanTimer[p] -= dt
            val x = world.posX[p]
            val z = world.posZ[p]
            if (replanTimer[p] <= 0f || dist(x, z, goalX[p], goalZ[p]) < 1.2f) {
                chooseTarget(p)
                chooseGoal(p, city)
                replanTimer[p] = profile.replanSeconds + world.rnd.nextFloat() * 0.2f
            }
            val dx = goalX[p] - x
            val dz = goalZ[p] - z
            val d = sqrt(dx * dx + dz * dz)
            val speed = world.config.leaderSpeed * BASE_SPEED_FACTOR * profile.speedBoost
            if (d > 0.05f) {
                world.velX[p] = dx / d * speed
                world.velZ[p] = dz / d * speed
            } else {
                world.velX[p] = 0f
                world.velZ[p] = 0f
            }
        }
    }

    private fun chooseTarget(p: Int) {
        val x = world.posX[p]
        val z = world.posZ[p]
        val mySize = world.crowdSize[p]

        // 1. Minaccia più vicina
        var threat = -1
        var threatD = profile.fleeRadius
        // 2. Preda più vicina
        var prey = -1
        var preyD = profile.chaseRadius
        for (q in 0 until n) {
            if (q == p || !world.alive[q]) continue
            val d = dist(x, z, world.posX[q], world.posZ[q])
            val other = world.crowdSize[q]
            if (other > mySize * profile.threatRatio && d < threatD) { threat = q; threatD = d }
            if (other * PREY_RATIO < mySize && d < preyD) { prey = q; preyD = d }
        }
        // Un bot ricercato scappa dai corpi di polizia che lo cercano, se non è abbastanza grande
        // da affrontarli (l'indice della minaccia è quello dell'entità capo).
        for (f in world.forces) {
            if (!f.active || (f.kind == ForceKind.REGULAR && world.policeInGrace)) continue
            if (!f.targets(p, world.reputation[p]) || world.canFight(f, p)) continue
            val cop = f.leader
            val d = dist(x, z, world.posX[cop], world.posZ[cop])
            if (d < profile.fleeRadius * POLICE_FLEE_FACTOR && (threat < 0 || d < threatD)) { threat = cop; threatD = d }
        }

        when {
            threat >= 0 -> {
                mode[p] = BotMode.FLEE
                var ax = x - world.posX[threat]
                var az = z - world.posZ[threat]
                val l = sqrt(ax * ax + az * az).coerceAtLeast(0.001f)
                ax /= l; az /= l
                val h = world.city.halfSize - 2f
                targetX[p] = (x + ax * FLEE_DISTANCE).coerceIn(-h, h)
                targetZ[p] = (z + az * FLEE_DISTANCE).coerceIn(-h, h)
            }
            prey >= 0 -> {
                mode[p] = BotMode.CHASE
                targetX[p] = world.posX[prey]
                targetZ[p] = world.posZ[prey]
            }
            else -> {
                // Bottino in vista: ha la precedenza sui neutrali.
                var loot: Loot? = null
                var lootD = profile.chaseRadius
                for (l in world.loot) {
                    if (!l.isAvailable) continue
                    val d = Loot.distance(l, x, z)
                    if (d < lootD) { lootD = d; loot = l }
                }
                if (loot != null) {
                    mode[p] = BotMode.LOOT
                    targetX[p] = loot.approachX
                    targetZ[p] = loot.approachZ
                    return
                }
                var best = -1
                var bestD = Float.MAX_VALUE
                repeat(profile.neutralSamples) {
                    val i = world.rnd.nextInt(world.count)
                    if (world.owner[i] == CrowdWorld.NEUTRAL) {
                        val d = dist(x, z, world.posX[i], world.posZ[i])
                        if (d < bestD) { bestD = d; best = i }
                    }
                }
                if (best >= 0) {
                    mode[p] = BotMode.COLLECT
                    targetX[p] = world.posX[best]
                    targetZ[p] = world.posZ[best]
                } else {
                    mode[p] = BotMode.WANDER
                    val k = world.rnd.nextInt(world.city.intersectionCount)
                    targetX[p] = world.city.intersections[k * 2]
                    targetZ[p] = world.city.intersections[k * 2 + 1]
                }
            }
        }
    }

    private fun chooseGoal(p: Int, city: CityLayout) {
        val out = navigationGoal(city, world.posX[p], world.posZ[p], targetX[p], targetZ[p], world.config.bodyRadius)
        goalX[p] = out[0]; goalZ[p] = out[1]
    }

    private fun dist(ax: Float, az: Float, bx: Float, bz: Float): Float {
        val dx = bx - ax
        val dz = bz - az
        return sqrt(dx * dx + dz * dz)
    }

    companion object {
        /** Velocità dei leader bot rispetto al giocatore, prima del boost del profilo. */
        const val BASE_SPEED_FACTOR = 0.92f
        const val FLEE_DISTANCE = 14f
        const val PREY_RATIO = 1.15f
        /** Un bot cattivo scappa dal Poliziotto entro fleeRadius × questo fattore. */
        const val POLICE_FLEE_FACTOR = 1.5f
    }
}

/**
 * Prossimo punto verso cui muoversi per raggiungere (tx, tz): l'obiettivo stesso se è in vista,
 * altrimenti l'incrocio visibile che minimizza la distanza totale (posizione → incrocio → obiettivo).
 */
internal fun navigationGoal(city: CityLayout, x: Float, z: Float, tx: Float, tz: Float, margin: Float): FloatArray {
    if (city.hasLineOfSight(x, z, tx, tz, margin)) return floatArrayOf(tx, tz)
    fun dist(ax: Float, az: Float, bx: Float, bz: Float) = kotlin.math.hypot(bx - ax, bz - az)
    var bestCost = Float.MAX_VALUE
    var bx = tx
    var bz = tz
    val pts = city.intersections
    for (k in 0 until city.intersectionCount) {
        val ix = pts[k * 2]
        val iz = pts[k * 2 + 1]
        val toI = dist(x, z, ix, iz)
        if (toI < 1.5f) continue // ci siamo già sopra: scegliamo il prossimo
        if (!city.hasLineOfSight(x, z, ix, iz, margin)) continue
        val cost = toI + dist(ix, iz, tx, tz)
        if (cost < bestCost) { bestCost = cost; bx = ix; bz = iz }
    }
    return floatArrayOf(bx, bz)
}

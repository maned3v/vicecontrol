package com.manedev.turfcontrol.core

import kotlin.math.hypot

/**
 * Intelligenza del Poliziotto. Vede i giocatori fino a [vision] (il doppio della distanza a cui
 * i bot vedono le prede) e insegue quello con il punteggio di attrazione più alto:
 * `cattiveria / (distanza + 10)`, così più un giocatore è cattivo più lo attira, anche da lontano.
 * Se nessun cattivo è in vista pattuglia gli incroci. Si muove alla stessa velocità dei bot.
 *
 * La polizia non indietreggia davanti alle gang, nemmeno le più numerose: le attacca.
 * Ritirata: solo quando è stata "mangiata", cioè quando restano [retreatThreshold] agenti o meno
 * (capo compreso); allora scappa dalle gang che possono abbatterla e non insegue nessuno finché
 * non si è raggruppata (tutti gli
 * agenti di nuovo attivi) e non è più in minoranza.
 */
class PoliceController(private val world: CrowdWorld, private val force: PoliceForce) {

    /** Controller della polizia ordinaria. */
    constructor(world: CrowdWorld) : this(world, requireNotNull(world.regularPolice) { "polizia disattivata" })

    /** Giocatore inseguito, -1 se nessuno. */
    var target = -1
        private set

    /** true mentre la polizia si ritira per raggrupparsi. */
    var retreating = false
        private set

    val vision: Float = world.config.bots.chaseRadius * 2f

    /** Distanza entro cui una gang più numerosa costringe la polizia alla ritirata. */
    val threatRadius: Float = vision * 0.5f

    /** Agenti attivi (capo compreso) a cui o sotto cui la polizia si ritira: un quinto, almeno 2. */
    val retreatThreshold: Int = maxOf(2, force.size / 5)

    private val cop = force.leader
    private var goalX = world.posX[cop]
    private var goalZ = world.posZ[cop]
    private var patrolX = goalX
    private var patrolZ = goalZ
    private var threatX = goalX
    private var threatZ = goalZ
    private var replanTimer = 0f

    fun update(dt: Float) {
        val x = world.posX[cop]
        val z = world.posZ[cop]
        replanTimer -= dt
        if (replanTimer <= 0f || hypot(goalX - x, goalZ - z) < 1.2f) {
            if (force.activeAgents <= retreatThreshold) {
                retreating = true // decimata: resta il capo con pochi agenti
            } else if (retreating && force.activeAgents >= force.size) {
                retreating = false // raggruppata: torna all'attacco
            }
            if (retreating) {
                val threat = nearestThreat(x, z)
                if (threat >= 0) { threatX = world.posX[threat]; threatZ = world.posZ[threat] }
            }

            val (tx, tz) = if (retreating) {
                target = -1
                fleePoint(x, z)
            } else {
                target = chooseTarget(x, z)
                if (target >= 0) {
                    world.posX[target] to world.posZ[target]
                } else {
                    if (hypot(patrolX - x, patrolZ - z) < 2f) pickPatrolPoint()
                    patrolX to patrolZ
                }
            }
            val g = navigationGoal(world.city, x, z, tx, tz, world.config.bodyRadius)
            goalX = g[0]; goalZ = g[1]
            replanTimer = world.config.bots.replanSeconds
        }
        val dx = goalX - x
        val dz = goalZ - z
        val d = hypot(dx, dz)
        val speed = world.config.leaderSpeed * BotController.BASE_SPEED_FACTOR * world.config.bots.speedBoost
        if (d > 0.05f) {
            world.velX[cop] = dx / d * speed
            world.velZ[cop] = dz / d * speed
        } else {
            world.velX[cop] = 0f; world.velZ[cop] = 0f
        }
    }

    /**
     * Gang più vicina entro [threatRadius] che può abbattere agenti ed è più numerosa degli
     * agenti attivi, oppure -1 (durante la ritirata è la gang da cui scappare).
     */
    fun nearestThreat(x: Float, z: Float): Int {
        var best = -1
        var bestD = threatRadius
        for (p in 0 until world.playerCount) {
            if (!world.alive[p] || !world.canFight(force, p)) continue
            if (world.crowdSize[p] <= force.activeAgents) continue
            val d = hypot(world.posX[p] - x, world.posZ[p] - z)
            if (d < bestD) { bestD = d; best = p }
        }
        return best
    }

    /** Punto lontano dall'ultima minaccia vista, dentro la mappa. */
    private fun fleePoint(x: Float, z: Float): Pair<Float, Float> {
        var ax = x - threatX
        var az = z - threatZ
        val l = hypot(ax, az).coerceAtLeast(0.001f)
        ax /= l; az /= l
        val h = world.city.halfSize - 2f
        return (x + ax * FLEE_DISTANCE).coerceIn(-h, h) to (z + az * FLEE_DISTANCE).coerceIn(-h, h)
    }

    /** Giocatore cattivo e visibile con l'attrazione più alta, oppure -1. */
    fun chooseTarget(x: Float, z: Float): Int {
        // Il corpo speciale punta sempre la gang dominante, ovunque sia.
        if (force.kind == ForceKind.SPECIAL) return force.wantedPlayer.takeIf { it >= 0 && world.alive[it] } ?: -1
        if (world.policeInGrace) return -1
        var best = -1
        var bestScore = 0f
        for (p in 0 until world.playerCount) {
            if (!world.alive[p] || !force.targets(p, world.reputation[p])) continue
            val d = hypot(world.posX[p] - x, world.posZ[p] - z)
            if (d > vision) continue
            val score = -world.reputation[p] / (d + 10f)
            if (score > bestScore) { bestScore = score; best = p }
        }
        return best
    }

    private fun pickPatrolPoint() {
        val k = world.rnd.nextInt(world.city.intersectionCount)
        patrolX = world.city.intersections[k * 2]
        patrolZ = world.city.intersections[k * 2 + 1]
    }

    companion object {
        const val FLEE_DISTANCE = 20f
    }
}

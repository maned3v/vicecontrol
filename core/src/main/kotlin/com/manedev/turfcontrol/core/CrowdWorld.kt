package com.manedev.turfcontrol.core

import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

data class WorldConfig(
    val playerCount: Int = MAX_PLAYERS,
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
    /** Agenti del Poliziotto (leader compreso), fissi per tutta la partita; 0 = niente polizia. */
    val policeSize: Int = bots.policeSize,
    /** Variazioni di reputazione: NPC bianco preso, membro rubato, leader eliminato (in aggiunta). */
    val reputationPerNeutral: Float = 1f,
    val reputationPerSteal: Float = -3f,
    val reputationPerElimination: Float = -10f,
    /** Secondi iniziali in cui la polizia è inoffensiva (non insegue e non arresta). */
    val policeGraceSeconds: Float = 60f,
    /**
     * Arresti proporzionali: ogni gang a contatto con un corpo di polizia perde questa frazione dei
     * propri membri al secondo (almeno [policeMinArrestsPerSecond]); il corpo speciale x specialBonus.
     */
    val policeArrestFractionPerSecond: Float = 0.04f,
    val policeMinArrestsPerSecond: Float = 1f,
    /** Agenti abbattuti che ricompaiono accanto al capo della polizia, al secondo. */
    val policeRespawnPerSecond: Float = 2f,
    /** Colpi andati a segno necessari per abbattere un agente. */
    val policeAgentHits: Int = 3,
    /** Secondi tra due tentativi di colpire un agente, per ciascun membro di una gang. */
    val policeHitInterval: Float = 1.2f,
    /** Agenti del corpo speciale (capo compreso): quanti la polizia ordinaria; 0 = disattivato. */
    val specialSize: Int = policeSize,
    /** Il corpo speciale si ritira quando la gang dominante scende sotto questa frazione delle altre. */
    val specialRetreatRatio: Float = 0.85f,
    /** Capacità di cattura (raggio e ritmo) del corpo speciale rispetto alla polizia ordinaria. */
    val specialBonus: Float = 1.25f,
    /** Potenza della polizia ordinaria (raggio e ritmo degli arresti); il corpo speciale la moltiplica per [specialBonus]. */
    val policePower: Float = 1.25f,
    /** Bottino in denaro (1 milione fisso) su auto, ombrelloni e gang. */
    val lootEnabled: Boolean = true,
) {
    init {
        require(playerCount in 1..MAX_PLAYERS) { "playerCount deve essere tra 1 e $MAX_PLAYERS" }
        require(policeSize >= 0) { "policeSize deve essere >= 0" }
        require(specialSize >= 0) { "specialSize deve essere >= 0" }
        require(entityCount >= playerCount + policeSize + specialSize) {
            "entityCount deve essere >= playerCount + policeSize + specialSize"
        }
        require(maxEntities >= entityCount) { "maxEntities deve essere >= entityCount" }
        require(durationSeconds > 0f) { "durationSeconds deve essere > 0" }
    }

    companion object {
        const val MAX_PLAYERS = 10
    }
}

enum class EndReason {
    /** Tempo scaduto: vince la folla più numerosa (a pari merito vincono tutte). */
    TIMEOUT,
    /** È rimasto un solo giocatore in gioco. */
    LAST_STANDING,
    /** Il giocatore umano è stato eliminato. */
    PLAYER_ELIMINATED,
    /** Un giocatore ha raccolto almeno Loot.WIN_AMOUNT (667.000 $). */
    MONEY_MAJORITY,
}

data class MatchResult(
    val winners: List<Int>,
    val reason: EndReason,
    /** Classifica finale: indici dei giocatori dal primo all'ultimo. */
    val ranking: List<Int>,
    /** Folla più grande raggiunta da ciascun giocatore durante la partita. */
    val peakSizes: List<Int>,
    /** Denaro finale di ciascun giocatore. */
    val cash: List<Int> = emptyList(),
)

/**
 * Stato e regole della partita, in layout SoA (array paralleli) per evitare allocazioni e
 * permettere al renderer di leggere direttamente i dati.
 *
 * Le entità 0 until playerCount nascono come leader; il leader 0 è il giocatore umano.
 * owner = NEUTRAL per gli NPC bianchi, altrimenti l'indice del giocatore. Un leader eliminato
 * resta in gioco come seguace della folla che lo ha catturato.
 *
 * Subito dopo i leader ci sono gli agenti della polizia ordinaria (owner = POLICE, il primo è
 * il capo) e poi quelli del corpo speciale (owner = SPECIAL, SPECIAL_DOWN quando non è schierato).
 * Ogni corpo è descritto da un [PoliceForce]. Gli agenti abbattuti da una gang grande hanno owner = POLICE_DOWN finché non
 * ricompaiono accanto al capo (che non può essere abbattuto).
 * Le entità distrutte dal Poliziotto hanno owner = DESTROYED: non vengono disegnate
 * né simulate e il loro slot viene riusato dal respawn (tranne quello dei leader).
 *
 * Regole:
 * - un neutrale che tocca un membro qualsiasi di una folla entra in quella folla;
 * - al contatto tra membri di folle diverse, la folla più numerosa ruba il membro avversario
 *   (a pari numero non succede niente); ogni membro ruba al massimo uno ogni stealInterval;
 * - un leader si può catturare solo quando è rimasto senza folla: il giocatore è eliminato;
 * - la partita finisce allo scadere del tempo, quando resta un solo giocatore o quando
 *   viene eliminato il giocatore umano;
 * - reputazione: sale prendendo NPC bianchi, scende rubando ad altri giocatori; sotto zero
 *   il giocatore è "cattivo";
 * - il Poliziotto distrugge i membri dei giocatori cattivi che tocca (raggio doppio rispetto
 *   ai bot), non subisce furti e non partecipa alla classifica.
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

    /** Reputazione per giocatore: 0 neutra, > 0 buona, < 0 cattiva. */
    val reputation = FloatArray(playerCount)

    /** Denaro di ciascuna gang. */
    val cash = IntArray(playerCount)

    /** Bottini a terra (presi o ancora disponibili). */
    val loot = ArrayList<Loot>()

    /** true finché la polizia è inoffensiva (inizio partita). */
    val policeInGrace: Boolean get() = elapsedSeconds < config.policeGraceSeconds
    val policeGraceRemaining: Float get() = max(0f, config.policeGraceSeconds - elapsedSeconds)

    val policeSize: Int = config.policeSize
    val specialSize: Int = config.specialSize

    /** Polizia ordinaria (null se disattivata). */
    val regularPolice: PoliceForce? = if (policeSize > 0) PoliceForce(
        ForceKind.REGULAR, POLICE, POLICE_DOWN, start = playerCount, size = policeSize,
        reachFactor = 2f * config.policePower, rateFactor = config.policePower,
    ) else null

    /** Corpo speciale (null se disattivato); schierato solo quando serve. */
    val specialPolice: PoliceForce? = if (specialSize > 0) PoliceForce(
        ForceKind.SPECIAL, SPECIAL, SPECIAL_DOWN, start = playerCount + policeSize, size = specialSize,
        reachFactor = 2f * config.policePower * config.specialBonus, rateFactor = config.policePower * config.specialBonus,
    ) else null

    val forces: List<PoliceForce> = listOfNotNull(regularPolice, specialPolice)

    /** Entità capo della polizia ordinaria, -1 se la polizia è disattivata. */
    val policeLeader: Int = regularPolice?.leader ?: -1
    private val specialLeader: Int = specialPolice?.leader ?: -1
    private val forcesEnd = playerCount + policeSize + specialSize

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
    val neutralCount: Int get() = count - crowdSize.sum() - policeSize - specialSize - destroyedCount

    /** Entità distrutte dal Poliziotto e non ancora riusate. */
    var destroyedCount = 0
        private set

    /** Agenti della polizia ordinaria abbattuti in attesa di ricomparire. */
    val policeDown: Int get() = regularPolice?.downCount ?: 0

    /** Agenti attivi della polizia ordinaria (capo compreso). */
    val policeActive: Int get() = regularPolice?.activeAgents ?: 0

    /** Giocatore inseguito dalla polizia ordinaria, -1 se nessuno. */
    val policeTarget: Int get() = regularPolice?.controller?.target ?: -1

    /** true mentre la polizia ordinaria si ritira per raggrupparsi. */
    val policeRetreating: Boolean get() = regularPolice?.controller?.retreating ?: false

    /** Agenti attivi del corpo speciale (0 se non schierato). */
    val specialActive: Int get() = specialPolice?.activeAgents ?: 0
    val specialTarget: Int get() = specialPolice?.takeIf { it.active }?.controller?.target ?: -1
    val specialRetreating: Boolean get() = specialPolice?.takeIf { it.active }?.controller?.retreating ?: false

    internal val rnd = Random(config.seed)
    private val hash = SpatialHash(city.halfSize, cellSize = 1f, capacity = capacity)
    private val obstacleGrid = ObstacleGrid(city.obstacles, city.halfSize, margin = config.bodyRadius)
    private val wanderTimer = FloatArray(capacity)
    private val stealCooldown = FloatArray(capacity)
    /** Colpi subiti da ciascun agente (azzerati quando ricompare). */
    private val agentHits = IntArray(capacity)
    private val neutralTarget: Int
    private var respawnAccumulator = 0f
    private val bots: BotController
    private val freeSlots = ArrayDeque<Int>()

    init {
        spawn()
        if (config.lootEnabled) {
            val (spots, start) = Loot.distribute(city, playerCount, rnd)
            loot += spots
            start.copyInto(cash)
        }
        crowdSize.copyInto(peakCrowdSize)
        neutralTarget = (neutralCount * config.neutralTargetFraction).toInt()
        bots = BotController(this)
        for (f in forces) f.controller = PoliceController(this, f)
    }

    /** true se l'entità è il leader (vivo) della propria folla. */
    fun isLeader(i: Int) = i < playerCount && owner[i] == i

    fun isBad(player: Int) = reputation[player] < 0f

    /** Entità da seguire per i membri della folla [o] (giocatore o polizia). */
    private fun leaderOf(o: Int) = when (o) {
        POLICE -> policeLeader
        SPECIAL -> specialLeader
        else -> o
    }

    /** true per il capo di un corpo di polizia (anche se non schierato). */
    fun isForceLeader(i: Int) = i == policeLeader || i == specialLeader

    private fun forceOf(ownerCode: Int): PoliceForce? = when (ownerCode) {
        POLICE -> regularPolice
        SPECIAL -> specialPolice
        else -> null
    }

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

        regularPolice?.let { f ->
            val k = order[playerCount % order.size]
            posX[f.leader] = city.intersections[k * 2]
            posZ[f.leader] = city.intersections[k * 2 + 1]
            owner[f.leader] = POLICE
            for (i in f.leader + 1 until f.end) {
                placeNear(i, posX[f.leader], posZ[f.leader], 3f)
                owner[i] = POLICE
            }
        }
        // Il corpo speciale parte non schierato (invisibile e fuori gioco).
        specialPolice?.let { f -> for (i in f.start until f.end) owner[i] = SPECIAL_DOWN }

        val maxFollowers = (count - forcesEnd) / playerCount
        val followers = min(config.initialFollowers, maxFollowers)
        var next = forcesEnd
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
        updateSpecialDeployment()
        for (f in forces) if (f.active) f.controller?.update(dt)
        steerFollowersAndNeutrals(dt)
        integrate(dt)
        for (i in 0 until count) if (stealCooldown[i] > 0f) stealCooldown[i] -= dt
        resolveContacts()
        collectLoot()
        policeArrests(dt)
        resolveStatic()
        respawnNeutrals(dt)
        respawnPolice(dt)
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
            if (isLeader(i) || isForceLeader(i)) continue
            val o = owner[i]
            if (isGone(o)) continue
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
                val l = leaderOf(o)
                val dx = posX[l] - posX[i]
                val dz = posZ[l] - posZ[i]
                val d = sqrt(dx * dx + dz * dz)
                var tx = 0f
                var tz = 0f
                if (d > 0.001f) {
                    // Inseguimento deciso: a regime i seguaci restano a poco più di 1 m dal capo.
                    val s = min(config.followerSpeed, d * FOLLOW_GAIN)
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
        val maxCapture = config.captureRadius * maxOf(1f, config.bots.eatBoost) + LEADER_REACH_BONUS
        val maxCapture2 = maxCapture * maxCapture
        val radius = maxOf(minDist, maxCapture)
        for (i in 0 until count) {
            val xi = posX[i]
            val zi = posZ[i]
            if (isGone(owner[i])) continue
            hash.forEachCandidate(xi, zi, radius) { j ->
                if (j > i && !isGone(owner[j])) {
                    val dx = posX[j] - xi
                    val dz = posZ[j] - zi
                    val d2 = dx * dx + dz * dz
                    if (d2 < maxCapture2) interact(i, j, d2)
                    if (d2 < minDist2 && d2 > 1e-8f) {
                        val d = sqrt(d2)
                        val push = (minDist - d) / d
                        // I leader si spostano poco: è la folla che si apre attorno a loro.
                        val wi = if (isLeader(i) || isForceLeader(i)) 0.1f else 0.5f
                        val wj = if (isLeader(j) || isForceLeader(j)) 0.1f else 0.5f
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

    /**
     * Distanza (al quadrato) a cui la gang [thief] può rubare l'entità [victim]: i capi sono
     * disegnati più grandi, quindi il loro "contatto" arriva da un po' più lontano.
     */
    private fun stealReach2(thief: Int, victim: Int): Float {
        val base = if (thief == 0) config.captureRadius else config.captureRadius * config.bots.eatBoost
        val r = if (isLeader(victim)) base + LEADER_REACH_BONUS else base
        return r * r
    }

    private fun interact(a: Int, b: Int, d2: Float) {
        val oa = owner[a]
        val ob = owner[b]
        // Un'entità può uscire dal gioco a metà del ciclo dei contatti (agente abbattuto).
        if (oa == ob || isGone(oa) || isGone(ob)) return
        // Gli arresti avvengono in un passaggio dedicato (policeArrests); qui solo le gang
        // abbastanza grandi possono abbattere un agente.
        if (isForceOwner(oa) || isForceOwner(ob)) {
            if (oa >= 0) tryHitPolice(a, b, d2) else if (ob >= 0) tryHitPolice(b, a, d2)
            return
        }
        when {
            oa == NEUTRAL -> if (d2 < reach2(ob)) convert(a, ob)
            ob == NEUTRAL -> if (d2 < reach2(oa)) convert(b, oa)
            crowdSize[oa] > crowdSize[ob] -> if (d2 < stealReach2(oa, b)) trySteal(attacker = a, victim = b)
            crowdSize[ob] > crowdSize[oa] -> if (d2 < stealReach2(ob, a)) trySteal(attacker = b, victim = a)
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
        reputation[newOwner] += if (old == NEUTRAL) config.reputationPerNeutral else config.reputationPerSteal
        if (wasLeader) {
            reputation[newOwner] += config.reputationPerElimination
            // Chi cattura tutta la gang ne eredita il denaro.
            cash[newOwner] += cash[old]
            cash[old] = 0
            alive[old] = false
            eliminationOrder += old
            Logger.i(TAG, "Giocatore $old eliminato dal giocatore $newOwner a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s")
        }
    }

    /**
     * Probabilità che un membro della gang [player] abbatta un agente al contatto: 0 finché la
     * gang non supera il numero di agenti, poi cresce in proporzione fino a 1 al doppio.
     */
    fun policeHitChance(player: Int): Float = regularPolice?.let { hitChance(it, player) } ?: 0f

    /** true se la gang [player] è abbastanza grande da abbattere agenti della polizia ordinaria. */
    fun canFightPolice(player: Int) = policeHitChance(player) > 0f

    /**
     * Probabilità che un colpo di un membro della gang [player] vada a segno su un agente del corpo
     * [force]: 0 finché la gang non supera 1.5 volte gli agenti del corpo, poi cresce fino al
     * massimo [POLICE_MAX_HIT_CHANCE] quando la gang è 4.5 volte più numerosa.
     */
    fun hitChance(force: PoliceForce, player: Int): Float {
        val start = force.size * POLICE_HIT_THRESHOLD
        val full = force.size * POLICE_HIT_FULL
        return ((crowdSize[player] - start) / (full - start)).coerceIn(0f, 1f) * POLICE_MAX_HIT_CHANCE
    }

    fun canFight(force: PoliceForce, player: Int) = hitChance(force, player) > 0f

    private fun tryHitPolice(member: Int, agent: Int, d2: Float) {
        val force = forceOf(owner[agent]) ?: return
        if (agent == force.leader) return // il capo non muore mai
        val o = owner[member]
        if (stealCooldown[member] > 0f || d2 >= reach2(o)) return
        val chance = hitChance(force, o)
        if (chance <= 0f) return
        stealCooldown[member] = config.policeHitInterval
        // ogni agente regge più colpi andati a segno prima di essere abbattuto
        if (rnd.nextFloat() < chance && ++agentHits[agent] >= config.policeAgentHits) {
            owner[agent] = force.downCode
            velX[agent] = 0f; velZ[agent] = 0f
            agentHits[agent] = 0
            force.downCount++
        }
    }

    /** Gli agenti abbattuti ricompaiono accanto al capo, policeRespawnPerSecond al secondo. */
    private fun respawnPolice(dt: Float) {
        for (f in forces) {
            if (!f.active || f.downCount == 0) { f.respawnAccumulator = 0f; continue }
            f.respawnAccumulator += dt * config.policeRespawnPerSecond
            while (f.respawnAccumulator >= 1f && f.downCount > 0) {
                f.respawnAccumulator -= 1f
                val agent = (f.leader + 1 until f.end).first { owner[it] == f.downCode }
                owner[agent] = f.ownerCode
                stealCooldown[agent] = 0f
                agentHits[agent] = 0
                placeNear(agent, posX[f.leader], posZ[f.leader], 2.5f)
                f.downCount--
            }
        }
    }

    /**
     * Gang in gioco con più seguaci di tutte le altre insieme (imbattibile per le altre gang),
     * oppure -1. Con [ratio] < 1 serve a decidere quando il corpo speciale può ritirarsi.
     */
    fun dominantPlayer(ratio: Float = 1f): Int {
        val total = (0 until playerCount).sumOf { if (alive[it]) crowdSize[it] else 0 }
        for (p in 0 until playerCount) {
            if (!alive[p]) continue
            val others = total - crowdSize[p]
            if (others > 0 && crowdSize[p] > others * ratio) return p
        }
        return -1
    }

    /**
     * Schiera il corpo speciale quando una gang diventa dominante e lo ritira quando scende sotto
     * l'85% della somma delle altre (margine per evitare che compaia e sparisca di continuo).
     */
    private fun updateSpecialDeployment() {
        val f = specialPolice ?: run { syncExclusions(); return }
        // con 2 sole gang la più grande "domina" sempre: non è un evento straordinario
        val enoughGangs = alive.count { it } >= SPECIAL_MIN_GANGS
        if (!f.active) {
            val dominant = if (enoughGangs) dominantPlayer() else -1
            if (dominant >= 0) deploy(f, dominant)
            syncExclusions()
            return
        }
        val still = f.wantedPlayer
        val keepHunting = enoughGangs && still >= 0 && alive[still] && dominantPlayer(config.specialRetreatRatio) == still
        if (!keepHunting) {
            for (i in f.start until f.end) { owner[i] = f.downCode; velX[i] = 0f; velZ[i] = 0f }
            f.active = false
            f.downCount = 0
            f.wantedPlayer = -1
            f.arrestAccumulator.clear()
            syncExclusions()
            Logger.i(TAG, "Corpo speciale ritirato a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s")
        }
    }

    /**
     * Una gang non viene mai inseguita da due corpi insieme: se il corpo speciale insegue una gang,
     * la polizia ordinaria la ignora e si occupa delle altre.
     */
    private fun syncExclusions() {
        val special = specialPolice
        regularPolice?.excludedPlayer = if (special != null && special.active) special.wantedPlayer else -1
    }

    /** Il corpo speciale entra da un incrocio lontano dal giocatore più ricercato. */
    private fun deploy(f: PoliceForce, wanted: Int) {
        val pts = city.intersections
        var best = 0
        var bestD = -1f
        for (k in 0 until city.intersectionCount) {
            val d = kotlin.math.hypot(pts[k * 2] - posX[wanted], pts[k * 2 + 1] - posZ[wanted])
            // il più lontano entro 45 m: arriva presto ma non addosso
            val score = if (d <= 45f) d else 45f - (d - 45f)
            if (score > bestD) { bestD = score; best = k }
        }
        posX[f.leader] = pts[best * 2]
        posZ[f.leader] = pts[best * 2 + 1]
        for (i in f.start until f.end) {
            owner[i] = f.ownerCode
            stealCooldown[i] = 0f
            velX[i] = 0f; velZ[i] = 0f
            if (i != f.leader) placeNear(i, posX[f.leader], posZ[f.leader], 2.5f)
        }
        f.active = true
        f.downCount = 0
        f.wantedPlayer = wanted
        f.arrestAccumulator.clear()
        f.controller = PoliceController(this, f)
        syncExclusions()
        Logger.i(TAG, "Corpo speciale schierato contro la gang dominante $wanted a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s")
    }

    /** Raggio a cui gli agenti della polizia ordinaria arrestano: doppio di quello dei bot. */
    val policeReach: Float get() = reachOf(regularPolice)

    /** Raggio d'arresto del corpo speciale (+25% rispetto alla polizia ordinaria). */
    val specialReach: Float get() = reachOf(specialPolice)

    private fun reachOf(f: PoliceForce?): Float =
        if (f == null) 0f else config.captureRadius * config.bots.eatBoost * f.reachFactor

    /**
     * Arresti proporzionali: ogni gang cercata da un corpo di polizia e a contatto con almeno un
     * agente perde circa la stessa frazione dei propri membri al secondo, qualunque sia la sua
     * dimensione (almeno policeMinArrestsPerSecond). Così la polizia fa paura a tutte le gang:
     * le grandi non possono ignorarla, le piccole non vengono spazzate via all'istante.
     * Vengono arrestati i membri a contatto; il capo solo quando è rimasto senza folla.
     */
    private fun policeArrests(dt: Float) {
        for (f in forces) {
            // la tregua iniziale vale solo per la polizia ordinaria
            if (!f.active || (f.kind == ForceKind.REGULAR && policeInGrace)) continue
            arrestsBy(f, dt)
        }
    }

    private fun arrestsBy(f: PoliceForce, dt: Float) {
        val reach = reachOf(f)
        val reach2 = reach * reach
        // membri a contatto con gli agenti, raggruppati per gang
        val contacts = HashMap<Int, LinkedHashSet<Int>>()
        for (c in f.start until f.end) {
            if (owner[c] != f.ownerCode) continue
            val cx = posX[c]
            val cz = posZ[c]
            hash.forEachCandidate(cx, cz, reach) { j ->
                val o = owner[j]
                if (o < 0 || !f.targets(o, reputation[o])) return@forEachCandidate
                val dx = posX[j] - cx
                val dz = posZ[j] - cz
                if (dx * dx + dz * dz < reach2) contacts.getOrPut(o) { LinkedHashSet() } += j
            }
        }
        // le gang non più a contatto non accumulano arresti
        f.arrestAccumulator.keys.retainAll(contacts.keys)
        for ((gang, members) in contacts) {
            val rate = max(config.policeMinArrestsPerSecond, crowdSize[gang] * config.policeArrestFractionPerSecond) * f.rateFactor
            var acc = (f.arrestAccumulator[gang] ?: 0f) + rate * dt
            val it = members.iterator()
            while (acc >= 1f && it.hasNext()) {
                val j = it.next()
                if (owner[j] != gang) continue
                if (isLeader(j) && crowdSize[gang] > 1) continue
                destroy(j)
                acc -= 1f
            }
            f.arrestAccumulator[gang] = acc.coerceAtMost(1f)
        }
    }

    /** Il primo membro di una gang che entra nell'area di un bottino lo prende. */
    private fun collectLoot() {
        for (l in loot) {
            if (!l.isAvailable) continue
            val cx = (l.minX + l.maxX) / 2f
            val cz = (l.minZ + l.maxZ) / 2f
            val radius = max(l.maxX - l.minX, l.maxZ - l.minZ) / 2f
            var taker = -1
            hash.forEachCandidate(cx, cz, radius) { j ->
                if (taker >= 0) return@forEachCandidate
                val o = owner[j]
                if (o >= 0 && alive[o] && l.contains(posX[j], posZ[j])) taker = o
            }
            if (taker >= 0) {
                l.takenBy = taker
                cash[taker] += l.amount
                Logger.i(TAG, "Giocatore $taker prende ${l.amount} $ (${l.source})")
            }
        }
    }

    /** Denaro ancora a terra. */
    val lootRemaining: Int get() = loot.sumOf { if (it.isAvailable) it.amount else 0 }

    private fun destroy(i: Int) {
        val o = owner[i]
        val wasLeader = isLeader(i)
        crowdSize[o]--
        owner[i] = DESTROYED
        velX[i] = 0f; velZ[i] = 0f
        destroyedCount++
        if (wasLeader) {
            // Lo slot di un leader non si riusa: il suo indice identifica il giocatore.
            alive[o] = false
            // Il denaro della gang arrestata resta a terra: il primo che arriva lo prende.
            if (cash[o] > 0) {
                loot += Loot.drop(posX[i], posZ[i], cash[o])
                cash[o] = 0
            }
            eliminationOrder += o
            Logger.i(TAG, "Giocatore $o arrestato dalla polizia a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s")
        } else {
            freeSlots.addLast(i)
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
            if (neutralCount >= target || (freeSlots.isEmpty() && count >= capacity)) {
                respawnAccumulator = 0f
                return
            }
            val i = if (freeSlots.isNotEmpty()) {
                destroyedCount--
                freeSlots.removeFirst()
            } else {
                count++
            }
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

    /** Giocatore in gioco con almeno Loot.WIN_AMOUNT, -1 se nessuno. */
    fun moneyMajorityHolder(): Int =
        (0 until playerCount).firstOrNull { alive[it] && cash[it] >= Loot.WIN_AMOUNT } ?: -1

    private fun checkEnd() {
        val rich = if (config.lootEnabled) moneyMajorityHolder() else -1
        val reason = when {
            !alive[0] -> EndReason.PLAYER_ELIMINATED
            rich >= 0 -> EndReason.MONEY_MAJORITY
            alive.count { it } <= 1 -> EndReason.LAST_STANDING
            elapsedSeconds >= config.durationSeconds -> EndReason.TIMEOUT
            else -> return
        }
        val ranking = ranking()
        val best = (0 until playerCount).filter { alive[it] }.maxOfOrNull { crowdSize[it] } ?: 0
        val winners = if (reason == EndReason.MONEY_MAJORITY) {
            listOf(rich)
        } else {
            (0 until playerCount).filter { alive[it] && crowdSize[it] == best }
        }
        result = MatchResult(winners, reason, ranking, peakCrowdSize.toList(), cash.toList())
        Logger.i(TAG, "Fine partita ($reason) a ${String.format(java.util.Locale.ROOT, "%.1f", elapsedSeconds)} s, vincitori $winners, classifica $ranking")
    }

    companion object {
        const val NEUTRAL = -1

        /** Gang in gioco necessarie perché possa intervenire il corpo speciale. */
        const val SPECIAL_MIN_GANGS = 3

        /** Una gang inizia a colpire gli agenti oltre questo multiplo dei loro membri. */
        const val POLICE_HIT_THRESHOLD = 1.5f
        /** Multiplo dei membri della polizia a cui la probabilità di colpire è massima. */
        const val POLICE_HIT_FULL = 4.5f
        /** Probabilità massima che un colpo vada a segno. */
        const val POLICE_MAX_HIT_CHANCE = 0.12f

        /** Guadagno con cui i seguaci accelerano verso il capo (velocità = distanza × guadagno). */
        const val FOLLOW_GAIN = 6f

        /** Raggio in più per toccare un capo (disegnato 1.6 volte più grande: 0.6 × 0.24 m). */
        const val LEADER_REACH_BONUS = 0.15f
        const val POLICE = -2
        const val DESTROYED = -3
        const val POLICE_DOWN = -4
        const val SPECIAL = -5
        const val SPECIAL_DOWN = -6

        /** Entità fuori dal gioco (distrutte, agenti abbattuti, corpo speciale non schierato). */
        fun isGone(o: Int) = o == DESTROYED || o == POLICE_DOWN || o == SPECIAL_DOWN

        /** true per gli agenti attivi di un corpo di polizia. */
        fun isForceOwner(o: Int) = o == POLICE || o == SPECIAL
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

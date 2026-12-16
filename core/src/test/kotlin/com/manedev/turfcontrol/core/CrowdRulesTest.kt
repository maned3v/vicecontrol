package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Scene costruite a mano lungo la strada z = 0, libera da edifici per tutta la larghezza
 * della mappa. I neutrali inutilizzati vengono parcheggiati lontano.
 */
class CrowdRulesTest {

    private val city = CityLayout.spikeDistrict()
    private val dt = 1f / 60f

    private fun world(players: Int, entities: Int, duration: Float = 180f, bots: BotProfile = BotProfile.NORMAL) = CrowdWorld(
        city,
        WorldConfig(
            playerCount = players,
            entityCount = entities,
            maxEntities = entities,
            initialFollowers = 0,
            durationSeconds = duration,
            neutralRespawnPerSecond = 0f,
            seed = 1,
            bots = bots,
            policeSize = 0,
            policeGraceSeconds = 0f,
        ),
    )

    /** Assegna le entità alle folle e le dispone; tutte le altre (neutrali) vanno lontano. */
    private fun CrowdWorld.setup(vararg members: Pair<Int, Int>) {
        for (i in 0 until count) {
            owner[i] = if (i < playerCount) i else CrowdWorld.NEUTRAL
            posX[i] = -55f + (i % 10) * 0.9f
            posZ[i] = if (i % 2 == 0) -58f else 58f
            velX[i] = 0f; velZ[i] = 0f
        }
        for ((entity, player) in members) owner[entity] = player
        for (p in 0 until playerCount) crowdSize[p] = owner.take(count).count { it == p }
    }

    private fun CrowdWorld.place(i: Int, x: Float, z: Float = 0f) { posX[i] = x; posZ[i] = z }

    @Test
    fun `la folla più grande ruba un membro alla più piccola`() {
        val w = world(players = 2, entities = 8)
        // folla 0: leader 0 + entità 2, 3, 4 (4 membri); folla 1: leader 1 + entità 5 (2 membri)
        w.setup(2 to 0, 3 to 0, 4 to 0, 5 to 1)
        w.place(0, -30f); w.place(3, -31f); w.place(4, -29f)
        w.place(1, 30f)
        w.place(2, 0f); w.place(5, 0.4f)
        w.step(dt)
        assertEquals(0, w.owner[5])
        assertEquals(5, w.crowdSize[0])
        assertEquals(1, w.crowdSize[1])
    }

    @Test
    fun `le folle dei bot catturano da più lontano del giocatore`() {
        val w = world(players = 2, entities = 10)
        w.setup()
        // Quattro neutrali attorno a ciascun leader, a metà strada tra il raggio del giocatore
        // e quello dei bot. Il leader bot si muove nel passo, quindi basta che ne catturi
        // almeno uno; il giocatore resta fermo.
        val playerReach = w.config.captureRadius
        val botReach = playerReach * w.config.bots.eatBoost
        val r = (playerReach + botReach) / 2f
        val offsets = listOf(r to 0f, -r to 0f, 0f to r, 0f to -r)
        w.place(0, -30f); w.place(1, 30f)
        offsets.forEachIndexed { k, (ox, oz) ->
            w.place(2 + k, -30f + ox, oz)
            w.place(6 + k, 30f + ox, oz)
        }
        w.step(dt)
        assertTrue((2..5).all { w.owner[it] == CrowdWorld.NEUTRAL }, "il giocatore non deve catturare a $r m")
        assertTrue((6..9).any { w.owner[it] == 1 }, "il bot deve catturare a $r m")
    }

    @Test
    fun `in modalità facile i bot catturano alla stessa distanza del giocatore`() {
        val w = world(players = 2, entities = 10, bots = BotProfile.EASY)
        w.setup()
        // Neutrali a 0.75 m: anche se il leader bot avanza di ~0.11 m verso uno di loro,
        // resta oltre 0.6 m (raggio del giocatore) e quindi oltre quello dei bot facili (0.54).
        val offsets = listOf(0.75f to 0f, -0.75f to 0f, 0f to 0.75f, 0f to -0.75f)
        w.place(0, -30f); w.place(1, 30f)
        offsets.forEachIndexed { k, (ox, oz) -> w.place(6 + k, 30f + ox, oz) }
        w.step(dt)
        assertTrue((6..9).all { w.owner[it] == CrowdWorld.NEUTRAL })
    }

    @Test
    fun `in ogni profilo il leader bot è più lento dei propri seguaci`() {
        val cfg = WorldConfig()
        for (d in Difficulty.entries) {
            val leader = cfg.leaderSpeed * BotController.BASE_SPEED_FACTOR * BotProfile.of(d).speedBoost
            assertTrue(leader < cfg.followerSpeed, "$d: leader $leader >= seguaci ${cfg.followerSpeed}")
        }
    }

    @Test
    fun `a pari numero non si ruba`() {
        val w = world(players = 2, entities = 6)
        w.setup(2 to 0, 3 to 1)
        w.place(0, -30f); w.place(1, 30f)
        w.place(2, 0f); w.place(3, 0.4f)
        repeat(30) { w.step(dt) }
        assertEquals(0, w.owner[2])
        assertEquals(1, w.owner[3])
    }

    @Test
    fun `un membro ruba al massimo un avversario per intervallo`() {
        val w = world(players = 2, entities = 10)
        // folla 0: 0, 2, 3, 4, 5 (5 membri); folla 1: 1, 6, 7 (3 membri)
        w.setup(2 to 0, 3 to 0, 4 to 0, 5 to 0, 6 to 1, 7 to 1)
        w.place(0, -30f); w.place(3, -31f); w.place(4, -29f); w.place(5, -30f, 1f)
        w.place(1, 30f)
        // l'attaccante 2 tocca contemporaneamente 6 e 7
        // Le tre entità vengono tenute ferme a contatto a ogni passo.
        fun hold() { w.place(2, 0f); w.place(6, 0.45f, 0.2f); w.place(7, 0.45f, -0.2f) }
        hold(); w.step(dt)
        assertEquals(1, listOf(6, 7).count { w.owner[it] == 0 }, "un solo furto nel primo passo")
        repeat((w.config.stealInterval / dt).toInt() + 2) { hold(); w.step(dt) }
        assertTrue(listOf(6, 7).all { w.owner[it] == 0 }, "dopo l'intervallo ruba anche il secondo")
    }

    @Test
    fun `il leader non si cattura finché ha una folla`() {
        val w = world(players = 3, entities = 9)
        // folla 0: 0, 3, 4, 5, 6 (5); folla 2: 2, 7 (2); folla 1 lontana
        w.setup(3 to 0, 4 to 0, 5 to 0, 6 to 0, 7 to 2)
        w.place(1, 40f, 40f)
        w.place(0, -30f); w.place(4, -31f); w.place(5, -29f); w.place(6, -30f, 1f)
        w.place(7, 20f)
        w.place(3, 0f); w.place(2, 0.4f) // l'attaccante 3 tocca il leader 2
        w.step(dt)
        assertEquals(2, w.owner[2])
        assertTrue(w.alive[2])
    }

    @Test
    fun `il leader rimasto solo viene catturato e il giocatore eliminato`() {
        val w = world(players = 3, entities = 7)
        // folla 0: 0, 3, 4 (3); giocatore 2 senza folla; giocatore 1 lontano con 5, 6
        w.setup(3 to 0, 4 to 0, 5 to 1, 6 to 1)
        w.place(1, 40f, 40f); w.place(5, 41f, 40f); w.place(6, 39f, 40f)
        w.place(0, -30f); w.place(4, -31f)
        w.place(3, 0f); w.place(2, 0.4f)
        w.step(dt)
        assertEquals(0, w.owner[2])
        assertFalse(w.alive[2])
        assertEquals(listOf(2), w.eliminationOrder)
        assertNull(w.result, "restano due giocatori: la partita continua")
        assertEquals(2, w.ranking().last())
    }

    @Test
    fun `un capo rimasto solo si cattura al contatto visivo`() {
        val w = world(players = 3, entities = 7)
        // folla 0: 0, 3, 4 (3); giocatore 2 senza folla; giocatore 1 lontano con 5, 6
        w.setup(3 to 0, 4 to 0, 5 to 1, 6 to 1)
        w.place(1, 40f, 40f); w.place(5, 41f, 40f); w.place(6, 39f, 40f)
        w.place(0, -30f); w.place(4, -31f)
        // il capo 2 è disegnato più grande: i corpi si toccano già a ~0.62 m
        w.place(3, 0f); w.place(2, 0.68f)
        w.velX.fill(0f); w.velZ.fill(0f)
        w.step(dt)
        assertFalse(w.alive[2], "il capo solo va catturato al contatto")
    }

    @Test
    fun `i seguaci stanno vicini al capo anche mentre corre`() {
        val cfg = WorldConfig(playerCount = 1, entityCount = 21, initialFollowers = 20, seed = 2,
            policeSize = 0, lootEnabled = false, neutralRespawnPerSecond = 0f)
        val w = CrowdWorld(city, cfg)
        w.inputX = 1f
        repeat(120) { w.step(dt) }
        var sum = 0f
        for (i in 1 until w.count) sum += kotlin.math.hypot(w.posX[i] - w.posX[0], w.posZ[i] - w.posZ[0])
        val avg = sum / (w.count - 1)
        assertTrue(avg < 2.2f, "distanza media dal capo in corsa troppo alta: $avg")
    }

    @Test
    fun `eliminare l'ultimo avversario termina la partita`() {
        val w = world(players = 2, entities = 4)
        w.setup(2 to 0, 3 to 0)
        w.place(0, -30f); w.place(3, -31f)
        w.place(2, 0f); w.place(1, 0.4f)
        w.step(dt)
        val r = w.result
        assertNotNull(r)
        r!!
        assertEquals(EndReason.LAST_STANDING, r.reason)
        assertEquals(listOf(0), r.winners)
        assertEquals(listOf(0, 1), r.ranking)
    }

    @Test
    fun `l'eliminazione del giocatore umano termina la partita`() {
        val w = world(players = 3, entities = 7)
        w.setup(3 to 1, 4 to 1, 5 to 2, 6 to 2)
        w.place(1, -30f); w.place(4, -31f)
        w.place(2, 40f, 40f); w.place(5, 41f, 40f); w.place(6, 39f, 40f)
        w.place(3, 0f); w.place(0, 0.4f)
        w.step(dt)
        assertFalse(w.alive[0])
        assertEquals(EndReason.PLAYER_ELIMINATED, w.result?.reason)
    }

    @Test
    fun `allo scadere del tempo vince la folla più numerosa`() {
        val w = world(players = 2, entities = 5, duration = 1f)
        w.setup(2 to 0, 3 to 0)
        w.place(0, -30f); w.place(2, -31f); w.place(3, -29f)
        w.place(1, 30f, 0f)
        repeat(70) { w.step(dt) }
        val r = w.result
        assertEquals(EndReason.TIMEOUT, r?.reason)
        assertEquals(listOf(0), r?.winners)
        val elapsed = w.elapsedSeconds
        w.step(dt)
        assertEquals(elapsed, w.elapsedSeconds, "dopo la fine la simulazione è ferma")
        assertEquals(0f, w.remainingSeconds)
    }

    @Test
    fun `a pari merito vincono tutti i primi`() {
        val w = world(players = 2, entities = 4, duration = 0.5f)
        w.setup(2 to 0, 3 to 1)
        w.place(0, -30f); w.place(2, -31f)
        w.place(1, 30f); w.place(3, 31f)
        repeat(40) { w.step(dt) }
        assertEquals(listOf(0, 1), w.result?.winners)
    }

    @Test
    fun `i neutrali ricompaiono senza superare il tetto di entità`() {
        val cfg = WorldConfig(
            playerCount = 2, entityCount = 200, maxEntities = 230, initialFollowers = 0,
            neutralRespawnPerSecond = 50f, neutralTargetFraction = 1f, seed = 4, policeSize = 0,
        )
        val w = CrowdWorld(city, cfg)
        val initialNeutrals = w.neutralCount
        // cattura forzata di 40 neutrali
        var taken = 0
        for (i in 2 until w.count) {
            if (taken == 40) break
            if (w.owner[i] == CrowdWorld.NEUTRAL) { w.owner[i] = 0; w.crowdSize[0]++; taken++ }
        }
        repeat(120) { w.step(dt) }
        assertEquals(230, w.count, "il tetto deve fermare il respawn")
        assertTrue(w.neutralCount <= initialNeutrals)
        for (i in 0 until w.count) {
            assertFalse(city.isBlocked(w.posX[i], w.posZ[i], w.config.bodyRadius - 0.05f))
        }
    }

    @Test
    fun `il respawn accelera quando restano pochi giocatori o una folla domina`() {
        val w = CrowdWorld(city, WorldConfig(entityCount = 400, seed = 8))
        assertEquals(1f, w.respawnMultiplier(), 0.01f, "partita equilibrata")
        // restano solo due giocatori
        for (p in 2 until w.playerCount) { w.alive[p] = false; w.crowdSize[p] = 0 }
        w.crowdSize[0] = 10; w.crowdSize[1] = 10
        assertTrue(w.respawnMultiplier() > 1.8f, "pochi giocatori: ${w.respawnMultiplier()}")
        // e uno dei due domina
        w.crowdSize[1] = 200
        assertEquals(3f, w.respawnMultiplier(), 0.01f, "tetto massimo")
    }

    @Test
    fun `i neutrali ricompaiono vicino a chi è in svantaggio`() {
        val cfg = WorldConfig(
            playerCount = 2, entityCount = 60, maxEntities = 200, initialFollowers = 0,
            neutralRespawnPerSecond = 30f, catchUpSpawnChance = 1f, seed = 6, policeSize = 0,
        )
        val w = CrowdWorld(city, cfg)
        // il bot possiede tutti i neutrali: il giocatore umano è molto indietro
        for (i in 2 until w.count) { w.owner[i] = 1; w.crowdSize[1]++ }
        val before = w.count
        repeat(30) { w.step(dt) }
        assertTrue(w.count > before, "devono comparire nuovi neutrali")
        for (i in before until w.count) {
            if (w.owner[i] != CrowdWorld.NEUTRAL) continue
            val d = kotlin.math.hypot(w.posX[i] - w.posX[0], w.posZ[i] - w.posZ[0])
            assertTrue(d < 20f, "neutrale $i a $d m dal giocatore in svantaggio")
        }
    }

    @Test
    fun `linea di vista bloccata da un edificio`() {
        val b = city.buildings.first()
        val cz = (b.minZ + b.maxZ) / 2
        assertFalse(city.hasLineOfSight(b.minX - 3f, cz, b.maxX + 3f, cz))
        // lungo la strada z = 0 la vista è libera
        assertTrue(city.hasLineOfSight(-55f, 0f, 40f, 0f))
    }

    @Test
    fun `partita completa coi bot rispetta gli invarianti`() {
        for (seed in 1L..3L) {
            val w = CrowdWorld(city, WorldConfig(entityCount = 1000, durationSeconds = 90f, seed = seed))
            val startX = FloatArray(w.playerCount) { w.posX[it] }
            val startZ = FloatArray(w.playerCount) { w.posZ[it] }
            val moved = BooleanArray(w.playerCount)
            var t = 0f
            while (!w.isFinished && t < 100f) {
                // il giocatore umano gira in tondo per non essere un bersaglio fermo
                w.inputX = kotlin.math.sin(t * 0.3f); w.inputZ = kotlin.math.cos(t * 0.3f)
                w.step(dt); t += dt
                for (p in 1 until w.playerCount) if (kotlin.math.hypot(w.posX[p] - startX[p], w.posZ[p] - startZ[p]) > 10f) moved[p] = true
            }
            assertNotNull(w.result, "seed $seed: la partita deve finire")
            for (p in 0 until w.playerCount) {
                assertEquals(w.owner.take(w.count).count { it == p }, w.crowdSize[p], "seed $seed folla $p")
                if (!w.alive[p]) assertEquals(0, w.crowdSize[p])
            }
            assertTrue(w.count <= w.capacity)
            assertTrue((1 until w.playerCount).all { moved[it] }, "seed $seed: un bot non si è mosso")
            // Folla massima raggiunta: i bot possono essere stati eliminati o arrestati prima della fine.
            val bots = (1 until w.playerCount).sumOf { w.peakCrowdSize[it] }
            assertTrue(bots > 7 * 6, "seed $seed: i bot non hanno raccolto neutrali ($bots)")
        }
    }
}

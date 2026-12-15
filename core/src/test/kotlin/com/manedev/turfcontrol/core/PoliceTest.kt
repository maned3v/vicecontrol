package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Scene costruite a mano lungo la strada z = 0. Entità: 0, 1 leader dei giocatori;
 * 2..(2 + police - 1) agenti (2 è il leader della polizia); poi folle e neutrali.
 */
class PoliceTest {

    private val city = CityLayout.spikeDistrict()
    private val dt = 1f / 60f

    private fun world(police: Int = 3, entities: Int = 16, players: Int = 2) = CrowdWorld(
        city,
        WorldConfig(
            playerCount = players, entityCount = entities, maxEntities = entities + 10,
            initialFollowers = 0, neutralRespawnPerSecond = 0f, seed = 1, policeSize = police, policeGraceSeconds = 0f,
            specialSize = 0,
        ),
    )

    /** Parcheggia tutto lontano; assegna le folle indicate (gli agenti restano della polizia). */
    private fun CrowdWorld.setup(vararg members: Pair<Int, Int>) {
        for (i in 0 until count) {
            if (owner[i] != CrowdWorld.POLICE) owner[i] = if (i < playerCount) i else CrowdWorld.NEUTRAL
            // parcheggio lontano e senza sovrapposizioni (2.2 m tra un'entità e l'altra)
            posX[i] = -55f + (i % 24) * 2.2f
            posZ[i] = if ((i / 24) % 2 == 0) -58f else 58f
            velX[i] = 0f; velZ[i] = 0f
        }
        for ((entity, player) in members) owner[entity] = player
        for (p in 0 until playerCount) crowdSize[p] = owner.take(count).count { it == p }
    }

    private fun CrowdWorld.place(i: Int, x: Float, z: Float = 0f) { posX[i] = x; posZ[i] = z }
    private fun CrowdWorld.policeCount() = owner.take(count).count { it == CrowdWorld.POLICE }

    @Test
    fun `la reputazione sale con gli NPC e scende con i furti e le eliminazioni`() {
        val w = world(police = 0, entities = 12)
        w.setup(6 to 0, 7 to 0, 8 to 0, 9 to 1)
        w.place(0, -30f); w.place(6, -31f); w.place(7, -29f)
        w.place(1, 30f)
        w.place(5, -30f, 0.4f) // neutrale accanto al leader 0
        w.step(dt)
        assertEquals(1f, w.reputation[0], "un NPC preso")
        w.place(8, 0f); w.place(9, 0.4f) // furto: la folla 0 è più grande
        w.step(dt)
        assertEquals(1f - 3f, w.reputation[0], "un membro rubato")
        // il giocatore 1 ora è solo: eliminarlo costa altri -3 -10
        repeat(30) { w.place(8, w.posX[1] + 0.4f, w.posZ[1]); w.step(dt) }
        assertFalse(w.alive[1])
        assertEquals(1f - 3f - 3f - 10f, w.reputation[0])
    }

    @Test
    fun `il poliziotto distrugge i membri dei cattivi senza cambiare colore`() {
        val w = world()
        w.setup(10 to 1, 11 to 1, 12 to 1)
        w.reputation[1] = -5f
        w.place(0, -40f); w.place(1, 30f); w.place(11, 31f); w.place(12, 29f)
        w.place(2, 0f) // leader della polizia
        w.place(10, 0.9f) // entro il raggio d'arresto (circa 1.3 m), oltre quello di cattura
        w.step(dt)
        assertEquals(CrowdWorld.DESTROYED, w.owner[10])
        assertEquals(3, w.crowdSize[1])
        assertEquals(1, w.destroyedCount)
        assertEquals(3, w.policeCount(), "gli agenti restano fissi")
    }

    @Test
    fun `il poliziotto ignora buoni, neutri e NPC bianchi`() {
        val w = world()
        w.setup(10 to 1, 11 to 0)
        w.reputation[1] = 4f
        w.place(0, -40f); w.place(1, 30f)
        w.place(2, 0f); w.place(10, 0.5f); w.place(11, -0.5f); w.place(12, 0f, 0.5f)
        repeat(5) { w.step(dt) }
        assertEquals(1, w.owner[10])
        assertEquals(0, w.owner[11])
        assertEquals(CrowdWorld.NEUTRAL, w.owner[12])
        assertEquals(0, w.destroyedCount)
    }

    @Test
    fun `nessuno può rubare agenti alla polizia`() {
        val w = world()
        // folla 1 con 8 membri, molto più grande della polizia (3)
        w.setup(*(5..11).map { it to 1 }.toTypedArray())
        w.place(1, 30f)
        w.place(2, 0f); w.place(5, 0.4f); w.place(3, -20f); w.place(4, -21f)
        repeat(10) { w.place(5, w.posX[2] + 0.4f, w.posZ[2]); w.step(dt) }
        assertEquals(3, w.policeCount())
    }

    @Test
    fun `il leader cattivo rimasto solo viene arrestato ed eliminato`() {
        val w = world(players = 3, entities = 18)
        w.setup(12 to 0, 13 to 0, 14 to 1, 15 to 1)
        w.reputation[2] = -1f
        w.place(0, -40f); w.place(12, -41f); w.place(13, -39f)
        w.place(1, 40f, 40f); w.place(14, 41f, 40f); w.place(15, 39f, 40f)
        w.place(3, 0f); w.place(2, 0.5f) // agente 3 accanto al leader del giocatore 2
        w.step(dt)
        assertFalse(w.alive[2])
        assertEquals(CrowdWorld.DESTROYED, w.owner[2])
        assertEquals(listOf(2), w.eliminationOrder)
    }

    @Test
    fun `gli slot distrutti vengono riusati dal respawn`() {
        val cfg = WorldConfig(
            playerCount = 2, entityCount = 40, maxEntities = 40, initialFollowers = 0,
            neutralRespawnPerSecond = 60f, neutralTargetFraction = 1f, seed = 3, policeSize = 3, policeGraceSeconds = 0f,
            specialSize = 0,
        )
        val w = CrowdWorld(city, cfg)
        val neutrals = w.neutralCount
        w.setup(*(10..19).map { it to 1 }.toTypedArray())
        w.reputation[1] = -10f
        w.place(1, 30f)
        // tutti i membri del cattivo addosso alla polizia: vengono distrutti uno alla volta
        repeat(120) { for (i in 10..19) if (w.owner[i] == 1) w.place(i, w.posX[2] + 0.5f, w.posZ[2]); w.step(dt) }
        assertTrue(w.crowdSize[1] < 11)
        assertEquals(40, w.count, "il tetto non si supera: si riusano gli slot")
        assertEquals(w.count - w.crowdSize.sum() - 3 - w.destroyedCount, w.neutralCount)
        assertTrue(w.neutralCount >= neutrals - 10, "i distrutti sono stati sostituiti da neutrali")
    }

    @Test
    fun `il poliziotto insegue il più cattivo e vede al doppio della distanza dei bot`() {
        val w = world(players = 3, entities = 12)
        val police = PoliceController(w)
        assertEquals(w.config.bots.chaseRadius * 2f, police.vision)
        w.setup()
        w.place(2, 0f) // poliziotto all'origine
        w.reputation[0] = -3f; w.place(0, 5f)     // poco cattivo e vicino: 3 / 15 = 0.2
        w.reputation[1] = -30f; w.place(1, 20f)   // molto cattivo, più lontano: 30 / 30 = 1
        w.reputation[2] = 50f; w.place(3, 1f)     // buono (entità 3 è un agente: qui non conta)
        assertEquals(1, police.chooseTarget(0f, 0f))
        // fuori dalla vista nessun bersaglio
        w.place(0, police.vision + 5f); w.place(1, -(police.vision + 5f))
        assertEquals(-1, police.chooseTarget(0f, 0f))
    }

    @Test
    fun `la probabilità di abbattere agenti cresce con la gang`() {
        val w = world(police = 10, entities = 40)
        w.crowdSize[0] = 10; assertEquals(0f, w.policeHitChance(0), "pari agli agenti: nessun effetto")
        w.crowdSize[0] = 15; assertEquals(0.5f, w.policeHitChance(0), 1e-4f)
        w.crowdSize[0] = 20; assertEquals(1f, w.policeHitChance(0), 1e-4f)
        w.crowdSize[0] = 80; assertEquals(1f, w.policeHitChance(0), 1e-4f)
        assertFalse(w.canFightPolice(1).also { w.crowdSize[1] = 3 })
    }

    @Test
    fun `una gang grande abbatte gli agenti ma mai il capo`() {
        val w = world(police = 3, entities = 30)
        // gang 0 con 12 membri: il doppio degli agenti (3) è superato, probabilità 1
        w.setup(*(10..20).map { it to 0 }.toTypedArray())
        w.place(1, 40f, 40f)
        w.place(0, -30f)
        // due membri accanto a un agente e al capo
        w.place(3, 5f); w.place(10, 5.4f)
        w.place(2, 10f); w.place(11, 10.4f)
        w.velX.fill(0f); w.velZ.fill(0f)
        w.step(dt)
        assertEquals(CrowdWorld.POLICE_DOWN, w.owner[3], "agente abbattuto")
        assertEquals(CrowdWorld.POLICE, w.owner[2], "il capo non muore mai")
        assertEquals(2, w.policeActive)
    }

    @Test
    fun `una gang piccola non può abbattere agenti`() {
        val w = world(police = 3, entities = 16)
        w.setup(10 to 0)
        w.place(1, 40f, 40f); w.place(0, -30f)
        w.place(3, 5f); w.place(10, 5.4f)
        repeat(30) { w.place(10, w.posX[3] + 0.4f, w.posZ[3]); w.step(dt) }
        assertEquals(3, w.policeActive)
    }

    @Test
    fun `gli agenti abbattuti ricompaiono uno al secondo accanto al capo`() {
        val w = world(police = 4, entities = 40)
        w.setup(*(10..30).map { it to 0 }.toTypedArray())
        w.place(1, 40f, 40f); w.place(0, -30f)
        // abbatte i tre agenti (non il capo)
        repeat(3) { k -> w.place(3 + k, 5f + k * 5f); w.place(10 + k, 5.4f + k * 5f) }
        w.velX.fill(0f); w.velZ.fill(0f)
        w.step(dt)
        assertEquals(3, w.policeDown)
        // da qui in poi niente più contatti: le gang vanno lontano
        for (i in 10..30) w.place(i, -50f + (i % 5), -50f)
        repeat(60) { w.step(dt) } // circa 1 secondo
        assertEquals(2, w.policeDown, "dopo un secondo ne torna uno")
        repeat(130) { w.step(dt) }
        assertEquals(0, w.policeDown)
        val leader = w.policeLeader
        for (a in leader + 1 until leader + 4) {
            val d = kotlin.math.hypot(w.posX[a] - w.posX[leader], w.posZ[a] - w.posZ[leader])
            assertTrue(d < 12f, "agente $a ricomparso lontano dal capo: $d m")
        }
    }

    @Test
    fun `in minoranza la polizia si ritira allontanandosi dalla gang`() {
        val w = world(police = 3, entities = 30)
        w.setup(*(10..20).map { it to 0 }.toTypedArray()) // gang 0 con 12 membri > 3 agenti
        w.reputation[0] = -20f
        val pc = PoliceController(w)
        w.place(2, 0f) // capo della polizia
        w.place(0, 10f); for (i in 10..20) w.place(i, 10f + (i - 10) * 0.3f, 1f)
        w.place(1, -40f, 40f)
        pc.update(1f)
        assertTrue(pc.retreating)
        assertEquals(-1, pc.target, "in ritirata non insegue nessuno")
        assertTrue(w.velX[2] < 0f, "si allontana dalla gang (che è a +X)")
    }

    @Test
    fun `davanti a una gang piccola la polizia non si ritira`() {
        val w = world(police = 3, entities = 16)
        w.setup(10 to 0)
        w.reputation[0] = -20f
        val pc = PoliceController(w)
        w.place(2, 0f); w.place(0, 10f); w.place(10, 10.5f); w.place(1, -40f, 40f)
        pc.update(1f)
        assertFalse(pc.retreating)
        assertEquals(0, pc.target, "insegue il cattivo")
    }

    @Test
    fun `la polizia torna a cacciare solo dopo essersi raggruppata`() {
        val w = world(police = 4, entities = 40)
        w.setup(*(10..30).map { it to 0 }.toTypedArray())
        w.reputation[0] = -20f
        val pc = PoliceController(w)
        w.place(1, 40f, 40f); w.place(0, 8f)
        w.place(2, 0f)
        // la gang abbatte i tre agenti
        repeat(3) { k -> w.place(3 + k, 4f + k * 1.5f, 3f); w.place(10 + k, 4.4f + k * 1.5f, 3f) }
        w.velX.fill(0f); w.velZ.fill(0f)
        w.step(dt)
        assertEquals(3, w.policeDown)
        pc.update(1f)
        assertTrue(pc.retreating, "in minoranza: ritirata")
        // la gang si allontana: la polizia resta in ritirata finché non è al completo
        w.place(0, -50f, -50f); for (i in 10..30) w.place(i, -50f + (i % 5), -50f)
        pc.update(1f)
        assertTrue(pc.retreating, "non ancora raggruppata")
        repeat(60 * 4) { w.step(dt) } // gli agenti tornano (1 al secondo)
        assertEquals(0, w.policeDown)
        pc.update(1f)
        assertFalse(pc.retreating, "raggruppata: torna a cacciare")
    }
}

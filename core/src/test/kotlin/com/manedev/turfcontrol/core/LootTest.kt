package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class LootTest {

    private val city = CityLayout.spikeDistrict()
    private val dt = 1f / 60f

    private fun world(players: Int = 2, entities: Int = 16, police: Int = 0, grace: Float = 0f) = CrowdWorld(
        city,
        WorldConfig(
            playerCount = players, entityCount = entities, maxEntities = entities + 10,
            initialFollowers = 0, neutralRespawnPerSecond = 0f, seed = 1,
            policeSize = police, policeGraceSeconds = grace, specialSize = 0,
        ),
    )

    private fun CrowdWorld.setup(vararg members: Pair<Int, Int>) {
        for (i in 0 until count) {
            if (owner[i] != CrowdWorld.POLICE) owner[i] = if (i < playerCount) i else CrowdWorld.NEUTRAL
            posX[i] = -55f + (i % 12) * 0.9f
            posZ[i] = if (i % 2 == 0) -58f else 58f
            velX[i] = 0f; velZ[i] = 0f
        }
        for ((entity, player) in members) owner[entity] = player
        for (p in 0 until playerCount) crowdSize[p] = owner.take(count).count { it == p }
    }

    private fun CrowdWorld.place(i: Int, x: Float, z: Float = 0f) { posX[i] = x; posZ[i] = z }
    private fun CrowdWorld.totalMoney() = cash.sum() + lootRemaining

    @Test
    fun `la distribuzione assegna sempre esattamente un milione`() {
        for (seed in 1L..20L) {
            val (loot, cash) = Loot.distribute(city, 8, Random(seed))
            assertEquals(Loot.TOTAL, loot.sumOf { it.amount } + cash.sum(), "seed $seed")
            assertEquals(Loot.LOOT_CARS, loot.count { it.source == LootSource.CAR })
            assertEquals(Loot.LOOT_UMBRELLAS, loot.count { it.source == LootSource.UMBRELLA })
            assertEquals(Loot.LOOT_GANGS, cash.count { it > 0 })
            assertTrue((loot.map { it.amount } + cash.filter { it > 0 }).all { it > 0 && it % 1000 == 0 })
        }
    }

    @Test
    fun `il denaro totale resta fisso per tutta la partita`() {
        for (seed in 1L..3L) {
            val w = CrowdWorld(city, WorldConfig(entityCount = 1000, durationSeconds = 120f, seed = seed))
            assertEquals(Loot.TOTAL, w.totalMoney())
            var t = 0f
            while (!w.isFinished) {
                w.inputX = kotlin.math.sin(t * 0.3f); w.inputZ = kotlin.math.cos(t * 0.3f)
                w.step(dt); t += dt
            }
            assertEquals(Loot.TOTAL, w.totalMoney(), "seed $seed")
            assertEquals(w.cash.toList(), w.result!!.cash)
        }
    }

    @Test
    fun `il primo membro che raggiunge il bottino lo prende`() {
        val w = world()
        w.loot.clear()
        w.loot += Loot.drop(0f, 0f, 250_000)
        w.cash.fill(0)
        w.setup(5 to 1)
        w.place(0, -40f); w.place(1, 40f)
        w.place(5, 0.5f) // un seguace del giocatore 1 entra nell'area
        w.step(dt)
        assertEquals(1, w.loot[0].takenBy)
        assertEquals(250_000, w.cash[1])
        // un secondo arrivo non prende niente
        w.place(0, 0f)
        w.step(dt)
        assertEquals(0, w.cash[0])
    }

    @Test
    fun `catturando tutta la gang se ne eredita il denaro`() {
        val w = world()
        w.cash[0] = 0; w.cash[1] = 300_000
        w.setup(5 to 0, 6 to 0)
        w.place(0, -30f); w.place(6, -31f)
        w.place(5, 0f); w.place(1, 0.4f) // il leader 1 è solo: viene catturato
        w.step(dt)
        assertFalse(w.alive[1])
        assertEquals(300_000, w.cash[0])
        assertEquals(0, w.cash[1])
    }

    @Test
    fun `con l'arresto il denaro della gang resta a terra`() {
        val w = world(players = 3, entities = 18, police = 3)
        w.loot.clear()
        w.cash.fill(0); w.cash[2] = 120_000
        w.setup(12 to 0, 13 to 0, 14 to 1)
        w.reputation[2] = -1f
        w.place(0, -40f); w.place(12, -41f); w.place(13, -39f); w.place(1, 40f, 40f); w.place(14, 41f, 40f)
        // l'agente 4 accanto al leader del giocatore 2 per 1.2 s (gli arresti maturano nel tempo)
        repeat(72) { w.place(4, 10f); if (w.alive[2]) w.place(2, 10.5f); w.step(dt) }
        assertFalse(w.alive[2])
        assertEquals(0, w.cash[2])
        val drop = w.loot.single()
        assertEquals(LootSource.DROP, drop.source)
        assertEquals(120_000, drop.amount)
        assertTrue(drop.isAvailable)
        assertEquals(Loot.TOTAL - (Loot.TOTAL - 120_000), w.lootRemaining)
    }

    @Test
    fun `nei primi 30 secondi si ruba subito ma la polizia non arresta`() {
        val w = world(players = 2, entities = 16, police = 3, grace = 30f)
        w.setup(10 to 0, 11 to 0, 12 to 0, 13 to 1, 14 to 1)
        w.reputation[1] = -5f
        w.place(0, -30f); w.place(11, -31f); w.place(12, -29f); w.place(1, 30f)
        // un agente accanto a un membro del cattivo: niente arresto durante la tregua della polizia
        w.place(14, 20f); w.place(3, 20.5f)
        w.place(10, 0f); w.place(13, 0.4f)
        w.step(dt)
        assertTrue(w.policeInGrace)
        assertEquals(0, w.owner[13], "le gang si catturano da subito")
        assertEquals(1, w.owner[14], "la polizia non arresta durante la tregua")
        assertEquals(0, w.destroyedCount)
    }

    @Test
    fun `chi raccoglie 667 mila dollari vince`() {
        val w = world(players = 3, entities = 12)
        w.cash.fill(0)
        w.cash[2] = 667_000
        w.step(dt)
        val r = w.result
        assertNotNull(r)
        assertEquals(EndReason.MONEY_MAJORITY, r!!.reason)
        assertEquals(listOf(2), r.winners)
    }

    @Test
    fun `sotto i 667 mila dollari la partita continua`() {
        val w = world(players = 3, entities = 12)
        w.cash.fill(0)
        w.cash[1] = 666_999
        w.step(dt)
        assertNull(w.result)
    }

    @Test
    fun `i bot vanno a prendere il bottino che vedono`() {
        val w = world(players = 2, entities = 6)
        w.setup()
        w.loot.clear()
        w.cash.fill(0)
        // bottino sulla strada z = 0, a 15 m dal bot: entro la sua distanza visiva
        w.place(1, 15f)
        w.place(0, -50f)
        w.loot += Loot.drop(0f, 0f, 50_000)
        repeat(60 * 5) { w.step(dt) }
        assertEquals(1, w.loot[0].takenBy)
        assertEquals(50_000, w.cash[1])
    }
}

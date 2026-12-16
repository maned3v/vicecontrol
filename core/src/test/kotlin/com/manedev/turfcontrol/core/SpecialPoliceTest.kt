package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Entità: 0, 1, 2 leader; 3..5 polizia ordinaria (3 agenti); 6..7 corpo speciale (2 agenti);
 * da 8 in poi folle e neutrali.
 */
class SpecialPoliceTest {

    private val city = CityLayout.spikeDistrict()
    private val dt = 1f / 60f

    private fun world(entities: Int = 30) = CrowdWorld(
        city,
        WorldConfig(
            playerCount = 3, entityCount = entities, maxEntities = entities + 10,
            initialFollowers = 0, neutralRespawnPerSecond = 0f, seed = 2,
            policeSize = 3, specialSize = 2, policeGraceSeconds = 0f, lootEnabled = false,
        ),
    )

    private fun CrowdWorld.setup(vararg members: Pair<Int, Int>) {
        for (i in 0 until count) {
            if (CrowdWorld.isForceOwner(owner[i]) || owner[i] == CrowdWorld.SPECIAL_DOWN) {
                // gli agenti restano nei loro corpi
            } else {
                owner[i] = if (i < playerCount) i else CrowdWorld.NEUTRAL
            }
            posX[i] = -55f + (i % 24) * 2.2f
            posZ[i] = if ((i / 24) % 2 == 0) -58f else 58f
            velX[i] = 0f; velZ[i] = 0f
        }
        for ((entity, player) in members) owner[entity] = player
        for (p in 0 until playerCount) crowdSize[p] = owner.take(count).count { it == p }
    }

    private fun CrowdWorld.place(i: Int, x: Float, z: Float = 0f) { posX[i] = x; posZ[i] = z }

    @Test
    fun `il corpo speciale non è schierato finché nessuno è molto cattivo`() {
        val w = world()
        w.reputation[1] = -49f
        w.step(dt)
        assertFalse(w.specialPolice!!.active)
        assertEquals(0, w.specialActive)
        assertTrue((6..7).all { w.owner[it] == CrowdWorld.SPECIAL_DOWN })
    }

    @Test
    fun `una reputazione di -50 schiera il corpo speciale`() {
        val w = world()
        w.reputation[1] = -50f
        w.step(dt)
        assertTrue(w.specialPolice!!.active)
        assertEquals(2, w.specialActive)
        assertTrue((6..7).all { w.owner[it] == CrowdWorld.SPECIAL })
    }

    @Test
    fun `il corpo speciale si ritira quando nessuno è più sotto soglia`() {
        val w = world()
        w.reputation[1] = -60f
        w.step(dt)
        assertTrue(w.specialPolice!!.active)
        w.reputation[1] = -10f // ha mangiato NPC e si è ripreso
        w.step(dt)
        assertFalse(w.specialPolice!!.active)
        assertTrue((6..7).all { w.owner[it] == CrowdWorld.SPECIAL_DOWN })
    }

    @Test
    fun `il corpo speciale arresta da più lontano della polizia ordinaria`() {
        val w = world()
        assertEquals(w.policeReach * 1.25f, w.specialReach, 1e-4f)
        w.setup(10 to 1, 11 to 1, 12 to 1)
        w.reputation[1] = -80f
        w.step(dt) // schiera il corpo speciale
        w.setup(10 to 1, 11 to 1, 12 to 1)
        w.place(0, -40f, 40f); w.place(1, 40f, 40f); w.place(2, -40f, -40f)
        w.place(11, 41f, 40f); w.place(12, 39f, 40f)
        // distanza tra il raggio della polizia ordinaria e quello del corpo speciale
        val d = (w.policeReach + w.specialReach) / 2f
        w.place(6, 0f); w.place(10, d)
        w.step(dt)
        assertEquals(CrowdWorld.DESTROYED, w.owner[10])
    }

    @Test
    fun `il corpo speciale ignora i cattivi sopra la soglia`() {
        val w = world()
        w.setup(10 to 1, 11 to 2)
        w.reputation[1] = -80f // fa schierare il corpo
        w.reputation[2] = -20f // cattivo ma non abbastanza
        w.step(dt)
        w.setup(10 to 1, 11 to 2)
        w.place(0, -40f, 40f); w.place(1, 40f, 40f); w.place(2, -40f, -40f)
        w.place(6, 0f); w.place(11, 0.5f)
        // la polizia ordinaria è lontana
        w.place(3, 50f, -50f); w.place(4, 51f, -50f); w.place(5, 52f, -50f)
        w.step(dt)
        assertEquals(2, w.owner[11])
    }

    @Test
    fun `il corpo speciale insegue il giocatore molto cattivo`() {
        val w = world()
        w.reputation[2] = -70f
        w.step(dt)
        val f = w.specialPolice!!
        val pc = PoliceController(w, f)
        w.reputation[1] = -30f // inseguito dalla polizia ordinaria, non dal corpo speciale
        assertEquals(2, pc.chooseTarget(w.posX[2], w.posZ[2]))
    }

    @Test
    fun `il corpo speciale ha tanti agenti quanti la polizia ordinaria`() {
        for (d in Difficulty.entries) {
            val cfg = WorldConfig(entityCount = 250, bots = BotProfile.of(d))
            assertEquals(cfg.policeSize, cfg.specialSize, "$d")
            // anche la partita più piccola ha posto per tutti (8 leader + 2 corpi di polizia)
            val w = CrowdWorld(city, cfg)
            assertEquals(cfg.policeSize, w.specialPolice!!.size)
        }
    }
}

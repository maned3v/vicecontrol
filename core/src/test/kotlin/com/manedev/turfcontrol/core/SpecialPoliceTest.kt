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

    private fun world(entities: Int = 60) = CrowdWorld(
        city,
        WorldConfig(
            playerCount = 3, entityCount = entities, maxEntities = entities + 10,
            initialFollowers = 0, neutralRespawnPerSecond = 0f, seed = 2,
            policeSize = 3, specialSize = 2, policeGraceSeconds = 0f, lootEnabled = false,
        ),
    )

    /** Assegna le folle indicate (le altre entità diventano neutrali) e parcheggia tutto lontano. */
    private fun CrowdWorld.setup(sizes: IntArray) {
        var next = 8
        for (i in 0 until count) {
            if (CrowdWorld.isForceOwner(owner[i]) || owner[i] == CrowdWorld.SPECIAL_DOWN) continue
            owner[i] = if (i < playerCount) i else CrowdWorld.NEUTRAL
        }
        for (p in 0 until playerCount) repeat(sizes[p] - 1) { owner[next++] = p }
        for (i in 0 until count) {
            posX[i] = -55f + (i % 24) * 2.2f
            posZ[i] = if ((i / 24) % 2 == 0) -58f else 58f
            velX[i] = 0f; velZ[i] = 0f
        }
        for (p in 0 until playerCount) crowdSize[p] = owner.take(count).count { it == p }
    }

    private fun CrowdWorld.place(i: Int, x: Float, z: Float = 0f) { posX[i] = x; posZ[i] = z }

    @Test
    fun `nessuna gang dominante, nessun corpo speciale`() {
        val w = world()
        w.setup(intArrayOf(20, 15, 10)) // 20 non supera 15 + 10
        assertEquals(-1, w.dominantPlayer())
        w.step(dt)
        assertFalse(w.specialPolice!!.active)
        assertTrue((6..7).all { w.owner[it] == CrowdWorld.SPECIAL_DOWN })
    }

    @Test
    fun `una gang con piu seguaci di tutte le altre insieme fa intervenire il corpo speciale`() {
        val w = world()
        w.setup(intArrayOf(10, 30, 8)) // 30 > 10 + 8
        assertEquals(1, w.dominantPlayer())
        w.step(dt)
        val f = w.specialPolice!!
        assertTrue(f.active)
        assertEquals(1, f.wantedPlayer)
        assertEquals(2, w.specialActive)
        assertTrue((6..7).all { w.owner[it] == CrowdWorld.SPECIAL })
    }

    @Test
    fun `il corpo speciale cerca solo la gang dominante, a prescindere dalla reputazione`() {
        val w = world()
        w.setup(intArrayOf(10, 30, 8))
        w.reputation[1] = 50f // buona
        w.reputation[2] = -80f // molto cattiva ma piccola
        w.step(dt)
        val f = w.specialPolice!!
        assertTrue(f.targets(1, 50f))
        assertFalse(f.targets(2, -80f))
        assertEquals(1, PoliceController(w, f).chooseTarget(0f, 0f))
    }

    @Test
    fun `il corpo speciale si ritira sotto l'85 percento delle altre gang`() {
        val w = world()
        w.setup(intArrayOf(10, 30, 8))
        w.step(dt)
        assertTrue(w.specialPolice!!.active)
        // ora 16 contro 18 (10 + 8): non più dominante ma sopra l'85% (15.3): resta
        w.setup(intArrayOf(10, 16, 8))
        w.step(dt)
        assertTrue(w.specialPolice!!.active, "margine: non si ritira subito")
        // 14 contro 18: sotto l'85%, si ritira
        w.setup(intArrayOf(10, 14, 8))
        w.step(dt)
        assertFalse(w.specialPolice!!.active)
        assertTrue((6..7).all { w.owner[it] == CrowdWorld.SPECIAL_DOWN })
    }

    @Test
    fun `il corpo speciale arresta la gang dominante e da piu lontano della polizia ordinaria`() {
        val w = world()
        assertEquals(w.policeReach * w.config.specialBonus, w.specialReach, 1e-4f)
        w.setup(intArrayOf(5, 30, 5))
        w.step(dt) // schiera il corpo speciale contro la gang 1
        val member = (8 until w.count).first { w.owner[it] == 1 }
        // distanza tra il raggio della polizia ordinaria e quello del corpo speciale
        val d = (w.policeReach + w.specialReach) / 2f
        repeat(72) { w.place(6, 0f); if (w.owner[member] == 1) w.place(member, d); w.step(dt) }
        assertEquals(CrowdWorld.DESTROYED, w.owner[member])
    }

    @Test
    fun `il corpo speciale ha tanti agenti quanti la polizia ordinaria`() {
        for (d in Difficulty.entries) {
            val cfg = WorldConfig(entityCount = 300, bots = BotProfile.of(d))
            assertEquals(cfg.policeSize, cfg.specialSize, "$d")
            // anche la partita più piccola ha posto per tutti (10 leader + 2 corpi di polizia)
            val w = CrowdWorld(city, cfg)
            assertEquals(cfg.specialSize, w.specialPolice!!.size)
        }
    }

    @Test
    fun `con solo 2 gang in gioco il corpo speciale non interviene`() {
        val w = world()
        w.setup(intArrayOf(30, 10, 1))
        w.alive[2] = false; w.crowdSize[2] = 0 // la gang 2 è stata eliminata
        assertEquals(0, w.dominantPlayer())
        w.step(dt)
        assertFalse(w.specialPolice!!.active, "con 2 gang il più grande domina sempre: niente corpo speciale")
    }

    @Test
    fun `il corpo speciale si ritira quando restano solo 2 gang`() {
        val w = world()
        w.setup(intArrayOf(30, 10, 8))
        w.step(dt)
        assertTrue(w.specialPolice!!.active)
        w.alive[2] = false; w.crowdSize[2] = 0
        w.step(dt)
        assertFalse(w.specialPolice!!.active)
    }

    @Test
    fun `la polizia ordinaria lascia al corpo speciale la gang dominante e insegue le altre`() {
        val w = world()
        w.setup(intArrayOf(10, 30, 8))
        w.reputation[1] = -40f // dominante e cattiva
        w.reputation[2] = -5f  // cattiva
        w.step(dt)
        val special = w.specialPolice!!
        val regular = w.regularPolice!!
        assertTrue(special.active)
        assertEquals(1, special.wantedPlayer)
        assertFalse(regular.targets(1, -40f), "la gang dominante è del corpo speciale")
        assertTrue(regular.targets(2, -5f))
        // l'inseguimento della polizia ordinaria va sulla gang 2, anche se la 1 è più cattiva
        w.place(1, 0f); w.place(2, 0f)
        assertEquals(2, PoliceController(w, regular).chooseTarget(0f, 0f))
        // e un membro della gang dominante a contatto con la polizia ordinaria non viene arrestato
        val member = (8 until w.count).first { w.owner[it] == 1 }
        repeat(72) { w.place(3, 20f); if (w.owner[member] == 1) w.place(member, 20.5f); w.step(dt) }
        assertEquals(1, w.owner[member])
    }
}

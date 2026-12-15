package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.sqrt

class CrowdWorldTest {

    private val city = CityLayout.spikeDistrict()
    private val dt = 1f / 60f

    private fun run(world: CrowdWorld, seconds: Float) {
        repeat((seconds / dt).toInt()) { world.step(dt) }
    }

    @Test
    fun `stesso seed produce la stessa simulazione`() {
        val a = CrowdWorld(city, WorldConfig(entityCount = 600, seed = 3))
        val b = CrowdWorld(city, WorldConfig(entityCount = 600, seed = 3))
        a.inputX = 0.7f; b.inputX = 0.7f
        run(a, 5f); run(b, 5f)
        assertArrayEquals(a.posX, b.posX)
        assertArrayEquals(a.posZ, b.posZ)
        assertArrayEquals(a.owner, b.owner)
    }

    @Test
    fun `nessuna entità dentro un edificio o fuori mappa`() {
        val world = CrowdWorld(city, WorldConfig(entityCount = 1500, seed = 11))
        world.inputX = 1f; world.inputZ = -0.4f
        run(world, 20f)
        val r = world.config.bodyRadius
        for (i in 0 until world.count) {
            assertTrue(city.isInside(world.posX[i], world.posZ[i]), "entità $i fuori mappa")
            // margine negativo: tolleriamo l'appoggio sul bordo dopo la risoluzione
            assertFalse(city.isBlocked(world.posX[i], world.posZ[i], r - 0.05f), "entità $i dentro un edificio")
        }
    }

    @Test
    fun `un neutrale a contatto con una folla viene catturato`() {
        val world = CrowdWorld(city, WorldConfig(playerCount = 2, entityCount = 10, initialFollowers = 0, seed = 5, policeSize = 0))
        val neutral = 2
        assertEquals(CrowdWorld.NEUTRAL, world.owner[neutral])
        world.posX[neutral] = world.posX[0] + 0.3f
        world.posZ[neutral] = world.posZ[0]
        world.step(dt)
        assertEquals(0, world.owner[neutral])
        assertEquals(2, world.crowdSize[0])
    }

    @Test
    fun `le dimensioni delle folle corrispondono ai proprietari`() {
        val world = CrowdWorld(city, WorldConfig(entityCount = 1000, seed = 9))
        run(world, 15f)
        for (p in 0 until world.playerCount) {
            assertEquals(world.owner.count { it == p }, world.crowdSize[p], "folla $p")
        }
    }

    @Test
    fun `i seguaci restano vicini al leader`() {
        val world = CrowdWorld(city, WorldConfig(playerCount = 1, entityCount = 31, initialFollowers = 30, seed = 2, policeSize = 0))
        world.inputX = 1f
        run(world, 1.5f)
        world.inputX = 0f
        run(world, 3f)
        var sum = 0f
        for (i in 1 until world.count) {
            val dx = world.posX[i] - world.posX[0]
            val dz = world.posZ[i] - world.posZ[0]
            sum += sqrt(dx * dx + dz * dz)
        }
        val avg = sum / (world.count - 1)
        assertTrue(avg < 3f, "distanza media dal leader troppo alta: $avg")
    }

    @Test
    fun `configurazione non valida viene rifiutata`() {
        assertThrows<IllegalArgumentException> { WorldConfig(playerCount = 0) }
        assertThrows<IllegalArgumentException> { WorldConfig(playerCount = 4, entityCount = 2) }
    }

    @Test
    fun `il fixed stepper limita i passi dopo una pausa`() {
        val stepper = FixedStepper(stepSeconds = 0.01f, maxStepsPerFrame = 4)
        var steps = 0
        stepper.advance(10f) { steps++ }
        assertEquals(4, steps)
    }
}

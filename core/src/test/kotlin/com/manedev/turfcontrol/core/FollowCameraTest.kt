package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FollowCameraTest {
    private val aspect = 1080f / 2340f
    private val out = FloatArray(2)

    private fun camera(crowd: Int = 25) = FollowCamera().apply { follow(30f, -12f, crowd, dt = 1f) }

    @Test
    fun `il punto di mira sta al centro dello schermo`() {
        val c = camera()
        assertTrue(c.project(c.x, 0f, c.targetZ, aspect, out))
        assertEquals(0.5f, out[0], 1e-4f)
        assertEquals(0.5f, out[1], 1e-4f)
    }

    @Test
    fun `destra alto e vicino vanno dalla parte giusta`() {
        val c = camera()
        c.project(c.x + 3f, 0f, c.targetZ, aspect, out)
        assertTrue(out[0] > 0.5f)
        c.project(c.x, 2f, c.targetZ, aspect, out)
        assertTrue(out[1] < 0.5f, "un punto più alto appare più su")
        c.project(c.x, 0f, c.z, aspect, out)
        assertTrue(out[1] > 0.5f, "il giocatore appare sotto il centro")
    }

    @Test
    fun `un punto dietro la telecamera non si proietta`() {
        val c = camera()
        assertFalse(c.project(c.x, 0f, c.eyeZ + 60f, aspect, out))
    }

    @Test
    fun `una folla piu grande allontana la telecamera`() {
        assertTrue(camera(400).eyeY > camera(4).eyeY)
    }
}

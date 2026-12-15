package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SpatialHashTest {

    @Test
    fun `trova gli stessi vicini della ricerca esaustiva`() {
        val n = 2000
        val half = 60f
        val rnd = Random(42)
        val xs = FloatArray(n) { (rnd.nextFloat() * 2 - 1) * half }
        val zs = FloatArray(n) { (rnd.nextFloat() * 2 - 1) * half }
        val hash = SpatialHash(half, 1f, n)
        hash.rebuild(xs, zs, n)
        val radius = 1.3f

        for (i in 0 until n step 37) {
            val expected = (0 until n).filter { j ->
                val dx = xs[j] - xs[i]; val dz = zs[j] - zs[i]
                dx * dx + dz * dz <= radius * radius
            }.toSet()
            val found = HashSet<Int>()
            hash.forEachCandidate(xs[i], zs[i], radius) { j ->
                val dx = xs[j] - xs[i]; val dz = zs[j] - zs[i]
                if (dx * dx + dz * dz <= radius * radius) found += j
            }
            assertEquals(expected, found, "vicini dell'entità $i")
        }
    }

    @Test
    fun `le posizioni fuori mappa finiscono nelle celle di bordo`() {
        val hash = SpatialHash(10f, 1f, 1)
        assertEquals(0, hash.cellOf(-100f))
        assertEquals(hash.cellsPerSide - 1, hash.cellOf(100f))
    }
}

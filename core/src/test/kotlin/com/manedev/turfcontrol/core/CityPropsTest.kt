package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class CityPropsTest {

    private val city = CityLayout.spikeDistrict()

    private fun overlap(a: Obstacle, b: Obstacle) =
        a.minX < b.maxX && a.maxX > b.minX && a.minZ < b.maxZ && a.maxZ > b.minZ

    @Test
    fun `ci sono auto, palme e sdraio`() {
        val byType = city.props.groupingBy { it.type }.eachCount()
        assertTrue((byType[PropType.CAR] ?: 0) >= 20, "auto: ${byType[PropType.CAR]}")
        assertTrue((byType[PropType.PALM] ?: 0) >= 15, "palme: ${byType[PropType.PALM]}")
        assertTrue((byType[PropType.LOUNGER] ?: 0) >= 10, "sdraio: ${byType[PropType.LOUNGER]}")
    }

    @Test
    fun `gli oggetti non si sovrappongono a edifici né tra loro`() {
        val buildings = city.buildings.map { Obstacle(it.minX, it.minZ, it.maxX, it.maxZ) }
        val props = city.props.map { it.bounds }
        for (p in props) assertTrue(buildings.none { overlap(it, p) }, "oggetto dentro un edificio: $p")
        for (i in props.indices) for (j in i + 1 until props.size) {
            assertFalse(overlap(props[i], props[j]), "oggetti sovrapposti: ${props[i]} ${props[j]}")
        }
    }

    @Test
    fun `palme e sdraio stanno sulla spiaggia, le auto in città`() {
        for (p in city.props) {
            when (p.type) {
                PropType.CAR -> assertTrue(p.bounds.maxX < city.beachStartX, "auto sulla spiaggia: $p")
                else -> assertTrue(p.bounds.minX >= city.beachStartX, "${p.type} fuori dalla spiaggia: $p")
            }
        }
    }

    @Test
    fun `incroci e assi stradali restano percorribili`() {
        val r = WorldConfig().bodyRadius
        val pts = city.intersections
        for (k in 0 until city.intersectionCount) {
            assertFalse(city.isBlocked(pts[k * 2], pts[k * 2 + 1], 1f), "incrocio $k bloccato")
        }
        for (c in city.roadLines) {
            assertTrue(city.hasLineOfSight(c, -56f, c, 56f, r), "strada verticale x=$c bloccata")
            assertTrue(city.hasLineOfSight(-56f, c, 42f, c, r), "strada orizzontale z=$c bloccata")
        }
    }

    @Test
    fun `la griglia trova gli stessi ostacoli della ricerca esaustiva`() {
        val margin = 0.28f
        val grid = ObstacleGrid(city.obstacles, city.halfSize, margin)
        val rnd = Random(3)
        repeat(5000) {
            val x = (rnd.nextFloat() * 2 - 1) * city.halfSize
            val z = (rnd.nextFloat() * 2 - 1) * city.halfSize
            val expected = city.obstacles.indices.filter { k ->
                val o = city.obstacles[k]
                x > o.minX - margin && x < o.maxX + margin && z > o.minZ - margin && z < o.maxZ + margin
            }
            val found = grid.near(x, z).filter { k ->
                val o = city.obstacles[k]
                x > o.minX - margin && x < o.maxX + margin && z > o.minZ - margin && z < o.maxZ + margin
            }
            assertEquals(expected.toSet(), found.toSet())
        }
    }
}

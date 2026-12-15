package com.manedev.turfcontrol.core

import kotlin.math.floor

/**
 * Indice spaziale degli ostacoli statici: ogni cella conosce gli ostacoli (allargati di
 * [margin]) che la toccano, così ogni entità controlla solo quelli vicini invece di tutti.
 */
class ObstacleGrid(
    val obstacles: List<Obstacle>,
    private val halfSize: Float,
    private val margin: Float,
    private val cellSize: Float = 4f,
) {
    private val perSide = (2 * halfSize / cellSize).toInt() + 1
    private val cells: Array<IntArray>

    init {
        val lists = Array(perSide * perSide) { ArrayList<Int>() }
        obstacles.forEachIndexed { k, o ->
            for (cz in cell(o.minZ - margin)..cell(o.maxZ + margin)) {
                for (cx in cell(o.minX - margin)..cell(o.maxX + margin)) lists[cz * perSide + cx] += k
            }
        }
        cells = Array(lists.size) { lists[it].toIntArray() }
    }

    private fun cell(v: Float): Int = floor((v + halfSize) / cellSize).toInt().coerceIn(0, perSide - 1)

    /** Indici degli ostacoli che possono contenere il punto (x, z) allargati di margin. */
    fun near(x: Float, z: Float): IntArray = cells[cell(z) * perSide + cell(x)]
}

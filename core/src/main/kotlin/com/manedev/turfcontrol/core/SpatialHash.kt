package com.manedev.turfcontrol.core

import kotlin.math.floor

/**
 * Griglia uniforme per trovare i vicini in O(n) medio. Le celle sono liste concatenate
 * su array preallocati: nessuna allocazione durante il gioco.
 */
class SpatialHash(
    private val halfSize: Float,
    val cellSize: Float,
    capacity: Int,
) {
    val cellsPerSide: Int = (2 * halfSize / cellSize).toInt() + 1
    private val head = IntArray(cellsPerSide * cellsPerSide)
    private val next = IntArray(capacity)

    fun cellOf(v: Float): Int =
        floor((v + halfSize) / cellSize).toInt().coerceIn(0, cellsPerSide - 1)

    fun rebuild(posX: FloatArray, posZ: FloatArray, count: Int) {
        head.fill(-1)
        for (i in 0 until count) {
            val c = cellOf(posZ[i]) * cellsPerSide + cellOf(posX[i])
            next[i] = head[c]
            head[c] = i
        }
    }

    /** Invoca [action] per ogni entità nelle celle che coprono il raggio (filtro di distanza a carico del chiamante). */
    inline fun forEachCandidate(x: Float, z: Float, radius: Float, action: (Int) -> Unit) {
        val cx0 = cellOf(x - radius)
        val cx1 = cellOf(x + radius)
        val cz0 = cellOf(z - radius)
        val cz1 = cellOf(z + radius)
        for (cz in cz0..cz1) {
            for (cx in cx0..cx1) {
                var j = headAt(cz * cellsPerSide + cx)
                while (j != -1) {
                    action(j)
                    j = nextOf(j)
                }
            }
        }
    }

    fun headAt(cell: Int): Int = head[cell]
    fun nextOf(i: Int): Int = next[i]
}

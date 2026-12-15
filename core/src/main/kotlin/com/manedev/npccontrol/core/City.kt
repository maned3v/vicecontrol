package com.manedev.npccontrol.core

import kotlin.random.Random

/** Edificio a pianta rettangolare (coordinate sul piano X/Z, metri). */
data class Building(
    val minX: Float,
    val minZ: Float,
    val maxX: Float,
    val maxZ: Float,
    val height: Float,
    /** Indice nella palette pastello del renderer. */
    val colorIndex: Int,
)

/**
 * Layout statico della città. L'area giocabile è [-halfSize, halfSize] su entrambi gli assi;
 * la fascia x > beachStartX è spiaggia (calpestabile, senza edifici), oltre halfSize c'è l'oceano.
 */
class CityLayout(
    val halfSize: Float,
    val beachStartX: Float,
    val buildings: List<Building>,
    /** Coordinate (x o z) degli assi stradali, usati come punti di spawn e waypoint. */
    val roadLines: FloatArray,
) {
    fun isBlocked(x: Float, z: Float, margin: Float = 0f): Boolean {
        for (b in buildings) {
            if (x > b.minX - margin && x < b.maxX + margin && z > b.minZ - margin && z < b.maxZ + margin) return true
        }
        return false
    }

    fun isInside(x: Float, z: Float): Boolean =
        x >= -halfSize && x <= halfSize && z >= -halfSize && z <= halfSize

    companion object {
        const val PASTEL_COLORS = 6

        /**
         * Distretto di prova: griglia di isolati con strade, spiaggia sul lato est.
         * Deterministico per un dato seed.
         */
        fun spikeDistrict(seed: Long = 7L): CityLayout {
            val rnd = Random(seed)
            val half = 60f
            val beachStart = 44f
            val block = 14f
            val centers = floatArrayOf(-50f, -30f, -10f, 10f, 30f)
            val buildings = ArrayList<Building>()
            for (cx in centers) {
                for (cz in centers) {
                    val minX = cx - block / 2
                    val minZ = cz - block / 2
                    val split = rnd.nextInt(3)
                    when (split) {
                        0 -> buildings += building(rnd, minX, minZ, minX + block, minZ + block)
                        1 -> {
                            val mid = minX + block / 2
                            buildings += building(rnd, minX, minZ, mid - 0.5f, minZ + block)
                            buildings += building(rnd, mid + 0.5f, minZ, minX + block, minZ + block)
                        }
                        else -> {
                            val mid = minZ + block / 2
                            buildings += building(rnd, minX, minZ, minX + block, mid - 0.5f)
                            buildings += building(rnd, minX, mid + 0.5f, minX + block, minZ + block)
                        }
                    }
                }
            }
            val roads = floatArrayOf(-40f, -20f, 0f, 20f, 40f)
            return CityLayout(half, beachStart, buildings, roads)
        }

        private fun building(rnd: Random, minX: Float, minZ: Float, maxX: Float, maxZ: Float): Building {
            val inset = 0.6f
            return Building(
                minX + inset, minZ + inset, maxX - inset, maxZ - inset,
                height = 4f + rnd.nextFloat() * 12f,
                colorIndex = rnd.nextInt(PASTEL_COLORS),
            )
        }
    }
}

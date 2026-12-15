package com.manedev.turfcontrol.core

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

/** Rettangolo di collisione sul piano X/Z. */
data class Obstacle(val minX: Float, val minZ: Float, val maxX: Float, val maxZ: Float)

enum class PropType { CAR, PALM, LOUNGER }

/**
 * Oggetto di scena statico (anche ostacolo).
 *
 * @property yaw rotazione attorno all'asse verticale, in radianti: per le auto 0 = muso lungo +Z,
 *   per le sdraio 0 = rivolta verso +X (l'oceano), per le palme è la direzione dell'inclinazione.
 * @property variant scelta del colore/forma nel renderer.
 * @property size altezza per le palme, non usata dagli altri tipi.
 */
data class Prop(
    val type: PropType,
    val x: Float,
    val z: Float,
    val yaw: Float,
    val variant: Int,
    val size: Float,
    val bounds: Obstacle,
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
    val props: List<Prop> = emptyList(),
) {
    /** Tutto ciò che blocca il movimento: edifici e oggetti di scena. */
    val obstacles: List<Obstacle> =
        buildings.map { Obstacle(it.minX, it.minZ, it.maxX, it.maxZ) } + props.map { it.bounds }

    fun isBlocked(x: Float, z: Float, margin: Float = 0f): Boolean {
        for (b in obstacles) {
            if (x > b.minX - margin && x < b.maxX + margin && z > b.minZ - margin && z < b.maxZ + margin) return true
        }
        return false
    }

    /**
     * Posizioni degli ombrelloni: uno per coppia di sdraio (generate consecutive), dietro le
     * sdraio verso l'entroterra.
     */
    fun umbrellaSpots(): List<Pair<Float, Float>> {
        val loungers = props.filter { it.type == PropType.LOUNGER }
        return (0 until loungers.size - 1 step 2).map { k ->
            val a = loungers[k]
            val b = loungers[k + 1]
            ((a.x + b.x) / 2f - UMBRELLA_OFFSET) to (a.z + b.z) / 2f
        }
    }

    fun isInside(x: Float, z: Float): Boolean =
        x >= -halfSize && x <= halfSize && z >= -halfSize && z <= halfSize

    /** Incroci stradali come coppie (x, z) appiattite: [x0, z0, x1, z1, ...]. */
    val intersections: FloatArray = FloatArray(roadLines.size * roadLines.size * 2).also { out ->
        var k = 0
        for (x in roadLines) for (z in roadLines) { out[k++] = x; out[k++] = z }
    }

    val intersectionCount: Int get() = intersections.size / 2

    /** true se il segmento (x0,z0)-(x1,z1) non attraversa ostacoli (allargati di [margin]). */
    fun hasLineOfSight(x0: Float, z0: Float, x1: Float, z1: Float, margin: Float = 0f): Boolean {
        for (b in obstacles) {
            if (segmentHitsBox(x0, z0, x1, z1, b.minX - margin, b.minZ - margin, b.maxX + margin, b.maxZ + margin)) return false
        }
        return true
    }

    private fun segmentHitsBox(
        x0: Float, z0: Float, x1: Float, z1: Float,
        minX: Float, minZ: Float, maxX: Float, maxZ: Float,
    ): Boolean {
        var tMin = 0f
        var tMax = 1f
        val dx = x1 - x0
        val dz = z1 - z0
        if (kotlin.math.abs(dx) < 1e-6f) {
            if (x0 < minX || x0 > maxX) return false
        } else {
            val t1 = (minX - x0) / dx
            val t2 = (maxX - x0) / dx
            tMin = maxOf(tMin, minOf(t1, t2))
            tMax = minOf(tMax, maxOf(t1, t2))
            if (tMin > tMax) return false
        }
        if (kotlin.math.abs(dz) < 1e-6f) {
            if (z0 < minZ || z0 > maxZ) return false
        } else {
            val t1 = (minZ - z0) / dz
            val t2 = (maxZ - z0) / dz
            tMin = maxOf(tMin, minOf(t1, t2))
            tMax = minOf(tMax, maxOf(t1, t2))
            if (tMin > tMax) return false
        }
        return true
    }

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
            // Generatore separato: aggiungere oggetti non cambia la disposizione degli edifici.
            val props = generateProps(Random(seed + 1), half, beachStart, roads)
            return CityLayout(half, beachStart, buildings, roads, props)
        }

        const val UMBRELLA_OFFSET = 1.25f
        const val CAR_WIDTH = 1.8f
        const val CAR_LENGTH = 4.0f
        const val CAR_VARIANTS = 6
        const val LOUNGER_VARIANTS = 3
        private const val HALF_PI = (Math.PI / 2).toFloat()

        private fun generateProps(rnd: Random, half: Float, beachStart: Float, roads: FloatArray): List<Prop> {
            val props = ArrayList<Prop>()

            // Auto parcheggiate a bordo strada, lontano dagli incroci. Il centro della
            // carreggiata resta libero (le auto occupano da 0.8 a 2.6 m dall'asse).
            fun farFromIntersections(v: Float) = roads.all { kotlin.math.abs(v - it) > 5.5f }
            val sideOffset = 1.7f
            for (c in roads) {
                var t = -56f
                while (t < 56f) {
                    for (side in floatArrayOf(-sideOffset, sideOffset)) {
                        // strada verticale x = c (auto lungo Z)
                        if (farFromIntersections(t) && rnd.nextFloat() < 0.22f) {
                            props += car(rnd, c + side, t, yaw = if (side > 0) 0f else Math.PI.toFloat(), alongZ = true)
                        }
                        // strada orizzontale z = c (auto lungo X), solo in città
                        if (t < beachStart - 4f && farFromIntersections(t) && rnd.nextFloat() < 0.22f) {
                            props += car(rnd, t, c + side, yaw = if (side > 0) HALF_PI else -HALF_PI, alongZ = false)
                        }
                    }
                    t += 5.5f
                }
            }

            // Palme: viale sul lungomare e altre sparse sulla spiaggia.
            fun palm(x: Float, z: Float) {
                val r = 0.3f
                props += Prop(
                    PropType.PALM, x, z,
                    yaw = rnd.nextFloat() * 2f * Math.PI.toFloat(),
                    variant = rnd.nextInt(2),
                    size = 4.5f + rnd.nextFloat() * 2f,
                    bounds = Obstacle(x - r, z - r, x + r, z + r),
                )
            }
            var z = -54f
            while (z <= 54f) { palm(beachStart + 1.2f, z + rnd.nextFloat() - 0.5f); z += 9f }
            var placed = 0
            var attempts = 0
            while (placed < 10 && attempts < 200) {
                attempts++
                val x = beachStart + 3f + rnd.nextFloat() * (half - beachStart - 5f)
                val pz = -55f + rnd.nextFloat() * 110f
                if (props.none { it.type == PropType.PALM && kotlin.math.hypot(it.x - x, it.z - pz) < 5f }) {
                    palm(x, pz); placed++
                }
            }

            // Sdraio a coppie rivolte verso l'oceano (+X).
            var pairs = 0
            attempts = 0
            while (pairs < 8 && attempts < 300) {
                attempts++
                val x = beachStart + 6f + rnd.nextFloat() * (half - beachStart - 9f)
                val pz = -52f + rnd.nextFloat() * 104f
                val free = props.none { kotlin.math.hypot(it.x - x, it.z - pz) < 3.2f }
                if (!free) continue
                val variant = rnd.nextInt(LOUNGER_VARIANTS)
                for (dz in floatArrayOf(-0.55f, 0.55f)) {
                    val lz = pz + dz
                    props += Prop(
                        PropType.LOUNGER, x, lz, yaw = 0f, variant = variant, size = 0f,
                        bounds = Obstacle(x - 0.95f, lz - 0.33f, x + 0.95f, lz + 0.33f),
                    )
                }
                pairs++
            }
            return props
        }

        private fun car(rnd: Random, x: Float, z: Float, yaw: Float, alongZ: Boolean): Prop {
            val hx = (if (alongZ) CAR_WIDTH else CAR_LENGTH) / 2f
            val hz = (if (alongZ) CAR_LENGTH else CAR_WIDTH) / 2f
            return Prop(
                PropType.CAR, x, z, yaw, variant = rnd.nextInt(CAR_VARIANTS), size = 0f,
                bounds = Obstacle(x - hx, z - hz, x + hx, z + hz),
            )
        }

        private fun building(rnd: Random, minX: Float, minZ: Float, maxX: Float, maxZ: Float): Building {
            val inset = 0.6f
            return Building(
                minX + inset, minZ + inset, maxX - inset, maxZ - inset,
                height = 3f + rnd.nextFloat() * 5f,
                colorIndex = rnd.nextInt(PASTEL_COLORS),
            )
        }
    }
}

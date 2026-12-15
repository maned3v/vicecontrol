package com.manedev.turfcontrol.core

import kotlin.math.hypot
import kotlin.random.Random

enum class LootSource { CAR, UMBRELLA, DROP }

/**
 * Un bottino in denaro a terra (auto, ombrellone o denaro lasciato da una gang arrestata).
 * Lo prende il primo membro di una gang che entra nell'area di raccolta.
 *
 * @property x posizione del segnalino.
 * @property approachX punto raggiungibile da cui raccoglierlo (le auto sono ostacoli).
 */
class Loot(
    val source: LootSource,
    val x: Float,
    val z: Float,
    val approachX: Float,
    val approachZ: Float,
    val amount: Int,
    /** Area di raccolta: rettangolo [minX, maxX] × [minZ, maxZ]. */
    val minX: Float,
    val minZ: Float,
    val maxX: Float,
    val maxZ: Float,
) {
    var takenBy: Int = -1
        internal set

    val isAvailable: Boolean get() = takenBy < 0

    fun contains(px: Float, pz: Float) = px in minX..maxX && pz in minZ..maxZ

    companion object {
        const val TOTAL = 1_000_000
        /** Denaro con cui si vince subito la partita (circa 2/3 del totale). */
        const val WIN_AMOUNT = 667_000
        const val CAR_SHARE = 0.4f
        const val UMBRELLA_SHARE = 0.2f
        const val LOOT_CARS = 6
        const val LOOT_UMBRELLAS = 3
        const val LOOT_GANGS = 3
        private const val ROUNDING = 1_000

        /** Bottino lasciato a terra in un punto qualsiasi. */
        fun drop(x: Float, z: Float, amount: Int): Loot {
            val r = 1.2f
            return Loot(LootSource.DROP, x, z, x, z, amount, x - r, z - r, x + r, z + r)
        }

        /**
         * Distribuisce [TOTAL] tra auto, ombrelloni e gang (scelti a caso) con importi variabili,
         * arrotondati a multipli di 1.000; la somma è sempre esattamente [TOTAL].
         * Restituisce i bottini a terra e il denaro iniziale di ciascuna gang.
         */
        fun distribute(city: CityLayout, players: Int, rnd: Random): Pair<List<Loot>, IntArray> {
            val cars = city.props.filter { it.type == PropType.CAR }.shuffled(rnd).take(LOOT_CARS)
            val umbrellas = city.umbrellaSpots().shuffled(rnd).take(LOOT_UMBRELLAS)
            val gangs = (0 until players).shuffled(rnd).take(minOf(LOOT_GANGS, players))

            val carTotal = if (cars.isEmpty()) 0 else round(TOTAL * CAR_SHARE)
            val umbrellaTotal = if (umbrellas.isEmpty()) 0 else round(TOTAL * UMBRELLA_SHARE)
            val gangTotal = TOTAL - carTotal - umbrellaTotal

            val carAmounts = split(carTotal, cars.size, rnd)
            val umbrellaAmounts = split(umbrellaTotal, umbrellas.size, rnd)
            val gangAmounts = split(gangTotal, gangs.size, rnd)

            val loot = ArrayList<Loot>()
            cars.forEachIndexed { k, car -> loot += carLoot(city, car, carAmounts[k]) }
            umbrellas.forEachIndexed { k, (ux, uz) ->
                val r = 1.6f
                loot += Loot(LootSource.UMBRELLA, ux, uz, ux, uz, umbrellaAmounts[k], ux - r, uz - r, ux + r, uz + r)
            }
            val cash = IntArray(players)
            gangs.forEachIndexed { k, p -> cash[p] = gangAmounts[k] }
            return loot to cash
        }

        private fun carLoot(city: CityLayout, car: Prop, amount: Int): Loot {
            val b = car.bounds
            val margin = 0.9f
            // Punto di avvicinamento: sull'asse della strada accanto all'auto.
            val alongZ = (b.maxZ - b.minZ) > (b.maxX - b.minX)
            val (ax, az) = if (alongZ) {
                city.roadLines.minBy { kotlin.math.abs(it - car.x) } to car.z
            } else {
                car.x to city.roadLines.minBy { kotlin.math.abs(it - car.z) }
            }
            return Loot(
                LootSource.CAR, car.x, car.z, ax, az, amount,
                b.minX - margin, b.minZ - margin, b.maxX + margin, b.maxZ + margin,
            )
        }

        private fun round(v: Float): Int = (v / ROUNDING).toInt() * ROUNDING

        /** Divide [total] in [n] parti variabili (pesi 0.5..1.5), multipli di 1.000, somma esatta. */
        internal fun split(total: Int, n: Int, rnd: Random): IntArray {
            if (n == 0) return IntArray(0)
            val weights = FloatArray(n) { 0.5f + rnd.nextFloat() }
            val sum = weights.sum()
            val parts = IntArray(n) { round(total * weights[it] / sum) }
            parts[n - 1] += total - parts.sum()
            return parts
        }

        fun distance(l: Loot, x: Float, z: Float) = hypot(l.approachX - x, l.approachZ - z)
    }
}

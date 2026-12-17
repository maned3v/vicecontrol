package com.manedev.turfcontrol.core

import kotlin.math.abs

/**
 * Adattamento automatico di un livello di difficoltà all'andamento del giocatore.
 *
 * Si guarda alle ultime [WINDOW] partite finite a quel livello: con almeno [THRESHOLD] vittorie
 * i bot diventano più forti di uno scatto ([STEP_PERCENT]), con almeno [THRESHOLD] sconfitte
 * più deboli, fino a ±[MAX_STEPS] scatti. Dopo ogni verdetto la finestra riparte da zero: è
 * l'inerzia che evita di reagire a ogni singola partita.
 *
 * @property steps scatti applicati: positivi = bot più forti, negativi = più deboli.
 * @property recent esiti delle ultime partite (true = vinta), dalla più vecchia.
 */
data class DifficultyAdaptation(
    val steps: Int = 0,
    val recent: List<Boolean> = emptyList(),
) {
    init {
        require(steps in -MAX_STEPS..MAX_STEPS) { "scatti fuori limite: $steps" }
        require(recent.size < WINDOW) { "finestra troppo lunga: ${recent.size}" }
    }

    /** Variazione in percentuale della forza dei bot, ad esempio +10 o -5. */
    val percent: Int get() = steps * STEP_PERCENT

    /** Fattore che moltiplica velocità e capacità di assorbire dei bot. */
    val factor: Float get() = 1f + percent / 100f

    /** Registra l'esito di una partita finita e restituisce lo stato aggiornato. */
    fun record(won: Boolean): DifficultyAdaptation {
        val window = recent + won
        val wins = window.count { it }
        val losses = window.size - wins
        return when {
            wins >= THRESHOLD -> DifficultyAdaptation((steps + 1).coerceAtMost(MAX_STEPS))
            losses >= THRESHOLD -> DifficultyAdaptation((steps - 1).coerceAtLeast(-MAX_STEPS))
            // finestra piena senza verdetto (2 a 2): si scarta la partita più vecchia
            window.size >= WINDOW -> DifficultyAdaptation(steps, window.drop(1))
            else -> DifficultyAdaptation(steps, window)
        }
    }

    /** Formato di salvataggio: `scatti;esiti`, con gli esiti come `1` (vinta) e `0` (persa). */
    fun encode(): String = "$steps;" + recent.joinToString("") { if (it) "1" else "0" }

    companion object {
        const val WINDOW = 4
        const val THRESHOLD = 3
        const val STEP_PERCENT = 5
        const val MAX_STEPS = 3
        private const val TAG = "DifficultyAdapter"

        /** Legge lo stato salvato; un valore non valido riparte da zero (e viene segnalato nel log). */
        fun decode(text: String?): DifficultyAdaptation {
            if (text.isNullOrBlank()) return DifficultyAdaptation()
            return runCatching {
                val parts = text.split(';')
                require(parts.size == 2) { "campi attesi 2, trovati ${parts.size}" }
                val recent = parts[1].map {
                    when (it) {
                        '1' -> true
                        '0' -> false
                        else -> throw IllegalArgumentException("esito non valido: $it")
                    }
                }
                DifficultyAdaptation(parts[0].toInt(), recent)
            }.getOrElse {
                Logger.w(TAG, "Adattamento della difficoltà non valido, azzerato", it)
                DifficultyAdaptation()
            }
        }

        /** Etichetta breve della variazione: "+10%", "-5%", oppure vuota se nulla. */
        fun label(percent: Int): String = when {
            percent > 0 -> "+$percent%"
            percent < 0 -> "-${abs(percent)}%"
            else -> ""
        }
    }
}

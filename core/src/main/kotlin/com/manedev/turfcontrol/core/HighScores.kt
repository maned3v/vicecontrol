package com.manedev.turfcontrol.core

/**
 * Un punteggio personale.
 *
 * @property score folla più grande raggiunta dal giocatore nella partita.
 * @property won true se il giocatore era tra i vincitori.
 * @property timestampMillis momento di fine partita (epoch, UTC).
 * @property adaptPercent adattamento automatico della difficoltà durante la partita (es. +10).
 */
data class HighScore(
    val score: Int,
    val difficulty: Difficulty,
    val won: Boolean,
    val timestampMillis: Long,
    val adaptPercent: Int = 0,
)

/**
 * Classifica personale: tiene i [capacity] punteggi migliori, dal più alto al più basso.
 * A parità di punteggio resta davanti quello ottenuto prima.
 *
 * Formato di salvataggio: una riga per punteggio, `score;DIFFICULTY;won;timestamp;adapt`
 * (le righe salvate prima dell'adattamento hanno 4 campi e valgono come adattamento 0).
 * Le righe non valide vengono scartate (e segnalate nel log) invece di far fallire la lettura.
 */
class HighScoreTable(private val capacity: Int = 10) {
    private val items = ArrayList<HighScore>()

    val entries: List<HighScore> get() = items.toList()

    /** Inserisce il punteggio; restituisce la posizione (0-based) o -1 se non entra in classifica. */
    fun add(entry: HighScore): Int {
        var index = items.indexOfFirst { it.score < entry.score }
        if (index == -1) index = items.size
        if (index >= capacity) return -1
        items.add(index, entry)
        while (items.size > capacity) items.removeAt(items.size - 1)
        return index
    }

    fun encode(): String = items.joinToString("\n") {
        "${it.score};${it.difficulty.name};${it.won};${it.timestampMillis};${it.adaptPercent}"
    }

    companion object {
        private const val TAG = "HighScores"

        fun decode(text: String, capacity: Int = 10): HighScoreTable {
            val table = HighScoreTable(capacity)
            text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                val parsed = runCatching {
                    val parts = line.split(';')
                    require(parts.size == 4 || parts.size == 5) { "campi attesi 4 o 5, trovati ${parts.size}" }
                    HighScore(
                        score = parts[0].toInt(),
                        difficulty = Difficulty.valueOf(parts[1]),
                        won = parts[2].toBooleanStrict(),
                        timestampMillis = parts[3].toLong(),
                        adaptPercent = parts.getOrNull(4)?.toInt() ?: 0,
                    )
                }
                parsed.onSuccess { table.add(it) }
                    .onFailure { Logger.w(TAG, "Riga della classifica ignorata", it) }
            }
            return table
        }
    }
}

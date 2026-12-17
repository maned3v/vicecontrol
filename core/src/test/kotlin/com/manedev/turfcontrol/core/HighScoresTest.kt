package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HighScoresTest {

    private fun hs(score: Int, t: Long = score.toLong(), d: Difficulty = Difficulty.NORMAL, won: Boolean = false) =
        HighScore(score, d, won, t)

    @Test
    fun `tiene solo i 10 migliori in ordine decrescente`() {
        val table = HighScoreTable()
        listOf(50, 10, 300, 70, 20, 90, 5, 40, 60, 80, 30, 100).forEach { table.add(hs(it)) }
        assertEquals(listOf(300, 100, 90, 80, 70, 60, 50, 40, 30, 20), table.entries.map { it.score })
    }

    @Test
    fun `restituisce la posizione o -1 se non entra`() {
        val table = HighScoreTable(capacity = 3)
        assertEquals(0, table.add(hs(10)))
        assertEquals(0, table.add(hs(20)))
        assertEquals(2, table.add(hs(5)))
        assertEquals(-1, table.add(hs(1)))
        assertEquals(1, table.add(hs(15)))
        assertEquals(listOf(20, 15, 10), table.entries.map { it.score })
    }

    @Test
    fun `a pari punteggio resta davanti il più vecchio`() {
        val table = HighScoreTable()
        table.add(hs(50, t = 1))
        table.add(hs(50, t = 2))
        assertEquals(listOf(1L, 2L), table.entries.map { it.timestampMillis })
    }

    @Test
    fun `codifica e decodifica conservano i dati`() {
        val table = HighScoreTable()
        table.add(HighScore(420, Difficulty.HARD, true, 1_765_000_000_000))
        table.add(HighScore(12, Difficulty.EASY, false, 1_765_000_100_000))
        val copy = HighScoreTable.decode(table.encode())
        assertEquals(table.entries, copy.entries)
    }

    @Test
    fun `le righe danneggiate vengono ignorate`() {
        val text = "100;NORMAL;true;1\nspazzatura\n50;IMPOSSIBLE;false;2\n70;EASY;false;3\n"
        val table = HighScoreTable.decode(text)
        assertEquals(listOf(100, 70), table.entries.map { it.score })
    }
}

class HighScoresAdaptTest {
    @Test
    fun `conserva l'adattamento e legge le righe vecchie a 4 campi`() {
        val t = HighScoreTable()
        t.add(HighScore(120, Difficulty.HARD, true, 42L, adaptPercent = 10))
        val back = HighScoreTable.decode(t.encode() + "\n80;EASY;false;7")
        assertEquals(listOf(10, 0), back.entries.map { it.adaptPercent })
    }
}

package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DifficultyAdapterTest {

    private fun play(vararg outcomes: Boolean, from: DifficultyAdaptation = DifficultyAdaptation()) =
        outcomes.fold(from) { a, won -> a.record(won) }

    @Test
    fun `tre vittorie consecutive rendono i bot piu forti di uno scatto`() {
        val a = play(true, true, true)
        assertEquals(5, a.percent)
        assertTrue(a.recent.isEmpty(), "dopo il verdetto la finestra riparte")
    }

    @Test
    fun `tre sconfitte su quattro rendono i bot piu deboli`() {
        val a = play(false, true, false, false)
        assertEquals(-5, a.percent)
    }

    @Test
    fun `due partite non bastano e il due a due non cambia nulla`() {
        assertEquals(0, play(true, true).percent)
        val tie = play(true, false, true, false)
        assertEquals(0, tie.percent)
        assertEquals(3, tie.recent.size, "si scarta la partita più vecchia")
    }

    @Test
    fun `inerzia - dopo uno scatto servono altre tre vittorie`() {
        val a = play(true, true, true, true, true)
        assertEquals(5, a.percent)
        assertEquals(10, play(true, from = a).percent)
    }

    @Test
    fun `non supera il limite di piu o meno quindici per cento`() {
        val up = play(*BooleanArray(30) { true })
        assertEquals(15, up.percent)
        val down = play(*BooleanArray(30) { false })
        assertEquals(-15, down.percent)
        assertEquals(0.85f, down.factor, 1e-6f)
    }

    @Test
    fun `salvataggio e lettura conservano lo stato`() {
        val a = play(true, true, true, false, true)
        assertEquals(a, DifficultyAdaptation.decode(a.encode()))
        assertEquals(DifficultyAdaptation(), DifficultyAdaptation.decode(null))
    }

    @Test
    fun `un valore salvato non valido riparte da zero`() {
        assertEquals(DifficultyAdaptation(), DifficultyAdaptation.decode("9;11"))
        assertEquals(DifficultyAdaptation(), DifficultyAdaptation.decode("x"))
        assertEquals(DifficultyAdaptation(), DifficultyAdaptation.decode("1;12"))
    }

    @Test
    fun `il profilo adattato cambia velocita e assorbimento ma rispetta il limite di velocita`() {
        val easy = BotProfile.EASY.adapted(0.85f)
        assertEquals(BotProfile.EASY.speedBoost * 0.85f, easy.speedBoost, 1e-6f)
        assertEquals(BotProfile.EASY.eatBoost * 0.85f, easy.eatBoost, 1e-6f)
        val hard = BotProfile.HARD.adapted(1.15f)
        assertEquals(BotProfile.MAX_SPEED_BOOST, hard.speedBoost, 1e-6f)
        assertEquals(BotProfile.HARD.eatBoost * 1.15f, hard.eatBoost, 1e-6f)
        assertEquals(BotProfile.NORMAL, BotProfile.NORMAL.adapted(1f))
    }

    @Test
    fun `etichetta della variazione`() {
        assertEquals("+10%", DifficultyAdaptation.label(10))
        assertEquals("-5%", DifficultyAdaptation.label(-5))
        assertEquals("", DifficultyAdaptation.label(0))
    }
}

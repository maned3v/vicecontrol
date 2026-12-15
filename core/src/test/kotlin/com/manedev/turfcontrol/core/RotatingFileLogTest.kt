package com.manedev.turfcontrol.core

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class RotatingFileLogTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun `scrive messaggio e stack trace completo`() {
        val log = RotatingFileLog(dir)
        val error = IllegalStateException("boom", RuntimeException("causa"))
        log.write(LogLevel.ERROR, "Test", "qualcosa è andato storto", error)
        val text = log.currentFile.readText()
        assertTrue(text.contains("ERROR"))
        assertTrue(text.contains("Test: qualcosa è andato storto"))
        assertTrue(text.contains("java.lang.IllegalStateException: boom"))
        assertTrue(text.contains("Caused by: java.lang.RuntimeException: causa"))
        assertTrue(text.contains("RotatingFileLogTest"), "lo stack trace deve includere i frame")
    }

    @Test
    fun `ruota i file e mantiene al massimo keep archivi`() {
        val log = RotatingFileLog(dir, maxBytes = 200, keep = 2)
        repeat(50) { log.write(LogLevel.INFO, "T", "riga numero $it con un po' di testo", null) }
        assertTrue(File(dir, "app.log").exists())
        assertTrue(File(dir, "app.1.log").exists())
        assertTrue(File(dir, "app.2.log").exists())
        assertFalse(File(dir, "app.3.log").exists())
    }
}

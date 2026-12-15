package com.manedev.turfcontrol.core

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scrive righe di log in [dir]/app.log ruotando i file quando superano [maxBytes]:
 * app.log -> app.1.log -> ... -> app.[keep].log (il più vecchio viene eliminato).
 *
 * Non registrare mai segreti, token o contenuti personali: qui finiscono solo
 * messaggi tecnici e stack trace.
 */
class RotatingFileLog(
    private val dir: File,
    private val maxBytes: Long = 1_000_000L,
    private val keep: Int = 3,
) {
    private val current = File(dir, "app.log")
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)

    init {
        dir.mkdirs()
    }

    val currentFile: File get() = current

    @Synchronized
    fun write(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        try {
            rotateIfNeeded()
            val sb = StringBuilder()
                .append(timeFormat.format(Date()))
                .append(' ').append(level.name)
                .append(" [").append(Thread.currentThread().name).append("] ")
                .append(tag).append(": ").append(message).append('\n')
            if (throwable != null) sb.append(throwable.stackTraceToString()).append('\n')
            current.appendText(sb.toString())
        } catch (e: Exception) {
            // Il logging non deve mai far cadere l'app.
            System.err.println("RotatingFileLog: scrittura fallita: $e")
        }
    }

    private fun rotateIfNeeded() {
        if (!current.exists() || current.length() < maxBytes) return
        File(dir, "app.$keep.log").delete()
        for (i in keep - 1 downTo 1) {
            val f = File(dir, "app.$i.log")
            if (f.exists()) f.renameTo(File(dir, "app.${i + 1}.log"))
        }
        current.renameTo(File(dir, "app.1.log"))
    }
}

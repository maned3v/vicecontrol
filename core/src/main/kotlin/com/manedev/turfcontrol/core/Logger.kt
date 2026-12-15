package com.manedev.turfcontrol.core

/**
 * Logging indipendente dalla piattaforma. Il modulo app installa un [LogSink] che scrive
 * su file e su Logcat; nei test JVM il default stampa su stderr.
 */
enum class LogLevel { DEBUG, INFO, WARN, ERROR, FATAL }

fun interface LogSink {
    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?)
}

object Logger {
    @Volatile
    var sink: LogSink = LogSink { level, tag, message, throwable ->
        System.err.println("$level/$tag: $message")
        throwable?.printStackTrace()
    }

    fun d(tag: String, message: String) = sink.log(LogLevel.DEBUG, tag, message, null)
    fun i(tag: String, message: String) = sink.log(LogLevel.INFO, tag, message, null)
    fun w(tag: String, message: String, t: Throwable? = null) = sink.log(LogLevel.WARN, tag, message, t)
    fun e(tag: String, message: String, t: Throwable? = null) = sink.log(LogLevel.ERROR, tag, message, t)
}

package com.manedev.turfcontrol

import android.app.Application
import android.os.Build
import android.util.Log
import com.manedev.turfcontrol.core.LogLevel
import com.manedev.turfcontrol.core.LogSink
import com.manedev.turfcontrol.core.Logger
import com.manedev.turfcontrol.core.RotatingFileLog
import java.io.File

/**
 * Installa il logging su file (filesDir/logs/app.log, con rotazione) e il gestore delle
 * eccezioni non catturate, così un crash su un dispositivo è diagnosticabile dal solo log.
 */
class TurfControlApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val fileLog = RotatingFileLog(File(filesDir, "logs"))
        Logger.sink = LogSink { level, tag, message, throwable ->
            val priority = when (level) {
                LogLevel.DEBUG -> Log.DEBUG
                LogLevel.INFO -> Log.INFO
                LogLevel.WARN -> Log.WARN
                LogLevel.ERROR -> Log.ERROR
                LogLevel.FATAL -> Log.ASSERT
            }
            val full = if (throwable != null) "$message\n${throwable.stackTraceToString()}" else message
            Log.println(priority, tag, full)
            if (level != LogLevel.DEBUG) fileLog.write(level, tag, message, throwable)
        }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            Logger.sink.log(LogLevel.FATAL, "Crash", "Eccezione non gestita nel thread ${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }

        val version = packageManager.getPackageInfo(packageName, 0).versionName
        Logger.i(
            "App",
            "Avvio $version — Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), " +
                "${Build.MANUFACTURER} ${Build.MODEL}, ABI ${Build.SUPPORTED_ABIS.firstOrNull()}",
        )
    }
}

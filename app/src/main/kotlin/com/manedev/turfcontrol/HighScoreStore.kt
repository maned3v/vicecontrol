package com.manedev.turfcontrol

import android.content.Context
import com.manedev.turfcontrol.core.HighScore
import com.manedev.turfcontrol.core.HighScoreTable
import com.manedev.turfcontrol.core.Logger
import java.io.File

/** Classifica personale salvata in filesDir/highscores.txt (solo su questo dispositivo). */
class HighScoreStore(context: Context) {
    private val file = File(context.filesDir, "highscores.txt")

    fun load(): HighScoreTable = try {
        if (file.exists()) HighScoreTable.decode(file.readText()) else HighScoreTable()
    } catch (e: Exception) {
        Logger.e(TAG, "Lettura della classifica non riuscita", e)
        HighScoreTable()
    }

    /** Aggiunge il punteggio e salva; restituisce la tabella aggiornata e la posizione (-1 se fuori). */
    fun add(entry: HighScore): Pair<HighScoreTable, Int> {
        val table = load()
        val position = table.add(entry)
        if (position >= 0) save(table)
        return table to position
    }

    private fun save(table: HighScoreTable) {
        try {
            // Scrittura atomica: un crash a metà non corrompe la classifica esistente.
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(table.encode())
            if (!tmp.renameTo(file)) {
                file.delete()
                check(tmp.renameTo(file)) { "rename di ${tmp.name} fallito" }
            }
        } catch (e: Exception) {
            Logger.e(TAG, "Salvataggio della classifica non riuscito", e)
        }
    }

    private companion object {
        const val TAG = "HighScoreStore"
    }
}

package com.ivantorbey.seuil

import android.content.Context
import java.time.LocalDate

/** Compteur du jour, remis à zéro au changement de date. Stockage local uniquement. */
class DayStats(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)

    val openings: Int
        get() = if (prefs.getString(DAY, null) == today()) prefs.getInt(OPENINGS, 0) else 0

    /** Dernière fois que la pause a été franchie. */
    var lastPassAt: Long
        get() = prefs.getLong(LAST_PASS, 0L)
        set(value) = prefs.edit().putLong(LAST_PASS, value).apply()

    fun addOpening(): Int {
        val count = openings + 1
        prefs.edit().putString(DAY, today()).putInt(OPENINGS, count).apply()
        return count
    }

    private fun today() = LocalDate.now().toString()

    private companion object {
        const val DAY = "jour"
        const val OPENINGS = "ouvertures"
        const val LAST_PASS = "derniere_entree"
    }
}

package com.ivantorbey.seuil

import android.content.Context
import java.time.LocalDate

/** Compteur du jour, remis à zéro au changement de date. Stockage local uniquement. */
class DayStats(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)

    val openings: Int get() = today(OPENINGS)
    val renunciations: Int get() = today(RENUNCIATIONS)

    /** Dernière fois que la pause a été franchie. */
    var lastPassAt: Long
        get() = prefs.getLong(LAST_PASS, 0L)
        set(value) = prefs.edit().putLong(LAST_PASS, value).apply()

    fun addOpening() = save(openings + 1, renunciations)

    /** La pause a été interrompue par un appel ou l'extinction de l'écran : elle sera reproposée et recomptée. */
    fun cancelOpening() = save((openings - 1).coerceAtLeast(0), renunciations)

    fun addRenunciation() = save(openings, renunciations + 1)

    private fun save(openings: Int, renunciations: Int) = prefs.edit()
        .putString(DAY, LocalDate.now().toString())
        .putInt(OPENINGS, openings)
        .putInt(RENUNCIATIONS, renunciations)
        .apply()

    private fun today(key: String) =
        if (prefs.getString(DAY, null) == LocalDate.now().toString()) prefs.getInt(key, 0) else 0

    private companion object {
        const val DAY = "jour"
        const val OPENINGS = "ouvertures"
        const val RENUNCIATIONS = "renoncements"
        const val LAST_PASS = "derniere_entree"
    }
}

package com.ivantorbey.seuil

import android.content.Context

/** Réglages de l'utilisateur, relus par le service à chaque pause : un changement s'applique tout de suite. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    var level: Int
        get() = prefs.getInt("niveau", 2).coerceIn(1, 3)
        set(value) = prefs.edit().putInt("niveau", value).apply()

    var returnDelayMinutes: Int
        get() = prefs.getInt("retour_min", 2)
        set(value) = prefs.edit().putInt("retour_min", value).apply()

    var afterCallSeconds: Int
        get() = prefs.getInt("apres_appel_s", 10)
        set(value) = prefs.edit().putInt("apres_appel_s", value).apply()

    val enabledTypes: Set<ExerciseType> get() = ExerciseType.entries.filter(::isEnabled).toSet()

    fun isEnabled(type: ExerciseType) = prefs.getBoolean("actif_${type.name}", type.enabledByDefault)

    fun setEnabled(type: ExerciseType, enabled: Boolean) =
        prefs.edit().putBoolean("actif_${type.name}", enabled).apply()

    fun seconds(type: ExerciseType): Int = prefs.getInt("duree_${type.name}", type.defaultSeconds)

    fun setSeconds(type: ExerciseType, seconds: Int) = prefs.edit().putInt("duree_${type.name}", seconds).apply()
}

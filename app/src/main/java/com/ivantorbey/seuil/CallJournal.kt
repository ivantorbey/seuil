package com.ivantorbey.seuil

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.TelecomManager
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Journal local de diagnostic. Uniquement des valeurs techniques : ni nom, ni numéro, ni texte. */
object Journal {
    private const val MAX_BYTES = 200_000L
    private val time = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss.SSS")

    private fun file(context: Context) = File(context.filesDir, "journal.txt")

    fun add(context: Context, line: String) {
        Log.i(TAG, line)
        val file = file(context)
        if (file.length() > MAX_BYTES) file.writeText(file.readLines().takeLast(500).joinToString("\n", postfix = "\n"))
        file.appendText("${LocalDateTime.now().format(time)}  $line\n")
    }

    fun lastLines(context: Context, count: Int): List<String> =
        file(context).takeIf { it.exists() }?.readLines().orEmpty().takeLast(count).reversed()

    fun clear(context: Context) {
        file(context).delete()
    }
}

fun canSeeCalls(context: Context) =
    context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

/**
 * Note les signaux d'appel (la règle est dans [PauseRule]) et transmet les changements de mode audio.
 */
class CallProbe(private val context: Context, private val onMode: (Int) -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val telecom = context.getSystemService(TelecomManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)

    private val modeListener = AudioManager.OnModeChangedListener { newMode ->
        record("mode changé")
        onMode(newMode)
    }
    private var lastUsages = ""
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val usages = describe(configs)
            if (usages != lastUsages) {
                lastUsages = usages
                record("son changé")
            }
        }
    }

    val mode: Int get() = audio.mode
    /** Appel en cours ou qui sonne, d'après Android. Faux si l'autorisation « Téléphone » n'est pas accordée. */
    val systemCall: Boolean
        @SuppressLint("MissingPermission")
        get() = canSeeCalls(context) && telecom.isInCall

    val locked: Boolean get() = !power.isInteractive || keyguard.isKeyguardLocked

    fun start() {
        audio.addOnModeChangedListener(context.mainExecutor, modeListener)
        audio.registerAudioPlaybackCallback(playbackCallback, Handler(Looper.getMainLooper()))
        record("service démarré")
    }

    fun stop() {
        audio.removeOnModeChangedListener(modeListener)
        audio.unregisterAudioPlaybackCallback(playbackCallback)
    }

    fun record(what: String) {
        val screen = when {
            !power.isInteractive -> "éteint"
            keyguard.isKeyguardLocked -> "verrouillé"
            else -> "déverrouillé"
        }
        Journal.add(
            context,
            "$what | mode=${modeName(audio.mode)} | sons=${describe(audio.activePlaybackConfigurations)} | appel système=${if (canSeeCalls(context)) systemCall else "?"} | écran=$screen",
        )
    }

    private fun describe(configs: List<AudioPlaybackConfiguration>): String =
        configs.map { usageName(it.audioAttributes.usage) }.distinct().sorted().joinToString("+").ifEmpty { "aucun" }

    private fun modeName(mode: Int) = when (mode) {
        AudioManager.MODE_NORMAL -> "NORMAL"
        AudioManager.MODE_RINGTONE -> "RINGTONE"
        AudioManager.MODE_IN_CALL -> "IN_CALL"
        AudioManager.MODE_IN_COMMUNICATION -> "IN_COMMUNICATION"
        AudioManager.MODE_CALL_SCREENING -> "CALL_SCREENING"
        AudioManager.MODE_CALL_REDIRECT -> "CALL_REDIRECT"
        AudioManager.MODE_COMMUNICATION_REDIRECT -> "COMMUNICATION_REDIRECT"
        else -> "$mode"
    }

    private fun usageName(usage: Int) = when (usage) {
        AudioAttributes.USAGE_MEDIA -> "média"
        AudioAttributes.USAGE_NOTIFICATION -> "notification"
        AudioAttributes.USAGE_NOTIFICATION_RINGTONE -> "sonnerie"
        AudioAttributes.USAGE_VOICE_COMMUNICATION -> "communication"
        AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING -> "signal d'appel"
        else -> "usage$usage"
    }
}

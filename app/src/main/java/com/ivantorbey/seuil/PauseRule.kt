package com.ivantorbey.seuil

import android.media.AudioManager

const val CALL_SCREEN_PREFIX = "com.whatsapp.calling.ui.VoipActivity"

enum class Decision { NOTHING, IGNORED_CALL, START_AFTER_CALL_TIMER, WAIT_FOR_UNLOCK, PAUSE }

/**
 * Décide quand afficher la pause. Sans dépendance au système, pour pouvoir rejouer un journal réel.
 *
 * Relevé sur un vrai appel, reçu écran verrouillé :
 * - sonnerie : mode NORMAL, seule VoipActivityV2 signale l'appel ;
 * - appel décroché : mode IN_COMMUNICATION ;
 * - raccroché : HomeActivity s'ouvre aussitôt.
 * Second appel, écran déverrouillé, décroché depuis la notification :
 * - sonnerie : aucun signal tant que WhatsApp n'est pas ouvert ;
 * - raccroché : retour au mode NORMAL, sans événement de fenêtre.
 * D'où la règle : appel = écran d'appel visible OU mode audio d'appel.
 */
class PauseRule(private var mode: Int) {
    private var callScreen = false
    private var inWhatsApp = false
    private var waitingAfterCall = false
    private var waitingForUnlock = false

    /** Vrai si l'appel en cours a mené dans WhatsApp : lire un vocal à l'oreille change aussi le mode audio. */
    private var enteredDuringCall = false

    /** Appel connu du système, sonnerie comprise. Toujours faux sans l'autorisation « Téléphone ». */
    private var systemCall = false

    val inCall get() = callScreen || systemCall || mode in CALL_MODES

    fun onWindow(className: String, currentMode: Int, locked: Boolean): Decision {
        val wasInCall = inCall
        mode = currentMode
        when {
            className.startsWith(CALL_SCREEN_PREFIX) -> {
                callScreen = true
                inWhatsApp = true
            }
            className.startsWith(WHATSAPP_PACKAGE) -> {
                callScreen = false
                inWhatsApp = true
            }
            className == GENERIC_WINDOW -> {
                // Émis en quittant WhatsApp, mais aussi juste avant une ouverture : l'activité suit alors.
                callScreen = false
                inWhatsApp = false
                waitingForUnlock = false
            }
            else -> return NOTHING // Boîte de dialogue interne.
        }
        if (inCall) {
            waitingAfterCall = false
            waitingForUnlock = false
            if (inWhatsApp) enteredDuringCall = true
            return if (inWhatsApp) Decision.IGNORED_CALL else NOTHING
        }
        if (wasInCall) return callEnded()
        if (!inWhatsApp || waitingAfterCall) return NOTHING
        return pauseOrWait(locked)
    }

    fun onMode(newMode: Int): Decision {
        val wasInCall = inCall
        val hungUp = mode in CALL_MODES && newMode !in CALL_MODES
        mode = newMode
        if (hungUp && callScreen) {
            // L'écran d'appel peut se fermer sans aucun événement (relevé écran déverrouillé).
            // Si WhatsApp reste affiché derrière, son activité émettra le sien.
            callScreen = false
            inWhatsApp = false
        }
        if (inCall) {
            waitingAfterCall = false
            waitingForUnlock = false
            return NOTHING
        }
        return if (wasInCall) callEnded() else NOTHING
    }

    fun onSystemCall(active: Boolean): Decision {
        if (active == systemCall) return NOTHING
        val wasInCall = inCall
        systemCall = active
        if (inCall) {
            waitingAfterCall = false
            waitingForUnlock = false
            return NOTHING
        }
        return if (wasInCall) callEnded() else NOTHING
    }

    /** Un appel a fait disparaître la pause : elle sera reproposée après, si WhatsApp est resté affiché. */
    fun onPauseInterruptedByCall() {
        enteredDuringCall = true
    }

    /** À appeler quand le délai après appel est écoulé. */
    fun onAfterCallTimer(locked: Boolean): Decision {
        if (!waitingAfterCall) return NOTHING
        waitingAfterCall = false
        return if (inWhatsApp) pauseOrWait(locked) else NOTHING
    }

    fun onUnlocked(): Decision {
        if (!waitingForUnlock || inCall || !inWhatsApp) return NOTHING
        return pauseOrWait(locked = false)
    }

    private fun callEnded(): Decision {
        if (!enteredDuringCall) return NOTHING
        enteredDuringCall = false
        waitingAfterCall = true
        return Decision.START_AFTER_CALL_TIMER
    }

    private fun pauseOrWait(locked: Boolean): Decision {
        waitingForUnlock = locked
        return if (locked) Decision.WAIT_FOR_UNLOCK else Decision.PAUSE
    }

    private companion object {
        val NOTHING = Decision.NOTHING
        const val GENERIC_WINDOW = "android.widget.FrameLayout"
        val CALL_MODES = setOf(
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
        )
    }
}

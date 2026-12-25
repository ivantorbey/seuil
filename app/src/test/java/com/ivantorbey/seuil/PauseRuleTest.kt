package com.ivantorbey.seuil

import android.media.AudioManager.MODE_IN_CALL
import android.media.AudioManager.MODE_IN_COMMUNICATION
import android.media.AudioManager.MODE_NORMAL
import org.junit.Assert.assertEquals
import org.junit.Test
import com.ivantorbey.seuil.Decision.*

class PauseRuleTest {
    private val frame = "android.widget.FrameLayout"
    private val home = "com.whatsapp.home.ui.HomeActivity"
    private val voip = "com.whatsapp.calling.ui.VoipActivityV2"
    private val rule = PauseRule(MODE_NORMAL)

    private fun window(name: String, mode: Int = MODE_NORMAL, locked: Boolean = false) = rule.onWindow(name, mode, locked)

    /** Séquence exacte relevée sur un vrai téléphone. */
    private fun replayLockedCall() {
        assertEquals(NOTHING, window(frame, locked = true))
        assertEquals(IGNORED_CALL, window(voip, locked = true))
        assertEquals(IGNORED_CALL, window(voip, locked = true))
        assertEquals(NOTHING, rule.onMode(MODE_IN_COMMUNICATION))
        assertEquals(START_AFTER_CALL_TIMER, window(frame, locked = true))
        assertEquals(NOTHING, window(home, locked = true))
        assertEquals(NOTHING, rule.onMode(MODE_NORMAL))
    }

    @Test fun `ouverture normale puis sortie`() {
        assertEquals(NOTHING, window(frame))
        assertEquals(PAUSE, window(home))
        assertEquals(NOTHING, window(frame))
    }

    @Test fun `appel verrouille, telephone deverrouille avant 10 s`() {
        replayLockedCall()
        assertEquals(NOTHING, rule.onUnlocked())
        assertEquals(PAUSE, rule.onAfterCallTimer(locked = false))
    }

    @Test fun `appel verrouille, pause reportee au deverrouillage`() {
        replayLockedCall()
        assertEquals(WAIT_FOR_UNLOCK, rule.onAfterCallTimer(locked = true))
        assertEquals(PAUSE, rule.onUnlocked())
        assertEquals(NOTHING, rule.onUnlocked())
    }

    @Test fun `sortie avant 10 s, aucune pause`() {
        replayLockedCall()
        window(frame, locked = true)
        assertEquals(NOTHING, rule.onAfterCallTimer(locked = false))
        assertEquals(NOTHING, rule.onUnlocked())
    }

    /** Séquence exacte relevée sur un vrai téléphone. */
    private fun replayUnlockedCall() {
        assertEquals(IGNORED_CALL, window(voip))
        assertEquals(IGNORED_CALL, window(voip))
        assertEquals(NOTHING, rule.onMode(MODE_IN_COMMUNICATION))
        assertEquals(START_AFTER_CALL_TIMER, rule.onMode(MODE_NORMAL))
    }

    @Test fun `appel deverrouille, puis ouverture plus tard`() {
        replayUnlockedCall()
        assertEquals(NOTHING, rule.onAfterCallTimer(locked = false))
        window(frame)
        assertEquals(PAUSE, window(home))
    }

    @Test fun `appel deverrouille, WhatsApp reste affiche`() {
        replayUnlockedCall()
        assertEquals(NOTHING, window(home))
        assertEquals(PAUSE, rule.onAfterCallTimer(locked = false))
    }

    @Test fun `appel refuse`() {
        window(voip)
        assertEquals(START_AFTER_CALL_TIMER, window(frame))
        assertEquals(NOTHING, rule.onAfterCallTimer(locked = false))
    }

    @Test fun `decroche depuis la notification, mode avant ecran`() {
        rule.onMode(MODE_IN_COMMUNICATION)
        assertEquals(IGNORED_CALL, window(voip, MODE_IN_COMMUNICATION))
        assertEquals(IGNORED_CALL, window(home, MODE_IN_COMMUNICATION))
        assertEquals(START_AFTER_CALL_TIMER, rule.onMode(MODE_NORMAL))
        assertEquals(PAUSE, rule.onAfterCallTimer(locked = false))
    }

    @Test fun `second appel pendant le delai annule la pause`() {
        replayLockedCall()
        window(voip)
        assertEquals(NOTHING, rule.onAfterCallTimer(locked = false))
    }

    @Test fun `vocal ecoute a l'oreille, aucune pause ajoutee`() {
        window(home)
        rule.onMode(MODE_IN_COMMUNICATION)
        assertEquals(NOTHING, rule.onMode(MODE_NORMAL))
    }

    @Test fun `sonnerie signalee par le systeme pendant la pause, appel refuse`() {
        assertEquals(PAUSE, window(home))
        assertEquals(NOTHING, rule.onSystemCall(true))
        assertEquals(true, rule.inCall)
        rule.onPauseInterruptedByCall()
        assertEquals(IGNORED_CALL, window(home))
        assertEquals(START_AFTER_CALL_TIMER, rule.onSystemCall(false))
        assertEquals(PAUSE, rule.onAfterCallTimer(locked = false))
    }

    @Test fun `ouverture pendant un appel classique`() {
        rule.onMode(MODE_IN_CALL)
        assertEquals(IGNORED_CALL, window(home, MODE_IN_CALL))
        assertEquals(START_AFTER_CALL_TIMER, rule.onMode(MODE_NORMAL))
    }
}

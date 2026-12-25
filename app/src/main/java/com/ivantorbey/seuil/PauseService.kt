package com.ivantorbey.seuil

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView

const val TAG = "Seuil"
const val WHATSAPP_PACKAGE = "com.whatsapp"

/**
 * Étape 3 : transmet les événements à [PauseRule] et affiche un bandeau là où viendra l'écran de pause.
 *
 * Pas de Toast : Android le supprime en arrière-plan si les notifications de l'app sont refusées.
 *
 * Le service ne reçoit que les événements de WhatsApp : c'est [WhatsAppUsage] qui distingue une vraie
 * ouverture d'un changement d'écran interne ou d'un retour rapide.
 */
class PauseService : AccessibilityService() {

    private lateinit var probe: CallProbe
    private lateinit var rule: PauseRule
    private lateinit var usage: WhatsAppUsage
    private lateinit var stats: DayStats
    private var connected = false
    private val afterCall = Runnable { apply(rule.onAfterCallTimer(probe.locked), "10 s après l'appel") }
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = apply(rule.onUnlocked(), "déverrouillage")
    }
    private val handler = Handler(Looper.getMainLooper())
    private val removeBanner = Runnable { hideBanner() }
    private var banner: TextView? = null
    private var lastBannerAt: Long? = null

    override fun onServiceConnected() {
        usage = WhatsAppUsage(this)
        stats = DayStats(this)
        probe = CallProbe(this) { mode -> apply(rule.onMode(mode), "") }
        rule = PauseRule(probe.mode)
        probe.start()
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), RECEIVER_NOT_EXPORTED)
        connected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!connected || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != WHATSAPP_PACKAGE) return
        val className = event.className?.toString() ?: return

        // Seul le nom de la classe est journalisé, jamais le texte de l'événement.
        probe.record("fenêtre $className")
        apply(rule.onWindow(className, probe.mode, probe.locked), OPENING)
    }

    private fun apply(decision: Decision, reason: String) {
        when (decision) {
            Decision.NOTHING -> Unit
            Decision.IGNORED_CALL -> Journal.add(this, "=> rien : appel")
            Decision.WAIT_FOR_UNLOCK -> Journal.add(this, "=> pause reportée au déverrouillage")
            Decision.START_AFTER_CALL_TIMER -> {
                // Un appel refusé peut n'être constaté qu'à l'ouverture suivante : le délai est alors déjà écoulé.
                val elapsed = if (reason == OPENING && usage.allowed) {
                    usage.lastCallScreenEnd()?.let { System.currentTimeMillis() - it } ?: 0L
                } else {
                    0L
                }
                val delay = (AFTER_CALL_DELAY_MS - elapsed).coerceIn(0L, AFTER_CALL_DELAY_MS)
                Journal.add(this, "=> appel terminé, délai de ${delay / 1000} s")
                handler.removeCallbacks(afterCall)
                handler.postDelayed(afterCall, delay)
            }
            Decision.PAUSE -> showPause(reason)
        }
    }

    private fun showPause(reason: String) {
        // Une même ouverture émet souvent plusieurs événements (écran de lancement, puis accueil).
        val now = SystemClock.elapsedRealtime()
        val last = lastBannerAt
        if (last != null && now - last < BANNER_DEBOUNCE_MS) return

        if (!usage.allowed) {
            // Sans cet accès, impossible de distinguer une ouverture : on ne compte rien.
            lastBannerAt = now
            Journal.add(this, "=> accès aux données d'utilisation manquant")
            showBanner("Seuil : autorise l'accès aux données d'utilisation")
            return
        }
        if (!usage.needsPause(stats.lastPassAt, RETURN_DELAY_MS)) {
            Journal.add(this, "=> rien : même visite")
            return
        }
        lastBannerAt = now
        val count = stats.addOpening()
        // L'étape 4 ne le fera qu'au bouton « Entrer ».
        stats.lastPassAt = System.currentTimeMillis()
        val minutes = usage.todayMs() / 60_000
        Journal.add(this, "=> PAUSE ($reason) : ouverture $count, $minutes min, calcul ${SystemClock.elapsedRealtime() - now} ms")
        showBanner("Ouvert $count fois aujourd'hui · $minutes min passées")
    }

    private fun showBanner(message: String) {
        hideBanner()
        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()

        val view = TextView(this).apply {
            text = message
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(px(20), px(12), px(20), px(12))
            background = GradientDrawable().apply {
                setColor(getColor(R.color.ic_background))
                cornerRadius = px(24).toFloat()
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = px(96)
            title = "Seuil bandeau"
        }
        getSystemService(WindowManager::class.java).addView(view, params)
        banner = view
        handler.postDelayed(removeBanner, BANNER_DURATION_MS)
    }

    private fun hideBanner() {
        handler.removeCallbacks(removeBanner)
        banner?.let { getSystemService(WindowManager::class.java).removeViewImmediate(it) }
        banner = null
    }

    override fun onDestroy() {
        if (connected) {
            connected = false
            probe.stop()
            unregisterReceiver(unlockReceiver)
        }
        handler.removeCallbacks(afterCall)
        hideBanner()
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    private companion object {
        const val OPENING = "ouverture"
        const val RETURN_DELAY_MS = 2 * 60_000L
        const val AFTER_CALL_DELAY_MS = 10_000L
        const val BANNER_DEBOUNCE_MS = 3_000L
        const val BANNER_DURATION_MS = 2_500L
    }
}

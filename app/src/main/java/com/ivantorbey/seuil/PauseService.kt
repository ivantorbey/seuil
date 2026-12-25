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
 * Transmet les événements à [PauseRule] et affiche l'écran de pause au-dessus de WhatsApp.
 *
 * Les messages courts sont des bandeaux, pas des Toasts : Android le supprime en arrière-plan si les notifications de l'app sont refusées.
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
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> apply(rule.onUnlocked(), "déverrouillage")
                Intent.ACTION_SCREEN_OFF -> interruptPause("écran éteint")
            }
        }
    }
    private val watch = object : Runnable {
        override fun run() = watchPause()
    }
    private val recheck = Runnable { recheckAfterRenouncing() }
    private var overlay: PauseOverlay? = null
    private var overlayShownAt = 0L
    private var hiddenChecks = 0
    private var settling = false
    private val memory by lazy { getSharedPreferences("tirage", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val removeBanner = Runnable { hideBanner() }
    private var banner: TextView? = null
    private var lastWarningAt: Long? = null

    override fun onServiceConnected() {
        usage = WhatsAppUsage(this)
        stats = DayStats(this)
        probe = CallProbe(this) { mode -> apply(rule.onMode(mode), "") }
        rule = PauseRule(probe.mode)
        probe.start()
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) }, RECEIVER_NOT_EXPORTED)
        connected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!connected || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != WHATSAPP_PACKAGE) return
        val className = event.className?.toString() ?: return

        // Seul le nom de la classe est journalisé, jamais le texte de l'événement.
        probe.record("fenêtre $className")
        checkSystemCall()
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
        if (overlay != null && rule.inCall) {
            interruptPause("appel")
            rule.onPauseInterruptedByCall()
        }
    }

    /** Tant qu'un appel est signalé par le système, on le suit : sa fin n'émet pas toujours d'événement. */
    private fun checkSystemCall() {
        val active = probe.systemCall
        apply(rule.onSystemCall(active), "")
        if (active) scheduleWatch()
    }

    private fun scheduleWatch() {
        handler.removeCallbacks(watch)
        handler.postDelayed(watch, WATCH_MS)
    }

    /** Pendant la pause : repère un appel qui sonne, ou le départ de WhatsApp par le geste d'accueil. */
    private fun watchPause() {
        checkSystemCall()
        if (overlay == null) return
        hiddenChecks = if (usage.stillVisible(overlayShownAt - OPENING_MARGIN_MS)) 0 else hiddenChecks + 1
        // Deux fois de suite : entre deux écrans, WhatsApp est brièvement absent.
        if (hiddenChecks >= 2) {
            finishRenouncing("WhatsApp quitté")
        } else {
            scheduleWatch()
        }
    }

    private fun showPause(reason: String) {
        if (overlay != null || settling) return
        val start = SystemClock.elapsedRealtime()

        if (!usage.allowed) {
            // Sans cet accès, impossible de distinguer une ouverture : ni pause, ni compteur.
            val last = lastWarningAt
            if (last != null && start - last < WARNING_DEBOUNCE_MS) return
            lastWarningAt = start
            Journal.add(this, "=> accès aux données d'utilisation manquant")
            showBanner("Seuil : autorise l'accès aux données d'utilisation")
            return
        }
        if (!usage.needsPause(stats.lastPassAt, RETURN_DELAY_MS)) {
            Journal.add(this, "=> rien : même visite")
            return
        }

        stats.addOpening()
        val content = ContentStore.load(this)
        val factory = ExerciseFactory(content)
        val header = "Ouvert ${stats.openings} fois aujourd'hui · ${usage.todayMs() / 60_000} min passées"
        val question = nextQuestion(content)
        overlayShownAt = System.currentTimeMillis()
        hiddenChecks = 0
        hideBanner()
        overlay = PauseOverlay(this, onBack = ::renounce) {
            PauseScreen(header, question, { nextExercise(factory) }, onRenounce = ::renounce, onEnter = ::enter)
        }.also { it.show() }
        scheduleWatch()
        Journal.add(this, "=> PAUSE ($reason) : ouverture ${stats.openings}, ${SystemClock.elapsedRealtime() - start} ms")
    }

    private fun nextQuestion(content: Content): String {
        val last = memory.getString(LAST_QUESTION, null)
        val question = (content.questions - setOfNotNull(last)).ifEmpty { content.questions }.random()
        memory.edit().putString(LAST_QUESTION, question).apply()
        return question
    }

    private fun nextExercise(factory: ExerciseFactory): Exercise {
        val lastType = ExerciseType.entries.find { it.name == memory.getString(LAST_TYPE, null) }
        val enabled = ExerciseType.entries.filter { it.enabledByDefault }.toSet()
        val exercise = factory.next(DEFAULT_LEVEL, enabled, lastType, memory.getString(LAST_EXERCISE, null))
        memory.edit().putString(LAST_TYPE, exercise.type.name).putString(LAST_EXERCISE, exercise.key).apply()
        return exercise
    }

    private fun enter() {
        if (overlay == null) return
        stats.lastPassAt = System.currentTimeMillis()
        hidePause()
        Journal.add(this, "=> entré")
    }

    private fun renounce() {
        if (overlay == null) return
        performGlobalAction(GLOBAL_ACTION_HOME)
        finishRenouncing("bouton ou retour")
    }

    private fun finishRenouncing(how: String) {
        stats.addRenunciation()
        // WhatsApp peut réapparaître un instant sous la pause : on attend que l'accueil soit affiché.
        settling = true
        hidePause()
        handler.postDelayed(recheck, SETTLE_MS)
        Journal.add(this, "=> renoncé ($how) : ${stats.renunciations} aujourd'hui")
        showBanner("Tu as choisi de ne pas entrer.\nRenoncements aujourd'hui : ${stats.renunciations}")
    }

    /** Si WhatsApp a été rouvert pendant l'attente, son événement a été ignoré : la pause est due. */
    private fun recheckAfterRenouncing() {
        settling = false
        if (!rule.inCall && !probe.locked && usage.stillVisible(overlayShownAt - OPENING_MARGIN_MS)) {
            showPause("rouvert aussitôt")
        }
    }

    /** Retire la pause sans que ce soit un choix : elle reviendra, et l'ouverture sera comptée à ce moment-là. */
    private fun interruptPause(why: String) {
        if (overlay == null) return
        hidePause()
        stats.cancelOpening()
        Journal.add(this, "=> pause interrompue : $why")
    }

    private fun hidePause() {
        overlay?.hide()
        overlay = null
    }

    private fun showBanner(message: String) {
        hideBanner()
        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()

        val view = TextView(this).apply {
            text = message
            textSize = 16f
            gravity = Gravity.CENTER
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
            unregisterReceiver(screenReceiver)
        }
        handler.removeCallbacksAndMessages(null)
        hidePause()
        hideBanner()
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    private companion object {
        const val OPENING = "ouverture"
        const val RETURN_DELAY_MS = 2 * 60_000L
        const val AFTER_CALL_DELAY_MS = 10_000L
        const val WARNING_DEBOUNCE_MS = 3_000L
        const val WATCH_MS = 500L
        const val SETTLE_MS = 1_500L

        /** L'affichage de WhatsApp précède de peu celui de la pause. */
        const val OPENING_MARGIN_MS = 3_000L
        const val DEFAULT_LEVEL = 2
        const val LAST_QUESTION = "question"
        const val LAST_TYPE = "type"
        const val LAST_EXERCISE = "exercice"
        const val BANNER_DURATION_MS = 2_500L
    }
}

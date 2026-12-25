package com.ivantorbey.seuil

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/** Lit l'historique d'utilisation de WhatsApp, et de lui seul. */
class WhatsAppUsage(private val context: Context) {
    private val manager = context.getSystemService(UsageStatsManager::class.java)

    val allowed: Boolean
        get() = context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED

    /** Temps passé aujourd'hui, écran d'appel exclu. */
    fun todayMs(now: Long = System.currentTimeMillis()): Long {
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return Visits.totalMs(Visits.intervals(events(midnight, now).filterNot(::isCall), midnight, now))
    }

    fun needsPause(lastPassAt: Long, returnDelayMs: Long, now: Long = System.currentTimeMillis()): Boolean =
        lastPassAt == 0L ||
            Visits.needsPause(events(lastPassAt, now).filterNot(::isCall), lastPassAt, now, returnDelayMs)

    /** WhatsApp est-il toujours affiché, sachant qu'il l'était à [since] ? */
    fun stillVisible(since: Long): Boolean = Visits.stillVisible(events(since, System.currentTimeMillis()))

    /** Heure de fermeture du dernier écran d'appel de l'heure écoulée. */
    fun lastCallScreenEnd(now: Long = System.currentTimeMillis()): Long? =
        events(now - 60 * 60 * 1000L, now).lastOrNull { isCall(it) && !it.resumed }?.time

    private fun isCall(event: ScreenEvent) = event.className.startsWith(CALL_SCREEN_PREFIX)

    private fun events(from: Long, to: Long): List<ScreenEvent> {
        val source = manager.queryEvents(from, to) ?: return emptyList()
        val result = mutableListOf<ScreenEvent>()
        val event = UsageEvents.Event()
        while (source.getNextEvent(event)) {
            if (event.packageName != WHATSAPP_PACKAGE) continue
            val resumed = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> true
                UsageEvents.Event.ACTIVITY_PAUSED -> false
                else -> continue
            }
            result += ScreenEvent(event.timeStamp, event.className ?: continue, resumed)
        }
        return result
    }
}

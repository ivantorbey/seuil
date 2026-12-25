package com.ivantorbey.seuil

/** Passage d'une activité WhatsApp au premier plan ([resumed]) ou en arrière-plan. Heures en ms (horloge murale). */
data class ScreenEvent(val time: Long, val className: String, val resumed: Boolean)

data class Interval(val start: Long, val end: Long)

/** Calculs purs sur l'historique d'utilisation. Les écrans d'appel doivent avoir été retirés avant. */
object Visits {

    /** Périodes où au moins une activité est au premier plan, entre [from] et [to]. */
    fun intervals(events: List<ScreenEvent>, from: Long, to: Long): List<Interval> {
        val result = mutableListOf<Interval>()
        val visible = mutableSetOf<String>()
        var start = from
        events.forEachIndexed { index, event ->
            if (event.resumed) {
                if (visible.isEmpty()) start = event.time
                visible += event.className
            } else {
                val wasVisible = visible.remove(event.className)
                // Un premier événement de sortie : WhatsApp était déjà affiché avant [from].
                if ((wasVisible && visible.isEmpty()) || index == 0) result += Interval(start, event.time)
            }
        }
        if (visible.isNotEmpty()) result += Interval(start, to)
        return result
    }

    fun totalMs(intervals: List<Interval>): Long = intervals.sumOf { it.end - it.start }

    /**
     * Faut-il une nouvelle pause ? Oui si, depuis la dernière pause franchie ([lastPassAt], WhatsApp étant
     * alors affiché), WhatsApp a été quitté plus de [returnDelayMs]. [events] commence à [lastPassAt].
     */
    fun needsPause(events: List<ScreenEvent>, lastPassAt: Long, now: Long, returnDelayMs: Long): Boolean {
        if (now < lastPassAt || now - lastPassAt > MAX_VISIT_MS) return true
        if (events.isEmpty()) return false // Jamais quitté.
        var lastSeen = lastPassAt
        for (interval in intervals(events, lastPassAt, now)) {
            if (interval.start - lastSeen > returnDelayMs) return true
            lastSeen = maxOf(lastSeen, interval.end)
        }
        // L'événement de l'ouverture en cours peut ne pas être encore enregistré.
        return now - lastSeen > returnDelayMs
    }

    /** WhatsApp est-il affiché à la fin de [events] ? Sans événement, rien n'a changé : il l'est toujours. */
    fun stillVisible(events: List<ScreenEvent>): Boolean {
        val visible = mutableSetOf<String>()
        events.forEach { if (it.resumed) visible += it.className else visible -= it.className }
        return events.isEmpty() || visible.isNotEmpty()
    }

    /** Au-delà, on redemande une pause sans relire un trop long historique. */
    private const val MAX_VISIT_MS = 12 * 60 * 60 * 1000L
}

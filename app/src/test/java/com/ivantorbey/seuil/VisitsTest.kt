package com.ivantorbey.seuil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitsTest {
    private val min = 60_000L
    private fun on(t: Long, name: String = "Home") = ScreenEvent(t, name, true)
    private fun off(t: Long, name: String = "Home") = ScreenEvent(t, name, false)
    private fun total(vararg e: ScreenEvent, to: Long = 60 * min) = Visits.totalMs(Visits.intervals(e.toList(), 0, to))
    private fun needs(now: Long, vararg e: ScreenEvent) = Visits.needsPause(e.toList(), 0, now, 2 * min)

    @Test fun `temps cumule`() = assertEquals(5 * min, total(on(min), off(3 * min), on(10 * min), off(13 * min)))
    @Test fun `visite en cours`() = assertEquals(10 * min, total(on(50 * min)))
    @Test fun `visite a cheval sur minuit`() = assertEquals(4 * min, total(off(4 * min)))
    @Test fun `ecrans superposes comptes une fois`() =
        assertEquals(4 * min, total(on(min), on(2 * min, "Chat"), off(3 * min), off(5 * min, "Chat")))
    @Test fun `aucune utilisation`() = assertEquals(0L, total())

    @Test fun `changement d'ecran interne`() =
        assertFalse(needs(10 * min, off(10 * min - 20), on(10 * min - 10, "Chat")))
    @Test fun `lecture longue sans quitter`() = assertFalse(needs(30 * min))
    @Test fun `retour apres 1 min`() = assertFalse(needs(6 * min, off(5 * min), on(6 * min)))
    @Test fun `retour apres 3 min`() = assertTrue(needs(8 * min, off(5 * min), on(8 * min)))
    @Test fun `retour apres 3 min, evenement pas encore enregistre`() = assertTrue(needs(8 * min, off(5 * min)))
    @Test fun `retours courts successifs`() =
        assertFalse(needs(8 * min, off(5 * min), on(6 * min), off(7 * min), on(8 * min)))
    @Test fun `toujours affiche`() {
        assertTrue(Visits.stillVisible(emptyList()))
        assertTrue(Visits.stillVisible(listOf(on(1), off(2), on(3, "Chat"))))
        assertFalse(Visits.stillVisible(listOf(on(1), off(2))))
        assertFalse(Visits.stillVisible(listOf(off(2))))
    }

    @Test fun `tres ancienne entree`() = assertTrue(needs(13 * 60 * min))
}

package io.github.omii623.garaslog.domain.budget

import io.github.omii623.garaslog.domain.dashboard.DashboardCalculator.Amount
import io.github.omii623.garaslog.domain.money.CurrencyConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Egy keret állása egy pillantásra. */
class BudgetGlanceTest {
    private val day = LocalDate.of(2026, 12, 28)

    private fun glance(spent: Long, limit: Long = 1000, today: LocalDate = day) = BudgetGlance.of(
        BudgetCalculator.status(limit, "HUF", 80, listOf(Amount("HUF", spent)), CurrencyConverter(emptyList()) { 0 }), today,
    )

    @Test fun `a mai nap is beleszámít a hátralévőkbe`() {
        assertEquals(4, glance(0).daysLeft)
        assertEquals(1, glance(0, today = LocalDate.of(2026, 12, 31)).daysLeft)
        assertEquals(29, glance(0, today = LocalDate.of(2028, 2, 1)).daysLeft)
    }

    @Test fun `egy napra jutó összeg lefelé kerekítve, elfogyott keretnél nincs`() {
        assertEquals(2L, glance(989).perDayMinor)
        assertNull(glance(998).perDayMinor)
        assertNull(glance(1000).perDayMinor)
        assertNull(glance(1200).perDayMinor)
    }

    @Test fun `a százalék nem mutat 100-at, amíg nem fogyott el, és túllépésnél mindig többet mutat`() {
        assertEquals(99, glance(999).percent)
        assertEquals(100, glance(1000).percent)
        assertEquals(101, glance(1001).percent)
        assertEquals(-201L, glance(1201).leftMinor)
    }

    @Test fun `óriási összegnél is pontos a százalék`() {
        val limit = 10_000_000_000_000_000
        assertEquals(99, glance(limit - 1, limit).percent)
        assertEquals(100, glance(limit, limit).percent)
        assertEquals(101, glance(limit + 1, limit).percent)
    }
}

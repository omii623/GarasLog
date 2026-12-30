package io.github.omii623.garaslog.domain.recurring

import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency.DAILY
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency.MONTHLY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Mi vár jóváhagyásra, és mi következik. */
class DueItemsTest {
    private val today = LocalDate.of(2026, 12, 28)

    private fun pending(name: String, due: LocalDate, postponedTo: LocalDate? = null, rule: Long = 1) = PendingDue(rule, due, postponedTo ?: due, name)

    private fun rule(
        name: String, next: LocalDate, id: Long = 1, frequency: RecurrenceFrequency = MONTHLY, end: LocalDate? = null, active: Boolean = true,
    ) = RuleDue(id, next, frequency, 1, next, end, active, name)

    private fun names(overview: DueOverview<String>) = overview.items.map { it.item }

    @Test fun `dátum szerint, a várók elöl`() {
        val overview = DueItems.overview(
            pending = listOf(pending("ma", today), pending("tegnapi", today.minusDays(1), rule = 2)),
            rules = listOf(rule("jövőre", today.plusDays(20), id = 3), rule("holnap", today.plusDays(1), id = 4)),
            today,
        )
        assertEquals(listOf("tegnapi", "ma", "holnap", "jövőre"), names(overview))
        assertEquals(2, overview.waiting)
        assertEquals(1, overview.soon)
    }

    @Test fun `az elhalasztott az új napján számít`() {
        val overview = DueItems.overview(
            listOf(
                pending("később", today.minusDays(5), postponedTo = today.plusDays(3)),
                pending("lejárt", today.minusDays(9), postponedTo = today, rule = 2),
            ),
            emptyList(), today,
        )
        assertEquals(1, overview.waiting)
        assertEquals(1, overview.soon)
        assertEquals(listOf(today, today.plusDays(3)), overview.items.map { it.date })
    }

    @Test fun `kikapcsolt és lejárt szabály nem ad tételt`() {
        val rules = listOf(
            rule("kikapcsolt", today.plusDays(1), active = false),
            rule("lejárt", today.plusDays(3), id = 2, end = today.plusDays(2)),
            rule("utolsó", today.plusDays(3), id = 3, end = today.plusDays(3)),
        )
        assertEquals(listOf("utolsó"), names(DueItems.overview(emptyList(), rules, today)))
    }

    @Test fun `már létrejött esedékesség nem szerepel kétszer`() {
        val next = today.plusDays(2)
        val overview = DueItems.overview(listOf(pending("tétel", next)), listOf(rule("tétel", next)), today)
        assertEquals(listOf(next, LocalDate.of(2027, 1, 30)), overview.items.map { it.date })
        assertEquals(1, overview.soon)
    }

    @Test fun `múltba visszaállított szabályból csak a következő alkalom látszik, várónak nem számít`() {
        val overview = DueItems.overview(emptyList(), listOf(rule("hitel", today.minusMonths(1))), today)
        assertEquals(0, overview.waiting)
        assertEquals(listOf(today.plusMonths(1)), overview.items.map { it.date })
    }

    @Test fun `gyakori szabály egy sor, de a hét napban minden alkalma számít`() {
        val overview = DueItems.overview(emptyList(), listOf(rule("napi", today.plusDays(1), frequency = DAILY)), today)
        assertEquals(1, overview.items.size)
        assertEquals(7, overview.soon)
    }

    @Test fun `a hetedik nap még beleszámít, a nyolcadik nem`() {
        fun soon(days: Long) = DueItems.overview(emptyList(), listOf(rule("x", today.plusDays(days))), today).soon
        assertEquals(1, soon(7))
        assertEquals(0, soon(8))
    }

    @Test fun `az esedékesség szövegének határai`() {
        fun at(days: Long) = DueWhen.of(today.plusDays(days), today)
        assertEquals(DueWhen.Overdue(2), at(-2))
        assertEquals(DueWhen.Overdue(1), at(-1))
        assertEquals(DueWhen.Today, at(0))
        assertEquals(DueWhen.Tomorrow, at(1))
        assertEquals(DueWhen.Later(LocalDate.of(2026, 12, 30), 2), at(2))
        assertTrue(at(-1).isUrgent && at(0).isUrgent)
        assertFalse(at(1).isUrgent)
    }
}

package io.github.omii623.garaslog.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Ismétlődő szabály szerkesztése: a függő tételek nem vesznek el, és a szünet alatti időszak nem pótlódik (#37). */
@RunWith(AndroidJUnit4::class)
class RecurringRuleEditTest : ReconcileTestBase() {
    override val today: LocalDate = LocalDate.of(2026, 6, 15)

    private suspend fun monthlyRule(start: LocalDate = LocalDate.of(2026, 3, 10)): RecurringRuleEntity {
        val id = recurring.saveRule(
            RecurringRuleEntity(
                name = "Albérlet", type = TransactionType.EXPENSE, amountMinor = 150_000, currencyCode = "HUF", accountId = bank,
                categoryId = food, frequency = RecurrenceFrequency.MONTHLY, startDate = start, nextDueDate = start,
            ),
            today,
        )
        return checkNotNull(recurring.getRule(id))
    }

    private suspend fun dueDates() = recurring.observePending().first().map { it.dueDate }

    @Test fun `későbbi záró dátum - minden függő tétel megmarad`() = runBlocking {
        val rule = monthlyRule()
        val before = dueDates()
        assertEquals(4, before.size)
        recurring.saveRule(rule.copy(endDate = LocalDate.of(2026, 12, 31)), today)
        assertEquals(before, dueDates())
        assertEquals(LocalDate.of(2026, 7, 10), recurring.getRule(rule.id)?.nextDueDate)
    }

    @Test fun `korábbi záró dátum - csak az utána esedékes tételek törlődnek`() = runBlocking {
        val rule = monthlyRule()
        recurring.saveRule(rule.copy(endDate = LocalDate.of(2026, 4, 30)), today)
        assertEquals(listOf(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 4, 10)), dueDates())
        assertFalse(checkNotNull(recurring.getRule(rule.id)).isActive)
    }

    @Test fun `visszakapcsolás a szerkesztőből - a szünet nem pótlódik`() = runBlocking {
        val rule = monthlyRule(start = LocalDate.of(2026, 6, 20))
        recurring.setActive(rule.id, false, today)
        val later = LocalDate.of(2026, 12, 1)
        recurring.saveRule(checkNotNull(recurring.getRule(rule.id)).copy(isActive = true), later)
        assertEquals(emptyList<LocalDate>(), dueDates())
        val saved = checkNotNull(recurring.getRule(rule.id))
        assertTrue(saved.isActive)
        assertEquals(LocalDate.of(2026, 12, 20), saved.nextDueDate)
    }

    @Test fun `más gyakoriság - a régi ütemezés függő tételei törlődnek`() = runBlocking {
        val rule = monthlyRule()
        recurring.saveRule(rule.copy(frequency = RecurrenceFrequency.YEARLY), today)
        assertEquals(emptyList<LocalDate>(), dueDates())
        assertEquals(LocalDate.of(2027, 3, 10), recurring.getRule(rule.id)?.nextDueDate)
    }
}

package io.github.omii623.garaslog.ui.home

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class HomeDateChangeTest : ReconcileTestBase() {
    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())

    @After fun clearSettings() = runBlocking { settings.clear() }

    /** Hónapfordulókor nyitva lévő app: az új hónap számai látszanak, nem a képernyő megnyitásakoriak (#40). */
    @Test fun `éjfélkor az új napra és hónapra vált`() = runBlocking {
        expense(1_000, LocalDate.of(2026, 12, 31))
        expense(250, LocalDate.of(2027, 1, 1))
        val day = MutableStateFlow(LocalDate.of(2026, 12, 31))
        val rule = recurring.saveRule(
            RecurringRuleEntity(
                name = "Albérlet", type = TransactionType.EXPENSE, amountMinor = 5_000, currencyCode = "HUF", accountId = cash,
                categoryId = food, frequency = RecurrenceFrequency.MONTHLY, startDate = day.value, nextDueDate = day.value,
            ),
            day.value,
        )
        recurring.postpone(recurring.observePending().first().single { it.ruleId == rule }.id, day.value.plusDays(1))
        val vm = HomeViewModel(settings, currencies, accounts, transactions, recurring, repository, day).let { it.watched(it.uiState) }
        val before = vm.uiState.await { !it.isLoading }
        assertEquals(Triple(YearMonth.of(2026, 12), "−1\u00A0000", 0), Triple(before.month, before.monthExpense, before.pendingCount))
        day.value = LocalDate.of(2027, 1, 1)
        val after = vm.uiState.await { it.month == YearMonth.of(2027, 1) }
        assertEquals("−250" to 1, after.monthExpense to after.pendingCount)
    }
}

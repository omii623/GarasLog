package io.github.omii623.garaslog.ui.reconcile

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.ExchangeDetailEntity
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.ReportRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.account.AccountDetailViewModel
import io.github.omii623.garaslog.ui.components.TransactionRowMapper
import io.github.omii623.garaslog.ui.components.UpToDate
import io.github.omii623.garaslog.ui.home.HomeViewModel
import io.github.omii623.garaslog.ui.navigation.Routes
import io.github.omii623.garaslog.ui.reports.ReportsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneOffset

/** Az egyeztetés nyoma a többi képernyőn: főoldal, számla, tételsorok, kimutatás. */
@RunWith(AndroidJUnit4::class)
class ReconcileDisplayTest : ReconcileTestBase() {
    // Ezek a képernyők a valódi mai nappal dolgoznak.
    override val today: LocalDate = LocalDate.now()
    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Context>())

    private suspend fun check(date: LocalDate, actual: Long, vararg items: ReconcileRepository.Item) =
        repository.save(listOf(ReconcileRepository.Draft(cash, date, checkNotNull(db.accountDao().getBalanceAsOf(cash, date)), actual, items.toList())))

    @Test fun `főoldal - mikor volt utoljára, és archivált számlák nélkül nincs gomb`() = runBlocking {
        val vm = HomeViewModel(settings, currencies, accounts, transactions, recurring, repository).let { it.watched(it.uiState) }
        val first = vm.uiState.await { !it.isLoading }
        assertTrue(first.canReconcile)
        assertNull(first.daysSinceCheck)
        check(today.minusDays(26), 84_300)
        assertEquals(26, vm.uiState.await { it.daysSinceCheck != null }.daysSinceCheck)
        check(today, 84_300)
        assertEquals(0, vm.uiState.await { it.daysSinceCheck != 26 }.daysSinceCheck)
        listOf(cash, bank, euro).forEach { accounts.setArchived(it, true) }
        // A két érték külön lekérdezésből jön, bármelyik érkezhet előbb.
        val archived = vm.uiState.await { !it.canReconcile && it.daysSinceCheck == null }
        assertFalse(archived.isLoading)
    }

    @Test fun `számla oldala - utolsó egyeztetés és a korrekció sora`() = runBlocking {
        val savedState = SavedStateHandle(mapOf(Routes.ARG_ID to cash))
        val vm = AccountDetailViewModel(savedState, accounts, currencies, transactions, settings, repository).let { it.watched(it.uiState) }
        assertNull(vm.uiState.await { !it.isLoading }.lastCheck)
        check(today, 80_000)
        val state = vm.uiState.await { it.lastCheck != null && it.transactions.isNotEmpty() }
        assertEquals(today, state.lastCheck)
        assertTrue(state.transactions.single().isAdjustment)
    }

    @Test fun `kimutatás - a korrekció külön szelet, nem fúrható le`() = runBlocking {
        check(today, 71_850, ReconcileRepository.Item(SettleKind.EXPENSE, 8_000, today, food))
        val vm = ReportsViewModel(ReportRepository(db.transactionDao()), categories, currencies, settings).let { it.watched(it.uiState) }
        val slices = vm.uiState.await { it.slices.size == 2 }.slices
        val adjustment = slices.single { it.isAdjustments }
        assertFalse(adjustment.canDrill)
        assertEquals("4\u00A0450\u00A0Ft", adjustment.amountText)
        assertTrue(slices.single { !it.isAdjustments }.canDrill)
    }

    @Test fun `korrekcióra koppintva a rendezés nyílik, más tételnél a szerkesztő`() = runBlocking {
        check(today, 70_000, ReconcileRepository.Item(SettleKind.EXPENSE, 300, today, food))
        val map = currencies.observeCurrencies().first()
        val (expense, adjustment) = rows(cash).map { TransactionRowMapper.map(it, map) }.sortedBy { it.isAdjustment }
        assertEquals(Routes.reconcileAdjustment(adjustment.id), Routes.openRow(adjustment))
        assertEquals(Routes.transactionEdit(TransactionType.EXPENSE, expense.id), Routes.openRow(expense))
        assertEquals(Routes.loanDetail(5), Routes.openRow(expense.copy(loanId = 5)))
        assertEquals("reconcile?account=7", Routes.reconcile(7))
    }

    @Test fun `átvezetés sora - két számla, árfolyam nélkül, valódi váltásnál marad az árfolyam`() = runBlocking {
        check(today, 64_300, ReconcileRepository.Item(SettleKind.TRANSFER_OUT, 20_000, today, otherAccountId = bank))
        val map = currencies.observeCurrencies().first()
        val item = rows(cash).single()
        val row = TransactionRowMapper.map(item, map)
        assertTrue(row.isTransfer)
        assertNull(row.rateText)
        assertEquals("Készpénz" to "Bank", row.accountName to row.targetAccountName)
        assertFalse(row.isAdjustment)
        val exchange = TransactionRowMapper.map(item.copy(targetCurrencyCode = "EUR", exchangeRate = 0.0025), map)
        assertFalse(exchange.isTransfer)
        assertEquals("1 € = 400 Ft", exchange.rateText)
    }

    @Test fun `átvezetés szerkesztése nem választja le az egyeztetésről`() = runBlocking {
        val saved = check(today, 64_300, ReconcileRepository.Item(SettleKind.TRANSFER_OUT, 20_000, today, otherAccountId = bank))
            as ReconcileRepository.Result.Saved
        val tx = checkNotNull(transactions.get(rows(cash).single().id))
        val detail: ExchangeDetailEntity = checkNotNull(transactions.getExchangeDetail(tx.id))
        transactions.updateExchange(tx.id, tx.copy(note = "ATM", balanceCheckId = null), detail)
        assertEquals("ATM", rows(cash).single().note)
        repository.undo(saved.checkIds)
        assertEquals(listOf(84_300L, 612_480L), listOf(balance(cash), balance(bank)))
    }

    @Test fun `naptár - a legkésőbbi nap még választható, a következő nem`() {
        fun millis(date: LocalDate) = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val day = LocalDate.of(2026, 12, 31)
        val dates = UpToDate(day)
        assertTrue(dates.isSelectableDate(millis(day)))
        assertFalse(dates.isSelectableDate(millis(day.plusDays(1))))
        assertTrue(dates.isSelectableYear(2026))
        assertFalse(dates.isSelectableYear(2027))
        assertTrue(UpToDate(null).isSelectableDate(millis(day.plusYears(9))))
        assertTrue(UpToDate(null).isSelectableYear(2035))
    }
}

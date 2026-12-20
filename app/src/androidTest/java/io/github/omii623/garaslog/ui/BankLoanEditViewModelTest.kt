package io.github.omii623.garaslog.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.TestDb
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.BankLoanRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.domain.loan.LoanCalculator
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.bankloan.BankLoanEditViewModel
import io.github.omii623.garaslog.ui.bankloan.BankLoanPrefill
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Banki hitel szerkesztő: előnézet, ellenőrzés, mentés, kitöltés a kalkulátorból. */
@RunWith(AndroidJUnit4::class)
class BankLoanEditViewModelTest {

    private lateinit var db: CashDatabase
    private lateinit var bankLoans: BankLoanRepository
    private lateinit var huf: Currency
    private var accountId = 0L

    @Before
    fun setUp() = runBlocking {
        db = TestDb.inMemory()
        accountId = TestDb.seedBasics(db).first
        bankLoans = BankLoanRepository(db)
        huf = CurrencyRepository(db.currencyDao(), db.exchangeRateDao()).observeCurrencies().first().getValue("HUF")
    }

    @After
    fun tearDown() = db.close()

    private fun viewModel(id: Long? = null, prefill: BankLoanPrefill? = null) = BankLoanEditViewModel(
        id, prefill, bankLoans, AccountRepository(db), CurrencyRepository(db.currencyDao(), db.exchangeRateDao()),
    )

    private fun money(v: Long) = MoneyFormatter.format(v, huf)

    @Test
    fun elonezet_a_kalkulator_szamolasaval() = runBlocking {
        val vm = viewModel()
        vm.uiState.awaitState { !it.isLoading }
        vm.onFirstDue(LocalDate.now().plusDays(10))
        vm.onPrincipal("1000000")
        vm.onThm("13,79") // tizedesvessző is jó
        vm.onMonths("36")

        val preview = vm.uiState.awaitState { it.preview != null }.preview!!
        val expected = LoanCalculator.calculate(1_000_000, 13.79, 36)
        assertEquals(money(expected.monthlyPaymentMinor), preview.monthly) // 34 076 Ft
        assertEquals(money(expected.monthlyPaymentMinor), preview.calculatedMonthly)
        assertNull(preview.currentBalance) // új hitel, még nincs befizetett részlet
    }

    @Test
    fun hianyzo_mezok_hibat_jeleznek_es_nem_mentenek() = runBlocking {
        val vm = viewModel()
        vm.uiState.awaitState { !it.isLoading }
        vm.onThm("-1")
        vm.onMonths("0")
        vm.save()
        val s = vm.uiState.value
        assertTrue(s.nameError)
        assertTrue(s.principalError)
        assertTrue(s.thmError)
        assertTrue(s.monthsError)
        assertFalse(s.isSaving)
        assertTrue(bankLoans.observeAll().first().isEmpty())
    }

    @Test
    fun mentes_hitelt_es_ismetlodo_szabalyt_hoz_letre() = runBlocking {
        val vm = viewModel()
        vm.uiState.awaitState { !it.isLoading }
        val first = LocalDate.now().plusDays(10)
        vm.onName("  Személyi  ")
        vm.onBankName("Bank")
        vm.onPrincipal("1 000 000")
        vm.onThm("13.79")
        vm.onMonths("36")
        vm.onFirstDue(first)
        vm.save()

        val id = vm.uiState.awaitState { it.doneId != null }.doneId!!
        val loan = bankLoans.get(id)!!
        assertEquals("Személyi", loan.name)
        assertEquals(1_000_000L, loan.principalMinor)
        assertEquals(13.79, loan.thmPercent, 0.0)
        assertEquals(36, loan.termMonths)
        assertEquals(first, loan.firstDueDate)
        assertEquals(accountId, loan.accountId)
        val rule = db.recurringDao().getRule(loan.recurringRuleId!!)!!
        assertEquals(LoanCalculator.calculate(1_000_000, 13.79, 36).monthlyPaymentMinor, rule.amountMinor)
    }

    @Test
    fun szerkesztes_betolti_a_mentett_hitelt() = runBlocking {
        val create = viewModel()
        create.uiState.awaitState { !it.isLoading }
        create.onName("Autó")
        create.onPrincipal("2500000")
        create.onThm("9.5")
        create.onMonths("60")
        create.onFirstDue(LocalDate.now().plusDays(5))
        create.save()
        val id = create.uiState.awaitState { it.doneId != null }.doneId!!

        val edit = viewModel(id)
        val s = edit.uiState.awaitState { !it.isLoading }
        assertFalse(s.isNew)
        assertEquals("Autó", s.name)
        assertEquals("2500000", s.principalText.filter { it.isDigit() })
        assertEquals("60", s.monthsText)
        assertNotNull(s.preview)
    }

    @Test
    fun kitoltes_a_kalkulatorbol() = runBlocking {
        val vm = viewModel(prefill = BankLoanPrefill("750000", 12.5, 48))
        val s = vm.uiState.awaitState { !it.isLoading }
        assertEquals("750000", s.principalText)
        assertEquals(12.5, s.thmText.replace(',', '.').toDouble(), 0.0)
        assertEquals("48", s.monthsText)
    }
}

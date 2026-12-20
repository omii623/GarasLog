package io.github.omii623.garaslog.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.TestDb
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.loan.LoanCalculator
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.loan.LoanCalculatorViewModel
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

/** Hitelkalkulátor: eredmények, előtörlesztés és a hibás bemenetek kezelése. */
@RunWith(AndroidJUnit4::class)
class LoanCalculatorViewModelTest {

    private lateinit var db: CashDatabase
    private lateinit var vm: LoanCalculatorViewModel

    @Before
    fun setUp() = runBlocking {
        db = TestDb.inMemory()
        // Az alap pénznem bármelyik lehet a négyből (beállítás) – mind legyen meg.
        db.currencyDao().insertAll(
            listOf(
                CurrencyEntity("HUF", "Forint", "Ft", 0),
                CurrencyEntity("RSD", "Dinár", "din", 0),
                CurrencyEntity("EUR", "Euró", "€", 2),
                CurrencyEntity("USD", "Dollár", "$", 2),
            )
        )
        vm = LoanCalculatorViewModel(SettingsRepository(TestDb.context), CurrencyRepository(db.currencyDao(), db.exchangeRateDao()))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun eredmeny_a_beirt_osszegre() = runBlocking {
        vm.uiState.awaitState { it.currency != null }
        vm.onThm(13.79)
        vm.onMonths(36)
        vm.onAmount("1000000")
        val s = vm.uiState.awaitState { it.monthlyPayment != null && it.months == 36 && it.thmPercent == 13.79 }
        val currency = s.currency!!
        val principal = 1_000_000L * Math.pow(10.0, currency.decimals.toDouble()).toLong()
        val expected = LoanCalculator.calculate(principal, 13.79, 36)
        assertEquals(MoneyFormatter.format(expected.monthlyPaymentMinor, currency), s.monthlyPayment)
        assertEquals(MoneyFormatter.format(expected.totalRepaymentMinor, currency), s.totalRepayment)
        assertEquals(MoneyFormatter.format(expected.totalCostMinor, currency), s.totalCost)
        assertFalse(s.amountError)
    }

    @Test
    fun ures_osszegnel_nincs_eredmeny_es_hiba_sem() = runBlocking {
        val s = vm.uiState.awaitState { it.currency != null }
        assertNull(s.monthlyPayment)
        assertFalse(s.amountError)
    }

    @Test
    fun ervenytelen_osszeg_hibat_jelez() = runBlocking {
        vm.uiState.awaitState { it.currency != null }
        vm.onAmount("abc")
        val s = vm.uiState.awaitState { it.amountText == "abc" }
        assertTrue(s.amountError)
        assertNull(s.monthlyPayment)
    }

    @Test
    fun elotorlesztes_es_hibas_honap() = runBlocking {
        vm.uiState.awaitState { it.currency != null }
        vm.onAmount("1000000")
        vm.onThm(13.79)
        vm.onMonths(36)
        vm.onPrepay("300000")
        vm.onPrepayMonth("12")
        val ok = vm.uiState.awaitState { it.prepay != null && it.months == 36 }
        assertEquals(12, ok.prepay!!.month)
        assertTrue(ok.prepay!!.shorterMonths < 24)

        vm.onPrepayMonth("36") // a futamidő végén már nem lehet
        val bad = vm.uiState.awaitState { it.prepayMonthText == "36" }
        assertTrue(bad.prepayMonthError)
        assertNull(bad.prepay)
    }

    @Test
    fun inflacio_mai_erteket_ad() = runBlocking {
        vm.uiState.awaitState { it.currency != null }
        vm.onAmount("1000000")
        vm.onInflation(5.0)
        val s = vm.uiState.awaitState { it.realTotal != null }
        assertNotNull(s.realCost)
        assertEquals(5.0, s.inflationPercent, 0.0)

        vm.onInflation(0.0) // 0 → nincs vásárlóerő-számítás
        assertNull(vm.uiState.awaitState { it.inflationPercent == 0.0 }.realTotal)
    }
}

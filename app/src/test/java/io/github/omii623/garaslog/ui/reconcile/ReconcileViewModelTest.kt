package io.github.omii623.garaslog.ui.reconcile

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class ReconcileViewModelTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), CashDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repository = ReconcileRepository(db)
    private val hide = MutableStateFlow(false)
    private val today = LocalDate.of(2026, 12, 26)
    private val viewModels = mutableListOf<ViewModel>()
    private var cash = 0L
    private var bank = 0L
    private var euro = 0L
    private var food = 0L
    private var salary = 0L

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db.currencyDao().insertAll(listOf(CurrencyEntity("HUF", "Forint", "Ft", 0), CurrencyEntity("EUR", "Euró", "€", 2)))
        cash = account("Készpénz", "HUF", 84_300)
        bank = account("Bank", "HUF", 612_480)
        euro = account("Euró", "EUR", 24_000)
        food = db.categoryDao().insert(CategoryEntity(name = "Élelmiszer", type = CategoryType.EXPENSE, icon = "food", color = 0))
        salary = db.categoryDao().insert(CategoryEntity(name = "Fizetés", type = CategoryType.INCOME, icon = "work", color = 0))
    }

    @After fun tearDown() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun account(name: String, code: String, balance: Long) =
        db.accountDao().insert(AccountEntity(name = name, currencyCode = code, initialBalanceMinor = balance, color = 0, icon = "cash"))

    private fun single(accountId: Long? = cash, adjustmentId: Long? = null) = ReconcileViewModel(
        accountId, adjustmentId, AccountRepository(db), CategoryRepository(db), CurrencyRepository(db.currencyDao(), db.exchangeRateDao()),
        RecurringRepository(db), TransactionRepository(db.transactionDao()), repository, hide, today,
    ).also { vm -> track(vm, vm.uiState) }

    private fun all() = ReconcileAllViewModel(
        CategoryRepository(db), CurrencyRepository(db.currencyDao(), db.exchangeRateDao()), repository, hide, today,
    ).also { vm -> track(vm, vm.uiState) }

    /** A képernyő helyett: az állapotot végig figyeli valaki. */
    private fun track(vm: ViewModel, state: StateFlow<*>) {
        viewModels += vm
        vm.viewModelScope.launch { state.collect {} }
    }

    private suspend fun <T> StateFlow<T>.await(condition: (T) -> Boolean): T = withTimeout(TIMEOUT) { first(condition) }

    private suspend fun StateFlow<List<Long>?>.awaitSaved(): List<Long> = withTimeout(TIMEOUT) { filterNotNull().first() }

    private suspend fun balance(id: Long) = db.accountDao().getBalanceAsOf(id, today)

    private suspend fun rows(id: Long) = db.transactionDao().observeForAccount(id).first()

    @Test fun `az üres mező nem nulla, a nulla érvényes`() = runBlocking {
        val vm = single()
        assertNull(vm.uiState.await { !it.isLoading }.direction)
        vm.save() // üresen nem történik semmi
        vm.onToggleSign() // árva mínusz sem érték
        assertNull(vm.uiState.await { it.amountText == "−" }.direction)
        vm.onAmountChange("0")
        assertEquals("−84\u00A0300\u00A0Ft", vm.uiState.await { it.direction == DiffDirection.LESS }.differenceText)
        assertNull(repository.observeLastDate(cash).first())
    }

    @Test fun `előjelváltás és hibás összeg`() = runBlocking {
        val vm = single(euro)
        vm.onAmountChange("12,50")
        vm.onToggleSign()
        assertEquals("−12,50\u00A0€", vm.uiState.await { it.direction != null }.actualText)
        vm.onToggleSign()
        assertEquals("12,50", vm.uiState.await { it.actualText == "12,50\u00A0€" }.amountText)
        vm.onAmountChange("12,505")
        val state = vm.uiState.await { it.amountError }
        assertNull(state.direction)
    }

    @Test fun `korrekció rögzítése dupla koppintással is egyszer`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71 850")
        vm.uiState.await { it.direction == DiffDirection.LESS }
        vm.save()
        vm.save()
        assertEquals(1, vm.saved.awaitSaved().size)
        assertEquals(71_850L, balance(cash))
        assertTrue(rows(cash).single().isAdjustment)
        // A bezárásig a mentett állapot látszik, nem villan át „egyezik”-re.
        assertEquals(DiffDirection.LESS, vm.uiState.value.direction)
    }

    @Test fun `felosztás kiadásra és átvezetésre, a maradék korrekció`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71850")
        vm.uiState.await { it.direction != null }
        vm.onExplain()
        val sheet = checkNotNull(vm.uiState.await { it.sheet != null }.sheet)
        assertEquals("12450", sheet.amountText)
        assertEquals(SettleKind.EXPENSE, sheet.kind)
        vm.onAddItem()
        assertTrue(checkNotNull(vm.uiState.await { it.sheet?.categoryError == true }.sheet).amountError.not())
        vm.onItemCategory(food)
        vm.onItemAmount("6500")
        vm.onAddItem()
        assertEquals("−5\u00A0950\u00A0Ft", vm.uiState.await { it.items.size == 1 }.remainingText)
        vm.onOpenSheet()
        vm.onItemTransfer()
        vm.onItemAmount("1500")
        // Egyetlen másik forintos számla van: nem kell választani.
        assertEquals(bank, vm.uiState.await { it.sheet?.kind == SettleKind.TRANSFER_OUT }.sheet?.otherAccountId)
        vm.onAddItem()
        vm.uiState.await { it.items.size == 2 }
        assertTrue(vm.onBack())
        assertEquals(2, vm.uiState.await { it.step == ReconcileStep.ENTER }.items.size)
        assertFalse(vm.onBack())
        vm.save()
        vm.saved.awaitSaved()
        assertEquals(71_850L, balance(cash))
        assertEquals(613_980L, balance(bank))
        assertEquals(4_450L, rows(cash).single { it.isAdjustment }.amountMinor)
    }

    @Test fun `rejtett összegeknél sem az eltérés, sem a kitöltés nem árul el semmit`() = runBlocking {
        hide.value = true
        val vm = single()
        vm.onAmountChange("71850")
        val state = vm.uiState.await { it.direction != null }
        assertEquals(DiffDirection.HIDDEN, state.direction)
        assertEquals(HomeViewModel.MASK, state.expectedText)
        assertEquals(HomeViewModel.MASK, state.differenceText)
        assertEquals("71\u00A0850\u00A0Ft", state.actualText)
        vm.onExplain()
        assertEquals("", vm.uiState.await { it.sheet != null }.sheet?.amountText)
        vm.onToggleReveal()
        assertEquals("−12\u00A0450\u00A0Ft", vm.uiState.await { !it.amountsHidden }.differenceText)
    }

    @Test fun `jövőbeli nap nem választható, korábbi napnál a tétel dátuma is igazodik`() = runBlocking {
        val vm = single()
        vm.onDateSelect(today.plusDays(5))
        vm.onAmountChange("80000")
        assertEquals(today, vm.uiState.await { it.direction != null }.date)
        vm.onExplain()
        vm.onItemCategory(food)
        vm.onItemDate(today.plusDays(1))
        vm.onAddItem()
        assertEquals(today, vm.uiState.await { it.items.size == 1 }.items.single().date)
        vm.onDateSelect(today.minusDays(3))
        assertEquals(today.minusDays(3), vm.uiState.await { it.date != today }.items.single().date)
    }

    @Test fun `korrekció utólagos megmagyarázása és törlése`() = runBlocking {
        repository.save(listOf(ReconcileRepository.Draft(cash, today, 84_300, 71_850)))
        val id = rows(cash).single().id
        val vm = single(null, id)
        assertEquals("−12\u00A0450\u00A0Ft", vm.uiState.await { it.step == ReconcileStep.SETTLE }.differenceText)
        vm.onOpenSheet()
        vm.onItemAmount("10000")
        vm.onItemCategory(food)
        vm.onAddItem()
        vm.uiState.await { it.items.size == 1 }
        vm.save()
        assertEquals(emptyList<Long>(), vm.saved.awaitSaved())
        assertEquals(71_850L, balance(cash))
        val second = single(null, id)
        second.uiState.await { it.step == ReconcileStep.SETTLE }
        second.deleteAdjustment()
        second.uiState.await { it.isGone }
        assertEquals(74_300L, balance(cash))
        single(null, id).uiState.await { it.isGone }
        Unit
    }

    @Test fun `több számla - közös kategória, egyedi beállítás, kihagyott számla`() = runBlocking {
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "71850")
        vm.onAmountChange(euro, "250,00")
        assertEquals(2, vm.uiState.await { it.canContinue && it.filled.size == 2 }.differing)
        vm.onContinue()
        vm.onCommon(food)
        var state = vm.uiState.await { it.step == ReconcileStep.SETTLE && it.common != null }
        // A közös (kiadási) kategória a többletre nem vonatkozik.
        assertEquals(listOf("Élelmiszer", null), state.filled.map { it.target?.name })
        vm.onOpenPicker(euro)
        assertEquals(listOf("Fizetés"), vm.uiState.await { it.picker != null }.picker?.categories?.map { it.name })
        vm.onPick(salary)
        state = vm.uiState.await { it.picker == null && it.filled.last().target != null }
        assertEquals(listOf("Élelmiszer", "Fizetés"), state.filled.map { it.target?.name })
        vm.save()
        val ids = vm.saved.awaitSaved()
        assertEquals(2, ids.size)
        assertEquals(listOf(71_850L, 612_480L, 25_000L), listOf(cash, bank, euro).map { balance(it) })
        assertEquals(TransactionType.INCOME, rows(euro).single().type)
        val undo = ReconcileUndoViewModel(repository).also { viewModels += it }
        undo.undo(ids)
        withTimeout(TIMEOUT) { db.transactionDao().observeForAccount(cash).first { it.isEmpty() } }
        assertEquals(84_300L, balance(cash))
    }

    @Test fun `több számla - ha minden egyezik, rögtön ment, hibás mezővel nem enged tovább`() = runBlocking {
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "84300")
        vm.onAmountChange(euro, "1,234")
        assertFalse(vm.uiState.await { s -> s.rows.any { it.amountError } }.canContinue)
        vm.onAmountChange(euro, "")
        vm.uiState.await { it.canContinue }
        vm.onContinue()
        assertEquals(1, vm.saved.awaitSaved().size)
        assertEquals(0, rows(cash).size)
    }

    @Test fun `jövőbeli tétel jelzése`() = runBlocking {
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE, date = today.plusDays(7), amountMinor = 500, currencyCode = "HUF",
                accountId = cash, accountAmountMinor = 500, categoryId = food,
            ),
        )
        val state = single().uiState.await { !it.isLoading }
        assertEquals(1, state.futureCount)
        assertEquals("84\u00A0300\u00A0Ft", state.expectedText)
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}

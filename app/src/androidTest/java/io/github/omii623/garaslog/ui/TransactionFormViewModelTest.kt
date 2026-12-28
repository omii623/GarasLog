package io.github.omii623.garaslog.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.TestDb
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.session.SessionDefaults
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.transaction.TransactionFormViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Bevétel / kiadás űrlap: ellenőrzés, mentés, szerkesztés – memóriabeli adatbázissal. */
@RunWith(AndroidJUnit4::class)
class TransactionFormViewModelTest {

    private lateinit var db: CashDatabase
    private var accountId = 0L
    private var categoryId = 0L

    @Before
    fun setUp() = runBlocking {
        db = TestDb.inMemory()
        val (a, c) = TestDb.seedBasics(db)
        accountId = a
        categoryId = c
    }

    @After
    fun tearDown() = db.close()

    private fun viewModel(
        editId: Long? = null,
        defaults: SessionDefaults? = null,
        type: TransactionType = TransactionType.EXPENSE,
    ) = TransactionFormViewModel(
        type,
        editId,
        AccountRepository(db),
        CategoryRepository(db),
        CurrencyRepository(db.currencyDao(), db.exchangeRateDao()),
        TransactionRepository(db.transactionDao()),
        sessionDefaults = defaults,
    )

    /** Egy második (nem az első) HUF számla. */
    private suspend fun secondAccount(): Long =
        db.accountDao().insert(AccountEntity(name = "Bankszámla", currencyCode = "HUF", color = 0xFF0000FF, icon = "bank", sortOrder = 1))

    /** Új kiadás mentése a megadott számlára (null: az űrlap alapértelmezett számlája). */
    private suspend fun saveExpense(defaults: SessionDefaults?, accountId: Long? = null, amount: String = "1000") = coroutineScope {
        val vm = viewModel(defaults = defaults)
        val job = keepSubscribed(vm.uiState)
        vm.uiState.awaitState { !it.isLoading }
        accountId?.let { id ->
            vm.onAccountSelect(id)
            vm.uiState.awaitState { it.account?.id == id }
        }
        vm.onAmountChange(amount)
        vm.onCategorySelect(categoryId)
        vm.uiState.awaitState { it.draft != null }
        vm.save()
        vm.uiState.awaitState { it.isSaved }
        job.cancel()
    }

    private suspend fun transactions() = db.transactionDao().observeRecent(10).first()

    @Test
    fun betoltes_utan_a_szamla_es_a_penznem_elotoltve() = runBlocking {
        val vm = viewModel()
        val state = vm.uiState.awaitState { !it.isLoading }
        assertEquals(accountId, state.account?.id)
        assertEquals("HUF", state.currency?.code)
        assertEquals(listOf(categoryId), state.categories.map { it.id })
        assertNull(state.draft)
    }

    @Test
    fun hianyos_urlap_nem_ment_hanem_hibat_mutat() = runBlocking {
        val vm = viewModel()
        val job = keepSubscribed(vm.uiState)
        vm.uiState.awaitState { !it.isLoading }

        vm.save() // se összeg, se kategória
        val state = vm.uiState.awaitState { it.amountError }
        assertTrue(state.categoryError)
        assertFalse(state.isSaved)

        vm.onAmountChange("abc")
        vm.onCategorySelect(categoryId)
        vm.save()
        assertTrue(vm.uiState.awaitState { it.selectedCategoryId == categoryId }.amountError)
        assertTrue(transactions().isEmpty())
        job.cancel()
    }

    @Test
    fun ervenyes_kiadas_mentese() = runBlocking {
        val vm = viewModel()
        val job = keepSubscribed(vm.uiState)
        vm.uiState.awaitState { !it.isLoading }
        val date = LocalDate.of(2026, 3, 14)

        vm.onAmountChange("12 500")
        vm.onCategorySelect(categoryId)
        vm.onDateSelect(date)
        vm.onNoteChange("  bevásárlás  ")
        // A piszkozat már az összeg és a kategória után létrejön: a dátumot és a megjegyzést is meg kell várni.
        vm.uiState.awaitState { it.draft != null && it.date == date && it.note.isNotEmpty() }
        vm.save()
        vm.uiState.awaitState { it.isSaved }

        val tx = db.transactionDao().getById(transactions().single().id)!!
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(12_500L, tx.amountMinor)
        assertEquals(12_500L, tx.accountAmountMinor)
        assertEquals("HUF", tx.currencyCode)
        assertEquals(accountId, tx.accountId)
        assertEquals(categoryId, tx.categoryId)
        assertEquals(date, tx.date)
        assertEquals("bevásárlás", tx.note) // levágva
        job.cancel()
    }

    @Test
    fun szerkesztes_betolti_es_frissiti_a_tetelt() = runBlocking {
        val create = viewModel()
        val createJob = keepSubscribed(create.uiState)
        create.uiState.awaitState { !it.isLoading }
        create.onAmountChange("1000")
        create.onCategorySelect(categoryId)
        create.uiState.awaitState { it.draft != null }
        create.save()
        create.uiState.awaitState { it.isSaved }
        createJob.cancel()
        val id = transactions().single().id

        val edit = viewModel(editId = id)
        val job = keepSubscribed(edit.uiState)
        val loaded = edit.uiState.awaitState { !it.isLoading }
        assertTrue(loaded.isEditing)
        assertEquals("1000", loaded.amountText)
        assertEquals(categoryId, loaded.selectedCategoryId)

        edit.onAmountChange("2000")
        edit.uiState.awaitState { it.draft?.amountMinor == 2_000L }
        edit.save()
        edit.uiState.awaitState { it.isSaved }
        assertEquals(2_000L, db.transactionDao().getById(id)!!.amountMinor)
        assertEquals(1, transactions().size)
        job.cancel()
    }

    @Test
    fun torles_szerkeszteskor() = runBlocking {
        val create = viewModel()
        val createJob = keepSubscribed(create.uiState)
        create.uiState.awaitState { !it.isLoading }
        create.onAmountChange("500")
        create.onCategorySelect(categoryId)
        create.uiState.awaitState { it.draft != null }
        create.save()
        create.uiState.awaitState { it.isSaved }
        createJob.cancel()

        val edit = viewModel(editId = transactions().single().id)
        val job = keepSubscribed(edit.uiState)
        edit.uiState.awaitState { !it.isLoading }
        edit.delete()
        edit.uiState.awaitState { it.isSaved }
        assertTrue(transactions().isEmpty())
        job.cancel()
    }

    // ------------------------------------------------------------------ számla megjegyzése az app futása alatt

    @Test
    fun valasztott_szamla_a_kovetkezo_uj_tetel_alapertelmezese() = runBlocking {
        val second = secondAccount()
        val defaults = SessionDefaults()
        assertEquals(accountId, viewModel(defaults = defaults).uiState.awaitState { !it.isLoading }.account?.id)

        saveExpense(defaults, accountId = second)
        assertEquals(second, defaults.lastTransactionAccountId)

        // A következő új kiadás és bevétel is a második számlával indul.
        assertEquals(second, viewModel(defaults = defaults).uiState.awaitState { !it.isLoading }.account?.id)
        val income = viewModel(defaults = defaults, type = TransactionType.INCOME)
        assertEquals(second, income.uiState.awaitState { !it.isLoading }.account?.id)

        // Alapértelmezett számlával mentve is megmarad.
        saveExpense(defaults)
        assertEquals(second, db.transactionDao().getById(transactions().maxOf { it.id })!!.accountId)
    }

    @Test
    fun ujrainditas_utan_ismet_az_elso_szamla() = runBlocking {
        val second = secondAccount()
        val defaults = SessionDefaults()
        saveExpense(defaults, accountId = second)

        defaults.reset() // az app új indítása (MainActivity)
        assertEquals(accountId, viewModel(defaults = defaults).uiState.awaitState { !it.isLoading }.account?.id)
    }

    @Test
    fun kivalasztas_mentes_nelkul_nem_jegyzodik_meg() = runBlocking {
        val second = secondAccount()
        val defaults = SessionDefaults()
        val vm = viewModel(defaults = defaults)
        vm.uiState.awaitState { !it.isLoading }
        vm.onAccountSelect(second)
        vm.uiState.awaitState { it.account?.id == second }
        assertNull(defaults.lastTransactionAccountId)
    }

    @Test
    fun szerkesztes_nem_irja_at_a_megjegyzett_szamlat() = runBlocking {
        val second = secondAccount()
        val defaults = SessionDefaults()
        saveExpense(null, accountId = accountId) // meglévő tétel az első számlán
        val id = transactions().single().id
        defaults.lastTransactionAccountId = second

        val edit = viewModel(editId = id, defaults = defaults)
        val job = keepSubscribed(edit.uiState)
        // Szerkesztésnél a tétel saját számlája látszik, nem a megjegyzett.
        assertEquals(accountId, edit.uiState.awaitState { !it.isLoading }.account?.id)
        edit.onAmountChange("3000")
        edit.uiState.awaitState { it.draft?.amountMinor == 3_000L }
        edit.save()
        edit.uiState.awaitState { it.isSaved }
        job.cancel()
        assertEquals(second, defaults.lastTransactionAccountId)
    }

    @Test
    fun archivalt_megjegyzett_szamla_helyett_az_elso() = runBlocking {
        val second = secondAccount()
        val defaults = SessionDefaults()
        saveExpense(defaults, accountId = second)
        AccountRepository(db).setArchived(second, true)
        assertEquals(accountId, viewModel(defaults = defaults).uiState.awaitState { !it.isLoading }.account?.id)
    }
}

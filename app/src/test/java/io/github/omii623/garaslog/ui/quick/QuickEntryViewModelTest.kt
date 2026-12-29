package io.github.omii623.garaslog.ui.quick

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** A gyors rögzítés ablaka valódi (memóriabeli) adatbázissal: mi kerül a könyvelésbe, és mi nem. */
@RunWith(AndroidJUnit4::class)
class QuickEntryViewModelTest : ReconcileTestBase() {
    private val defaultAccount = MutableStateFlow<Long?>(null)
    private val widgetAccounts = MutableStateFlow(emptyMap<WidgetButton, Long>())
    private var now: LocalDate = today

    private suspend fun open(type: TransactionType = TransactionType.EXPENSE, widgetId: Int? = null): QuickEntryViewModel {
        val vm = QuickEntryViewModel(accounts, categories, currencies, transactions, defaultAccount, widgetAccounts) { now }.watched()
        vm.start(type, widgetId)
        vm.uiState.await { !it.isLoading && it.type == type && it.categories.isNotEmpty() }
        return vm
    }

    private suspend fun QuickEntryViewModel.type(digits: String) {
        onDigits(digits)
        uiState.await { it.hasAmount }
    }

    private suspend fun QuickEntryViewModel.awaitSaved(): SavedQuickEntry = checkNotNull(uiState.await { it.saved != null && !it.isSaving }.saved)

    private suspend fun stored(id: Long): TransactionEntity = checkNotNull(transactions.get(id))

    @Test fun `összeg után a kategória azonnal ment`() = runBlocking {
        val vm = open()
        vm.type("2490")
        vm.onCategory(food)
        val saved = vm.awaitSaved()
        val tx = stored(saved.id)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(2_490L, tx.amountMinor)
        assertEquals(2_490L, tx.accountAmountMinor)
        assertEquals(cash, tx.accountId)
        assertEquals("HUF", tx.currencyCode)
        assertEquals(food, tx.categoryId)
        assertNull(tx.subcategoryId)
        assertEquals(today, tx.date)
        assertEquals("−2\u00A0490\u00A0Ft", saved.amountText)
        assertEquals(84_300L - 2_490, balance(cash))
    }

    @Test fun `kategória előbb - csak a Mentés gomb ment`() = runBlocking {
        val vm = open()
        vm.onCategory(food)
        vm.uiState.await { it.selectedCategoryId == food }
        vm.type("890")
        assertTrue(vm.uiState.await { it.canSave }.saved == null)
        assertTrue(rows(cash).isEmpty())
        vm.save()
        assertEquals(890L, stored(vm.awaitSaved().id).amountMinor)
    }

    @Test fun `kijelölt kategória cseréje nem ment`() = runBlocking {
        val leisure = db.categoryDao().insert(CategoryEntity(name = "Szórakozás", type = CategoryType.EXPENSE, icon = "fun", color = 0))
        val vm = open()
        vm.uiState.await { it.categories.size == 2 }
        vm.onCategory(food)
        vm.type("890")
        vm.onCategory(leisure)
        assertNull(vm.uiState.await { it.selectedCategoryId == leisure }.saved)
        assertTrue(rows(cash).isEmpty())
    }

    @Test fun `összeg vagy kategória nélkül nem ment`() = runBlocking {
        val vm = open()
        vm.save()
        vm.onCategory(food)
        vm.onDigits("000")
        vm.save()
        assertFalse(vm.uiState.await { it.selectedCategoryId == food }.canSave)
        assertTrue(rows(cash).isEmpty())
    }

    @Test fun `gyors dupla koppintás egy tételt vesz fel`() = runBlocking {
        val vm = open()
        vm.type("500")
        vm.onCategory(food)
        vm.onCategory(food)
        vm.save()
        vm.awaitSaved()
        vm.save()
        vm.onCategory(food)
        assertEquals(1, rows(cash).size)
    }

    @Test fun `bevétel bevételi kategóriával, növeli az egyenleget`() = runBlocking {
        val vm = open(TransactionType.INCOME)
        assertEquals(listOf("Fizetés"), vm.uiState.value.categories.map { it.name })
        vm.type("1000")
        vm.onCategory(salary)
        val saved = vm.awaitSaved()
        assertEquals(TransactionType.INCOME, stored(saved.id).type)
        assertEquals("+1\u00A0000\u00A0Ft", saved.amountText)
        assertEquals(85_300L, balance(cash))
    }

    @Test fun `alkategória utólag, újra koppintva törlődik`() = runBlocking {
        val vm = open()
        vm.type("300")
        vm.onCategory(food)
        val saved = vm.awaitSaved()
        assertEquals(listOf("Piac"), saved.subcategories.map { it.name })
        vm.onSubcategory(market)
        vm.uiState.await { it.saved?.selectedSubcategoryId == market && !it.isSaving }
        assertEquals(market, stored(saved.id).subcategoryId)
        vm.onSubcategory(market)
        vm.uiState.await { it.saved?.selectedSubcategoryId == null && !it.isSaving }
        assertNull(stored(saved.id).subcategoryId)
        assertEquals(1, rows(cash).size)
    }

    @Test fun `alkategória választása nem írja vissza a közben máshol módosított összeget`() = runBlocking {
        val vm = open()
        vm.type("300")
        vm.onCategory(food)
        val id = vm.awaitSaved().id
        transactions.updateIncomeOrExpense(id, stored(id).copy(amountMinor = 999, accountAmountMinor = 999, note = "piac"))
        vm.onSubcategory(market)
        vm.uiState.await { it.saved?.selectedSubcategoryId == market && !it.isSaving }
        assertEquals(999L, stored(id).amountMinor)
        assertEquals("piac", stored(id).note)
        assertEquals(market, stored(id).subcategoryId)
    }

    @Test fun `közben más kategóriába tett tétel nem kap idegen alkategóriát`() = runBlocking {
        val leisure = db.categoryDao().insert(CategoryEntity(name = "Szórakozás", type = CategoryType.EXPENSE, icon = "fun", color = 0))
        val vm = open()
        vm.type("300")
        vm.onCategory(food)
        val id = vm.awaitSaved().id
        transactions.updateIncomeOrExpense(id, stored(id).copy(categoryId = leisure))
        vm.onSubcategory(market)
        assertTrue(vm.uiState.await { it.failed }.saved != null)
        assertNull(stored(id).subcategoryId)
    }

    @Test fun `visszavonás törli a tételt, az összeg marad`() = runBlocking {
        val earlier = expense(1_000)
        val vm = open()
        vm.type("300")
        vm.onCategory(food)
        val id = vm.awaitSaved().id
        vm.undo()
        val state = vm.uiState.await { it.saved == null && !it.isSaving }
        assertNull(transactions.get(id))
        assertNotNull(transactions.get(earlier))
        assertEquals("−300\u00A0Ft", state.amountText)
        assertNull(state.selectedCategoryId)
        vm.onCategory(food)
        assertEquals(300L, stored(vm.awaitSaved().id).amountMinor)
    }

    @Test fun `eurós alapszámla - vesszővel, a számla pénznemében`() = runBlocking {
        defaultAccount.value = euro
        val vm = open()
        vm.onDigits("12")
        vm.onComma()
        vm.onDigits("5")
        vm.uiState.await { it.amountText == "−12,5\u00A0€" }
        vm.onCategory(food)
        val tx = stored(vm.awaitSaved().id)
        assertEquals(1_250L, tx.amountMinor)
        assertEquals("EUR", tx.currencyCode)
        assertEquals(euro, tx.accountId)
        assertNull(tx.rateToAccount)
    }

    @Test fun `számlaváltáskor a beírt összeg az új pénznemre kerekítve mentődik`() = runBlocking {
        defaultAccount.value = euro
        val vm = open()
        vm.onDigits("12")
        vm.onComma()
        vm.onDigits("50")
        vm.onAccount(bank)
        assertEquals("13\u00A0Ft", vm.uiState.await { it.amountText == "−12,50\u00A0Ft" }.roundedText)
        vm.onCategory(food)
        val saved = vm.awaitSaved()
        assertEquals("−13\u00A0Ft", saved.amountText)
        val tx = stored(saved.id)
        assertEquals(13L, tx.amountMinor)
        assertEquals(bank, tx.accountId)
    }

    @Test fun `archivált alapszámla helyett az első aktív`() = runBlocking {
        defaultAccount.value = bank
        accounts.setArchived(bank, true)
        assertEquals(cash, open().uiState.value.account?.id)
    }

    @Test fun `a widget gombjához választott számlára ment, nem az alapszámlára`() = runBlocking {
        defaultAccount.value = cash
        widgetAccounts.value = mapOf(WidgetButton(7, TransactionType.EXPENSE) to bank)
        val vm = open(widgetId = 7)
        assertEquals(bank, vm.uiState.value.account?.id)
        vm.type("500")
        vm.onCategory(food)
        assertEquals(bank, stored(vm.awaitSaved().id).accountId)
    }

    @Test fun `más widgetről és parancsikonról az alapszámlával nyílik`() = runBlocking {
        defaultAccount.value = cash
        widgetAccounts.value = mapOf(WidgetButton(7, TransactionType.EXPENSE) to bank)
        assertEquals(cash, open(widgetId = 8).uiState.value.account?.id)
        assertEquals(cash, open().uiState.value.account?.id)
    }

    @Test fun `a widget két gombja a saját számlájával nyílik`() = runBlocking {
        widgetAccounts.value = mapOf(WidgetButton(7, TransactionType.EXPENSE) to cash, WidgetButton(7, TransactionType.INCOME) to bank)
        assertEquals(cash, open(TransactionType.EXPENSE, widgetId = 7).uiState.value.account?.id)
        assertEquals(bank, open(TransactionType.INCOME, widgetId = 7).uiState.value.account?.id)
    }

    @Test fun `az ablakban választott számla megelőzi a widgetét`() = runBlocking {
        widgetAccounts.value = mapOf(WidgetButton(7, TransactionType.EXPENSE) to bank)
        val vm = open(widgetId = 7)
        vm.onAccount(cash)
        assertEquals(cash, vm.uiState.await { it.account?.id == cash }.account?.id)
    }

    @Test fun `a widget archivált számlája helyett az alapszámla`() = runBlocking {
        defaultAccount.value = bank
        widgetAccounts.value = mapOf(WidgetButton(7, TransactionType.EXPENSE) to euro)
        accounts.setArchived(euro, true)
        assertEquals(bank, open(widgetId = 7).uiState.value.account?.id)
    }

    @Test fun `éjfél után mentve az új nap számít, a választott nap marad`() = runBlocking {
        val vm = open()
        vm.type("100")
        now = today.plusDays(1)
        vm.onCategory(food)
        assertEquals(today.plusDays(1), stored(vm.awaitSaved().id).date)

        vm.start(TransactionType.EXPENSE)
        vm.uiState.await { it.saved == null && !it.hasAmount }
        vm.onDate(today.minusDays(3))
        vm.type("100")
        vm.onCategory(food)
        assertEquals(today.minusDays(3), stored(vm.awaitSaved().id).date)
    }

    @Test fun `adatbázishibánál nincs Mentve kártya, az összeg marad, és újra lehet próbálni`() = runBlocking {
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail BEFORE INSERT ON transactions BEGIN SELECT RAISE(ABORT, 'teszthiba'); END")
        val vm = open()
        vm.type("450")
        vm.onCategory(food)
        val state = vm.uiState.await { it.failed }
        assertNull(state.saved)
        assertEquals("−450\u00A0Ft", state.amountText)
        assertTrue(state.canSave)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail")
        vm.save()
        assertEquals(450L, stored(vm.awaitSaved().id).amountMinor)
    }

    @Test fun `számla nélkül szól, nem ment`() = runBlocking {
        listOf(cash, bank, euro).forEach { accounts.setArchived(it, true) }
        val vm = QuickEntryViewModel(accounts, categories, currencies, transactions, defaultAccount) { now }.watched()
        vm.uiState.await { it.noAccount }
        vm.onDigits("100")
        vm.onCategory(food)
        assertNull(vm.uiState.value.saved)
    }
}

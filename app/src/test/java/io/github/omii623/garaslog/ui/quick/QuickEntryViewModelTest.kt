package io.github.omii623.garaslog.ui.quick

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.FavoriteRepository
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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
    private val favorites = FavoriteRepository(db)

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

    @Test fun `kitöltve sem ment magától, csak a Mentés gombra`() = runBlocking {
        val leisure = db.categoryDao().insert(CategoryEntity(name = "Szórakozás", type = CategoryType.EXPENSE, icon = "fun", color = 0))
        val vm = open()
        vm.uiState.await { it.categories.size == 2 }
        vm.type("2490")
        vm.onCategory(leisure)
        assertNull(vm.uiState.await { it.canSave }.saved)
        assertTrue(rows(cash).isEmpty())
        vm.save()
        val saved = vm.awaitSaved()
        val tx = stored(saved.id)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(2_490L, tx.amountMinor)
        assertEquals(2_490L, tx.accountAmountMinor)
        assertEquals(cash, tx.accountId)
        assertEquals("HUF", tx.currencyCode)
        assertEquals(leisure, tx.categoryId)
        assertNull(tx.subcategoryId)
        assertEquals(today, tx.date)
        assertEquals("−2\u00A0490\u00A0Ft", saved.amountText)
        assertEquals(84_300L - 2_490, balance(cash))
    }

    @Test fun `alkategória - a kategória után jön, és a Mentés gombra kerül a tételbe`() = runBlocking {
        val vm = open()
        vm.type("2490")
        assertTrue(vm.uiState.value.subcategories.isEmpty())
        vm.onCategory(food)
        val state = vm.uiState.await { it.subcategories.isNotEmpty() }
        assertEquals(listOf("Piac"), state.subcategories.map { it.name })
        vm.onSubcategory(market)
        assertNull(vm.uiState.await { it.selectedSubcategoryId == market }.saved)
        assertTrue(rows(cash).isEmpty())
        vm.save()
        val saved = vm.awaitSaved()
        assertEquals("Piac", saved.subcategoryName)
        assertEquals(market, stored(saved.id).subcategoryId)
        assertEquals(food, stored(saved.id).categoryId)
    }

    @Test fun `alkategória összeg előtt - csak kijelöl, újra koppintva törli`() = runBlocking {
        val vm = open()
        vm.onCategory(food)
        vm.onSubcategory(market)
        assertNull(vm.uiState.await { it.selectedSubcategoryId == market }.missing)
        vm.onSubcategory(market)
        vm.uiState.await { it.selectedSubcategoryId == null }
        vm.type("890")
        vm.save()
        assertNull(stored(vm.awaitSaved().id).subcategoryId)
    }

    @Test fun `a kategória elengedése után újra lehet választani, az összeg marad`() = runBlocking {
        val vm = open()
        vm.type("890")
        vm.onCategory(food)
        vm.uiState.await { it.selectedCategoryId == food }
        vm.onClearCategory()
        val state = vm.uiState.await { it.selectedCategoryId == null }
        assertTrue(state.subcategories.isEmpty())
        assertEquals("−890\u00A0Ft", state.amountText)
        vm.onCategory(food)
        vm.onSubcategory(market)
        vm.save()
        assertEquals(890L, stored(vm.awaitSaved().id).amountMinor)
    }

    @Test fun `másik kategóriánál az alkategória törlődik`() = runBlocking {
        val leisure = db.categoryDao().insert(CategoryEntity(name = "Szórakozás", type = CategoryType.EXPENSE, icon = "fun", color = 0))
        val vm = open()
        vm.uiState.await { it.categories.size == 2 }
        vm.onCategory(food)
        vm.onSubcategory(market)
        vm.onCategory(leisure)
        val state = vm.uiState.await { it.selectedCategoryId == leisure }
        assertNull(state.selectedSubcategoryId)
        assertTrue(state.subcategories.isEmpty())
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
        vm.save() // az első mentés még fut
        vm.awaitSaved()
        vm.save() // a kártya már látszik
        assertEquals(1, rows(cash).size)
    }

    @Test fun `bevétel bevételi kategóriával, növeli az egyenleget`() = runBlocking {
        val vm = open(TransactionType.INCOME)
        assertEquals(listOf("Fizetés"), vm.uiState.value.categories.map { it.name })
        vm.type("1000")
        vm.onCategory(salary)
        vm.save()
        val saved = vm.awaitSaved()
        assertEquals(TransactionType.INCOME, stored(saved.id).type)
        assertEquals("+1\u00A0000\u00A0Ft", saved.amountText)
        assertEquals(85_300L, balance(cash))
    }

    @Test fun `visszavonás törli a tételt, a kitöltött adatok maradnak`() = runBlocking {
        val earlier = expense(1_000)
        val vm = open()
        vm.type("300")
        vm.onCategory(food)
        vm.save()
        val id = vm.awaitSaved().id
        vm.undo()
        val state = vm.uiState.await { it.saved == null && !it.isSaving }
        assertNull(transactions.get(id))
        assertNotNull(transactions.get(earlier))
        assertEquals("−300\u00A0Ft", state.amountText)
        assertEquals(food, state.selectedCategoryId)
        vm.save()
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
        vm.save()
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
        vm.uiState.await { it.amountText == "−12,50\u00A0Ft" }
        vm.onCategory(food)
        vm.save()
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
        vm.save()
        assertEquals(bank, stored(vm.awaitSaved().id).accountId)
    }

    @Test fun `más widgetről és parancsikonról az alapszámlával nyílik`() = runBlocking {
        defaultAccount.value = cash
        widgetAccounts.value = mapOf(WidgetButton(7, TransactionType.EXPENSE) to bank)
        assertEquals(cash, open(widgetId = 8).uiState.value.account?.id)
        assertEquals(cash, open().uiState.value.account?.id)
    }

    @Test fun `hiányos mentésnél kiírja, mi hiányzik, a következő koppintásig`() = runBlocking {
        val vm = open()
        vm.save()
        assertEquals(QuickMissing.BOTH, vm.uiState.await { it.missing != null }.missing)
        vm.onDigits("5")
        assertNull(vm.uiState.await { it.hasAmount }.missing)
        vm.save()
        assertEquals(QuickMissing.CATEGORY, vm.uiState.await { it.missing != null }.missing)
        vm.onCategory(food)
        vm.save()
        assertNull(vm.awaitSaved().subcategoryName)
        assertNull(vm.uiState.value.missing)
    }

    @Test fun `előbb a kategória - ez még nem hiba, csak a Mentés gombnál`() = runBlocking {
        val vm = open()
        vm.onCategory(food)
        assertNull(vm.uiState.await { it.selectedCategoryId == food }.missing)
        vm.save()
        assertEquals(QuickMissing.AMOUNT, vm.uiState.await { it.missing != null }.missing)
        assertNull(vm.uiState.value.saved)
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
        vm.save()
        assertEquals(today.plusDays(1), stored(vm.awaitSaved().id).date)

        vm.start(TransactionType.EXPENSE)
        vm.uiState.await { it.saved == null && !it.hasAmount }
        vm.onDate(today.minusDays(3))
        vm.type("100")
        vm.onCategory(food)
        vm.save()
        assertEquals(today.minusDays(3), stored(vm.awaitSaved().id).date)
    }

    @Test fun `adatbázishibánál nincs Mentve kártya, az összeg marad, és újra lehet próbálni`() = runBlocking {
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail BEFORE INSERT ON transactions BEGIN SELECT RAISE(ABORT, 'teszthiba'); END")
        val vm = open()
        vm.type("450")
        vm.onCategory(food)
        vm.save()
        val state = vm.uiState.await { it.failed }
        assertNull(state.saved)
        assertEquals("−450\u00A0Ft", state.amountText)
        assertTrue(state.canSave)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail")
        vm.save()
        assertEquals(450L, stored(vm.awaitSaved().id).amountMinor)
    }

    /** @param change mi történik a kedvenc felvétele és a rákoppintás között */
    private suspend fun openFavorite(favorite: FavoriteEntity = coffee(), change: suspend (Long) -> Unit = {}): QuickEntryViewModel {
        val id = favorites.save(favorite)
        change(id)
        val vm = QuickEntryViewModel(accounts, categories, currencies, transactions, defaultAccount, widgetAccounts, favorites::get) { now }.watched()
        vm.start(TransactionType.EXPENSE, favoriteId = id)
        vm.uiState.await { !it.isLoading }
        return vm
    }

    private fun coffee() = FavoriteEntity(
        name = "Kávé", type = TransactionType.EXPENSE, categoryId = food, subcategoryId = market, accountId = bank, amountMinor = 890, currencyCode = "HUF",
    )

    @Test fun `kedvenc - kitöltve nyílik, de csak a Mentés gomb ment`() = runBlocking {
        defaultAccount.value = cash
        val vm = openFavorite()
        val state = vm.uiState.value
        assertEquals("−890\u00A0Ft", state.amountText)
        assertEquals(food, state.selectedCategoryId)
        assertEquals(market, state.selectedSubcategoryId)
        assertEquals(bank, state.account?.id)
        assertTrue(state.canSave)
        assertTrue(rows(bank).isEmpty())
        vm.save()
        val tx = stored(vm.awaitSaved().id)
        assertEquals(listOf(890L, bank, food, market), listOf(tx.amountMinor, tx.accountId, tx.categoryId, tx.subcategoryId))
    }

    @Test fun `kedvenc - a betöltés alatt nem látszik üres űrlap`() = runBlocking {
        val id = favorites.save(coffee())
        val gate = CompletableDeferred<Unit>()
        val slow: suspend (Long) -> FavoriteEntity? = {
            gate.await()
            favorites.get(it)
        }
        val vm = QuickEntryViewModel(accounts, categories, currencies, transactions, defaultAccount, widgetAccounts, slow) { now }.watched()
        vm.start(TransactionType.EXPENSE, favoriteId = id)
        val seen = mutableListOf<QuickEntryUiState>()

        @Suppress("InjectDispatcher") // minden közbülső állapotot látni kell
        val watching = launch(Dispatchers.Unconfined) { vm.uiState.collect { seen += it } }
        delay(200)
        assertTrue(seen.all { it.isLoading })
        gate.complete(Unit)
        vm.uiState.await { !it.isLoading }
        assertEquals("−890\u00A0Ft", seen.first { !it.isLoading }.amountText)
        watching.cancel()
    }

    @Test fun `kedvenc - bevételnél a bevételi kategóriák látszanak`() = runBlocking {
        val vm = openFavorite(FavoriteEntity(name = "Bér", type = TransactionType.INCOME, categoryId = salary))
        val state = vm.uiState.value
        assertEquals(TransactionType.INCOME, state.type)
        assertEquals(salary, state.selectedCategoryId)
        assertFalse(state.hasAmount)
    }

    @Test fun `kedvenc - az összeg folytatható és törölhető`() = runBlocking {
        val vm = openFavorite()
        vm.onBackspace()
        vm.uiState.await { it.amountText == "−89\u00A0Ft" }
        vm.onDigits("5")
        vm.uiState.await { it.amountText == "−895\u00A0Ft" }
        Unit
    }

    @Test fun `kedvenc - forgatás után a beírtak maradnak`() = runBlocking {
        val vm = openFavorite()
        vm.onDigits("5")
        vm.onSubcategory(market)
        vm.uiState.await { it.amountText == "−8\u00A0905\u00A0Ft" && it.selectedSubcategoryId == null }
        vm.start(TransactionType.EXPENSE, favoriteId = 1, onlyIfNew = true)
        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals("−8\u00A0905\u00A0Ft", state.amountText)
        assertNull(state.selectedSubcategoryId)
    }

    @Test fun `kedvenc - időközben törölve üres űrlap nyílik`() = runBlocking {
        val state = openFavorite { favorites.delete(it) }.uiState.value
        assertNull(state.selectedCategoryId)
        assertFalse(state.hasAmount)
        assertEquals(cash, state.account?.id)
    }

    @Test fun `kedvenc - archivált kategóriánál a kategória üres, az összeg marad`() = runBlocking {
        val state = openFavorite {
            expense(100)
            categories.deleteCategory(food)
        }.uiState.value
        assertNull(state.selectedCategoryId)
        assertNull(state.selectedSubcategoryId)
        assertEquals("−890\u00A0Ft", state.amountText)
        assertFalse(state.canSave)
    }

    @Test fun `kedvenc - archivált alkategória nem kerül a tételbe`() = runBlocking {
        val vm = openFavorite {
            val sub = checkNotNull(categories.getSubcategory(market))
            db.categoryDao().updateSubcategory(sub.copy(isArchived = true))
        }
        assertNull(vm.uiState.value.selectedSubcategoryId)
        vm.save()
        assertNull(stored(vm.awaitSaved().id).subcategoryId)
    }

    @Test fun `kedvenc - archivált számla helyett az alapszámla, az összeg azonos pénznemnél marad`() = runBlocking {
        defaultAccount.value = cash
        val state = openFavorite { accounts.setArchived(bank, true) }.uiState.value
        assertEquals(cash, state.account?.id)
        assertEquals("−890\u00A0Ft", state.amountText)
    }

    @Test fun `kedvenc - más pénznemű alapszámlánál az összeg üres, nem más pénznemben ugyanannyi`() = runBlocking {
        defaultAccount.value = euro
        val vm = openFavorite { accounts.setArchived(bank, true) }
        assertEquals(euro, vm.uiState.value.account?.id)
        assertEquals("0\u00A0€", vm.uiState.value.amountText)
        assertFalse(vm.uiState.value.canSave)
        vm.save()
        assertEquals(QuickMissing.AMOUNT, vm.uiState.await { it.missing != null }.missing)
        assertTrue(rows(euro).isEmpty())
    }

    @Test fun `kedvenc - az ablakban másik pénznemű számlára váltva sem lesz forintból euró`() = runBlocking {
        val vm = openFavorite()
        vm.onAccount(euro)
        assertFalse(vm.uiState.await { it.account?.id == euro }.hasAmount)
        vm.onAccount(cash)
        assertEquals("−890\u00A0Ft", vm.uiState.await { it.account?.id == cash }.amountText)
    }

    @Test fun `kedvenc - ha nem olvasható, üresen is lehet rögzíteni`() = runBlocking {
        val vm = QuickEntryViewModel(
            accounts, categories, currencies, transactions, defaultAccount, widgetAccounts, findFavorite = { error("teszthiba") },
        ).watched()
        vm.start(TransactionType.EXPENSE, favoriteId = 1)
        assertNull(vm.uiState.await { !it.isLoading }.selectedCategoryId)
    }

    @Test fun `kedvenc után új indítás tiszta lapot ad`() = runBlocking {
        val vm = openFavorite()
        vm.start(TransactionType.EXPENSE)
        val state = vm.uiState.await { !it.hasAmount }
        assertNull(state.selectedCategoryId)
    }

    @Test fun `számla nélkül szól, nem ment`() = runBlocking {
        listOf(cash, bank, euro).forEach { accounts.setArchived(it, true) }
        val vm = QuickEntryViewModel(accounts, categories, currencies, transactions, defaultAccount) { now }.watched()
        vm.uiState.await { it.noAccount }
        vm.onDigits("100")
        vm.onCategory(food)
        vm.save()
        assertTrue(vm.uiState.value.noAccount)
        assertNull(vm.uiState.value.saved)
        listOf(cash, bank, euro).forEach { assertTrue(rows(it).isEmpty()) }
    }
}

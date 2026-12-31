package io.github.omii623.garaslog.ui.favorite

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.repository.FavoriteRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.home.HomeViewModel
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A kedvencek listája és szerkesztője valódi (memóriabeli) adatbázissal. */
@RunWith(AndroidJUnit4::class)
class FavoriteViewModelsTest : ReconcileTestBase() {
    private val favorites = FavoriteRepository(db)
    private val defaultAccount = MutableStateFlow<Long?>(null)
    private val hidden = MutableStateFlow(false)

    private fun coffee() = FavoriteEntity(
        name = "Kávé", type = TransactionType.EXPENSE, categoryId = food, subcategoryId = market, accountId = bank, amountMinor = 890, currencyCode = "HUF",
    )

    private suspend fun edit(id: Long? = null): FavoriteEditViewModel {
        val vm = FavoriteEditViewModel(id, favorites, accounts, categories, currencies, defaultAccount)
        vm.watched(vm.uiState)
        vm.uiState.await { !it.isLoading && it.categories.isNotEmpty() }
        return vm
    }

    private suspend fun list(): FavoritesViewModel {
        val vm = FavoritesViewModel(favorites, currencies, hidden)
        vm.watched(vm.uiState)
        vm.uiState.await { !it.isLoading }
        return vm
    }

    private suspend fun FavoriteEditViewModel.saved(): FavoriteEntity {
        save()
        uiState.await { it.isDone }
        return db.favoriteDao().getAll().last()
    }

    @Test fun `névvel és kategóriával már menthető, számla és összeg nélkül`() = runBlocking {
        val vm = edit()
        vm.onName("  Kávé ")
        vm.onCategory(food)
        vm.uiState.await { it.name.isNotBlank() && it.selectedCategoryId == food }
        val saved = vm.saved()
        assertEquals(FavoriteEntity(id = saved.id, name = "Kávé", type = TransactionType.EXPENSE, categoryId = food), saved)
    }

    @Test fun `hiányos vagy hibás adatnál kiírja, mi a baj, és nem ment`() = runBlocking {
        val vm = edit()
        vm.onAmount("12,5")
        vm.uiState.await { it.amountText == "12,5" }
        vm.save()
        val state = vm.uiState.await { it.nameError }
        assertTrue(state.categoryError)
        assertTrue("forintnál nincs tizedes", state.amountError)
        assertTrue(db.favoriteDao().getAll().isEmpty())
    }

    @Test fun `az összeg a választott számla, annak híján az alapszámla pénznemében van`() = runBlocking {
        defaultAccount.value = euro
        val vm = edit()
        assertEquals("EUR", vm.uiState.await { it.currency?.code == "EUR" }.currency?.code)
        vm.onName("Ebéd")
        vm.onCategory(food)
        vm.onAmount("12,5")
        vm.uiState.await { it.amountText == "12,5" && it.selectedCategoryId == food }
        val saved = vm.saved()
        assertEquals(1_250L, saved.amountMinor)
        assertEquals("EUR", saved.currencyCode)
        assertNull("az alapszámla nem rögzül", saved.accountId)

        val onBank = edit(saved.id)
        onBank.onAccount(bank)
        assertEquals("", onBank.uiState.await { it.currency?.code == "HUF" }.amountText)
    }

    @Test fun `szerkesztésnél minden mező visszajön, és ugyanaz a kedvenc változik`() = runBlocking {
        val id = favorites.save(coffee())
        val vm = edit(id)
        val state = vm.uiState.value
        assertFalse(state.isNew)
        assertEquals(listOf("Kávé", "890"), listOf(state.name, state.amountText))
        assertEquals(listOf(food, market, bank), listOf(state.selectedCategoryId, state.selectedSubcategoryId, state.account?.id))
        vm.onAmount("")
        vm.onSubcategory(market)
        vm.onAccount(null)
        vm.uiState.await { it.amountText.isEmpty() && it.selectedSubcategoryId == null && it.account == null }
        assertEquals(coffee().copy(id = id, subcategoryId = null, accountId = null, amountMinor = null, currencyCode = null), vm.saved())
    }

    @Test fun `átnevezésnél az archivált számla és a most nem látszó összeg is megmarad`() = runBlocking {
        defaultAccount.value = euro
        val id = favorites.save(coffee())
        accounts.setArchived(bank, true)
        val vm = edit(id)
        val state = vm.uiState.await { it.currency?.code == "EUR" }
        assertNull(state.account)
        assertEquals("", state.amountText)
        vm.onName("Reggeli kávé")
        vm.uiState.await { it.name == "Reggeli kávé" }
        assertEquals(coffee().copy(id = id, name = "Reggeli kávé"), vm.saved())
    }

    @Test fun `más pénznemű számlát választva a régi összeg nem marad meg`() = runBlocking {
        val id = favorites.save(coffee())
        val vm = edit(id)
        vm.onAccount(euro)
        vm.uiState.await { it.account?.id == euro && it.amountText.isEmpty() }
        assertEquals(coffee().copy(id = id, accountId = euro, amountMinor = null, currencyCode = null), vm.saved())
    }

    @Test fun `típusváltáskor új kategóriát kell választani`() = runBlocking {
        val vm = edit(favorites.save(coffee()))
        vm.onType(TransactionType.INCOME)
        val state = vm.uiState.await { s -> s.categories.map { it.name } == listOf("Fizetés") }
        assertNull(state.selectedCategoryId)
        vm.onCategory(salary)
        vm.uiState.await { it.selectedCategoryId == salary }
        val saved = vm.saved()
        assertEquals(TransactionType.INCOME, saved.type)
        assertEquals(salary, saved.categoryId)
        assertNull(saved.subcategoryId)
    }

    @Test fun `archivált kategóriánál nincs kijelölve semmi, és új választása nélkül nem ment`() = runBlocking {
        val id = favorites.save(coffee())
        db.categoryDao().insert(CategoryEntity(name = "Szórakozás", type = CategoryType.EXPENSE, icon = "fun", color = 0))
        expense(100)
        categories.deleteCategory(food)
        val vm = edit(id)
        assertNull(vm.uiState.value.selectedCategoryId)
        vm.save()
        assertTrue(vm.uiState.await { it.categoryError }.categoryError)
    }

    @Test fun `törlés után bezárul, törölt kedvencet nem nyit meg`() = runBlocking {
        val id = favorites.save(coffee())
        val vm = edit(id)
        vm.delete()
        vm.uiState.await { it.isDone }
        assertNull(favorites.get(id))
        val gone = FavoriteEditViewModel(id, favorites, accounts, categories, currencies, defaultAccount)
        gone.watched(gone.uiState)
        assertTrue(gone.uiState.await { it.isDone }.isDone)
    }

    @Test fun `mentési hibánál nyitva marad a beírtakkal`() = runBlocking {
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail BEFORE INSERT ON favorites BEGIN SELECT RAISE(ABORT, 'teszthiba'); END")
        val vm = edit()
        vm.onName("Kávé")
        vm.onCategory(food)
        vm.uiState.await { it.name == "Kávé" && it.selectedCategoryId == food }
        vm.save()
        val state = vm.uiState.await { it.saveFailed }
        assertFalse(state.isDone)
        assertEquals("Kávé", state.name)
        vm.dismissSaveError()
        assertFalse(vm.uiState.await { !it.saveFailed }.isDone)
    }

    @Test fun `a lista részleteket és előjeles összeget mutat, elrejtve csillagokat`() = runBlocking {
        favorites.save(coffee())
        favorites.save(FavoriteEntity(name = "Vásárlás", type = TransactionType.EXPENSE, categoryId = food))
        val vm = list()
        val (first, second) = vm.uiState.value.items
        assertEquals("Élelmiszer · Piac · Bank", first.details)
        assertEquals("−890\u00A0Ft", first.amountText)
        assertNull(second.amountText)
        hidden.value = true
        val masked = vm.uiState.await { it.items.first().amountText != first.amountText }
        assertEquals(listOf(HomeViewModel.MASK, null), masked.items.map { it.amountText })
    }

    @Test fun `a lista sorrendje a nyilakkal változik, a szélén nem`() = runBlocking {
        val ids = listOf("A", "B", "C").map { favorites.save(coffee().copy(name = it)) }
        val vm = list()
        vm.move(ids[0], -1)
        vm.move(ids[2], 1)
        vm.move(ids[2], -1)
        val state = vm.uiState.await { s -> s.items.map { it.name } != listOf("A", "B", "C") }
        assertEquals(listOf("A", "C", "B"), state.items.map { it.name })
    }
}

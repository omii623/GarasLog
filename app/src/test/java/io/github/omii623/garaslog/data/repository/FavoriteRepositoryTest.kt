package io.github.omii623.garaslog.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.repository.CurrencyRepository.RemoveResult
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Kedvencek tárolása: sorrend, és mi történik velük, ha törlik azt, amire hivatkoznak. */
@RunWith(AndroidJUnit4::class)
class FavoriteRepositoryTest : ReconcileTestBase() {
    private val favorites = FavoriteRepository(db)

    private fun coffee() = FavoriteEntity(
        name = "Kávé", type = TransactionType.EXPENSE, categoryId = food, subcategoryId = market, accountId = cash, amountMinor = 890, currencyCode = "HUF",
    )

    private suspend fun names() = favorites.observe().first().map { it.favorite.name }

    @Test fun `az új a lista végére kerül, a szerkesztés nem mozdítja el, a sorrend átrendezhető`() = runBlocking {
        val first = favorites.save(coffee())
        val second = favorites.save(coffee().copy(name = "Ebéd"))
        val third = favorites.save(coffee().copy(name = "Parkolás"))
        assertEquals(listOf("Kávé", "Ebéd", "Parkolás"), names())
        assertEquals(second, favorites.save(coffee().copy(id = second, name = "Menü")))
        assertEquals(listOf("Kávé", "Menü", "Parkolás"), names())
        favorites.reorder(listOf(third, first, second))
        assertEquals(listOf("Parkolás", "Kávé", "Menü"), names())
        favorites.delete(first)
        assertEquals(listOf("Parkolás", "Menü"), names())
    }

    @Test fun `a listához a kategória, az alkategória és a számla neve is megjön`() = runBlocking {
        favorites.save(coffee())
        favorites.save(coffee().copy(subcategoryId = null, accountId = null))
        val (full, bare) = favorites.observe().first()
        assertEquals(listOf("Élelmiszer", "Piac", "Készpénz"), listOf(full.categoryName, full.subcategoryName, full.accountName))
        assertEquals(listOf("Élelmiszer", null, null), listOf(bare.categoryName, bare.subcategoryName, bare.accountName))
    }

    @Test fun `összeg csak pénznemmel együtt tárolható`() {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { favorites.save(coffee().copy(currencyCode = null)) } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { favorites.save(coffee().copy(amountMinor = null)) } }
    }

    @Test fun `a kategóriával együtt törlődik, és nem akadályozza a törlését`() = runBlocking {
        favorites.save(coffee())
        assertTrue(categories.deleteCategory(food))
        assertTrue(names().isEmpty())
    }

    @Test fun `használt kategória csak archiválódik, a kedvenc jelölve megmarad`() = runBlocking {
        favorites.save(coffee())
        expense(100)
        categories.deleteCategory(food)
        assertTrue(favorites.observe().first().single().categoryArchived)
    }

    @Test fun `törölt alkategória és számla kiürül a kedvencből, az összeg marad`() = runBlocking {
        val id = favorites.save(coffee())
        assertTrue(categories.deleteSubcategory(checkNotNull(categories.getSubcategory(market))))
        assertTrue(accounts.delete(cash))
        val left = checkNotNull(favorites.get(id))
        assertNull(left.subcategoryId)
        assertNull(left.accountId)
        assertEquals(890L, left.amountMinor)
        assertEquals("HUF", left.currencyCode)
    }

    @Test fun `ha a számla pénzneme megváltozik, a hozzá megadott összeg törlődik`() = runBlocking {
        val onCash = favorites.save(coffee())
        val onBank = favorites.save(coffee().copy(accountId = bank))
        accounts.save(AccountRepository.AccountDraft(cash, "Készpénz", "EUR", 0, 0, "cash"))
        assertNull(favorites.get(onCash)?.amountMinor)
        assertNull(favorites.get(onCash)?.currencyCode)
        assertEquals(890L, favorites.get(onBank)?.amountMinor)
    }

    @Test fun `csak kedvencben használt pénznem törölhető, pénznem nélküli összeg nem marad`() = runBlocking {
        assertTrue(currencies.addCurrency("USD"))
        val id = favorites.save(coffee().copy(accountId = null, amountMinor = 500, currencyCode = "USD"))
        assertEquals(RemoveResult.REMOVED, currencies.removeCurrency("USD", baseCurrency = "HUF"))
        val left = checkNotNull(favorites.get(id))
        assertNull(left.amountMinor)
        assertNull(left.currencyCode)
    }

    @Test fun `az összes adat törlése a kedvenceket is törli`() = runBlocking {
        favorites.save(coffee())
        db.clearAllTables()
        assertTrue(names().isEmpty())
    }
}

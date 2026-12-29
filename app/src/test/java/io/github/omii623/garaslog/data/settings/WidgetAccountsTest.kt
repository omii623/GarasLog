package io.github.omii623.garaslog.data.settings

import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Melyik widget melyik gombja melyik számlára rögzít. */
class WidgetAccountsTest {
    private val accounts = WidgetAccounts(InMemoryPreferencesStore())
    private val expense7 = WidgetButton(7, TransactionType.EXPENSE)
    private val income7 = WidgetButton(7, TransactionType.INCOME)
    private val expense8 = WidgetButton(8, TransactionType.EXPENSE)

    @Test fun `gombonként és widgetenként külön számla`() = runBlocking {
        accounts.set(expense7, 1)
        accounts.set(income7, 2)
        accounts.set(expense8, 3)
        assertEquals(mapOf(expense7 to 1L, income7 to 2L, expense8 to 3L), accounts.all.first())
    }

    @Test fun `az alapszámlára visszaállítva a választás törlődik`() = runBlocking {
        accounts.set(expense7, 1)
        accounts.set(expense7, null)
        assertEquals(emptyMap<WidgetButton, Long>(), accounts.all.first())
    }

    @Test fun `levett widget beállítása törlődik, a többié marad`() = runBlocking {
        accounts.set(expense7, 1)
        accounts.set(income7, 2)
        accounts.set(expense8, 3)
        accounts.remove(listOf(7))
        assertEquals(mapOf(expense8 to 3L), accounts.all.first())
    }

    @Test fun `új telefonon az új azonosítókhoz kerül, akkor is, ha a régi és az új átfed`() = runBlocking {
        accounts.set(expense7, 1)
        accounts.set(expense8, 3)
        accounts.move(mapOf(7 to 8, 8 to 9))
        assertEquals(mapOf(expense8 to 1L, WidgetButton(9, TransactionType.EXPENSE) to 3L), accounts.all.first())
    }
}

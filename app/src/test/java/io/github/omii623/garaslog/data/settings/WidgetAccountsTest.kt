package io.github.omii623.garaslog.data.settings

import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Melyik widget melyik gombja melyik számlára rögzít. */
class WidgetAccountsTest {
    private val store = InMemoryPreferencesStore()
    private val oldPhone = WidgetAccounts(store) { "régi" }
    private val accounts = WidgetAccounts(store) { "új" }
    private val expense7 = WidgetButton(7, TransactionType.EXPENSE)
    private val income7 = WidgetButton(7, TransactionType.INCOME)
    private val expense8 = WidgetButton(8, TransactionType.EXPENSE)

    @Test fun `gombonként és widgetenként külön számla`() = runBlocking {
        accounts.set(SINGLE, expense7, 1)
        accounts.set(SINGLE, income7, 2)
        accounts.set(SINGLE, expense8, 3)
        assertEquals(mapOf(expense7 to 1L, income7 to 2L, expense8 to 3L), accounts.all.first())
    }

    @Test fun `az alapszámlára visszaállítva a választás törlődik`() = runBlocking {
        accounts.set(SINGLE, expense7, 1)
        accounts.set(SINGLE, expense7, null)
        assertEquals(emptyMap<WidgetButton, Long>(), accounts.all.first())
    }

    @Test fun `levett widget beállítása törlődik, a többié marad`() = runBlocking {
        accounts.set(SINGLE, expense7, 1)
        accounts.set(SINGLE, income7, 2)
        accounts.set(SINGLE, expense8, 3)
        accounts.remove(listOf(7))
        assertEquals(mapOf(expense8 to 3L), accounts.all.first())
    }

    @Test fun `új telefonon az új azonosítókhoz kerül, akkor is, ha a régi és az új átfed`() = runBlocking {
        oldPhone.set(SINGLE, expense7, 1)
        oldPhone.set(SINGLE, expense8, 3)
        accounts.move(SINGLE, mapOf(7 to 8, 8 to 9))
        assertEquals(mapOf(expense8 to 1L, WidgetButton(9, TransactionType.EXPENSE) to 3L), accounts.all.first())
    }

    @Test fun `új telefonon a két widgetfajta külön kap új azonosítót, és nem írják felül egymást`() = runBlocking {
        val single = SINGLE to mapOf(7 to 8)
        val double = DOUBLE to mapOf(8 to 9)
        listOf(listOf(single, double), listOf(double, single)).forEach { order ->
            val store = InMemoryPreferencesStore()
            val old = WidgetAccounts(store) { "régi" }
            old.set(SINGLE, expense7, 1)
            old.set(DOUBLE, expense8, 3)
            val restored = WidgetAccounts(store) { "új" }
            order.forEach { (kind, ids) -> restored.move(kind, ids) }
            assertEquals(mapOf(expense8 to 1L, WidgetButton(9, TransactionType.EXPENSE) to 3L), restored.all.first())
        }
    }

    @Test fun `régi telefonról maradt választás nem ragad rá az új telefon azonos számú widgetjére`() = runBlocking {
        oldPhone.set(SINGLE, expense7, 1)
        assertEquals(emptyMap<WidgetButton, Long>(), accounts.all.first())
        // Más fajtájú widget ugyanazzal az azonosítóval: a saját választása érvényes, és vissza is állítható.
        accounts.set(DOUBLE, expense7, 3)
        assertEquals(mapOf(expense7 to 3L), accounts.all.first())
        accounts.set(DOUBLE, expense7, null)
        assertEquals(emptyMap<WidgetButton, Long>(), accounts.all.first())
    }

    @Test fun `a telepítés azonosítója megmarad, de másik telepítésnél más`() = runBlocking {
        val folder = Files.createTempDirectory("garaslog").toFile()
        val id = InstallationId(File(folder, "a/id")).get()
        assertEquals(id, InstallationId(File(folder, "a/id")).get())
        assertNotEquals(id, InstallationId(File(folder, "b/id")).get())
        folder.deleteRecursively()
        Unit
    }

    private companion object {
        const val SINGLE = "EXPENSE"
        const val DOUBLE = "EXPENSE_INCOME"
    }
}

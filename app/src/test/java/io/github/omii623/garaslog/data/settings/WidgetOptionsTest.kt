package io.github.omii623.garaslog.data.settings

import androidx.datastore.preferences.core.edit
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Az adatot mutató widgetek beállításai, és hogy mikor kerülhet ki összeg. */
class WidgetOptionsTest {
    private val store = InMemoryPreferencesStore()
    private val oldPhone = WidgetOptionsStore(store) { "régi" }
    private val options = WidgetOptionsStore(store) { "új" }
    private val sample = WidgetOptions(listOf("3", "EUR"), LOCK, countOnly = true)

    @Test fun `frissen kitett widgeten nincs összeg`() {
        assertFalse(WidgetOptions().showsAmounts(LOCK, hiddenInApp = false))
    }

    @Test fun `az appban elrejtett összeg a widgeten sem látszik`() {
        assertFalse(WidgetOptions(amounts = LOCK).showsAmounts(LOCK, hiddenInApp = true))
    }

    @Test fun `az engedély a zár állapotának változásával megszűnik`() {
        val open = WidgetOptions(amounts = LOCK)
        assertTrue(open.showsAmounts(LOCK, hiddenInApp = false))
        assertFalse(open.showsAmounts("másik", hiddenInApp = false))
    }

    @Test fun `a nem kitett widgetek beállítása törlődik, a más fajtájúaké nem`() = runBlocking {
        options.update(KIND, 7) { sample }
        options.update(KIND, 8) { sample }
        options.update("DUE", 7) { sample }
        options.keepOnly(KIND, listOf(8))
        assertEquals(setOf(8), options.of(KIND).first().keys)
        assertEquals(setOf(7), options.of("DUE").first().keys)
    }

    @Test fun `visszaállítás után csak a darabszám-mód marad`() = runBlocking {
        options.update(KIND, 7) { sample }
        options.update(KIND, 8) { sample.copy(countOnly = false) }
        val kept = options.keptOnRestore(store.data.first())
        store.edit { prefs ->
            prefs.clear()
            kept.forEach { (key, value) -> prefs[key] = value }
        }
        assertEquals(mapOf(7 to WidgetOptions(countOnly = true)), options.of(KIND).first())
    }

    @Test fun `minden beállítás visszaolvasható, widgetenként külön`() = runBlocking {
        options.update(KIND, 7) { sample }
        options.update(KIND, 8) { it.copy(countOnly = true) }
        assertEquals(mapOf(7 to sample, 8 to WidgetOptions(countOnly = true)), options.of(KIND).first())
    }

    @Test fun `levett widget beállítása törlődik`() = runBlocking {
        options.update(KIND, 7) { sample }
        options.update(KIND, 8) { sample }
        options.remove(listOf(7))
        assertEquals(setOf(8), options.of(KIND).first().keys)
    }

    @Test fun `új telefonon a választás megmarad, de az összegek elrejtve indulnak`() = runBlocking {
        oldPhone.update(KIND, 7) { sample }
        oldPhone.update(KIND, 8) { WidgetOptions(listOf("5")) }
        assertEquals(emptyMap<Int, WidgetOptions>(), options.of(KIND).first())
        options.move(KIND, mapOf(7 to 8, 8 to 9))
        assertEquals(mapOf(8 to sample.copy(amounts = null), 9 to WidgetOptions(listOf("5"))), options.of(KIND).first())
    }

    private companion object {
        const val KIND = "BUDGETS"
        const val LOCK = "zár"
    }
}

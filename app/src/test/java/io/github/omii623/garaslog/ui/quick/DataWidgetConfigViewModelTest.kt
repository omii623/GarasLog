package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.data.settings.WidgetOptionsStore
import io.github.omii623.garaslog.widget.DataWidget
import io.github.omii623.garaslog.widget.PlacedDataWidget
import io.github.omii623.garaslog.widget.WidgetChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Az adatot mutató widget beállító ablaka azt tárolja, amit a widget olvas. */
@OptIn(ExperimentalCoroutinesApi::class)
class DataWidgetConfigViewModelTest {
    /** Zárva az írások várakoznak, mint egy lassú tárolónál. */
    private val gate = Mutex()
    private val store = WidgetOptionsStore(InMemoryPreferencesStore()) { gate.withLock { "itt" } }
    private val lock = MutableStateFlow("nincs zár")
    private val hidden = MutableStateFlow(false)
    private val choices = (1..6).map { WidgetChoice("$it", "Kategória $it", null, 0xFF000000) }
    private lateinit var viewModel: DataWidgetConfigViewModel

    @Before fun open() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = DataWidgetConfigViewModel(store, lock, hidden) { flowOf(choices) }
        viewModel.open(PlacedDataWidget(7, DataWidget.BUDGETS))
    }

    @After fun close() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private suspend fun state(ready: (DataWidgetConfigUiState) -> Boolean) = withTimeout(5_000) { viewModel.uiState.filterNotNull().first(ready) }

    private suspend fun stored(ready: (WidgetOptions) -> Boolean) = withTimeout(5_000) { store.of("BUDGETS").first { it[7]?.let(ready) == true } }.getValue(7)

    @Test fun `választás előtt az első négy van bejelölve, több nem jelölhető`() = runBlocking {
        val state = state { it.selected.size == 4 }
        assertEquals(setOf("1", "2", "3", "4"), state.selected)
        assertFalse(state.canChange("5"))
        viewModel.setItem("2", false)
        assertEquals(listOf("1", "3", "4"), stored { it.items.size == 3 }.items)
        assertTrue(state { it.selected.size == 3 }.canChange("5"))
    }

    @Test fun `két gyors kivételnél egyik sem jön vissza`() = runBlocking {
        state { it.selected.size == 4 }
        gate.lock()
        viewModel.setItem("1", false)
        viewModel.setItem("2", false)
        gate.unlock()
        assertEquals(listOf("3", "4"), stored { it.items.size == 2 }.items)
    }

    @Test fun `a megkezdett írás az ablak bezárása után is befejeződik`() = runBlocking {
        state { it.selected.size == 4 }
        gate.lock()
        viewModel.setCountOnly(true)
        viewModel.setAmounts(true)
        viewModel.viewModelScope.cancel()
        gate.unlock()
        assertEquals("nincs zár", stored { it.countOnly && it.amounts != null }.amounts)
    }

    @Test fun `az utolsó elem nem vehető ki`() = runBlocking {
        store.update("BUDGETS", 7) { it.copy(items = listOf("5")) }
        assertFalse(state { it.selected == setOf("5") }.canChange("5"))
    }

    @Test fun `az egyenlegnél egy számla választható, az új a régi helyére lép`() = runBlocking {
        viewModel.open(PlacedDataWidget(7, DataWidget.BALANCE))
        assertEquals(setOf("1"), state { it.widget == DataWidget.BALANCE }.selected)
        viewModel.setItem("3", true)
        val state = state { it.selected == setOf("3") }
        assertTrue(state.canChange("1"))
        assertEquals(listOf("3"), withTimeout(5_000) { store.of("BALANCE").first { it.isNotEmpty() } }.getValue(7).items)
    }

    @Test fun `az összegek engedélye a zár állapotával együtt tárolódik`() = runBlocking {
        state { true }
        viewModel.setAmounts(true)
        assertEquals("nincs zár", stored { it.amounts != null }.amounts)
        assertTrue(state { it.showAmounts }.showAmounts)
        lock.value = "zár"
        assertFalse(state { !it.showAmounts }.showAmounts)
        viewModel.setAmounts(true)
        assertEquals("zár", stored { it.amounts == "zár" }.amounts)
    }

    @Test fun `elrejtett összegeknél a kapcsoló is kikapcsoltat mutat`() = runBlocking {
        store.update("BUDGETS", 7) { it.copy(amounts = lock.value) }
        hidden.value = true
        val state = state { it.amountsBlocked }
        assertFalse(state.showAmounts)
    }
}

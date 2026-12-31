package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.data.settings.WidgetOptionsStore
import io.github.omii623.garaslog.widget.DataWidget
import io.github.omii623.garaslog.widget.PlacedDataWidget
import io.github.omii623.garaslog.widget.WidgetChoice
import io.github.omii623.garaslog.widget.pick
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DataWidgetConfigUiState(
    val widget: DataWidget,
    val choices: List<WidgetChoice> = emptyList(),
    /** A bejelölt elemek kulcsai. */
    val selected: Set<String> = emptySet(),
    val showAmounts: Boolean = false,
    /** Az appban el vannak rejtve az összegek: a kapcsoló itt nem használható. */
    val amountsBlocked: Boolean = false,
    val countOnly: Boolean = false,
) {
    /** Az utolsó bejelölt elem nem vehető ki, és a legnagyobb számnál több nem jelölhető be. */
    fun canChange(key: String): Boolean = if (key in selected) selected.size > 1 else isSingleChoice || selected.size < widget.maxItems

    /** Egy elem választható: az új választás a régi helyére lép. */
    val isSingleChoice: Boolean get() = widget.maxItems == 1
}

/** Egy kitett, adatot mutató widget beállításai. A választás azonnal érvényes. */
@OptIn(ExperimentalCoroutinesApi::class)
class DataWidgetConfigViewModel(
    private val options: WidgetOptionsStore,
    private val lockStateId: Flow<String>,
    hiddenInApp: Flow<Boolean>,
    choices: (DataWidget) -> Flow<List<WidgetChoice>>,
) : ViewModel() {
    private val placed = MutableStateFlow<PlacedDataWidget?>(null)

    /** `null`: még tölt. */
    val uiState: StateFlow<DataWidgetConfigUiState?> = placed.filterNotNull().flatMapLatest { (id, widget) ->
        combine(choices(widget), options.of(widget.name), lockStateId, hiddenInApp) { all, stored, lock, hidden ->
            val own = stored[id] ?: WidgetOptions()
            DataWidgetConfigUiState(
                widget = widget,
                choices = all,
                selected = own.selected(all, widget),
                showAmounts = own.showsAmounts(lock, hidden),
                amountsBlocked = hidden,
                countOnly = own.countOnly,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun open(widget: PlacedDataWidget) {
        placed.value = widget
    }

    fun setItem(key: String, shown: Boolean) {
        val state = uiState.value ?: return
        update { own ->
            // A tárolt állapotból indul: két gyors koppintásnál a képernyőé még a régi lehet.
            val now = state.copy(selected = own.selected(state.choices, state.widget))
            val selected = when {
                !now.canChange(key) -> now.selected
                now.isSingleChoice -> setOf(key)
                shown -> now.selected + key
                else -> now.selected - key
            }
            own.copy(items = selected.toList())
        }
    }

    fun setAmounts(shown: Boolean) {
        write {
            val consent = if (shown) lockStateId.first() else null
            store { it.copy(amounts = consent) }
        }
    }

    fun setCountOnly(countOnly: Boolean) = update { it.copy(countOnly = countOnly) }

    private fun update(change: (WidgetOptions) -> WidgetOptions) = write { store(change) }

    /** A „Kész” rögtön bezárja az ablakot: a megkezdett írás akkor is fejeződjön be. */
    private fun write(action: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { action() } }
    }

    private fun WidgetOptions.selected(choices: List<WidgetChoice>, widget: DataWidget): Set<String> =
        pick(choices, WidgetChoice::key).take(widget.maxItems).map { it.key }.toSet()

    private suspend fun store(change: (WidgetOptions) -> WidgetOptions) {
        val (id, widget) = placed.value ?: return
        options.update(widget.name, id, change)
    }
}

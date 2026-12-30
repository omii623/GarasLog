package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.widget.PlacedWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuickSettingsUiState(
    val isLoading: Boolean = true,
    val accounts: List<AccountOption> = emptyList(),
    val account: AccountOption? = null,
    /** A kezdőképernyőn lévő widgetek, a gombjaikhoz választott számlákkal. */
    val placed: List<PlacedWidget> = emptyList(),
    val chosen: Map<WidgetButton, AccountOption> = emptyMap(),
    /** A PIN sora csak bekapcsolt zárnál látszik. */
    val lockEnabled: Boolean = false,
    val askPin: Boolean = true,
)

class QuickSettingsViewModel(
    private val settings: SettingsRepository,
    private val security: SecurityRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private data class Widgets(val placed: List<PlacedWidget>, val chosen: Map<WidgetButton, Long>)

    private val placed = MutableStateFlow(emptyList<PlacedWidget>())

    val uiState: StateFlow<QuickSettingsUiState> = combine(
        accounts.observeActive(), settings.quickEntryAccountId, security.lockEnabled, security.quickEntryWithoutPin,
        combine(placed, settings.widgetAccounts.all, ::Widgets),
    ) { active, accountId, lock, withoutPin, widgets ->
        val options = active.map { AccountOption(it.id, it.name, it.currencyCode) }
        QuickSettingsUiState(
            isLoading = false,
            accounts = options,
            // Ugyanaz a szabály, mint az ablakban: archivált vagy törölt alapszámla helyett az első aktív.
            account = options.firstOrNull { it.id == accountId } ?: options.firstOrNull(),
            placed = widgets.placed,
            chosen = options.chosenFor(widgets.chosen),
            lockEnabled = lock,
            askPin = withoutPin != true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickSettingsUiState())

    /** A képernyő minden megjelenésekor: a kezdőképernyőn közben változhatott, mi van kint. */
    fun onPlacedWidgets(widgets: List<PlacedWidget>) {
        placed.value = widgets
    }

    fun setAccount(id: Long) {
        viewModelScope.launch { settings.setQuickEntryAccount(id) }
    }

    fun setAskPin(ask: Boolean) {
        viewModelScope.launch { security.setQuickEntryWithoutPin(!ask) }
    }
}

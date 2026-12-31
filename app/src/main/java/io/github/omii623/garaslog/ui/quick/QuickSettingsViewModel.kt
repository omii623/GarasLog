package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.widget.PlacedDataWidget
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
    val placedData: List<PlacedDataWidget> = emptyList(),
    /** Az ablak csúszás helyett áttűnéssel nyílik. */
    val noMotion: Boolean = false,
    /** A PIN sora csak bekapcsolt zárnál látszik. */
    val lockEnabled: Boolean = false,
    val askPin: Boolean = true,
)

class QuickSettingsViewModel(
    private val settings: SettingsRepository,
    private val security: SecurityRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private data class Placed(val widgets: List<PlacedWidget> = emptyList(), val data: List<PlacedDataWidget> = emptyList())

    private data class Widgets(val placed: Placed, val chosen: Map<WidgetButton, Long>)

    private data class Defaults(val accountId: Long?, val noMotion: Boolean)

    private val placed = MutableStateFlow(Placed())

    val uiState: StateFlow<QuickSettingsUiState> = combine(
        accounts.observeActive(), combine(settings.quickEntryAccountId, settings.quickNoMotion, ::Defaults),
        security.lockEnabled, security.quickEntryWithoutPin,
        combine(placed, settings.widgetAccounts.all, ::Widgets),
    ) { active, defaults, lock, withoutPin, widgets ->
        val options = active.map { AccountOption(it.id, it.name, it.currencyCode) }
        QuickSettingsUiState(
            isLoading = false,
            accounts = options,
            // Ugyanaz a szabály, mint az ablakban: archivált vagy törölt alapszámla helyett az első aktív.
            account = options.firstOrNull { it.id == defaults.accountId } ?: options.firstOrNull(),
            placed = widgets.placed.widgets,
            placedData = widgets.placed.data,
            chosen = options.chosenFor(widgets.chosen),
            noMotion = defaults.noMotion,
            lockEnabled = lock,
            askPin = withoutPin != true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickSettingsUiState())

    /** A képernyő minden megjelenésekor: a kezdőképernyőn közben változhatott, mi van kint. */
    fun onPlacedWidgets(widgets: List<PlacedWidget>, data: List<PlacedDataWidget> = emptyList()) {
        placed.value = Placed(widgets, data)
    }

    fun setAccount(id: Long) {
        viewModelScope.launch { settings.setQuickEntryAccount(id) }
    }

    fun setNoMotion(enabled: Boolean) {
        viewModelScope.launch { settings.setQuickNoMotion(enabled) }
    }

    fun setAskPin(ask: Boolean) {
        viewModelScope.launch { security.setQuickEntryWithoutPin(!ask) }
    }
}

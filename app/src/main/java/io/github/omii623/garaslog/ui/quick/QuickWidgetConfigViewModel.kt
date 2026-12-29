package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.settings.WidgetAccounts
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.widget.PlacedWidget
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuickWidgetConfigUiState(
    val isLoading: Boolean = true,
    val accounts: List<AccountOption> = emptyList(),
    /** A gombokhoz választott számlák; ami hiányzik, az alapszámlával nyílik. */
    val chosen: Map<WidgetButton, AccountOption> = emptyMap(),
)

/** Egy kitett widget beállítása: melyik gombja melyik számlára rögzítsen. A választás azonnal érvényes. */
class QuickWidgetConfigViewModel(private val widgetAccounts: WidgetAccounts, accounts: AccountRepository) : ViewModel() {

    val uiState: StateFlow<QuickWidgetConfigUiState> = combine(accounts.observeActive(), widgetAccounts.all) { active, chosen ->
        val options = active.map { AccountOption(it.id, it.name, it.currencyCode) }
        QuickWidgetConfigUiState(isLoading = false, accounts = options, chosen = options.chosenFor(chosen))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, QuickWidgetConfigUiState())

    fun setAccount(placed: PlacedWidget, type: TransactionType, accountId: Long?) {
        viewModelScope.launch { widgetAccounts.set(placed.widget.name, WidgetButton(placed.id, type), accountId) }
    }
}

/** Archivált vagy törölt számla nem számít választásnak: olyankor a gomb is az alapszámlával nyílik. */
internal fun List<AccountOption>.chosenFor(chosen: Map<WidgetButton, Long>): Map<WidgetButton, AccountOption> = buildMap {
    chosen.forEach { (button, id) -> this@chosenFor.firstOrNull { it.id == id }?.let { put(button, it) } }
}

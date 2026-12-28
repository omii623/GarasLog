package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.ui.transaction.AccountOption
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuickSettingsUiState(
    val isLoading: Boolean = true,
    val accounts: List<AccountOption> = emptyList(),
    val account: AccountOption? = null,
    /** A PIN sora csak bekapcsolt zárnál látszik. */
    val lockEnabled: Boolean = false,
    val askPin: Boolean = true,
)

class QuickSettingsViewModel(
    private val settings: SettingsRepository,
    private val security: SecurityRepository,
    accounts: AccountRepository,
) : ViewModel() {

    val uiState: StateFlow<QuickSettingsUiState> = combine(
        accounts.observeActive(), settings.quickEntryAccountId, security.lockEnabled, security.quickEntryWithoutPin,
    ) { active, accountId, lock, withoutPin ->
        val options = active.map { AccountOption(it.id, it.name, it.currencyCode) }
        QuickSettingsUiState(
            isLoading = false,
            accounts = options,
            // Ugyanaz a szabály, mint az ablakban: archivált vagy törölt alapszámla helyett az első aktív.
            account = options.firstOrNull { it.id == accountId } ?: options.firstOrNull(),
            lockEnabled = lock,
            askPin = withoutPin != true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickSettingsUiState())

    fun setAccount(id: Long) {
        viewModelScope.launch { settings.setQuickEntryAccount(id) }
    }

    fun setAskPin(ask: Boolean) {
        viewModelScope.launch { security.setQuickEntryWithoutPin(!ask) }
    }
}

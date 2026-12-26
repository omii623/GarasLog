package io.github.omii623.garaslog.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.components.TransactionRowMapper
import io.github.omii623.garaslog.ui.components.TransactionRowUi
import io.github.omii623.garaslog.ui.home.HomeViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class AccountDetailUiState(
    val isLoading: Boolean = true,
    /** A számlát időközben törölték. */
    val notFound: Boolean = false,
    val account: AccountItemUi? = null,
    val isArchived: Boolean = false,
    val initialBalance: String = "",
    val transactions: List<TransactionRowUi> = emptyList(),
    /** Az utolsó egyeztetés napja (null: még nem volt). */
    val lastCheck: LocalDate? = null,
)

/** Egy számla: egyenleg + a saját tételei (a bejövő váltásokkal együtt). */
class AccountDetailViewModel(
    private val accountId: Long,
    accountRepository: AccountRepository,
    currencyRepository: CurrencyRepository,
    transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
    reconcileRepository: ReconcileRepository,
) : ViewModel() {

    val uiState: StateFlow<AccountDetailUiState> = combine(
        accountRepository.observeWithBalance(accountId),
        transactionRepository.observeForAccount(accountId),
        currencyRepository.observeCurrencies(),
        settingsRepository.hideAmounts,
        reconcileRepository.observeLastDate(accountId),
    ) { account, items, currencies, hidden, lastCheck ->
        if (account == null) return@combine AccountDetailUiState(isLoading = false, notFound = true)
        val currency = currencies[account.account.currencyCode]
        AccountDetailUiState(
            isLoading = false,
            account = account.toItemUi(currencies, hidden),
            isArchived = account.account.isArchived,
            lastCheck = lastCheck,
            initialBalance = when {
                hidden -> HomeViewModel.MASK
                currency != null -> MoneyFormatter.format(account.account.initialBalanceMinor, currency)
                else -> ""
            },
            transactions = items.map {
                val row = TransactionRowMapper.map(it, currencies, perspectiveAccountId = accountId)
                if (hidden) row.copy(amountText = HomeViewModel.MASK) else row
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailUiState())
}

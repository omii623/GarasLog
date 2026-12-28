package io.github.omii623.garaslog.ui.account

import androidx.lifecycle.SavedStateHandle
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
import io.github.omii623.garaslog.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class AccountDetailUiState(
    val isLoading: Boolean = true,
    /** A számlát időközben törölték. */
    val notFound: Boolean = false,
    val account: AccountItemUi? = null,
    val isArchived: Boolean = false,
    val initialBalance: String = "",
    /** A legújabb tételek; görgetéskor bővül ([AccountDetailViewModel.loadMore]). */
    val transactions: List<TransactionRowUi> = emptyList(),
    /** Az utolsó egyeztetés napja (null: még nem volt). */
    val lastCheck: LocalDate? = null,
)

/**
 * Egy számla: egyenleg + a saját tételei (a bejövő váltásokkal együtt).
 *
 * A tételekből csak a legújabbak töltődnek be, és a lista vége felé görgetve egyre több. Mindig egyetlen lekérdezés adja
 * a teljes betöltött részt, ezért közben felvett vagy törölt tételnél sem maradhat ki vagy duplázódhat sor.
 * Az egyenleget az adatbázis számolja az összes tételből, nem a betöltött sorokból.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModel(
    private val savedState: SavedStateHandle,
    accountRepository: AccountRepository,
    currencyRepository: CurrencyRepository,
    transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
    reconcileRepository: ReconcileRepository,
) : ViewModel() {

    private val accountId: Long = checkNotNull(savedState[Routes.ARG_ID])

    /** Hány tétel van kérve. Mentett állapot, hogy a görgetési hely a folyamat újraindulása után is meglegyen. */
    private val limit = savedState.getStateFlow(KEY_LIMIT, PAGE_SIZE)

    val uiState: StateFlow<AccountDetailUiState> = combine(
        accountRepository.observeWithBalance(accountId),
        limit.flatMapLatest { transactionRepository.observeForAccount(accountId, it) },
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

    /** A lista vége közeledik: több tétel kell. Nem tesz semmit, ha már minden látszik, vagy ha az előző kérés még tart. */
    fun loadMore() {
        // Duplázás: a legrégebbi tételig is kevés lépésből el lehet jutni.
        if (uiState.value.transactions.size >= limit.value) savedState[KEY_LIMIT] = limit.value * 2
    }

    companion object {
        const val PAGE_SIZE = 100
        private const val KEY_LIMIT = "transactionLimit"
    }
}

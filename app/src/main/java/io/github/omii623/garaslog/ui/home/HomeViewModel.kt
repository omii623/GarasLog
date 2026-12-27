package io.github.omii623.garaslog.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.local.model.AccountWithBalance
import io.github.omii623.garaslog.data.local.model.TransactionListItem
import io.github.omii623.garaslog.data.local.model.TypeCurrencyTotal
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.dashboard.DashboardCalculator
import io.github.omii623.garaslog.domain.dashboard.DashboardCalculator.Amount
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.CurrencyConverter
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.components.TransactionRowMapper
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class HomeViewModel(
    private val settingsRepository: SettingsRepository,
    currencyRepository: CurrencyRepository,
    accountRepository: AccountRepository,
    transactionRepository: TransactionRepository,
    recurringRepository: RecurringRepository,
    reconcileRepository: ReconcileRepository,
) : ViewModel() {

    private val month: YearMonth = YearMonth.now()

    /** Az átváltáshoz szükséges „környezet” egyben. */
    private data class MoneyContext(
        val base: String,
        val currencies: Map<String, Currency>,
        val converter: CurrencyConverter,
        val hideAmounts: Boolean,
    )

    private val moneyContext = combine(
        settingsRepository.baseCurrency,
        currencyRepository.observeCurrencies(),
        currencyRepository.observeConverter(),
        settingsRepository.hideAmounts,
        ::MoneyContext,
    )

    private data class Reminders(val pendingCount: Int, val lastCheck: LocalDate?)

    /**
     * Összegek elrejtése / megjelenítése (a teljes egyenleg kártyán lévő szem gomb). Csak ideiglenes:
     * a következő indításkor a Beállításokban megadott alapérték érvényes.
     */
    fun toggleHideAmounts() {
        settingsRepository.setHideAmountsTemporarily(!uiState.value.amountsHidden)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        moneyContext,
        accountRepository.observeActiveWithBalance(),
        transactionRepository.observeMonthTotals(month),
        transactionRepository.observeRecent(RECENT_LIMIT),
        combine(recurringRepository.observePendingCount(), reconcileRepository.observeLastDateOfAny(), ::Reminders),
    ) { ctx, accounts, totals, recent, reminders ->
        buildState(ctx, accounts, totals, recent, reminders)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun buildState(
        ctx: MoneyContext,
        accounts: List<AccountWithBalance>,
        totals: List<TypeCurrencyTotal>,
        recent: List<TransactionListItem>,
        reminders: Reminders,
    ): HomeUiState {
        // Pénznemek betöltése előtt (első indítás, seed fut) nincs mit mutatni.
        val base = SettingsRepository.validBaseCurrency(ctx.base, ctx.currencies.keys) ?: return HomeUiState(isLoading = true, month = month)
        val baseCurrency = ctx.currencies.getValue(base)
        fun fmt(minor: Long, code: String, plus: Boolean = false): String =
            ctx.currencies[code]?.let { MoneyFormatter.format(minor, it, plus) } ?: "$minor $code"

        val balanceAmounts = accounts.map { Amount(it.account.currencyCode, it.balanceMinor) }
        val total = DashboardCalculator.sumIn(base, balanceAmounts, ctx.converter)

        val income = DashboardCalculator.sumIn(base, totals.amountsOf(TransactionType.INCOME), ctx.converter)
        val expense = DashboardCalculator.sumIn(base, totals.amountsOf(TransactionType.EXPENSE), ctx.converter)
        val net = income.totalMinor - expense.totalMinor

        return HomeUiState(
            isLoading = false,
            month = month,
            baseCurrencyCode = base,
            totalBalance = MoneyFormatter.format(total.totalMinor, baseCurrency),
            balancesByCurrency = DashboardCalculator.groupByCurrency(balanceAmounts)
                .entries
                .sortedBy { ctx.currencies.keys.indexOf(it.key) }
                .map { (code, minor) -> fmt(minor, code) },
            missingRates = total.missingCurrencies + income.missingCurrencies + expense.missingCurrencies,
            monthIncome = MoneyFormatter.formatNumber(income.totalMinor, baseCurrency.decimals, showPlusSign = true),
            monthExpense = MoneyFormatter.formatNumber(-expense.totalMinor, baseCurrency.decimals),
            monthNet = MoneyFormatter.formatNumber(net, baseCurrency.decimals, showPlusSign = true),
            monthNetNegative = net < 0,
            pendingCount = reminders.pendingCount,
            canReconcile = accounts.isNotEmpty(),
            daysSinceCheck = reminders.lastCheck?.let { ChronoUnit.DAYS.between(it, LocalDate.now()).toInt().coerceAtLeast(0) },
            recent = recent.map { TransactionRowMapper.map(it, ctx.currencies) },
        ).let { if (ctx.hideAmounts) it.masked() else it }
    }

    /** Minden pénzösszeg helyére csillagok; a szerkezet (sorok, színek) marad. */
    private fun HomeUiState.masked() = copy(
        amountsHidden = true,
        totalBalance = MASK,
        balancesByCurrency = emptyList(),
        monthIncome = MASK,
        monthExpense = MASK,
        monthNet = MASK,
        monthNetNegative = false,
        recent = recent.map { it.copy(amountText = MASK) },
    )

    private fun List<TypeCurrencyTotal>.amountsOf(type: TransactionType) =
        filter { it.type == type }.map { Amount(it.currencyCode, it.totalMinor) }

    companion object {
        const val RECENT_LIMIT = 5
        const val MASK = "*****"
    }
}

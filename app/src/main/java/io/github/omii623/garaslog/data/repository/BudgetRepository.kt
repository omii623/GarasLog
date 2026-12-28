package io.github.omii623.garaslog.data.repository

import io.github.omii623.garaslog.data.local.entity.BudgetEntity
import io.github.omii623.garaslog.domain.budget.BudgetCalculator
import io.github.omii623.garaslog.domain.currentDateFlow
import io.github.omii623.garaslog.domain.dashboard.DashboardCalculator.Amount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth

/** Egy kategória költségkerete és az állása az adott hónapban. */
data class BudgetState(val budget: BudgetEntity, val month: YearMonth, val status: BudgetCalculator.Status)

/** Költségkeretek állása a mindenkori hónapban (a Kategóriák oldalhoz és az értesítésekhez). */
class BudgetRepository(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val currencyRepository: CurrencyRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStates(today: Flow<LocalDate> = currentDateFlow()): Flow<List<BudgetState>> =
        today.map { YearMonth.from(it) }.distinctUntilChanged().flatMapLatest { month ->
            combine(
                categoryRepository.observeBudgets(),
                transactionRepository.observeMonthExpenseByCategory(month),
                currencyRepository.observeConverter(),
            ) { budgets, spent, converter ->
                budgets.map { b ->
                    val status = BudgetCalculator.status(
                        limitMinor = b.limitMinor,
                        budgetCurrency = b.currencyCode,
                        warnThresholdPercent = b.warnThresholdPercent,
                        spentByCurrency = spent.filter { it.categoryId == b.categoryId }.map { Amount(it.currencyCode, it.totalMinor) },
                        converter = converter,
                    )
                    BudgetState(b, month, status)
                }
            }
        }
}

package io.github.omii623.garaslog.notifications

import io.github.omii623.garaslog.data.repository.BudgetRepository
import io.github.omii623.garaslog.data.repository.BudgetState
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.settings.BudgetNoticeLog
import io.github.omii623.garaslog.domain.budget.BudgetCalculator.Level
import io.github.omii623.garaslog.domain.currentDateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** Egy kategória kerete elérte a figyelmeztetési küszöböt, vagy túllépte. Összeg szándékosan nincs benne. */
data class BudgetAlert(val categoryId: Long, val categoryName: String, val percent: Int, val isOver: Boolean)

/**
 * Értesítés a költségkeretekről: a küszöbnél és túllépéskor, havonta egyszer-egyszer. A keretek állását figyeli, így
 * mindegy, honnan jött a kiadás (űrlap, jóváhagyott ismétlődő tétel, egyeztetés).
 *
 * @param show megjeleníti az értesítést; hamis, ha nem lehetett (nincs engedély) – akkor később újra próbálkozik
 */
class BudgetAlerts(
    private val budgets: BudgetRepository,
    private val categories: CategoryRepository,
    private val log: BudgetNoticeLog,
    private val today: Flow<LocalDate> = currentDateFlow(),
    private val show: (BudgetAlert) -> Boolean,
) {
    /** Addig fut, amíg a hívó scope-ja él. */
    suspend fun run() = budgets.observeStates(today).collect(::check)

    private suspend fun check(states: List<BudgetState>) {
        val sent = log.sent.first()
        // A korábbi hónapok bejegyzései már nem kellenek.
        val month = states.firstOrNull()?.month ?: return
        val kept = sent.filterTo(mutableSetOf()) { it.startsWith("$month|") }
        states.filter { it.budget.notify && it.status.level != Level.OK }.forEach { state ->
            if (state.key(state.status.level) in kept) return@forEach
            val category = categories.getCategory(state.budget.categoryId) ?: return@forEach
            val percent = (state.status.spentMinor * PERCENT / state.status.limitMinor.coerceAtLeast(1)).toInt()
            if (!show(BudgetAlert(category.id, category.name, percent, state.status.level == Level.OVER))) return@forEach
            kept += state.key(state.status.level)
            // Túllépés után a küszöbről már nem szólunk (pl. ha egy tétel törlésével visszacsúszik alá).
            kept += state.key(Level.WARNING)
        }
        if (kept != sent) log.setSent(kept)
    }

    /** A keret összege is része: módosított keretnél újra érdemes szólni. */
    private fun BudgetState.key(level: Level) = "$month|${budget.categoryId}|${budget.limitMinor} ${budget.currencyCode}|$level"

    private companion object {
        const val PERCENT = 100.0
    }
}

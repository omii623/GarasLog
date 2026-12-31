package io.github.omii623.garaslog.widget

import io.github.omii623.garaslog.domain.budget.BudgetCalculator
import io.github.omii623.garaslog.domain.dashboard.DashboardCalculator.Amount
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.CurrencyConverter
import io.github.omii623.garaslog.domain.recurring.DueItem
import io.github.omii623.garaslog.domain.recurring.DueOverview
import java.time.LocalDate
import java.time.ZoneId

/** Kitalált adatok a widgetek tesztjeihez. */
object WidgetSamples {
    val today: LocalDate = LocalDate.of(2026, 12, 28)
    val forint = Currency("HUF", "Magyar forint", "Ft", 0)

    @Suppress("LongParameterList")
    private fun budget(id: Long, name: String, icon: String, color: Long, spent: Long, limit: Long, vararg other: Amount) = BudgetLine(
        id, name, icon, color,
        BudgetCalculator.status(limit, "HUF", 80, listOf(Amount("HUF", spent)) + other, CurrencyConverter(emptyList()) { 0 }), forint,
    )

    val incompleteBudget = budget(1, "Élelmiszer", "food", 0xFFEF5350, 104_270, 122_670, Amount("EUR", 100))

    private fun favorite(id: Long, name: String, icon: String, color: Long, amount: String?) =
        FavoriteLine(id, TransactionType.EXPENSE, name, icon, color, amount)

    val favorites = FavoritesRenderer(
        listOf(
            favorite(1, "Kávé", "coffee", 0xFFEF5350, "890\u00A0Ft"),
            favorite(2, "Ebéd", "food", 0xFFEF5350, "2\u00A0400\u00A0Ft"),
            favorite(3, "Parkolás", "transport", 0xFF26A69A, "600\u00A0Ft"),
            favorite(4, "Vásárlás", "shopping", 0xFFFF7043, null),
        ),
    )

    val budgets = BudgetsRenderer(
        listOf(
            budget(1, "Élelmiszer", "food", 0xFFEF5350, 104_270, 122_670),
            budget(2, "Közlekedés", "transport", 0xFF26A69A, 22_000, 40_000),
            budget(3, "Szórakozás", "movie", 0xFFAB47BC, 33_200, 30_000),
        ),
        today,
    )

    val balances = BalanceRenderer(
        listOf(
            BalanceLine(1, "Készpénz", "cash", 0xFF2E7D32, "45\u00A0200\u00A0Ft", false),
            BalanceLine(2, "Bankszámla", "bank", 0xFF1565C0, "−1\u00A0312\u00A0500\u00A0Ft", true),
        ),
    )

    val euro = Currency("EUR", "Euró", "€", 2)
    val dollar = Currency("USD", "Amerikai dollár", "$", 2)
    val dinar = Currency("RSD", "Szerb dinár", "din.", 0)

    fun fetchedAt(date: LocalDate, hour: Int = 8, minute: Int = 12): Long =
        date.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val rateRows = listOf(
        RateRow(euro, "€", "Ft", "399"),
        RateRow(dollar, "$", "Ft", "367,1"),
        RateRow(dinar, "din.", "Ft", "3,41"),
    )

    val rates = RatesRenderer(rateRows, fetchedAt(today), today)

    val dueLine = DueLine("Villanyszámla", "bills", 0xFFFFA726, "Számlák", "−18\u00A0400\u00A0Ft", false)

    /** Két jóváhagyásra váró és két későbbi tétel. */
    val due = DueRenderer(
        DueOverview(
            waiting = 2, soon = 1,
            items = listOf(
                DueItem(today.minusDays(1), dueLine),
                DueItem(today, DueLine("Lakbér", "home", 0xFF5C6BC0, "Lakás", "−150\u00A0000\u00A0Ft", false)),
                DueItem(LocalDate.of(2026, 12, 29), DueLine("Edzőterem", null, null, "Sport", "−12\u00A0000\u00A0Ft", false)),
                DueItem(LocalDate.of(2027, 1, 5), DueLine("Fizetés", "work", 0xFF66BB6A, "Fizetés", "+420\u00A0000\u00A0Ft", true)),
            ),
        ),
        today,
    )
}

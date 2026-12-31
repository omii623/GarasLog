package io.github.omii623.garaslog.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.budget.BudgetCalculator.Level
import io.github.omii623.garaslog.domain.budget.BudgetCalculator.Status
import io.github.omii623.garaslog.domain.budget.BudgetGlance
import io.github.omii623.garaslog.domain.currentDateFlow
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.navigation.AppPage
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/** A havi keretek állása. */
class BudgetsWidget : DataWidgetProvider(DataWidget.BUDGETS)

/** Egy kategória kerete a widgeten. */
data class BudgetLine(val categoryId: Long, val name: String, val icon: String, val color: Long, val status: Status, val currency: Currency)

object BudgetsWidgetContent : DataWidgetContent {
    override fun observe(container: AppContainer): Flow<DataWidgetRenderer> =
        combine(lines(container), currentDateFlow(), ::BudgetsRenderer).distinctUntilChanged()

    override fun choices(container: AppContainer): Flow<List<WidgetChoice>> =
        lines(container).map { lines -> lines.map { WidgetChoice(it.categoryId.toString(), it.name, it.icon, it.color) } }.distinctUntilChanged()

    /** A kategóriák sorrendjében; archivált kategória kerete nem látszik. */
    private fun lines(container: AppContainer): Flow<List<BudgetLine>> = with(container) {
        combine(
            budgetRepository.observeStates(), categoryRepository.observeAllCategories(), currencyRepository.observeCurrencies(),
        ) { states, categories, currencies ->
            categories.filter { !it.isArchived }.mapNotNull { category ->
                val state = states.firstOrNull { it.budget.categoryId == category.id }
                val currency = state?.let { currencies[it.budget.currencyCode] }
                if (currency == null) null else BudgetLine(category.id, category.name, category.icon, category.color, state.status, currency)
            }
        }
    }
}

/** Kis méretben egy keret nagy számmal, különben annyi sor, amennyi elfér. */
data class BudgetsRenderer(private val lines: List<BudgetLine>, private val today: LocalDate) : DataWidgetRenderer {

    override fun views(context: Context, frame: WidgetFrame): RemoteViews {
        val shown = frame.options.pick(lines) { it.categoryId.toString() }
        return when {
            shown.isEmpty() -> messageViews(
                context, context.getString(R.string.widget_budgets_empty), context.getString(R.string.widget_budgets_empty_action),
                openPage(context, AppPage.CATEGORIES),
            )
            frame.size.width < SMALL_WIDTH -> small(context, shown.first(), frame)
            else -> list(context, shown, frame)
        }
    }

    private fun list(context: Context, shown: List<BudgetLine>, frame: WidgetFrame): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        val large = context.isLargeFont
        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_budgets_label))
        views.setTextViewText(R.id.widget_side, today.format(DateTimeFormatter.ofPattern(if (large) "LLL" else "LLLL", context.locale)))
        views.setOnClickPendingIntent(R.id.widget_root, openPage(context, AppPage.CATEGORIES))
        views.removeAllViews(R.id.widget_rows)
        val rows = rowsThatFit(frame.size.height, HEADER_HEIGHT * context.fontScale, maxOf(MIN_ROW, ROW_TEXT * context.fontScale + ROW_REST))
        shown.take(rows).forEach { views.addView(R.id.widget_rows, row(context, it, frame.showAmounts, large)) }
        return views
    }

    private fun row(context: Context, line: BudgetLine, showAmounts: Boolean, large: Boolean) =
        RemoteViews(context.packageName, R.layout.widget_budget_row).apply {
            bind(context, line, value(context, line, showAmounts, short = large))
            show(R.id.widget_icon, !large)
            setContentDescription(R.id.widget_row, "${line.name}, ${value(context, line, showAmounts, short = false)}")
            setOnClickPendingIntent(R.id.widget_row, newExpense(context, line))
        }

    private fun small(context: Context, line: BudgetLine, frame: WidgetFrame): RemoteViews {
        val showAmounts = frame.showAmounts
        val glance = BudgetGlance.of(line.status, today)
        val over = line.status.level == Level.OVER
        val label = context.getString(
            when {
                !showAmounts -> R.string.widget_budgets_spent
                over -> R.string.widget_budgets_overrun
                else -> R.string.widget_budgets_remaining
            }
        )
        val perDay = glance.perDayMinor?.takeIf { showAmounts && !line.status.incomplete }
        val days = context.resources.getQuantityString(R.plurals.widget_budgets_days, glance.daysLeft, glance.daysLeft)
        return RemoteViews(context.packageName, R.layout.widget_budget_small).apply {
            bind(context, line, value(context, line, showAmounts, short = true))
            show(R.id.widget_icon, !context.isLargeFont)
            setTextViewText(R.id.widget_label, label)
            val bottom = if (perDay == null) days else {
                context.resources.getQuantityString(R.plurals.widget_budgets_per_day, glance.daysLeft, glance.daysLeft, money(perDay, line))
            }
            setTextViewText(R.id.widget_bottom, bottom)
            // Ami nem fér ki, az ne félbevágva látsszon: előbb az alsó sor marad el, aztán a „maradt” szó.
            val text = context.fontScale
            val basic = CARD_PADDING + maxOf(SMALL_ICON, SMALL_NAME * text) + SMALL_VALUE * text + SMALL_REST
            show(R.id.widget_label, frame.size.height >= basic + SMALL_LINE * text)
            show(R.id.widget_bottom, frame.size.height >= basic + 2 * SMALL_LINE * text + SMALL_GAP)
            setContentDescription(R.id.widget_root, "${line.name}, ${value(context, line, showAmounts, short = false)}, $bottom")
            setOnClickPendingIntent(R.id.widget_root, newExpense(context, line))
        }
    }

    /** Ami a sorban és a kis méretben közös: ikon, név, érték és sáv. A szín mellett túllépésnél jel is van. */
    private fun RemoteViews.bind(context: Context, line: BudgetLine, value: String) {
        setImageViewBitmap(R.id.widget_icon, WidgetIcons.badge(context, line.icon, line.color, line.name))
        setTextViewText(R.id.widget_name, line.name)
        val (valueView, bar) = when (line.status.level) {
            Level.OK -> R.id.widget_value_ok to R.id.widget_bar_ok
            Level.WARNING -> R.id.widget_value_warning to R.id.widget_bar_warning
            Level.OVER -> R.id.widget_value_over to R.id.widget_bar_over
        }
        showOnly(valueView, R.id.widget_value_ok, R.id.widget_value_warning, R.id.widget_value_over)
        showOnly(bar, R.id.widget_bar_ok, R.id.widget_bar_warning, R.id.widget_bar_over)
        setViewVisibility(R.id.widget_alert, if (line.status.level == Level.OVER) View.VISIBLE else View.GONE)
        setTextViewText(valueView, value)
        setProgressBar(bar, BAR_MAX, (line.status.progress * BAR_MAX).roundToInt(), false)
    }

    /**
     * Összeg csak [showAmounts] mellett. Hiányzó árfolyamnál az elköltött rész alulbecsült, ezért a maradék „legfeljebb”,
     * a túllépés és a százalék „legalább” ennyi.
     *
     * @param short a „maradt” és a „túllépés” szó nélkül
     */
    private fun value(context: Context, line: BudgetLine, showAmounts: Boolean, short: Boolean): String {
        val glance = BudgetGlance.of(line.status, today)
        val over = line.status.level == Level.OVER
        val amount = if (showAmounts) money(glance.leftMinor.absoluteValue, line) else context.getString(R.string.widget_percent, glance.percent)
        val bounded = when {
            !line.status.incomplete -> amount
            showAmounts && !over -> context.getString(R.string.widget_at_most, amount)
            else -> context.getString(R.string.widget_at_least, amount)
        }
        return when {
            !showAmounts || short -> bounded
            over -> context.getString(R.string.widget_budgets_over, bounded)
            else -> context.getString(R.string.widget_budgets_left, bounded)
        }
    }

    private fun money(minor: Long, line: BudgetLine) = MoneyFormatter.format(minor, line.currency)

    private fun newExpense(context: Context, line: BudgetLine) =
        activity(context, QuickEntryActivity.intent(context, TransactionType.EXPENSE, categoryId = line.categoryId))

    private companion object {
        const val BAR_MAX = 1000

        /** Egy sor: legalább a koppintható magasság; a szöveg a betűmérettel nő, a sáv és a közök nem. */
        const val MIN_ROW = 48f
        const val ROW_TEXT = 20f
        const val ROW_REST = 22f

        /** A kis méret részei (dp, alapméretű betűvel). */
        const val SMALL_ICON = 32f
        const val SMALL_NAME = 20f
        const val SMALL_VALUE = 27f
        const val SMALL_LINE = 16f
        const val SMALL_GAP = 6f
        const val SMALL_REST = 16f
    }
}

internal val Context.locale: Locale get() = resources.configuration.locales[0]

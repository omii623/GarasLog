package io.github.omii623.garaslog.widget

import android.content.Context
import android.widget.RemoteViews
import androidx.annotation.PluralsRes
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.local.model.PendingItem
import io.github.omii623.garaslog.data.local.model.RuleItem
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.currentDateFlow
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.domain.recurring.DueItem
import io.github.omii623.garaslog.domain.recurring.DueItems
import io.github.omii623.garaslog.domain.recurring.DueOverview
import io.github.omii623.garaslog.domain.recurring.DueWhen
import io.github.omii623.garaslog.domain.recurring.PendingDue
import io.github.omii623.garaslog.domain.recurring.RuleDue
import io.github.omii623.garaslog.ui.bankloan.iconKey
import io.github.omii623.garaslog.ui.navigation.AppPage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Mi vár jóváhagyásra, és mi következik. */
class DueWidget : DataWidgetProvider(DataWidget.DUE)

/** Egy tétel a widgeten. A [color] `null`: az alap (kiadás) szín; a [label] a betűjelhez kell, ha nincs ikon. */
data class DueLine(val name: String, val icon: String?, val color: Long?, val label: String, val amount: String, val isIncome: Boolean)

object DueWidgetContent : DataWidgetContent {
    /**
     * Az új nap tételeit előbb létre kell hozni, és csak utána szabad olvasni: enélkül a ma esedékes tétel a napi háttérfeladatig
     * nem látszana, az egyszeri újrarajzolás pedig a létrehozás előtti állapotot rajzolná ki.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(container: AppContainer): Flow<DataWidgetRenderer> = with(container) {
        currentDateFlow().onEach { recurringRepository.generateDue(it) }.flatMapLatest { today ->
            combine(
                recurringRepository.observePending(), recurringRepository.observeRules(), currencyRepository.observeCurrencies(),
            ) { pending, rules, currencies -> renderer(pending, rules, currencies, today) }
        }.distinctUntilChanged()
    }

    internal fun renderer(pending: List<PendingItem>, rules: List<RuleItem>, currencies: Map<String, Currency>, today: LocalDate): DueRenderer {
        val overview = DueItems.overview(pending.map { it.toDue(currencies) }, rules.map { it.toDue(currencies) }, today)
        return DueRenderer(overview, today)
    }

    private fun PendingItem.toDue(currencies: Map<String, Currency>) = PendingDue(
        ruleId, dueDate, effectiveDate,
        DueLine(
            name = ruleName,
            icon = categoryIcon ?: bankLoanIcon ?: bankLoanKind?.iconKey(),
            color = categoryColor ?: bankLoanColor,
            label = categoryName ?: ruleName,
            amount = amount(amountMinor, currencyCode, type, currencies),
            isIncome = type == TransactionType.INCOME,
        ),
    )

    private fun RuleItem.toDue(currencies: Map<String, Currency>) = RuleDue(
        rule.id, rule.startDate, rule.frequency, rule.interval, rule.nextDueDate, rule.endDate, rule.isActive,
        DueLine(
            name = rule.name,
            icon = categoryIcon ?: bankLoanIcon ?: bankLoanKind?.iconKey(),
            color = categoryColor ?: bankLoanColor,
            label = categoryName ?: rule.name,
            amount = amount(rule.amountMinor, rule.currencyCode, rule.type, currencies),
            isIncome = rule.type == TransactionType.INCOME,
        ),
    )

    /** Előjellel, mint az Ismétlődő tételek oldalon. */
    private fun amount(minor: Long, code: String, type: TransactionType, currencies: Map<String, Currency>): String {
        val currency = currencies[code] ?: return "$minor $code"
        return if (type == TransactionType.INCOME) MoneyFormatter.format(minor, currency, showPlusSign = true) else MoneyFormatter.format(-minor, currency)
    }
}

/**
 * Nagy méretben a tételek, vagy ha a nevek nem látszhatnak, két darabszám; kicsiben a várók száma és a legközelebbi nap.
 * Összeg csak a nagy méret soraiban lehet.
 */
data class DueRenderer(private val overview: DueOverview<DueLine>, private val today: LocalDate) : DataWidgetRenderer {

    override fun views(context: Context, frame: WidgetFrame): RemoteViews = when {
        overview.items.isEmpty() -> messageViews(
            context, context.getString(R.string.widget_due_empty), context.getString(R.string.rec_title), openPage(context, AppPage.RECURRING),
        )
        isSmall(context, frame) -> small(context, overview.items.first(), frame)
        else -> list(context, frame)
    }

    /** A fejléc alá egy sor (vagy a két darabszám) sem férne be teljesen. */
    private fun isSmall(context: Context, frame: WidgetFrame): Boolean {
        val content = if (frame.options.countOnly) 2 * countHeight(context) else rowHeight(context, frame)
        return frame.size.width < SMALL_WIDTH || frame.size.height < CARD_PADDING + HEADER_HEIGHT * context.fontScale + content
    }

    private fun countHeight(context: Context) = COUNT_TEXT * context.fontScale + COUNT_REST

    /** Nagy betűnél az összeg külön sorba kerül. */
    private fun rowHeight(context: Context, frame: WidgetFrame): Float {
        val amountBelow = if (context.isLargeFont && frame.showAmounts) NAME_TEXT else 0f
        return maxOf(MIN_ROW, (NAME_TEXT + WHEN_TEXT + amountBelow) * context.fontScale + ROW_REST)
    }

    private fun list(context: Context, frame: WidgetFrame): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        val width = frame.size.width - CARD_PADDING - ROW_SIDES
        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_due_title))
        // A kezdőképernyő a meglévő nézeteket frissíti: ami már nem kell, azt el is kell rejteni.
        val hasWaiting = !frame.options.countOnly && overview.waiting > 0
        views.showOnly(R.id.widget_side_alert.takeIf { hasWaiting }, R.id.widget_side, R.id.widget_side_alert)
        views.setOnClickPendingIntent(R.id.widget_root, openPage(context, AppPage.RECURRING))
        views.removeAllViews(R.id.widget_rows)
        if (frame.options.countOnly) {
            views.addView(R.id.widget_rows, count(context, R.plurals.widget_due_waiting, overview.waiting, overview.waiting > 0, width))
            views.addView(R.id.widget_rows, count(context, R.plurals.widget_due_soon, overview.soon, false, width))
        } else {
            if (hasWaiting) {
                val short = context.isLargeFont || frame.size.width < ROOMY_WIDTH
                views.setFittingText(context, R.id.widget_side_alert, waiting(context, short), SMALL_SP, width)
            }
            val rows = rowsThatFit(frame.size.height, HEADER_HEIGHT * context.fontScale, rowHeight(context, frame))
            overview.items.take(rows).forEach { views.addView(R.id.widget_rows, row(context, it, frame)) }
        }
        return views
    }

    private fun waiting(context: Context, short: Boolean): String {
        val text = if (short) R.plurals.widget_due_waiting_short else R.plurals.widget_due_waiting
        return context.resources.getQuantityString(text, overview.waiting, overview.waiting)
    }

    private fun count(context: Context, @PluralsRes text: Int, count: Int, urgent: Boolean, width: Int) =
        RemoteViews(context.packageName, R.layout.widget_due_count_row).apply {
            val view = if (urgent) R.id.widget_value_warning else R.id.widget_value_ok
            showOnly(view, R.id.widget_value_ok, R.id.widget_value_warning)
            setFittingText(context, view, context.resources.getQuantityString(text, count, count, DueItems.SOON_DAYS), COUNT_SP, width)
        }

    private fun row(context: Context, due: DueItem<DueLine>, frame: WidgetFrame): RemoteViews {
        val large = context.isLargeFont
        val line = due.item
        val width = frame.size.width - CARD_PADDING - ROW_SIDES - if (large) 0 else ICON_WIDTH
        return RemoteViews(context.packageName, if (large) R.layout.widget_due_row_large else R.layout.widget_due_row).apply {
            show(R.id.widget_icon, !large)
            val color = line.color ?: context.getColor(R.color.widget_expense).toLong()
            setImageViewBitmap(R.id.widget_icon, WidgetIcons.badge(context, line.icon, color, line.label))
            setTextViewText(R.id.widget_name, line.name)
            whenText(context, due.date, short = frame.size.width / context.fontScale < ROOMY_WIDTH, width)
            if (frame.showAmounts) {
                val amount = if (line.isIncome) R.id.widget_amount_income else R.id.widget_amount_expense
                show(amount, true)
                setFittingText(context, amount, line.amount, NAME_SP, if (large) width else width - MIN_NAME)
            }
        }
    }

    private fun small(context: Context, next: DueItem<DueLine>, frame: WidgetFrame): RemoteViews {
        val countOnly = frame.options.countOnly
        val scale = context.fontScale
        val width = frame.size.width - CARD_PADDING
        val height = frame.size.height - SMALL_PADDING
        // A szám után annyi sor, amennyi elfér: előbb a nap, aztán a név, végül a cím.
        val lines = ((height - SMALL_COUNT_SP * LINE_HEIGHT * scale) / (SMALL_SP * LINE_HEIGHT * scale)).toInt()
        val nameLines = if (countOnly) 0 else 1
        return RemoteViews(context.packageName, R.layout.widget_due_small).apply {
            show(R.id.widget_title, lines > 1 + nameLines)
            val value = if (overview.waiting > 0) R.id.widget_value_warning else R.id.widget_value_ok
            showOnly(value, R.id.widget_value_ok, R.id.widget_value_warning)
            setFittingText(context, value, waiting(context, short = true), minOf(SMALL_COUNT_SP, height / LINE_HEIGHT / scale), width)
            if (!countOnly) setTextViewText(R.id.widget_name, next.item.name)
            show(R.id.widget_name, !countOnly && lines > 1)
            val date = whenText(context, next.date, short = true, width)
            if (lines < 1) showOnly(null, R.id.widget_due_urgent, R.id.widget_due_later)
            val description = listOfNotNull(waiting(context, short = false), next.item.name.takeIf { !countOnly }, date)
            setContentDescription(R.id.widget_root, description.joinToString())
            setOnClickPendingIntent(R.id.widget_root, openPage(context, AppPage.RECURRING))
        }
    }

    /** Az esedékesség napja; a mai és a lejárt figyelmeztető színnel. Visszaadja a kiírt szöveget. */
    private fun RemoteViews.whenText(context: Context, date: LocalDate, short: Boolean, width: Int): String {
        val due = DueWhen.of(date, today)
        val text = text(context, due, short)
        val view = if (due.isUrgent) R.id.widget_due_urgent else R.id.widget_due_later
        showOnly(view, R.id.widget_due_urgent, R.id.widget_due_later)
        setFittingText(context, view, text, SMALL_SP, width)
        return text
    }

    /** @param short későbbi tételnél csak a dátum */
    private fun text(context: Context, due: DueWhen, short: Boolean): String = when (due) {
        is DueWhen.Overdue ->
            if (due.days == 1) context.getString(R.string.widget_due_yesterday)
            else context.resources.getQuantityString(R.plurals.widget_due_overdue, due.days, due.days)
        DueWhen.Today -> context.getString(R.string.widget_due_today)
        DueWhen.Tomorrow -> context.getString(R.string.widget_due_tomorrow)
        is DueWhen.Later -> {
            val pattern = when {
                // Egy év múlva ugyanaz a nap év nélkül félrevezetne.
                due.days >= WITH_YEAR_DAYS -> R.string.fmt_date
                short -> R.string.fmt_short_date
                else -> R.string.widget_due_date
            }
            val date = due.date.format(DateTimeFormatter.ofPattern(context.getString(pattern), context.locale))
            if (short) date else context.resources.getQuantityString(R.plurals.widget_due_later, due.days, due.days, date)
        }
    }

    private companion object {
        const val WITH_YEAR_DAYS = 330

        /** Egy sor (dp): a szövegek a betűmérettel nőnek, a közök nem. */
        const val MIN_ROW = 48f
        const val NAME_TEXT = 20f
        const val WHEN_TEXT = 17f
        const val ROW_REST = 12f
        const val COUNT_TEXT = 22f
        const val COUNT_REST = 4f

        const val ROW_SIDES = 8
        const val ICON_WIDTH = 42
        const val MIN_NAME = 56
        const val SMALL_PADDING = 16

        /** Alapméretű betűvel ettől a szélességtől fér ki a teljes szöveg („szeptember 25., 268 nap múlva”). */
        const val ROOMY_WIDTH = 250

        const val NAME_SP = 14f
        const val COUNT_SP = 15f
        const val SMALL_COUNT_SP = 18f
        const val SMALL_SP = 12f
    }
}

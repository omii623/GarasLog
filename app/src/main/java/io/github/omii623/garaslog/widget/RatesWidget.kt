package io.github.omii623.garaslog.widget

import android.content.Context
import android.text.format.DateFormat
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.currentDateFlow
import io.github.omii623.garaslog.domain.model.CategoryIcon
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.money.CurrencyConverter
import io.github.omii623.garaslog.ui.components.currencyName
import io.github.omii623.garaslog.ui.currency.CurrenciesViewModel
import io.github.omii623.garaslog.ui.navigation.AppPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/** Árfolyamok az alap pénznemhez, a letöltés idejével. */
class RatesWidget : DataWidgetProvider(DataWidget.RATES)

/** „1 [left] = [value] [right]” (a drágább balra); a [value] `null`, ha ehhez a pénznemhez nincs árfolyam. */
data class RateRow(val currency: Currency, val left: String, val right: String, val value: String?)

object RatesWidgetContent : DataWidgetContent {
    /** A betűjelek színe: világos és sötét kártyán is olvasható, mint a kategóriáké. */
    private const val EURO_COLOR = 0xFF29B6F6
    private const val DOLLAR_COLOR = 0xFF66BB6A
    private const val DINAR_COLOR = 0xFFAB47BC
    private const val OTHER_COLOR = 0xFF5C6BC0

    override fun observe(container: AppContainer): Flow<DataWidgetRenderer> = with(container) {
        combine(
            settingsRepository.baseCurrency, currencyRepository.observeCurrencies(), currencyRepository.observeConverter(),
            exchangeRateRepository.observeLastFetchedAt(), currentDateFlow(),
        ) { base, currencies, converter, fetchedAt, today -> RatesRenderer(rows(base, currencies, converter), fetchedAt, today) }.distinctUntilChanged()
    }

    override fun choices(container: AppContainer): Flow<List<WidgetChoice>> = with(container) {
        combine(settingsRepository.baseCurrency, currencyRepository.observeCurrencies()) { base, currencies ->
            val locale = AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()
            currencies.values.filter { it.code != base }
                .map { WidgetChoice(it.code, currencyName(it, locale), CategoryIcon.Letter(badgeText(it.symbol)).encode(), color(it.code)) }
        }.distinctUntilChanged()
    }

    /** Ugyanaz az irány és kerekítés, mint a Pénznemek oldalon. */
    internal fun rows(base: String, currencies: Map<String, Currency>, converter: CurrencyConverter): List<RateRow> =
        CurrenciesViewModel.rateLines(currencies.values.toList(), base, converter).map { line ->
            RateRow(currencies.getValue(line.code), currencies.getValue(line.leftCode).symbol, currencies.getValue(line.rightCode).symbol, line.text)
        }

    internal fun color(code: String): Long = when (code) {
        "EUR" -> EURO_COLOR
        "USD" -> DOLLAR_COLOR
        "RSD" -> DINAR_COLOR
        else -> OTHER_COLOR
    }

    internal fun badgeText(symbol: String): String = symbol.removeSuffix(".")
}

/** Kis méretben egy pénznem nagy számmal, különben annyi sor, amennyi elfér. A letöltés ideje mindig látszik. */
data class RatesRenderer(private val rows: List<RateRow>, private val fetchedAt: Long?, private val today: LocalDate) : DataWidgetRenderer {

    private class Downloaded(val text: String, val isOld: Boolean)

    override fun views(context: Context, frame: WidgetFrame): RemoteViews {
        val shown = frame.options.pick(rows) { it.currency.code }
        return when {
            shown.isEmpty() -> message(context, R.string.widget_rates_no_currency, R.string.widget_rates_no_currency_action)
            // A Pénznemek oldal megnyitáskor magától letölt.
            fetchedAt == null -> message(context, R.string.widget_rates_empty, R.string.widget_rates_empty_action)
            isSmall(context, frame.size) -> small(context, shown.first(), fetchedAt, frame.size)
            else -> list(context, shown, fetchedAt, frame.size)
        }
    }

    private fun message(context: Context, @StringRes text: Int, @StringRes action: Int) =
        messageViews(context, context.getString(text), context.getString(action), openPage(context, AppPage.CURRENCIES))

    /** A fejléc alá egy sor sem férne be teljesen. */
    private fun isSmall(context: Context, size: WidgetSize) =
        size.width < SMALL_WIDTH || size.height < CARD_PADDING + HEADER_HEIGHT * context.fontScale + rowHeight(context, size)

    /** Nagy betűnél és keskenyen a név az érték fölé kerül, mert egymás mellett nem férnek el. */
    private fun isStacked(context: Context, size: WidgetSize) = context.isLargeFont || size.width < STACKED_BELOW

    private fun rowHeight(context: Context, size: WidgetSize): Float {
        val lines = if (isStacked(context, size)) 2 else 1
        return maxOf(MIN_ROW, lines * ROW_TEXT * context.fontScale + ROW_REST)
    }

    private fun list(context: Context, shown: List<RateRow>, fetchedAt: Long, size: WidgetSize): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        val downloaded = downloaded(context, fetchedAt, short = context.isLargeFont)
        val side = if (downloaded.isOld) R.id.widget_side_alert else R.id.widget_side
        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_rates_label))
        views.showOnly(side, R.id.widget_side, R.id.widget_side_alert)
        views.setFittingText(context, side, downloaded.text, SIDE_SP, size.width - CARD_PADDING - ROW_SIDES)
        views.setOnClickPendingIntent(R.id.widget_root, openPage(context, AppPage.CURRENCIES))
        views.removeAllViews(R.id.widget_rows)
        val count = rowsThatFit(size.height, HEADER_HEIGHT * context.fontScale, rowHeight(context, size))
        shown.take(count).forEach { views.addView(R.id.widget_rows, row(context, it, size)) }
        return views
    }

    private fun row(context: Context, row: RateRow, size: WidgetSize): RemoteViews {
        val stacked = isStacked(context, size)
        val showIcon = !context.isLargeFont
        val width = size.width - CARD_PADDING - ROW_SIDES - (if (showIcon) ICON_WIDTH else 0) - (if (stacked) 0 else MIN_NAME)
        return RemoteViews(context.packageName, if (stacked) R.layout.widget_rate_row_stacked else R.layout.widget_rate_row).apply {
            show(R.id.widget_icon, showIcon)
            setImageViewBitmap(R.id.widget_icon, badge(context, row, row.currency.symbol))
            setTextViewText(R.id.widget_name, currencyName(row.currency, context.locale))
            value(context, row, equation(row), VALUE_SP, width)
        }
    }

    /** Jelvénnyel elég a szám, mert a jelvény az egyenlet bal oldala; anélkül az egész egyenlet kell. */
    private fun small(context: Context, row: RateRow, fetchedAt: Long, size: WidgetSize): RemoteViews {
        val downloaded = downloaded(context, fetchedAt, short = context.isLargeFont)
        val showIcon = !context.isLargeFont && size.width >= SMALL_WITH_ICON
        val width = size.width - CARD_PADDING - if (showIcon) ICON_WIDTH else 0
        // A két sor alacsony widgeten is férjen el egymás alatt.
        val height = (size.height - SMALL_PADDING) / context.fontScale / LINE_HEIGHT
        return RemoteViews(context.packageName, R.layout.widget_rate_small).apply {
            show(R.id.widget_icon, showIcon)
            setImageViewBitmap(R.id.widget_icon, badge(context, row, if (row.value == null) row.currency.symbol else row.left))
            val text = if (showIcon && row.value != null) "${row.value} ${row.right}" else equation(row)
            value(context, row, text, minOf(SMALL_VALUE_SP, height * VALUE_PART), width)
            val time = if (downloaded.isOld) R.id.widget_side_alert else R.id.widget_side
            showOnly(time, R.id.widget_side, R.id.widget_side_alert)
            setFittingText(context, time, downloaded.text, minOf(SIDE_SP, height * (1 - VALUE_PART)), width)
            val description = listOf(currencyName(row.currency, context.locale), equation(row) ?: context.getString(R.string.cur_no_rate), downloaded.text)
            setContentDescription(R.id.widget_root, description.joinToString())
            setOnClickPendingIntent(R.id.widget_root, openPage(context, AppPage.CURRENCIES))
        }
    }

    private fun badge(context: Context, row: RateRow, symbol: String) =
        WidgetIcons.letters(context, RatesWidgetContent.badgeText(symbol), RatesWidgetContent.color(row.currency.code))

    private fun equation(row: RateRow): String? = row.value?.let { "1 ${row.left} = $it ${row.right}" }

    /** @param text `null`, ha nincs árfolyam */
    private fun RemoteViews.value(context: Context, row: RateRow, text: String?, maxSp: Float, width: Int) {
        val view = if (row.value == null) R.id.widget_rate_none else R.id.widget_rate
        showOnly(view, R.id.widget_rate, R.id.widget_rate_none)
        setFittingText(context, view, text ?: context.getString(R.string.cur_no_rate), maxSp, width)
    }

    /**
     * A letöltés ideje a telefon időzónájában. Naptári napokban számol, mint a „tegnap”.
     *
     * @param short régi árfolyamnál csak a kora, dátum nélkül
     */
    private fun downloaded(context: Context, fetchedAt: Long, short: Boolean): Downloaded {
        val date = Instant.ofEpochMilli(fetchedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        val days = ChronoUnit.DAYS.between(date, today).toInt()
        val time = DateFormat.getTimeFormat(context).format(Date(fetchedAt))
        val day = date.format(DateTimeFormatter.ofPattern(context.getString(R.string.fmt_short_date), context.locale))
        return when {
            days >= OLD_DAYS -> {
                val age = context.resources.getQuantityString(R.plurals.widget_rates_old, days, days)
                Downloaded(if (short) age else "$age, $day", isOld = true)
            }
            days == 1 -> Downloaded(context.getString(R.string.widget_rates_yesterday, time), isOld = false)
            days == 0 -> Downloaded(context.getString(R.string.widget_rates_today, time), isOld = false)
            // Visszaállított óránál a letöltés a jövőben van: ott csak a dátum igaz.
            else -> Downloaded("$day, $time", isOld = false)
        }
    }

    private companion object {
        const val OLD_DAYS = 2

        /** Sorok (dp): a szöveg a betűmérettel nő, a jelvény és a közök nem. */
        const val MIN_ROW = 40f
        const val ROW_TEXT = 20f
        const val ROW_REST = 8f
        const val ROW_SIDES = 8
        const val ICON_WIDTH = 42
        const val MIN_NAME = 56
        const val STACKED_BELOW = 250

        const val SMALL_PADDING = 16
        const val SMALL_WITH_ICON = 140

        /** Kis méretben a magasság ekkora része a számé, a többi az időé. */
        const val VALUE_PART = 0.6f
        const val VALUE_SP = 14f
        const val SMALL_VALUE_SP = 20f
        const val SIDE_SP = 12f
    }
}

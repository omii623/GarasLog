package io.github.omii623.garaslog.widget

import android.content.Context
import android.widget.RemoteViews
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.local.model.FavoriteItem
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.navigation.AppPage
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Kedvencek: a gyors rögzítést kitöltve nyitó gombok. */
class FavoritesWidget : DataWidgetProvider(DataWidget.FAVORITES)

/** Egy kedvenc gombja a widgeten. */
data class FavoriteLine(val id: Long, val type: TransactionType, val name: String, val icon: String, val color: Long, val amount: String?)

object FavoritesWidgetContent : DataWidgetContent {
    override fun observe(container: AppContainer): Flow<DataWidgetRenderer> = lines(container).map(::FavoritesRenderer).distinctUntilChanged()

    override fun choices(container: AppContainer): Flow<List<WidgetChoice>> =
        lines(container).map { lines -> lines.map { WidgetChoice(it.id.toString(), it.name, it.icon, it.color) } }.distinctUntilChanged()

    private fun lines(container: AppContainer): Flow<List<FavoriteLine>> =
        combine(container.favoriteRepository.observe(), container.currencyRepository.observeCurrencies(), ::favoriteLines)
}

/** A felhasználó sorrendjében; archivált kategóriával nem lehet rögzíteni, ezért az a kedvenc nem látszik. */
internal fun favoriteLines(favorites: List<FavoriteItem>, currencies: Map<String, Currency>): List<FavoriteLine> =
    favorites.filter { !it.categoryArchived }.map { item ->
        val favorite = item.favorite
        val currency = favorite.currencyCode?.let { currencies[it] }
        val amount = favorite.amountMinor?.let { minor -> currency?.let { MoneyFormatter.format(minor, it) } }
        FavoriteLine(favorite.id, favorite.type, favorite.name, item.categoryIcon, item.categoryColor, amount)
    }

/** Annyi gomb egymás mellett, amennyi a szélességben elfér. */
data class FavoritesRenderer(private val lines: List<FavoriteLine>) : DataWidgetRenderer {

    override fun views(context: Context, frame: WidgetFrame): RemoteViews {
        val shown = frame.options.pick(lines) { it.id.toString() }.take(buttonsThatFit(frame.size.width))
        if (shown.isEmpty()) return empty(context)
        val texts = NAME_LINE * context.fontScale + PADDING
        val amountLine = AMOUNT_LINE * context.fontScale
        val showAmounts = frame.showAmounts && frame.size.height >= texts + amountLine
        val iconSpace = frame.size.height - texts - if (showAmounts && shown.any { it.amount != null }) amountLine else 0f
        val look = Look(
            amountAllowed = frame.showAmounts,
            amountVisible = showAmounts,
            icon = !context.isLargeFont && iconSpace >= ICON,
            textWidth = (frame.size.width - GAP * (shown.size - 1)) / shown.size - SIDE_PADDING,
        )
        return RemoteViews(context.packageName, R.layout.widget_favorites).apply {
            removeAllViews(R.id.widget_rows)
            shown.forEach { addView(R.id.widget_rows, button(context, it, look)) }
        }
    }

    /** Ami a gombokon közös, hogy egyformák legyenek. */
    private class Look(
        /** Kikerülhet-e az összeg a kezdőképernyőre. Ha csak a helye hiányzik ([amountVisible]), a felolvasó akkor is mondja. */
        val amountAllowed: Boolean,
        val amountVisible: Boolean,
        val icon: Boolean,
        /** Ennyi hely jut a szövegnek (dp). */
        val textWidth: Int,
    )

    private fun button(context: Context, line: FavoriteLine, look: Look): RemoteViews {
        val amount = line.amount?.takeIf { look.amountAllowed }
        return RemoteViews(context.packageName, R.layout.widget_favorite).apply {
            show(R.id.widget_icon, look.icon)
            if (look.icon) setImageViewBitmap(R.id.widget_icon, WidgetIcons.badge(context, line.icon, line.color, line.name))
            setTextViewText(R.id.widget_name, line.name)
            show(R.id.widget_amount, look.amountVisible && amount != null)
            // Hosszú összegnél inkább kisebb betű: levágva más számnak látszana.
            if (look.amountVisible && amount != null) setFittingText(context, R.id.widget_amount, amount, AMOUNT_SP, look.textWidth)
            setContentDescription(R.id.widget_row, listOfNotNull(line.name, amount).joinToString())
            // Csak az azonosító megy a kérésben: a tartalmát a kis ablak olvassa be.
            setOnClickPendingIntent(R.id.widget_row, activity(context, QuickEntryActivity.intent(context, line.type, favoriteId = line.id)))
        }
    }

    /** Ha van kedvenc, csak épp a kiválasztottakat törölték, a „még nincs” nem lenne igaz. */
    private fun empty(context: Context): RemoteViews {
        val message = if (lines.isEmpty()) R.string.widget_favorites_empty else R.string.widget_favorites_none_chosen
        return messageViews(context, context.getString(message), context.getString(R.string.widget_favorites_edit), openPage(context, AppPage.FAVORITES))
    }

    private companion object {
        /** Egy gomb legkisebb szélessége és a köztük lévő hely (`widget_gap`), dp. */
        const val MIN_BUTTON = 64
        const val GAP = 8

        /** A gomb magassága részenként (dp): a két szövegsor a betűmérettel nő, a többi nem. */
        const val PADDING = 12f
        const val ICON = 34f
        const val NAME_LINE = 18f
        const val AMOUNT_LINE = 16f
        const val AMOUNT_SP = 12f

        /** A gomb két oldalsó margója összesen (dp). */
        const val SIDE_PADDING = 8

        fun buttonsThatFit(width: Int): Int = ((width + GAP) / (MIN_BUTTON + GAP)).coerceIn(1, MAX_WIDGET_ITEMS)
    }
}

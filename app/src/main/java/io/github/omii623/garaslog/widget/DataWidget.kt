package io.github.omii623.garaslog.widget

import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import androidx.annotation.StringRes
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.di.AppContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Négy cella széles widget, két, illetve egy cella magasan. */
private val TALL = WidgetSize(width = 250, height = 180)
private val ONE_ROW = WidgetSize(width = 250, height = 80)

/** Az adatot mutató widgetek. A név a tárolt beállítások kulcsában is benne van: ne nevezd át. */
enum class DataWidget(
    val provider: Class<out AppWidgetProvider>,
    @param:StringRes val label: Int,
    val content: DataWidgetContent,
    /** Méret, ha a kezdőképernyő nem közölt ilyet (dp). */
    val defaultSize: WidgetSize,
    /** Az „Összegek mutatása” kapcsoló csak ott van, ahol van mit elrejteni. */
    val hasAmounts: Boolean = false,
    val hasCountOnly: Boolean = false,
    /** Mit mutat, az a mai naptól is függ: éjfél után újra kell rajzolni. */
    val dependsOnDate: Boolean = false,
    /** Ennyi elem választható a beállító ablakában; egynél a választás a régit cseréli le. */
    val maxItems: Int = MAX_WIDGET_ITEMS,
) {
    BUDGETS(
        BudgetsWidget::class.java, R.string.widget_budgets_label, BudgetsWidgetContent, TALL, hasAmounts = true, dependsOnDate = true,
    ),
    FAVORITES(FavoritesWidget::class.java, R.string.widget_favorites_label, FavoritesWidgetContent, ONE_ROW, hasAmounts = true),
    RATES(RatesWidget::class.java, R.string.widget_rates_label, RatesWidgetContent, TALL, dependsOnDate = true),
    DUE(
        DueWidget::class.java, R.string.widget_due_label, DueWidgetContent, TALL,
        hasAmounts = true, hasCountOnly = true, dependsOnDate = true,
    ),
    BALANCE(BalanceWidget::class.java, R.string.widget_balance_label, BalanceWidgetContent, ONE_ROW, hasAmounts = true, maxItems = 1),
}

/** Egy kitett, adatot mutató widget. */
data class PlacedDataWidget(val id: Int, val widget: DataWidget)

/** A widget mérete dp-ben. */
data class WidgetSize(val width: Int, val height: Int)

/** Amit egy widgetnek a rajzoláshoz tudnia kell magáról. */
data class WidgetFrame(
    val widgetId: Int,
    val size: WidgetSize,
    val options: WidgetOptions = WidgetOptions(),
    /** Már a zárat és az „Összegek elrejtése” beállítást is figyelembe véve. Ha hamis, összeg a [RemoteViews]-ba sem kerülhet. */
    val showAmounts: Boolean = false,
)

/** Egy fajta widget adata és beállítható elemei. */
interface DataWidgetContent {
    /** A mindenkori adat, rajzolásra készen; új érték csak akkor jön, ha változott, ami látszik. */
    fun observe(container: AppContainer): Flow<DataWidgetRenderer>

    /** Miből lehet választani a widget beállító ablakában; üres: ennél a widgetnél nincs mit. */
    fun choices(container: AppContainer): Flow<List<WidgetChoice>> = flowOf(emptyList())
}

/** Egy adott pillanat adatának rajza. A [Context] már az app választott nyelvén ad szöveget. */
interface DataWidgetRenderer {
    fun views(context: Context, frame: WidgetFrame): RemoteViews
}

/** A beállító ablak egy sora. A [key] kerül a [WidgetOptions.items]-be. */
data class WidgetChoice(val key: String, val name: String, val icon: String?, val color: Long)

/** Ennyi elem fér ki legfeljebb egy widgetre. */
const val MAX_WIDGET_ITEMS = 4

/**
 * A widgeten látszó elemek, az [all] sorrendjében. Amíg nincs választás, az elsők; ha minden választott elemet töröltek,
 * üres (helyettük nem kerülhet ki kéretlenül más).
 */
fun <T> WidgetOptions.pick(all: List<T>, key: (T) -> String): List<T> =
    (if (items.isEmpty()) all else all.filter { key(it) in items }).take(MAX_WIDGET_ITEMS)

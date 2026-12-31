package io.github.omii623.garaslog.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetOptions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Az adatot mutató widgetek ([DataWidget]) rajzolása és frissen tartása. */
object DataWidgets {
    /** Olvasási hiba után ennyi idővel próbálja újra. */
    private const val RETRY_MILLIS = 30_000L

    /** Nő, ha widgetet tettek ki, vettek le vagy méreteztek át, vagy változott a dátum: a [keepUpdated] ilyenkor mindent újranéz. */
    private val changes = MutableStateFlow(0)

    /** Az olvasás és a rajzolás együtt: egy régebbi állapot (pl. még látható összegekkel) ne írhasson felül egy újabb rajzot. */
    private val locks = DataWidget.entries.associateWith { Mutex() }

    /** Egy fajta widget minden kitett példányának rajza egy adott pillanatban. */
    private class Drawing(val renderer: DataWidgetRenderer, val options: Map<Int, WidgetOptions>, val lockStateId: String, val hiddenInApp: Boolean)

    fun placed(context: Context): List<PlacedDataWidget> = DataWidget.entries.flatMap { widget -> ids(context, widget).map { PlacedDataWidget(it, widget) } }

    /** Néhány eszközön (widget nélküli rendszer) nincs ilyen szolgáltatás. */
    private fun ids(context: Context, widget: DataWidget): List<Int> {
        val ids: IntArray? = AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, widget.provider))
        return ids?.toList().orEmpty()
    }

    fun onPlacementChanged() = changes.update { it + 1 }

    /** A futó figyelés legfeljebb egy óráig még a régi napot tudná, és a következő változásnál azt rajzolná vissza. */
    fun onDateChanged() = changes.update { it + 1 }

    /** Amíg az app fut, minden adat- és beállításváltozás után újrarajzol. Ami nincs kitéve, annak az adatát nem figyeli. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun keepUpdated(app: CashApplication) = coroutineScope {
        DataWidget.entries.forEach { widget ->
            launch {
                changes.flatMapLatest { if (ids(app, widget).isEmpty()) emptyFlow() else drawings(app, widget) }
                    .conflate()
                    .collect { drawing -> locks.getValue(widget).withLock { draw(app, widget, drawing) } }
            }
        }
    }

    /** Egyszeri újrarajzolás a mostani adattal (a rendszer hívásaiból és a háttérfeladatból). */
    suspend fun refresh(context: Context, widgets: Collection<DataWidget> = DataWidget.entries) {
        val app = context.applicationContext as? CashApplication ?: return
        widgets.filter { ids(app, it).isNotEmpty() }.forEach { widget ->
            locks.getValue(widget).withLock { draw(app, widget, drawings(app, widget).first()) }
        }
    }

    private fun drawings(app: CashApplication, widget: DataWidget): Flow<Drawing> = with(app.container) {
        combine(
            // Olvasási hibánál se maradjon kint egy réginek nem látszó adat, és a többi widget frissítése se álljon le.
            widget.content.observe(this).retryWhen { _, _ ->
                emit(UnavailableRenderer)
                delay(RETRY_MILLIS)
                true
            },
            settingsRepository.widgetOptions.of(widget.name), securityRepository.lockStateId, settingsRepository.hideAmountsDefault,
            ::Drawing,
        )
    }

    private fun draw(context: Context, widget: DataWidget, drawing: Drawing) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        ids(context, widget).forEach { id ->
            val options = drawing.options[id] ?: WidgetOptions()
            val showAmounts = widget.hasAmounts && options.showsAmounts(drawing.lockStateId, drawing.hiddenInApp)
            draw(context, manager, widget, id) { WidgetFrame(id, it, options, showAmounts) to drawing.renderer }
        }
    }

    private fun draw(context: Context, manager: AppWidgetManager, widget: DataWidget, id: Int, frame: (WidgetSize) -> Pair<WidgetFrame, DataWidgetRenderer>) {
        // Android 13 alatt a háttérből rajzolva a rendszer nyelve jönne az app beállított nyelve helyett.
        val localized = ContextCompat.getContextForLanguage(context)
        fun views(size: WidgetSize): RemoteViews = frame(size).let { (f, renderer) -> renderer.views(localized, f) }
        val options = manager.getAppWidgetOptions(id)
        fun size(width: String, height: String) = WidgetSize(
            options.getInt(width).takeIf { it > 0 } ?: widget.defaultSize.width,
            options.getInt(height).takeIf { it > 0 } ?: widget.defaultSize.height,
        )
        val portrait = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val landscape = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        manager.updateAppWidget(id, if (portrait == landscape) views(portrait) else RemoteViews(views(landscape), views(portrait)))
    }
}

/** Ha az adat nem olvasható: semleges felirat, sosem 0 Ft. */
internal object UnavailableRenderer : DataWidgetRenderer {
    override fun views(context: Context, frame: WidgetFrame): RemoteViews =
        messageViews(context, context.getString(R.string.app_name), context.getString(R.string.widget_tap_to_open), openApp(context))
}

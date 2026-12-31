package io.github.omii623.garaslog.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.omii623.garaslog.CashApplication
import kotlinx.coroutines.launch

/** Az adatot mutató widgetek közös része: a rendszer hívásaira újrarajzol, és rendben tartja a tárolt beállításokat. */
open class DataWidgetProvider(private val widget: DataWidget) : AppWidgetProvider() {
    /** A rendszer ugyanabban a hívásban az [onRestored] után az [onUpdate]-et is meghívja. */
    private var restored = false

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!restored) redraw(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) = redraw(context)

    override fun onDeleted(context: Context, appWidgetIds: IntArray) = inBackground(context) {
        it.container.settingsRepository.widgetOptions.remove(appWidgetIds.toList())
        DataWidgets.onPlacementChanged()
    }

    override fun onDisabled(context: Context) {
        if (context.applicationContext is CashApplication) WidgetWork.sync(context)
    }

    /** Az átírás és az újrarajzolás egy művelet: a rendszer csak a kettő után állíthatja le az appot. */
    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        if (context.applicationContext !is CashApplication) return
        restored = true
        inBackground(context) {
            it.container.settingsRepository.widgetOptions.move(widget.name, oldWidgetIds.zip(newWidgetIds).toMap())
            update(it)
        }
    }

    private fun redraw(context: Context) = inBackground(context, ::update)

    private suspend fun update(app: CashApplication) {
        app.container.settingsRepository.widgetOptions.keepOnly(widget.name, DataWidgets.placed(app).filter { it.widget == widget }.map { it.id })
        DataWidgets.onPlacementChanged()
        WidgetWork.sync(app)
        DataWidgets.refresh(app, listOf(widget))
    }
}

/** Átállított óra, időzóna vagy rendszernyelv: a dátumok és a szövegek újrarajzolása. (Az éjféli napváltásról a rendszer nem szól.) */
class WidgetClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        inBackground(context) {
            WidgetWork.sync(it, clockChanged = true)
            DataWidgets.onDateChanged()
            DataWidgets.refresh(it)
        }
    }

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED)
    }
}

/** A rendszer addig nem állítja le az appot, amíg az [action] be nem fejeződik. */
private fun BroadcastReceiver.inBackground(context: Context, action: suspend (CashApplication) -> Unit) {
    val app = context.applicationContext as? CashApplication ?: return
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    app.container.appScope.launch {
        try {
            action(app)
        } finally {
            pending?.finish()
        }
    }
}

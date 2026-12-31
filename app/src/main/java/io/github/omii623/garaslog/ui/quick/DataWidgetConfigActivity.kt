package io.github.omii623.garaslog.ui.quick

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.widget.DataWidget
import io.github.omii623.garaslog.widget.DataWidgets
import io.github.omii623.garaslog.widget.PlacedDataWidget

/**
 * Egy adatot mutató widget beállító ablaka. A kezdőképernyő nyitja (a widget hosszú nyomására, Android 12 alatt a
 * kihelyezéskor is), vagy az app a Gyors rögzítés oldaláról. Zárolt appnál mindig PIN kell hozzá: itt engedhető ki az adat.
 */
class DataWidgetConfigActivity : QuickWindowActivity() {

    private val viewModel: DataWidgetConfigViewModel by viewModels { AppViewModelProvider.Factory }
    private var placed: PlacedDataWidget? = null

    override val alwaysLocked = true

    override fun onCreate(savedInstanceState: Bundle?) {
        placed = findWidget()
        super.onCreate(savedInstanceState)
        // Kihelyezéskor a „Kész” nélküli kilépés azt jelenti, hogy mégsem kell a widget.
        setResult(Activity.RESULT_CANCELED, result())
        placed?.let(viewModel::open) ?: finish()
        // Kihelyezéskor nem minden kezdőképernyő szól a widgetnek: az első rajz innen is induljon el.
        DataWidgets.onPlacementChanged()
    }

    private fun widgetId() = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

    private fun findWidget(): PlacedDataWidget? {
        val provider = AppWidgetManager.getInstance(this)?.getAppWidgetInfo(widgetId())?.provider?.className
        return DataWidget.entries.firstOrNull { it.provider.name == provider }?.let { PlacedDataWidget(widgetId(), it) }
    }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId())

    @Composable
    override fun Window(access: QuickAccess) {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val shown = state
        if (shown == null) {
            QuickScrim(::closeWindow)
            return
        }
        DataWidgetConfigScreen(
            shown,
            DataWidgetConfigActions(
                onItem = viewModel::setItem,
                onAmounts = viewModel::setAmounts,
                onCountOnly = viewModel::setCountOnly,
                onPage = { page ->
                    setResult(Activity.RESULT_OK, result())
                    startActivity(MainActivity.openPageIntent(this, page))
                    finish()
                },
                onDone = {
                    setResult(Activity.RESULT_OK, result())
                    closeWindow()
                },
                onClose = ::closeWindow,
            ),
        )
    }

    companion object {
        fun intent(context: Context, widgetId: Int): Intent =
            Intent(context, DataWidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
    }
}

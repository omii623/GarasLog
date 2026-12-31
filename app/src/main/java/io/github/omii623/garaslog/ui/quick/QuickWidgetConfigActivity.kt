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
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.widget.PlacedWidget
import io.github.omii623.garaslog.widget.QuickWidget

/**
 * Egy widget beállító ablaka. A kezdőképernyő nyitja (a widget hosszú nyomására, Android 12 alatt a kihelyezéskor is), vagy
 * az app a Gyors rögzítés oldaláról.
 */
class QuickWidgetConfigActivity : QuickWindowActivity() {

    private val viewModel: QuickWidgetConfigViewModel by viewModels { AppViewModelProvider.Factory }
    private var placed: PlacedWidget? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        placed = findWidget()
        super.onCreate(savedInstanceState)
        // Kihelyezéskor a „Kész” nélküli kilépés azt jelenti, hogy mégsem kell a widget.
        setResult(Activity.RESULT_CANCELED, result())
        if (placed == null) finish()
    }

    private fun widgetId() = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

    private fun findWidget(): PlacedWidget? {
        val provider = AppWidgetManager.getInstance(this)?.getAppWidgetInfo(widgetId())?.provider?.className
        return QuickWidget.entries.firstOrNull { it.provider.name == provider }?.let { PlacedWidget(widgetId(), it) }
    }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId())

    @Composable
    override fun Window(access: QuickAccess) {
        val widget = placed ?: return
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        if (state.isLoading) {
            QuickScrim(::closeWindow)
            return
        }
        QuickWidgetConfigScreen(
            widget,
            state,
            onAccount = { type, account -> viewModel.setAccount(widget, type, account) },
            onDone = {
                setResult(Activity.RESULT_OK, result())
                closeWindow()
            },
            onClose = ::closeWindow,
        )
    }

    companion object {
        fun intent(context: Context, widgetId: Int): Intent =
            Intent(context, QuickWidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
    }
}

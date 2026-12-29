package io.github.omii623.garaslog.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.core.content.ContextCompat
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetAccounts
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Az egysoros widgetek: a gombjaik a gyors rögzítés ablakát nyitják. Egyenleg egyiken sem látszik. */
enum class QuickWidget(
    val provider: Class<out AppWidgetProvider>,
    @param:LayoutRes val layout: Int,
    /** Ennél keskenyebben (dp) csak az ikonok látszanak, felirat nélkül. */
    val labelMinWidth: Int,
    val types: List<TransactionType>,
) {
    EXPENSE(QuickExpenseWidget::class.java, R.layout.widget_quick_expense, labelMinWidth = 100, listOf(TransactionType.EXPENSE)),
    EXPENSE_INCOME(
        QuickExpenseIncomeWidget::class.java, R.layout.widget_quick_expense_income, labelMinWidth = 210,
        listOf(TransactionType.EXPENSE, TransactionType.INCOME),
    ),
}

object QuickWidgets {

    /** A kitett widgetek. Néhány eszközön (widget nélküli rendszer) nincs ilyen szolgáltatás. */
    fun placed(context: Context): List<PlacedWidget> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptyList()
        return QuickWidget.entries.flatMap { widget ->
            val ids: IntArray? = manager.getAppWidgetIds(ComponentName(context, widget.provider))
            ids?.map { PlacedWidget(it, widget) }.orEmpty()
        }
    }

    /** Az összes kitett widget újrarajzolása, a gombokhoz választott számlák nevével. */
    suspend fun refresh(context: Context) {
        val placed = placed(context)
        if (placed.isEmpty()) return
        val names = (context.applicationContext as? CashApplication)?.container?.widgetAccountNames()?.first().orEmpty()
        val manager = AppWidgetManager.getInstance(context)
        placed.forEach { (id, widget) -> update(context, manager, widget, id, names) }
    }

    /** Újrarajzolás, ha egy gomb számlája, vagy annak neve megváltozik (átnevezés, archiválás, visszaállítás). */
    suspend fun keepUpdated(app: CashApplication) = app.container.widgetAccountNames().distinctUntilChanged().collect { refresh(app) }

    /** Csak a külön választott, aktív számlák: a többi gomb az alapszámlával nyílik, azon nincs név. */
    private fun AppContainer.widgetAccountNames(): Flow<Map<WidgetButton, String>> =
        combine(settingsRepository.widgetAccounts.all, accountRepository.observeActive()) { chosen, accounts ->
            buildMap { chosen.forEach { (button, id) -> accounts.firstOrNull { it.id == id }?.let { put(button, it.name) } } }
        }

    fun update(context: Context, manager: AppWidgetManager, widget: QuickWidget, id: Int, accountNames: Map<WidgetButton, String> = emptyMap()) {
        // 0: a kezdőképernyő nem közölt méretet; ilyenkor a felirat látszik.
        val width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val showLabels = width == 0 || width >= widget.labelMinWidth
        val views = RemoteViews(context.packageName, widget.layout)
        widget.types.forEach { type ->
            val button = WidgetButton(id, type)
            // Android 13 alatt a háttérből rajzolva a rendszer nyelve jönne az app beállított nyelve helyett.
            views.button(ContextCompat.getContextForLanguage(context), button, showLabels, accountNames[button])
        }
        manager.updateAppWidget(id, views)
    }

    private fun RemoteViews.button(context: Context, button: WidgetButton, showLabel: Boolean, accountName: String?) {
        val income = button.type == TransactionType.INCOME
        val view = if (income) R.id.widget_income else R.id.widget_expense
        val account = if (income) R.id.widget_income_account else R.id.widget_expense_account
        val title = context.getString(if (income) R.string.form_title_income else R.string.form_title_expense)
        setTextViewText(
            if (income) R.id.widget_income_label else R.id.widget_expense_label,
            context.getString(if (income) R.string.home_month_income else R.string.home_month_expense),
        )
        setTextViewText(account, accountName.orEmpty())
        setViewVisibility(account, if (accountName != null) View.VISIBLE else View.GONE)
        setViewVisibility(if (income) R.id.widget_income_texts else R.id.widget_expense_texts, if (showLabel) View.VISIBLE else View.GONE)
        setContentDescription(view, if (accountName == null) title else context.getString(R.string.widget_button_account, title, accountName))
        setOnClickPendingIntent(view, openIntent(context, button))
    }

    private fun openIntent(context: Context, button: WidgetButton): PendingIntent = PendingIntent.getActivity(
        context,
        // Gombonként külön kérés, különben két gomb (vagy két widget) ugyanazt nyitná.
        button.widgetId * TransactionType.entries.size + button.type.ordinal,
        QuickEntryActivity.intent(context, button.type, button.widgetId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Egy kitett widget: a rendszertől kapott azonosítója és a fajtája. */
data class PlacedWidget(val id: Int, val widget: QuickWidget)

open class QuickWidgetProvider(private val widget: QuickWidget) : AppWidgetProvider() {
    /** A rendszer ugyanabban a hívásban az [onRestored] után az [onUpdate]-et is meghívja. */
    private var restored = false

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!restored) redraw(context, appWidgetManager, appWidgetIds)
    }

    /** Átméretezéskor a felirat megjelenik vagy eltűnik. */
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) =
        redraw(context, appWidgetManager, intArrayOf(appWidgetId))

    override fun onDeleted(context: Context, appWidgetIds: IntArray) = inBackground(context) { it.remove(appWidgetIds.toList()) }

    /** Az átírás és az újrarajzolás egy művelet: a rendszer csak a kettő után állíthatja le az appot. */
    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        if (context.applicationContext !is CashApplication) return
        restored = true
        inBackground(context) {
            it.move(widget.name, oldWidgetIds.zip(newWidgetIds).toMap())
            QuickWidgets.refresh(context)
        }
    }

    /** A számlák nevét a háttérben olvassuk be; a gomb addig is működik (a számlát az ablak maga keresi ki). */
    private fun redraw(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (context.applicationContext is CashApplication) {
            inBackground(context) { QuickWidgets.refresh(context) }
        } else {
            ids.forEach { QuickWidgets.update(context, manager, widget, it) }
        }
    }

    private fun inBackground(context: Context, action: suspend (WidgetAccounts) -> Unit) {
        val container = (context.applicationContext as? CashApplication)?.container ?: return
        val pending: PendingResult? = goAsync()
        container.appScope.launch {
            try {
                action(container.settingsRepository.widgetAccounts)
            } finally {
                pending?.finish()
            }
        }
    }
}

/** Egyetlen Kiadás gomb. */
class QuickExpenseWidget : QuickWidgetProvider(QuickWidget.EXPENSE)

/** Kiadás és Bevétel gomb egymás mellett. */
class QuickExpenseIncomeWidget : QuickWidgetProvider(QuickWidget.EXPENSE_INCOME)

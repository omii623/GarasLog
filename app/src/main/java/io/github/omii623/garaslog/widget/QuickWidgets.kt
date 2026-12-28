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
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity

/** Az egysoros widgetek: a gombjaik a gyors rögzítés ablakát nyitják. Egyenleg egyiken sem látszik. */
enum class QuickWidget(
    val provider: Class<out AppWidgetProvider>,
    @param:LayoutRes val layout: Int,
    /** Ennél keskenyebben (dp) csak az ikonok látszanak, felirat nélkül. */
    val labelMinWidth: Int,
    val hasIncome: Boolean,
) {
    EXPENSE(QuickExpenseWidget::class.java, R.layout.widget_quick_expense, labelMinWidth = 100, hasIncome = false),
    EXPENSE_INCOME(QuickExpenseIncomeWidget::class.java, R.layout.widget_quick_expense_income, labelMinWidth = 210, hasIncome = true),
}

object QuickWidgets {

    /** Az összes kitett widget újrarajzolása (pl. nyelvváltás után). */
    fun refresh(context: Context) {
        // Néhány eszközön (widget nélküli rendszer) nincs ilyen szolgáltatás.
        val manager = AppWidgetManager.getInstance(context) ?: return
        QuickWidget.entries.forEach { widget ->
            manager.getAppWidgetIds(ComponentName(context, widget.provider))?.forEach { update(context, manager, widget, it) }
        }
    }

    fun update(context: Context, manager: AppWidgetManager, widget: QuickWidget, id: Int) {
        // 0: a kezdőképernyő nem közölt méretet; ilyenkor a felirat látszik.
        val width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        manager.updateAppWidget(id, views(context, widget, showLabels = width == 0 || width >= widget.labelMinWidth))
    }

    fun views(context: Context, widget: QuickWidget, showLabels: Boolean): RemoteViews =
        RemoteViews(context.packageName, widget.layout).apply {
            button(context, TransactionType.EXPENSE, R.id.widget_expense, R.id.widget_expense_label, showLabels)
            if (widget.hasIncome) button(context, TransactionType.INCOME, R.id.widget_income, R.id.widget_income_label, showLabels)
        }

    private fun RemoteViews.button(context: Context, type: TransactionType, button: Int, label: Int, showLabel: Boolean) {
        val income = type == TransactionType.INCOME
        setTextViewText(label, context.getString(if (income) R.string.home_month_income else R.string.home_month_expense))
        setViewVisibility(label, if (showLabel) View.VISIBLE else View.GONE)
        setContentDescription(button, context.getString(if (income) R.string.form_title_income else R.string.form_title_expense))
        setOnClickPendingIntent(button, openIntent(context, type))
    }

    private fun openIntent(context: Context, type: TransactionType): PendingIntent = PendingIntent.getActivity(
        context,
        type.ordinal, // típusonként külön kérés, különben a két gomb ugyanazt nyitná
        QuickEntryActivity.intent(context, type),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

open class QuickWidgetProvider(private val widget: QuickWidget) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { QuickWidgets.update(context, appWidgetManager, widget, it) }
    }

    /** Átméretezéskor a felirat megjelenik vagy eltűnik. */
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        QuickWidgets.update(context, appWidgetManager, widget, appWidgetId)
    }
}

/** Egyetlen Kiadás gomb. */
class QuickExpenseWidget : QuickWidgetProvider(QuickWidget.EXPENSE)

/** Kiadás és Bevétel gomb egymás mellett. */
class QuickExpenseIncomeWidget : QuickWidgetProvider(QuickWidget.EXPENSE_INCOME)

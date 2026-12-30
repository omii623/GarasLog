package io.github.omii623.garaslog.widget

import android.content.Context
import android.util.TypedValue
import android.widget.RemoteViews
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.home.HomeViewModel
import io.github.omii623.garaslog.ui.navigation.AppPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Egy számla egyenlege. */
class BalanceWidget : DataWidgetProvider(DataWidget.BALANCE)

/** Egy számla a widgeten. */
data class BalanceLine(val accountId: Long, val name: String, val icon: String, val color: Long, val amount: String, val isNegative: Boolean)

object BalanceWidgetContent : DataWidgetContent {
    override fun observe(container: AppContainer): Flow<DataWidgetRenderer> = lines(container).map(::BalanceRenderer).distinctUntilChanged()

    override fun choices(container: AppContainer): Flow<List<WidgetChoice>> =
        lines(container).map { lines -> lines.map { WidgetChoice(it.accountId.toString(), it.name, it.icon, it.color) } }.distinctUntilChanged()

    /** A számlák sorrendjében; archivált számla nem látszik. */
    private fun lines(container: AppContainer): Flow<List<BalanceLine>> = with(container) {
        combine(accountRepository.observeActiveWithBalance(), currencyRepository.observeCurrencies()) { accounts, currencies ->
            accounts.mapNotNull { (account, balance) ->
                currencies[account.currencyCode]?.let { currency ->
                    BalanceLine(account.id, account.name, account.icon, account.color, MoneyFormatter.format(balance, currency), balance < 0)
                }
            }
        }
    }
}

/** A számla neve és alatta az egyenlege; engedély nélkül csillagok, mint az appban. */
data class BalanceRenderer(private val lines: List<BalanceLine>) : DataWidgetRenderer {

    override fun views(context: Context, frame: WidgetFrame): RemoteViews {
        val line = frame.options.pick(lines) { it.accountId.toString() }.firstOrNull()
            ?: return messageViews(
                context, context.getString(R.string.widget_balance_empty), context.getString(R.string.widget_balance_empty_action),
                openPage(context, AppPage.ACCOUNTS),
            )
        return card(context, line, frame)
    }

    private fun card(context: Context, line: BalanceLine, frame: WidgetFrame): RemoteViews {
        val showIcon = !context.isLargeFont && frame.size.width >= WITH_ICON
        val width = frame.size.width - CARD_PADDING - if (showIcon) ICON_WIDTH else 0
        // A két sor alacsony widgeten is férjen el egymás alatt.
        val height = (frame.size.height - PADDING) / context.fontScale / LINE_HEIGHT
        return RemoteViews(context.packageName, R.layout.widget_balance).apply {
            show(R.id.widget_icon, showIcon)
            setImageViewBitmap(R.id.widget_icon, WidgetIcons.badge(context, line.icon, line.color, line.name))
            setTextViewText(R.id.widget_name, line.name)
            setTextViewTextSize(R.id.widget_name, TypedValue.COMPLEX_UNIT_SP, minOf(NAME_SP, height * (1 - VALUE_PART)))
            // A takart egyenlegről az se derüljön ki, hogy mínuszos.
            val value = if (frame.showAmounts && line.isNegative) R.id.widget_value_over else R.id.widget_value_ok
            showOnly(value, R.id.widget_value_ok, R.id.widget_value_over)
            // A nem látszó nézetben se maradjon korábbi összeg.
            setTextViewText(R.id.widget_value_over, "")
            setFittingText(context, value, if (frame.showAmounts) line.amount else HomeViewModel.MASK, minOf(VALUE_SP, height * VALUE_PART), width)
            val spoken = if (frame.showAmounts) line.amount else context.getString(R.string.widget_balance_hidden)
            setContentDescription(R.id.widget_root, "${line.name}, $spoken")
            setOnClickPendingIntent(R.id.widget_root, openAccount(context, line.accountId))
        }
    }

    private companion object {
        const val PADDING = 16
        const val WITH_ICON = 140
        const val ICON_WIDTH = 42

        /** A magasság ekkora része az egyenlegé, a többi a névé. */
        const val VALUE_PART = 0.6f
        const val VALUE_SP = 20f
        const val NAME_SP = 13f
    }
}

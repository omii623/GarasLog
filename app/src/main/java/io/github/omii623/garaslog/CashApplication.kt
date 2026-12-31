package io.github.omii623.garaslog

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.notifications.BudgetAlerts
import io.github.omii623.garaslog.notifications.BudgetNotifications
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.notifications.RecurringWorker
import io.github.omii623.garaslog.widget.DataWidgets
import io.github.omii623.garaslog.widget.QuickWidgets
import io.github.omii623.garaslog.widget.WidgetWork
import kotlinx.coroutines.launch

open class CashApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        startUp()
    }

    /** Indítási teendők (kezdő adatok, hálózat, háttérfeladat). A felületi tesztek ezt cserélik le. */
    protected open fun startUp() {
        container.start()
        // Az alkalmazászár a folyamat előtérbe/háttérbe kerülését figyeli (az Activity újralétrehozását nem).
        container.appLockManager.attach(ProcessLifecycleOwner.get().lifecycle)
        RecurringNotifications.createChannel(this)
        BudgetNotifications.createChannel(this)
        container.appScope.launch { budgetAlerts().run() }
        RecurringWorker.schedule(this)
        container.appScope.launch { QuickWidgets.keepUpdated(this@CashApplication) }
        container.appScope.launch { DataWidgets.keepUpdated(this@CashApplication) }
        WidgetWork.sync(this)
    }

    private fun budgetAlerts() = with(container) {
        BudgetAlerts(budgetRepository, categoryRepository, settingsRepository.budgetNoticeLog) { BudgetNotifications.show(this@CashApplication, it) }
    }
}

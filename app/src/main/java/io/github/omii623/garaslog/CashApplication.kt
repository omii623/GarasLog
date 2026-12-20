package io.github.omii623.garaslog

import android.app.Application
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.notifications.RecurringWorker

class CashApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this).also { it.start() }
        RecurringNotifications.createChannel(this)
        RecurringWorker.schedule(this)
    }
}

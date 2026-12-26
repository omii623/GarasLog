package io.github.omii623.garaslog

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.notifications.RecurringWorker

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
        RecurringWorker.schedule(this)
    }
}

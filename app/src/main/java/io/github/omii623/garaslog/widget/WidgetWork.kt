package io.github.omii623.garaslog.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.omii623.garaslog.CashApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** A widgetek háttérfeladatai. Csak akkor futnak, ha van kitett widget, amelynek kellenek. */
object WidgetWork {
    private const val DAY_WORK = "widget_day"
    private const val RATES_WORK = "widget_rates"

    /** @param clockChanged az éjfélre időzített feladatot a mostani óra szerint újra kell időzíteni */
    fun sync(context: Context, clockChanged: Boolean = false) {
        val placed = DataWidgets.placed(context).map { it.widget }.toSet()
        val work = WorkManager.getInstance(context)
        if (placed.any { it.dependsOnDate }) {
            scheduleDay(work, if (clockChanged) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP)
        } else {
            work.cancelUniqueWork(DAY_WORK)
        }
        if (DataWidget.RATES in placed) scheduleRates(work) else work.cancelUniqueWork(RATES_WORK)
    }

    /** A futó feladatból: a következő éjfélre. A KEEP itt nem jó, mert a mostani még nem ért véget. */
    internal fun scheduleNextDay(context: Context) {
        if (DataWidgets.placed(context).any { it.widget.dependsOnDate }) {
            scheduleDay(WorkManager.getInstance(context), ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
    }

    private fun scheduleDay(work: WorkManager, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<WidgetDayWorker>().setInitialDelay(untilNextDay(LocalDateTime.now())).build()
        work.enqueueUniqueWork(DAY_WORK, policy, request)
    }

    private fun scheduleRates(work: WorkManager) {
        val request = PeriodicWorkRequestBuilder<WidgetRatesWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniquePeriodicWork(RATES_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Éjfél után egy perccel, hogy egy kicsit korán futó feladat se az előző napot rajzolja. */
    internal fun untilNextDay(now: LocalDateTime): Duration = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(1))
}

/** Napváltás után: az új nap (és hónap) szerint rajzol újra. Alvó telefonon késhet. */
class WidgetDayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CashApplication
        try {
            app.container.recurringRepository.generateDue()
            DataWidgets.onDateChanged()
            DataWidgets.refresh(app)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            // Egy rajz kimaradhat, de sikertelen feladat után a hozzáfűzött következő nap sem futna le.
        }
        WidgetWork.scheduleNextDay(app)
        return Result.success()
    }
}

/** Naponta egy árfolyam-letöltés, amíg van kitett Árfolyam widget. Hiba esetén marad a régi, a korával együtt. */
class WidgetRatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CashApplication
        // Az indulási 12 órás határral kimaradhatna egy nap, és jó hálózat mellett is réginek látszana az árfolyam.
        val rates = app.container.exchangeRateRepository
        rates.refreshIfStale(maxAgeMs = FRESH_MILLIS)
        DataWidgets.refresh(app, listOf(DataWidget.RATES))
        val fetchedAt = rates.observeLastFetchedAt().first()
        val isFresh = fetchedAt != null && System.currentTimeMillis() - fetchedAt <= FRESH_MILLIS
        // Átmeneti hiba miatt ne kelljen egy napot várni.
        return if (isFresh || runAttemptCount >= MAX_RETRIES) Result.success() else Result.retry()
    }

    private companion object {
        val FRESH_MILLIS = TimeUnit.HOURS.toMillis(1)
        const val MAX_RETRIES = 3
    }
}

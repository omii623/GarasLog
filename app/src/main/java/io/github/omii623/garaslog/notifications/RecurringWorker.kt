package io.github.omii623.garaslog.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.omii623.garaslog.CashApplication
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Napi háttérfeladat: létrehozza az esedékes ismétlődő tételeket, és ha van jóváhagyandó,
 * értesítést küld (ha a felhasználó nem kapcsolta ki).
 */
class RecurringWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as CashApplication).container
        val today = LocalDate.now()
        container.recurringRepository.generateDue(today)
        if (RecurringNotifications.canNotify(applicationContext)) {
            container.recurringReminder.remind(today) { RecurringNotifications.showPending(applicationContext, it) }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "recurring_daily"

        /**
         * A feladat első futását erre az időpontra igazítjuk. Ez csak a kezdeti késleltetést
         * határozza meg: a periodikus WorkManager-feladat a további futásokat az előzőhöz képest
         * ütemezi (rugalmas időablakkal, Doze/akkumulátorkímélés mellett késhet is), így az
         * időpont idővel elcsúszhat. Pontos 08:00-s értesítés tehát nem garantált.
         */
        private val NOTIFY_AT: LocalTime = LocalTime.of(8, 0)

        /**
         * Naponta kb. egyszer fut; többszöri hívás nem hoz létre újabb feladatot.
         * A [ExistingPeriodicWorkPolicy.KEEP] miatt a már meglévő feladat megmarad, ezért
         * az ismételt hívás az elcsúszott időpontot sem igazítja vissza [NOTIFY_AT]-hoz.
         */
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            var nextRun = now.toLocalDate().atTime(NOTIFY_AT)
            if (!nextRun.isAfter(now)) nextRun = nextRun.plusDays(1)
            val request = PeriodicWorkRequestBuilder<RecurringWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, nextRun).toMinutes(), TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

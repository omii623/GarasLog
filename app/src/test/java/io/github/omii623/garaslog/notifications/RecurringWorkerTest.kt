package io.github.omii623.garaslog.notifications

import android.Manifest
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.data.local.seed.DatabaseSeeder
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Az app hálózat és ütemezés nélkül; az indulási `generateDue()` hívást a tesztek maguk végzik. */
class WorkerTestApplication : CashApplication() {
    override fun startUp() = runBlocking {
        val database = CashDatabase.build(this@WorkerTestApplication)
        DatabaseSeeder(database).seedIfEmpty()
        database.close()
        RecurringNotifications.createChannel(this@WorkerTestApplication)
    }
}

/** A napi háttérfeladat: akkor is szól, ha az esedékes tételt már az app indulása létrehozta (#31). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = WorkerTestApplication::class)
class RecurringWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<WorkerTestApplication>()
    private val container get() = app.container
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val today = LocalDate.now()

    @Before fun setUp() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        container.settingsRepository.clear()
    }

    /** Havi szabály, amelynek az első tétele [due] napon esedékes, de még nem jött létre. */
    private suspend fun rule(due: LocalDate): Long {
        val account = container.accountRepository.observeActive().first().first()
        val category = container.categoryRepository.observeCategories(CategoryType.EXPENSE).first().first()
        return container.recurringRepository.saveRule(
            RecurringRuleEntity(
                name = "Albérlet", type = TransactionType.EXPENSE, amountMinor = 150_000, currencyCode = account.currencyCode,
                accountId = account.id, categoryId = category.id, frequency = RecurrenceFrequency.MONTHLY, startDate = due, nextDueDate = due,
            ),
            today = due.minusDays(1),
        )
    }

    private suspend fun runWorker() {
        val result = TestListenableWorkerBuilder<RecurringWorker>(app).build().doWork()
        assertEquals(ListenableWorker.Result.success(), result)
    }

    private fun shown() = shadowOf(notifications).size()

    @Test fun `értesít, ha a tételt az app indulása hozta létre`() = runBlocking {
        rule(due = today)
        assertEquals(1, container.recurringRepository.generateDue()) // ezt teszi az AppContainer.start()
        runWorker()
        assertEquals(1, shown())
    }

    @Test fun `ugyanarról a tételről nem szól kétszer`() = runBlocking {
        rule(due = today)
        runWorker()
        assertEquals(1, shown())
        notifications.cancelAll()
        runWorker()
        assertEquals(0, shown())
    }

    @Test fun `az elhalasztott tétel az új napján ismét jelez`() = runBlocking {
        rule(due = today.minusDays(3))
        container.recurringRepository.generateDue(today.minusDays(3))
        val pending = container.recurringRepository.observePending().first().single()
        container.recurringRepository.postpone(pending.id, today)
        runWorker()
        assertEquals(1, shown())
    }

    @Test fun `új esedékesség az előző értesítés után ismét jelez`() = runBlocking {
        rule(due = today.minusDays(1))
        container.settingsRepository.recurringNoticeLog.setLastShown(today.minusDays(1))
        runWorker()
        assertEquals("a tegnapiról már szólt", 0, shown())
        rule(due = today)
        runWorker()
        assertEquals(1, shown())
    }

    @Test fun `kikapcsolt értesítésnél nem szól`() = runBlocking {
        container.settingsRepository.setRecurringNotifications(false)
        rule(due = today)
        runWorker()
        assertEquals(0, shown())
    }
}

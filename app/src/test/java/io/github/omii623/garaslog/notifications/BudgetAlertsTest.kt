package io.github.omii623.garaslog.notifications

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.BudgetEntity
import io.github.omii623.garaslog.data.repository.BudgetRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

/** Költségkeret-értesítés: a küszöbnél és túllépéskor havonta egyszer (#39). A keret 10 000 Ft, a küszöb 80%. */
@RunWith(AndroidJUnit4::class)
class BudgetAlertsTest : ReconcileTestBase() {
    override val today: LocalDate = LocalDate.of(2026, 12, 26)
    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
    private val day = MutableStateFlow(today)
    private val shown = CopyOnWriteArrayList<BudgetAlert>()
    private var allowed = true

    @Before fun clearSettings() = runBlocking { settings.clear() }

    private suspend fun budget(notify: Boolean = true) =
        db.budgetDao().insert(BudgetEntity(categoryId = food, limitMinor = 10_000, currencyCode = "HUF", warnThresholdPercent = 80, notify = notify))

    private fun CoroutineScope.watch(): Job {
        val budgets = BudgetRepository(categories, transactions, currencies)
        val alerts = BudgetAlerts(budgets, categories, settings.budgetNoticeLog, day) { alert -> allowed.also { if (it) shown += alert } }
        return launch { alerts.run() }
    }

    private suspend fun awaitShown(count: Int) = withTimeout(TIMEOUT) { while (shown.size < count) delay(10) }

    /** Megvárja, hogy a figyelő biztosan feldolgozza az utolsó változást is. */
    private suspend fun settle() = delay(300)

    @Test fun `küszöbnél és túllépéskor egyszer-egyszer szól`() = runBlocking {
        budget()
        expense(7_900)
        val job = watch()
        settle()
        assertEquals(emptyList<BudgetAlert>(), shown)
        expense(100)
        awaitShown(1)
        assertEquals(BudgetAlert(food, "Élelmiszer", 80, isOver = false), shown.last())
        expense(500)
        settle()
        assertEquals(1, shown.size)
        expense(2_000)
        awaitShown(2)
        assertEquals(BudgetAlert(food, "Élelmiszer", 105, isOver = true), shown.last())
        // A leállítás előtt kerüljön be a nyilvántartásba is.
        withTimeout(TIMEOUT) { settings.budgetNoticeLog.sent.first { keys -> keys.any { it.endsWith("|OVER") } } }
        job.cancelAndJoin()
        // Az app újraindulása után sem ismétel.
        val again = watch()
        settle()
        assertEquals(2, shown.size)
        // Új hónapban újra érvényes.
        expense(9_000, LocalDate.of(2027, 1, 2))
        day.value = LocalDate.of(2027, 1, 2)
        awaitShown(3)
        assertEquals(90 to false, shown.last().percent to shown.last().isOver)
        settle()
        assertEquals(setOf("2027-01"), settings.budgetNoticeLog.sent.first().map { it.substringBefore('|') }.toSet())
        again.cancelAndJoin()
    }

    @Test fun `kikapcsolt kapcsolónál nem szól`() = runBlocking {
        budget(notify = false)
        expense(20_000)
        val job = watch()
        settle()
        assertEquals(emptyList<BudgetAlert>(), shown)
        job.cancelAndJoin()
    }

    @Test fun `engedély nélkül nem jegyzi meg elküldöttként`() = runBlocking {
        allowed = false
        budget()
        expense(20_000)
        val job = watch()
        settle()
        assertEquals(emptySet<String>(), settings.budgetNoticeLog.sent.first())
        allowed = true
        expense(1)
        awaitShown(1)
        job.cancelAndJoin()
    }
}

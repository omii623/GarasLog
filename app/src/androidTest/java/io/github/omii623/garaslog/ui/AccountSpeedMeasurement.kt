package io.github.omii623.garaslog.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.omii623.garaslog.data.TestDb
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.account.AccountDetailScreen
import io.github.omii623.garaslog.ui.account.AccountDetailViewModel
import io.github.omii623.garaslog.ui.navigation.Routes
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Sebességmérés 1 és 10 évnyi tétellel. Nem ellenőrzés: csak kézzel indítva fut (README), mert az idő a készüléktől függ, és
 * CI-ben ingadozna. Az eredmény a teszt kimenetében és a logcatben van („GarasLogMeres”). Debug build: a kiadott app gyorsabb.
 */
@RunWith(AndroidJUnit4::class)
class AccountSpeedMeasurement {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun egyEv() = measure(3_650)

    @Test
    fun tizEv() = measure(36_500)

    private fun measure(count: Int) {
        assumeTrue("Csak kézzel indítva fut", InstrumentationRegistry.getArguments().getString("meres") == "true")
        TestDb.context.deleteDatabase(DB)
        val db = Room.databaseBuilder(TestDb.context, CashDatabase::class.java, DB).build()
        try {
            val account = runBlocking { fill(db, count) }
            val balances = median { runBlocking { db.accountDao().observeActiveWithBalance().first() } }
            val opening = median { openScreen(db, account) }
            report("$count tétel: egyenlegek $balances ms, számla oldalának megnyitása $opening ms (medián)")
        } finally {
            db.close()
            TestDb.context.deleteDatabase(DB)
        }
    }

    /** A tételek fele egyetlen számlán van. */
    private suspend fun fill(db: CashDatabase, count: Int): Long = db.withTransaction {
        val (main, category) = TestDb.seedBasics(db)
        val others = List(3) { db.accountDao().insert(checkNotNull(db.accountDao().getById(main)).copy(id = 0, name = "Számla $it")) }
        val today = LocalDate.now()
        repeat(count) {
            db.transactionDao().insert(
                TransactionEntity(
                    type = if (it % 10 == 0) TransactionType.INCOME else TransactionType.EXPENSE, date = today.minusDays(it / 10L),
                    amountMinor = 100L + it, currencyCode = "HUF", accountId = if (it % 2 == 0) main else others[it % 3],
                    accountAmountMinor = 100L + it, categoryId = category,
                ),
            )
        }
        main
    }

    /** A megnyitástól addig, amíg a tételek sorai ki nem rajzolódtak. */
    private fun openScreen(db: CashDatabase, account: Long) {
        val done = CountDownLatch(1)
        val store = ViewModelStore()
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                started = SystemClock.elapsedRealtimeNanos()
                val viewModel = AccountDetailViewModel(
                    SavedStateHandle(mapOf(Routes.ARG_ID to account)), AccountRepository(db),
                    CurrencyRepository(db.currencyDao(), db.exchangeRateDao()), TransactionRepository(db.transactionDao()),
                    SettingsRepository(TestDb.context), ReconcileRepository(db),
                )
                store.put("account", viewModel)
                activity.setContent {
                    CashAppTheme {
                        val state by viewModel.uiState.collectAsStateWithLifecycle()
                        AccountDetailScreen(state, {}, {})
                        // Az üzenet a képkocka (elrendezés, rajzolás) után kerül sorra.
                        LaunchedEffect(state.isLoading) {
                            if (!state.isLoading) Handler(Looper.getMainLooper()).post { finished = SystemClock.elapsedRealtimeNanos(); done.countDown() }
                        }
                    }
                }
            }
            assertTrue("A képernyő nem készült el", done.await(1, TimeUnit.MINUTES))
            instrumentation.runOnMainSync { store.clear() }
        }
    }

    @Volatile private var started = 0L

    @Volatile private var finished = 0L

    private fun median(block: () -> Unit): String {
        val times = List(ROUNDS) {
            started = SystemClock.elapsedRealtimeNanos()
            finished = 0
            block()
            (if (finished > 0) finished else SystemClock.elapsedRealtimeNanos()) - started
        }
        return "%.1f".format(Locale.ROOT, times.sorted()[ROUNDS / 2] / 1e6)
    }

    private fun report(text: String) {
        android.util.Log.i("GarasLogMeres", text)
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "\n$text\n") })
    }

    private companion object {
        const val DB = "sebessegmeres.db"
        const val ROUNDS = 9
    }
}

package io.github.omii623.garaslog.ui.reconcile

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.data.local.entity.SubcategoryEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Az egyeztetés ViewModel-tesztjeinek közös adatbázisa: két forintos és egy eurós számla, néhány kategória. */
@OptIn(ExperimentalCoroutinesApi::class)
@Config(sdk = [35], application = Application::class)
open class ReconcileTestBase {
    protected val db: CashDatabase = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), CashDatabase::class.java)
        .allowMainThreadQueries().build()
    protected val repository = ReconcileRepository(db)
    protected val accounts = AccountRepository(db)
    protected val categories = CategoryRepository(db)
    protected val currencies = CurrencyRepository(db.currencyDao(), db.exchangeRateDao())
    protected val recurring = RecurringRepository(db)
    protected val transactions = TransactionRepository(db.transactionDao())
    protected open val today: LocalDate = LocalDate.of(2026, 12, 26)
    protected var cash = 0L
    protected var bank = 0L
    protected var euro = 0L
    protected var food = 0L
    protected var market = 0L
    protected var salary = 0L
    private val viewModels = mutableListOf<ViewModel>()

    @Before fun createData() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db.currencyDao().insertAll(listOf(CurrencyEntity("HUF", "Forint", "Ft", 0), CurrencyEntity("EUR", "Euró", "€", 2)))
        cash = account("Készpénz", "HUF", 84_300)
        bank = account("Bank", "HUF", 612_480)
        euro = account("Euró", "EUR", 24_000)
        food = db.categoryDao().insert(CategoryEntity(name = "Élelmiszer", type = CategoryType.EXPENSE, icon = "food", color = 0))
        market = db.categoryDao().insertSubcategory(SubcategoryEntity(categoryId = food, name = "Piac"))
        salary = db.categoryDao().insert(CategoryEntity(name = "Fizetés", type = CategoryType.INCOME, icon = "work", color = 0))
    }

    @After fun closeAll() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
        db.close()
    }

    protected suspend fun account(name: String, code: String, balance: Long) =
        db.accountDao().insert(AccountEntity(name = name, currencyCode = code, initialBalanceMinor = balance, color = 0, icon = "cash"))

    protected suspend fun expense(amount: Long, date: LocalDate = today) = db.transactionDao().insert(
        TransactionEntity(
            type = TransactionType.EXPENSE, date = date, amountMinor = amount, currencyCode = "HUF", accountId = cash, accountAmountMinor = amount,
            categoryId = food,
        ),
    )

    /** A képernyő helyett: az állapotot végig figyeli valaki. */
    protected fun <T : ViewModel> T.watched(state: StateFlow<*>? = null): T = also { vm ->
        viewModels += vm
        if (state != null) vm.viewModelScope.launch { state.collect {} }
    }

    protected suspend fun <T> StateFlow<T>.await(condition: (T) -> Boolean): T = withTimeout(TIMEOUT) { first(condition) }

    protected suspend fun StateFlow<List<Long>?>.awaitSaved(): List<Long> = checkNotNull(await { it != null })

    /** Innentől minden egyeztetés mentése adatbázishibával elszáll. */
    protected fun makeSavingFail() = db.openHelper.writableDatabase.execSQL(
        "CREATE TRIGGER fail BEFORE INSERT ON balance_checks BEGIN SELECT RAISE(ABORT, 'teszthiba'); END",
    )

    protected suspend fun balance(id: Long) = db.accountDao().getBalanceAsOf(id, today)

    protected suspend fun rows(id: Long) = db.transactionDao().observeForAccount(id, Int.MAX_VALUE).first()

    protected companion object {
        const val TIMEOUT = 5_000L
    }
}

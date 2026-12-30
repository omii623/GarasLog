package io.github.omii623.garaslog.data.repository

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.domain.report.ReportCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class ReconcileRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), CashDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repository = ReconcileRepository(db)
    private val accounts = AccountRepository(db)
    private val transactions = TransactionRepository(db.transactionDao())
    private val today = LocalDate.of(2026, 12, 26)
    private var cash = 0L
    private var bank = 0L
    private var food = 0L

    @Before fun setUp() = runBlocking {
        db.currencyDao().insertAll(listOf(CurrencyEntity("HUF", "Forint", "Ft", 0), CurrencyEntity("EUR", "Euró", "€", 2)))
        cash = db.accountDao().insert(AccountEntity(name = "Készpénz", currencyCode = "HUF", initialBalanceMinor = 84_300, color = 0, icon = "cash"))
        bank = db.accountDao().insert(AccountEntity(name = "Bank", currencyCode = "HUF", initialBalanceMinor = 600_000, color = 0, icon = "bank"))
        food = db.categoryDao().insert(CategoryEntity(name = "Élelmiszer", type = CategoryType.EXPENSE, icon = "food", color = 0))
    }

    @After fun tearDown() = db.close()

    private suspend fun asOf(id: Long, date: LocalDate = today) = db.accountDao().getBalanceAsOf(id, date)

    private suspend fun rows(id: Long = cash) = transactions.observeForAccount(id, Int.MAX_VALUE).first()

    private fun draft(actual: Long, vararg items: ReconcileRepository.Item) =
        ReconcileRepository.Draft(cash, today, 84_300, actual, items.toList())

    private suspend fun save(vararg drafts: ReconcileRepository.Draft) = repository.save(drafts.toList())

    private suspend fun insert(type: TransactionType, amount: Long, date: LocalDate) =
        db.transactionDao().insert(
            TransactionEntity(
                type = type, date = date, amountMinor = amount, currencyCode = "HUF", accountId = cash, accountAmountMinor = amount, categoryId = food,
            ),
        )

    @Test fun `korrekció, majd visszavonás`() = runBlocking {
        val saved = save(draft(71_850)) as ReconcileRepository.Result.Saved
        assertEquals(71_850L, asOf(cash))
        assertTrue(rows().single().isAdjustment)
        assertEquals(today, repository.observeLastDate(cash).first())
        repository.undo(saved.checkIds)
        assertEquals(84_300L, asOf(cash))
        assertEquals(0, rows().size)
        assertNull(repository.observeLastDate(cash).first())
    }

    @Test fun `ha egyezik, nem készül tétel, de az egyeztetés megmarad`() = runBlocking {
        save(draft(84_300))
        assertEquals(0, rows().size)
        assertEquals(today, repository.observeLastDateOfAny().first())
    }

    @Test fun `felosztás kategóriára és maradék korrekcióra`() = runBlocking {
        save(draft(71_850, ReconcileRepository.Item(SettleKind.EXPENSE, 8_000, today.minusDays(2), food)))
        assertEquals(71_850L, asOf(cash))
        assertEquals(listOf(4_450L, 8_000L), rows().map { it.amountMinor })
        assertEquals(listOf(true, false), rows().map { it.isAdjustment })
    }

    @Test fun `a korrekció beleszámít a havi kiadásba és külön csoport a kimutatásban, a keretekben nincs`() = runBlocking {
        save(draft(71_850, ReconcileRepository.Item(SettleKind.EXPENSE, 8_000, today, food)))
        val from = today.withDayOfMonth(1)
        assertEquals(12_450L, db.transactionDao().observeTotals(from, today).first().single().totalMinor)
        assertEquals(8_000L, db.transactionDao().observeExpenseByCategory(from, today).first().single().totalMinor)
        val groups = db.transactionDao().observeCategoryTotals("EXPENSE", from, today).first().associate { it.id to it.amountMinor }
        assertEquals(mapOf<Long?, Long>(ReportCalculator.ADJUSTMENT_GROUP_ID to 4_450L, food to 8_000L), groups)
    }

    @Test fun `átvezetés mindkét számlát igazítja, és nem kiadás`() = runBlocking {
        val item = ReconcileRepository.Item(SettleKind.TRANSFER_IN, 20_000, today, otherAccountId = bank)
        val saved = save(draft(104_300, item)) as ReconcileRepository.Result.Saved
        assertEquals(104_300L, asOf(cash))
        assertEquals(580_000L, asOf(bank))
        assertEquals(0, db.transactionDao().observeTotals(today, today).first().size)
        repository.undo(saved.checkIds)
        assertEquals(84_300L, asOf(cash))
        assertEquals(600_000L, asOf(bank))
        // Kifelé: a másik számlára kerül.
        save(draft(64_300, item.copy(kind = SettleKind.TRANSFER_OUT)))
        assertEquals(620_000L, asOf(bank))
    }

    @Test fun `a jövőbeli tétel nem számít bele`() = runBlocking {
        insert(TransactionType.EXPENSE, 50_000, today.plusDays(3))
        assertEquals(84_300L, asOf(cash))
        assertEquals(1, repository.observeCountAfter(cash, today).first())
        save(draft(80_000))
        assertEquals(80_000L, asOf(cash))
        assertEquals(30_000L, accounts.observeWithBalance(cash).first()?.balanceMinor)
    }

    @Test fun `ha közben változott az egyenleg, egyik számláról sem kerül be semmi`() = runBlocking {
        insert(TransactionType.EXPENSE, 100, today)
        val other = ReconcileRepository.Draft(bank, today, 600_000, 590_000)
        assertEquals(ReconcileRepository.Result.BalanceChanged, save(other, draft(71_850)))
        assertEquals(600_000L, asOf(bank))
        assertNull(repository.observeLastDateOfAny().first())
    }

    @Test fun `hibás tételnél az egész visszagördül`() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { save(draft(71_850, ReconcileRepository.Item(SettleKind.EXPENSE, 10, today.plusDays(1), food))) }
        }
        assertNull(repository.observeLastDate(cash).first())
        assertEquals(84_300L, asOf(cash))
    }

    @Test fun `korrekció utólagos megmagyarázása nem mozdítja az egyenleget`() = runBlocking {
        save(draft(71_850))
        val id = rows().single().id
        repository.resolveAdjustment(id, -12_450, listOf(ReconcileRepository.Item(SettleKind.EXPENSE, 8_000, today, food)))
        assertEquals(71_850L, asOf(cash))
        assertEquals(4_450L, rows().single { it.isAdjustment }.amountMinor)
        // Elavult összeggel nem megy, a maradék megmagyarázásával pedig a korrekció eltűnik.
        assertEquals(ReconcileRepository.Result.BalanceChanged, repository.resolveAdjustment(id, -12_450, emptyList()))
        repository.resolveAdjustment(id, -4_450, listOf(ReconcileRepository.Item(SettleKind.EXPENSE, 4_450, today, food)))
        assertEquals(71_850L, asOf(cash))
        assertTrue(rows().none { it.isAdjustment })
    }

    @Test fun `a tétel szerkesztése nem választja le az egyeztetésről`() = runBlocking {
        val saved = save(draft(74_300, ReconcileRepository.Item(SettleKind.EXPENSE, 10_000, today, food))) as ReconcileRepository.Result.Saved
        val tx = checkNotNull(transactions.get(rows().single().id))
        transactions.updateIncomeOrExpense(tx.id, tx.copy(note = "piac", balanceCheckId = null))
        repository.undo(saved.checkIds)
        assertEquals(84_300L, asOf(cash))
    }

    @Test fun `csak egyeztetett számla törölhető, pénznemváltáskor az egyeztetés törlődik`() = runBlocking {
        save(draft(84_300))
        val draft = AccountRepository.AccountDraft(cash, "Készpénz", "EUR", 100, 0, "cash")
        accounts.save(draft)
        assertNull(repository.observeLastDate(cash).first())
        repository.save(listOf(ReconcileRepository.Draft(cash, today, 100, 100)))
        assertTrue(accounts.delete(cash))
    }
}

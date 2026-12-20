package io.github.omii623.garaslog.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.TestDb
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.domain.model.PendingStatus
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class RecurringRepositoryTest {

    private lateinit var db: CashDatabase

    @Before
    fun setUp() { db = TestDb.inMemory() }

    @After
    fun tearDown() = db.close()

    @Test
    fun generateDueKetszerHivvaSemDuplikal() = runTest {
        val (accountId, categoryId) = TestDb.seedBasics(db)
        val repo = RecurringRepository(db)
        val ruleId = repo.saveRule(
            RecurringRuleEntity(
                name = "Napi kávé", type = TransactionType.EXPENSE, amountMinor = 500, currencyCode = "HUF",
                accountId = accountId, categoryId = categoryId, frequency = RecurrenceFrequency.DAILY,
                startDate = today.minusDays(4), nextDueDate = today.minusDays(4),
            ),
            today,
        )
        assertEquals(5, db.recurringDao().observePending().first().size)

        // Másodszori hívás ugyanarra a napra: nincs új tétel
        assertEquals(0, repo.generateDue(today))
        // Akkor sem duplikál, ha a következő esedékesség (pl. párhuzamos futás miatt) visszamaradt
        val rule = db.recurringDao().getRule(ruleId)!!
        db.recurringDao().updateRule(rule.copy(nextDueDate = today.minusDays(4)))
        repo.generateDue(today)
        repo.generateDue(today)

        val pending = db.recurringDao().observePending().first()
        assertEquals(5, pending.size)
        assertEquals(5, pending.map { it.dueDate }.toSet().size)
    }

    // --- Jóváhagyási folyamat: tranzakció csak kifejezett jóváhagyásra jöhet létre ---

    private val today = LocalDate.of(2026, 3, 15)

    /** Egy havi szabály, aminek ma esedékes egy jóváhagyandó tétele; visszaadja: (függő tétel id, szabály id). */
    private suspend fun oneDuePending(repo: RecurringRepository): Pair<Long, Long> {
        val (accountId, categoryId) = TestDb.seedBasics(db)
        val ruleId = repo.saveRule(
            RecurringRuleEntity(
                name = "Albérlet", type = TransactionType.EXPENSE, amountMinor = 150_000, currencyCode = "HUF",
                accountId = accountId, categoryId = categoryId, frequency = RecurrenceFrequency.MONTHLY,
                startDate = today, nextDueDate = today,
            ),
            today,
        )
        val pending = db.recurringDao().observePending().first().single()
        return pending.id to ruleId
    }

    private fun transactionCount(): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM transactions").use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun esedekesTetelLetrehozasaMegNemKonyvel() = runTest {
        val repo = RecurringRepository(db)
        oneDuePending(repo)
        repo.generateDue(today.plusMonths(2))

        assertEquals(3, db.recurringDao().observePending().first().size)
        assertEquals(0, transactionCount())
    }

    @Test
    fun jovahagyasPontosanEgyTranzakciotHozLetreAMegadottAdatokkal() = runTest {
        val repo = RecurringRepository(db)
        val (pendingId, ruleId) = oneDuePending(repo)
        val date = today.plusDays(2)

        repo.approve(pendingId, amountMinor = 148_500, date = date)
        // Másodszori jóváhagyás (pl. dupla koppintás): nincs második tranzakció
        repo.approve(pendingId, amountMinor = 148_500, date = date)

        assertEquals(1, transactionCount())
        val pending = db.recurringDao().getPending(pendingId)!!
        assertEquals(PendingStatus.APPROVED, pending.status)
        val tx = db.transactionDao().getById(requireNotNull(pending.transactionId))!!
        assertEquals(148_500L, tx.amountMinor)
        assertEquals(date, tx.date)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(ruleId, tx.recurringRuleId)
        assertEquals("Albérlet", tx.note)
        assertTrue(db.recurringDao().observePending().first().isEmpty())
    }

    @Test
    fun nemPozitivOsszeggelNemHagyhatoJova() = runTest {
        val repo = RecurringRepository(db)
        val (pendingId, _) = oneDuePending(repo)

        val error = runCatching { repo.approve(pendingId, amountMinor = 0, date = today) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(0, transactionCount())
        assertEquals(PendingStatus.PENDING, db.recurringDao().getPending(pendingId)!!.status)
    }

    @Test
    fun kihagyasNemKonyvelEsUtanaMarNemHagyhatoJova() = runTest {
        val repo = RecurringRepository(db)
        val (pendingId, _) = oneDuePending(repo)

        repo.skip(pendingId)
        repo.approve(pendingId, amountMinor = 150_000, date = today)

        assertEquals(0, transactionCount())
        val pending = db.recurringDao().getPending(pendingId)!!
        assertEquals(PendingStatus.SKIPPED, pending.status)
        assertNull(pending.transactionId)
        assertTrue(db.recurringDao().observePending().first().isEmpty())
    }

    @Test
    fun halasztasNemKonyvelATetelJovahagyandoMarad() = runTest {
        val repo = RecurringRepository(db)
        val (pendingId, _) = oneDuePending(repo)
        val later = today.plusDays(5)

        repo.postpone(pendingId, later)

        assertEquals(0, transactionCount())
        val item = db.recurringDao().observePending().first().single()
        assertEquals(later, item.postponedTo)
        // A halasztott tétel a mai napra még nem számít esedékesnek, a halasztás napján igen
        assertEquals(0, db.recurringDao().observePendingCount(today).first())
        assertEquals(1, db.recurringDao().observePendingCount(later).first())

        repo.approve(pendingId, amountMinor = 150_000, date = later)
        assertEquals(1, transactionCount())
    }

    @Test
    fun lezartTetelAllapotaNemValtozik() = runTest {
        val repo = RecurringRepository(db)
        val (pendingId, _) = oneDuePending(repo)
        repo.approve(pendingId, amountMinor = 150_000, date = today)

        repo.skip(pendingId)
        repo.postpone(pendingId, today.plusDays(3))

        val pending = db.recurringDao().getPending(pendingId)!!
        assertEquals(PendingStatus.APPROVED, pending.status)
        assertNull(pending.postponedTo)
        assertEquals(1, transactionCount())
    }
}

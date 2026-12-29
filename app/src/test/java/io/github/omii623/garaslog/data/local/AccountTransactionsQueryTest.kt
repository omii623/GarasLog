package io.github.omii623.garaslog.data.local

import android.app.Application
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.data.local.entity.ExchangeDetailEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.domain.model.RateSource
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.random.Random

/**
 * Egy számla tételei és az egyenlegek: az eredmény véletlen adatokon egyezik egy független (Kotlinban számolt)
 * eredménnyel, és a lekérdezések nem olvassák végig a tételek tábláját. Az utóbbit a lekérdezési terv mutatja meg:
 * az ezredmásodpercekkel szemben ez nem függ a géptől.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class AccountTransactionsQueryTest {

    private val queries = mutableListOf<Pair<String, List<Any?>>>()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), CashDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryCallback(RoomDatabase.QueryCallback { sql, args -> queries += sql to args }) { it.run() }
        .build()
    private val dao = db.transactionDao()
    private val today = LocalDate.of(2026, 3, 15)

    /** A tárolt adatok másolata: azonosító → tétel és (váltásnál) a cél oldal. */
    private val stored = sortedMapOf<Long, Pair<TransactionEntity, ExchangeDetailEntity?>>()

    @Before fun createAccounts() = runBlocking {
        db.currencyDao().insertAll(listOf(CurrencyEntity("HUF", "Forint", "Ft", 0)))
        repeat(ACCOUNTS) {
            db.accountDao().insert(AccountEntity(name = "Számla $it", currencyCode = "HUF", initialBalanceMinor = it * 100L, color = 0, icon = "cash"))
        }
    }

    @After fun close() = db.close()

    /** Véletlen tétel; csak [DAYS] különböző nap van, hogy sok legyen az azonos dátum. */
    private suspend fun insertRandom(random: Random) {
        val type = if (random.nextInt(4) == 0) TransactionType.EXCHANGE else TransactionType.entries.filter { it != TransactionType.EXCHANGE }.random(random)
        val account = random.nextLong(1, ACCOUNTS + 1L)
        val amount = random.nextLong(1, 100_000)
        val tx = TransactionEntity(
            type = type, date = today.minusDays(random.nextLong(DAYS)), amountMinor = amount, currencyCode = "HUF",
            accountId = account, accountAmountMinor = amount,
        )
        if (type == TransactionType.EXCHANGE) {
            val target = (1L..ACCOUNTS).filter { it != account }.random(random)
            val detail = ExchangeDetailEntity(0, target, random.nextLong(1, 100_000), "HUF", 1.0, RateSource.API)
            val id = dao.insertExchange(tx, detail)
            stored[id] = tx.copy(id = id) to detail
        } else {
            val id = dao.insert(tx)
            stored[id] = tx.copy(id = id) to null
        }
    }

    private suspend fun deleteRandom(random: Random) {
        val id = stored.keys.random(random)
        dao.deleteById(id)
        stored.remove(id)
    }

    private fun expectedIds(account: Long) = stored.values
        .filter { (tx, detail) -> tx.accountId == account || detail?.targetAccountId == account }
        .sortedWith(compareByDescending<Pair<TransactionEntity, *>> { it.first.date }.thenByDescending { it.first.id })
        .map { it.first.id }

    private fun expectedBalance(account: Long, until: LocalDate = LocalDate.MAX) = (account - 1) * 100 + stored.values.filter { it.first.date <= until }.sumOf {
        val (tx, detail) = it
        val own = if (tx.accountId != account) 0 else if (tx.type == TransactionType.INCOME) tx.accountAmountMinor else -tx.accountAmountMinor
        own + if (detail?.targetAccountId == account) detail.targetAmountMinor else 0
    }

    private suspend fun ids(account: Long, limit: Int) = dao.observeForAccount(account, limit).first().map { it.id }

    @Test fun `véletlen adatokon a lista és az egyenleg egyezik a független számítással`() = runBlocking {
        val random = Random(1)
        repeat(600) { insertRandom(random) }
        val day = today.minusDays(DAYS / 2)
        val balances = db.accountDao().observeActiveWithBalance().first().associate { it.account.id to it.balanceMinor }
        for (account in 1L..ACCOUNTS) {
            val expected = expectedIds(account)
            for (limit in listOf(1, 7, 50, 100, expected.size, Int.MAX_VALUE)) assertEquals(expected.take(limit), ids(account, limit))
            assertEquals(expectedBalance(account), balances[account])
            assertEquals(expectedBalance(account, day), db.accountDao().getBalanceAsOf(account, day))
        }
    }

    @Test fun `lapozás közbeni felvétel és törlés után sincs kimaradó vagy dupla sor`() = runBlocking {
        val random = Random(2)
        repeat(300) { insertRandom(random) }
        var limit = 5
        repeat(40) {
            if (random.nextBoolean()) insertRandom(random) else deleteRandom(random)
            for (account in 1L..ACCOUNTS) assertEquals(expectedIds(account).take(limit), ids(account, limit))
            limit += 5
        }
    }

    @Test fun `egyik lekérdezés sem olvassa végig a tételeket`() = runBlocking {
        val random = Random(3)
        repeat(50) { insertRandom(random) }
        assertUsesOnlyIndexes { dao.observeForAccount(1, 100).first() }
        val covering = "COVERING INDEX index_transactions_accountId_type_date_accountAmountMinor"
        // Az egyenlegek ráadásul csak az indexből számolnak.
        assertTrue(assertUsesOnlyIndexes { db.accountDao().observeActiveWithBalance().first() }.count { covering in it } == 2)
        assertTrue(assertUsesOnlyIndexes { db.accountDao().observeActiveWithBalanceAsOf(today).first() }.count { covering in it } == 2)
    }

    /** A [block] által futtatott SELECT terve; elbukik, ha valamelyik lépés a tételek vagy a váltások tábláját végigolvassa. */
    private suspend fun assertUsesOnlyIndexes(block: suspend () -> Unit): List<String> {
        queries.clear()
        block()
        val (sql, args) = queries.toList().single { (sql, _) -> "accounts a" in sql }
        val plan = db.openHelper.writableDatabase.query("EXPLAIN QUERY PLAN $sql", args.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) }
        }
        val fullScans = plan.filter { FULL_SCAN.containsMatchIn(it) }
        assertTrue("Teljes végigolvasás: $fullScans\n${plan.joinToString("\n")}", fullScans.isEmpty())
        return plan
    }

    private companion object {
        const val ACCOUNTS = 4
        const val DAYS = 12L

        /** A tételek és a váltások táblája (álnevekkel). A régebbi SQLite „SCAN TABLE x AS y” alakban írja. */
        val FULL_SCAN = Regex("""^SCAN (TABLE \w+ AS )?(t|e|own|inc|src|transactions|exchange_details)\b""")
    }
}

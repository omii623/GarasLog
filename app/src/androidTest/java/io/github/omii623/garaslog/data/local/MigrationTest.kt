package io.github.omii623.garaslog.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.omii623.garaslog.data.TestDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Séma-migrációk ellenőrzése az exportált (app/schemas) JSON-ok alapján. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), CashDatabase::class.java)

    @Test
    fun migrate1To2_feeMinorAlapertelmezes0() {
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                "INSERT INTO exchange_details (transactionId, targetAccountId, targetAmountMinor, targetCurrencyCode, rate, rateSource) " +
                    "VALUES (1, 2, 1000, 'EUR', 0.0025, 'API')"
            )
        }
        helper.runMigrationsAndValidate(dbName, 2, true, Migrations.MIGRATION_1_2).use { db ->
            db.query("SELECT feeMinor FROM exchange_details WHERE transactionId = 1").use { c ->
                c.moveToFirst()
                assertEquals(0L, c.getLong(0))
            }
        }
    }

    @Test
    fun migrate2To3_duplikatumokTorlodnekEsEgyediIndex() {
        helper.createDatabase(dbName, 2).use { db ->
            // (1, 100): két PENDING → a kisebb id marad
            db.execSQL("INSERT INTO pending_recurring (id, ruleId, dueDate, status) VALUES (1, 1, 100, 'PENDING')")
            db.execSQL("INSERT INTO pending_recurring (id, ruleId, dueDate, status) VALUES (2, 1, 100, 'PENDING')")
            // (1, 101): PENDING + APPROVED → az elbírált marad
            db.execSQL("INSERT INTO pending_recurring (id, ruleId, dueDate, status) VALUES (3, 1, 101, 'PENDING')")
            db.execSQL("INSERT INTO pending_recurring (id, ruleId, dueDate, status) VALUES (4, 1, 101, 'APPROVED')")
            // egyedi sor
            db.execSQL("INSERT INTO pending_recurring (id, ruleId, dueDate, status) VALUES (5, 2, 100, 'PENDING')")
        }
        helper.runMigrationsAndValidate(dbName, 3, true, Migrations.MIGRATION_2_3).use { db ->
            db.query("SELECT id FROM pending_recurring ORDER BY id").use { c ->
                val ids = buildList { while (c.moveToNext()) add(c.getLong(0)) }
                assertEquals(listOf(1L, 4L, 5L), ids)
            }
        }
    }

    @Test
    fun migrate3To4_loansTablaEsLoanIdOszlop() {
        helper.createDatabase(dbName, 3).use { db ->
            db.execSQL("INSERT INTO currencies (code, name, symbol, decimals, isActive, sortOrder) VALUES ('HUF', 'Forint', 'Ft', 0, 1, 0)")
            db.execSQL(
                "INSERT INTO accounts (id, name, currencyCode, initialBalanceMinor, color, icon, sortOrder, isArchived) " +
                    "VALUES (1, 'K', 'HUF', 0, 0, 'cash', 0, 0)",
            )
            db.execSQL(
                "INSERT INTO transactions (id, type, date, amountMinor, currencyCode, accountId, accountAmountMinor, note, createdAt) " +
                    "VALUES (1, 'EXPENSE', 100, 500, 'HUF', 1, 500, '', 0)"
            )
        }
        helper.runMigrationsAndValidate(dbName, 4, true, Migrations.MIGRATION_3_4).use { db ->
            db.query("SELECT loanId FROM transactions WHERE id = 1").use { c ->
                c.moveToFirst()
                assertEquals(true, c.isNull(0))
            }
            db.query("SELECT COUNT(*) FROM loans").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        }
    }

    @Test
    fun migrate4To5_bankiKolcsonTablakEsBankLoanIdOszlop() {
        helper.createDatabase(dbName, 4).use { db ->
            db.execSQL("INSERT INTO currencies (code, name, symbol, decimals, isActive, sortOrder) VALUES ('HUF', 'Forint', 'Ft', 0, 1, 0)")
            db.execSQL(
                "INSERT INTO accounts (id, name, currencyCode, initialBalanceMinor, color, icon, sortOrder, isArchived) " +
                    "VALUES (1, 'K', 'HUF', 0, 0, 'cash', 0, 0)",
            )
            db.execSQL("INSERT INTO categories (id, name, type, icon, color, sortOrder, isArchived) VALUES (1, 'Hitel', 'EXPENSE', 'bank', 0, 0, 0)")
            db.execSQL(
                "INSERT INTO transactions (id, type, date, amountMinor, currencyCode, accountId, accountAmountMinor, categoryId, note, createdAt) " +
                    "VALUES (1, 'EXPENSE', 100, 500, 'HUF', 1, 500, 1, '', 0)"
            )
            db.execSQL(
                "INSERT INTO recurring_rules (id, name, type, amountMinor, currencyCode, accountId, categoryId, note, frequency, " +
                    "interval, startDate, nextDueDate, isActive) VALUES (1, 'Lakbér', 'EXPENSE', 900, 'HUF', 1, 1, '', 'MONTHLY', 1, 100, 130, 1)"
            )
            db.execSQL("INSERT INTO pending_recurring (id, ruleId, dueDate, status) VALUES (1, 1, 100, 'PENDING')")
        }
        helper.runMigrationsAndValidate(dbName, 5, true, Migrations.MIGRATION_4_5).use { db ->
            // Az újraépített szabálytábla megtartja a szabályt és a függő tételt; a kategória már lehet null.
            db.query("SELECT name, categoryId FROM recurring_rules WHERE id = 1").use { c ->
                c.moveToFirst()
                assertEquals("Lakbér", c.getString(0))
                assertEquals(1L, c.getLong(1))
            }
            db.query("SELECT COUNT(*) FROM pending_recurring WHERE ruleId = 1").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.execSQL(
                "INSERT INTO recurring_rules (id, name, type, amountMinor, currencyCode, accountId, categoryId, note, frequency, " +
                    "interval, startDate, nextDueDate, isActive) VALUES (2, 'Részlet', 'EXPENSE', 900, 'HUF', 1, NULL, '', 'MONTHLY', 1, 100, 130, 1)"
            )

            db.query("SELECT bankLoanId FROM transactions WHERE id = 1").use { c ->
                c.moveToFirst()
                assertEquals(true, c.isNull(0))
            }
            // Az új táblák használhatók: hitel + rá hivatkozó tétel és esemény.
            db.execSQL(
                "INSERT INTO bank_loans (id, name, bankName, kind, currencyCode, principalMinor, thmPercent, termMonths, firstDueDate, " +
                    "paidMonthsBefore, accountId, recurringRuleId, note, createdAt) " +
                    "VALUES (1, 'Személyi', 'Bank', 'PERSONAL', 'HUF', 1000000, 13.79, 36, 200, 0, 1, 2, '', 0)"
            )
            db.execSQL("UPDATE transactions SET bankLoanId = 1 WHERE id = 1")
            db.execSQL("INSERT INTO bank_loan_events (bankLoanId, date, afterInstallment, type, newThmPercent) VALUES (1, 300, 1, 'RATE_CHANGE', 9.5)")
            db.query("SELECT thmPercent FROM bank_loans WHERE id = 1").use { c -> c.moveToFirst(); assertEquals(13.79, c.getDouble(0), 0.0) }
            db.query("SELECT COUNT(*) FROM bank_loan_events").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        }
    }

    @Test
    fun migrate5To6_egyeztetesTablaEsBalanceCheckIdOszlop() {
        helper.createDatabase(dbName, 5).use { db ->
            db.execSQL("INSERT INTO currencies (code, name, symbol, decimals, isActive, sortOrder) VALUES ('HUF', 'Forint', 'Ft', 0, 1, 0)")
            db.execSQL(
                "INSERT INTO accounts (id, name, currencyCode, initialBalanceMinor, color, icon, sortOrder, isArchived) " +
                    "VALUES (1, 'K', 'HUF', 1000, 0, 'cash', 0, 0)",
            )
            db.execSQL("INSERT INTO categories (id, name, type, icon, color, sortOrder, isArchived) VALUES (1, 'Étel', 'EXPENSE', 'food', 0, 0, 0)")
            db.execSQL(
                "INSERT INTO transactions (id, type, date, amountMinor, currencyCode, accountId, accountAmountMinor, categoryId, note, createdAt) " +
                    "VALUES (1, 'EXPENSE', 100, 500, 'HUF', 1, 500, 1, 'megmarad', 0)",
            )
        }
        helper.runMigrationsAndValidate(dbName, 6, true, Migrations.MIGRATION_5_6).use { db ->
            db.query("SELECT note, balanceCheckId FROM transactions WHERE id = 1").use { c ->
                c.moveToFirst()
                assertEquals("megmarad", c.getString(0))
                assertEquals(true, c.isNull(1))
            }
            db.execSQL("INSERT INTO balance_checks (id, accountId, date, expectedMinor, actualMinor, createdAt) VALUES (1, 1, 100, 500, 400, 0)")
            db.execSQL(
                "INSERT INTO transactions (id, type, date, amountMinor, currencyCode, accountId, accountAmountMinor, note, createdAt, balanceCheckId) " +
                    "VALUES (2, 'EXPENSE', 100, 100, 'HUF', 1, 100, '', 0, 1)",
            )
            db.query("SELECT COUNT(*) FROM transactions WHERE balanceCheckId = 1").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        }
    }

    @Test
    fun migrate6To7_bovebbSzamlaIndex_adatokEsEgyenlegValtozatlan() {
        helper.createDatabase(dbName, 6).use { db ->
            db.execSQL("INSERT INTO currencies (code, name, symbol, decimals, isActive, sortOrder) VALUES ('HUF', 'Forint', 'Ft', 0, 1, 0)")
            db.execSQL(
                "INSERT INTO accounts (id, name, currencyCode, initialBalanceMinor, color, icon, sortOrder, isArchived) " +
                    "VALUES (1, 'K', 'HUF', 1000, 0, 'cash', 0, 0), (2, 'B', 'HUF', 0, 0, 'bank', 1, 0)",
            )
            db.execSQL(
                "INSERT INTO transactions (id, type, date, amountMinor, currencyCode, accountId, accountAmountMinor, note, createdAt) VALUES " +
                    "(1, 'EXPENSE', 100, 300, 'HUF', 1, 300, 'megmarad', 0), (2, 'INCOME', 101, 50, 'HUF', 1, 50, '', 0), " +
                    "(3, 'EXCHANGE', 101, 200, 'HUF', 1, 200, '', 0)",
            )
            db.execSQL(
                "INSERT INTO exchange_details (transactionId, targetAccountId, targetAmountMinor, targetCurrencyCode, rate, rateSource, feeMinor) " +
                    "VALUES (3, 2, 200, 'HUF', 1.0, 'API', 0)",
            )
        }
        helper.runMigrationsAndValidate(dbName, 7, true, Migrations.MIGRATION_6_7).use { db ->
            db.query("SELECT note FROM transactions ORDER BY id").use { c ->
                assertEquals(listOf("megmarad", "", ""), buildList { while (c.moveToNext()) add(c.getString(0)) })
            }
        }
        openWithRoom().run {
            try {
                assertEquals(listOf(550L, 200L), runBlocking { accountDao().observeActiveWithBalance().first() }.map { it.balanceMinor })
            } finally {
                close()
            }
        }
    }

    @Test
    fun migrate7To8_kedvencekTabla_kategoriavalTorlodik() {
        helper.createDatabase(dbName, 7).use { db ->
            db.execSQL("INSERT INTO currencies (code, name, symbol, decimals, isActive, sortOrder) VALUES ('HUF', 'Forint', 'Ft', 0, 1, 0)")
            db.execSQL("INSERT INTO categories (id, name, type, icon, color, sortOrder, isArchived) VALUES (1, 'Étel', 'EXPENSE', 'food', 0, 0, 0)")
        }
        helper.runMigrationsAndValidate(dbName, 8, true, Migrations.MIGRATION_7_8).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.query("SELECT name FROM categories WHERE id = 1").use { c -> c.moveToFirst(); assertEquals("Étel", c.getString(0)) }
            db.execSQL(
                "INSERT INTO favorites (id, name, type, categoryId, amountMinor, currencyCode, sortOrder) VALUES (1, 'Kávé', 'EXPENSE', 1, 890, 'HUF', 0)",
            )
            db.execSQL("DELETE FROM categories WHERE id = 1")
            db.query("SELECT COUNT(*) FROM favorites").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        }
    }

    /** Bármelyik korábbi verzióról frissítve ugyanazok az indexek vannak, mint egy frissen telepített appban. */
    @Test
    fun mindenVerziorolAFrissTelepitesIndexeiLesznek() {
        val fresh = TestDb.inMemory().run {
            try { indexes(openHelper.writableDatabase) } finally { close() }
        }
        assertTrue(fresh.toString(), fresh.any { "index_transactions_accountId_type_date_accountAmountMinor" in it })
        for (version in 1..7) {
            TestDb.context.deleteDatabase(dbName)
            helper.createDatabase(dbName, version).close()
            helper.runMigrationsAndValidate(dbName, 8, true, *Migrations.ALL).use { assertEquals("v$version → v8", fresh, indexes(it)) }
            // A Room is meg tudja nyitni a migrált adatbázist (séma-ellenőrzéssel).
            openWithRoom().apply { openHelper.writableDatabase; close() }
        }
    }

    private fun indexes(db: SupportSQLiteDatabase) = db.query("SELECT sql FROM sqlite_master WHERE type = 'index' AND sql IS NOT NULL ORDER BY name").use { c ->
        buildList { while (c.moveToNext()) add(c.getString(0)) }
    }

    private fun openWithRoom() = Room.databaseBuilder(TestDb.context, CashDatabase::class.java, dbName).addMigrations(*Migrations.ALL).build()
}

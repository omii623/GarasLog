package io.github.omii623.garaslog.data.backup

import android.app.Application
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Régi mentés, amelyen a 2 → 3 migráció adatjavítása még nem futott le (#38). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BackupOldVersionRestoreTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).allowMainThreadQueries().build()
    private val manager = BackupManager(database, SettingsRepository(context), RecurringRepository(database), context.contentResolver)

    @After fun tearDown() = database.close()

    private suspend fun oldBackup(): Backup {
        val file = File(context.cacheDir, "regi.json")
        file.writeBytes(checkNotNull(javaClass.classLoader?.getResource("backup/regi-mentes-format1.json")).readBytes())
        return (manager.open(Uri.fromFile(file)) as BackupFile.Plain).backup
    }

    private fun pending(id: Long, dueDate: LocalDate, status: String) =
        mapOf<String, Any?>("id" to id, "ruleId" to 1L, "dueDate" to dueDate.toEpochDay(), "status" to status)

    @Test fun `ismétlődő függő tételek a régi mentésben - a már elbírált marad meg`() = runBlocking {
        val base = oldBackup()
        val account = base.tables.getValue("accounts").first()
        val far = LocalDate.of(2099, 1, 1).toEpochDay()
        val rule = mapOf<String, Any?>(
            "id" to 1L, "name" to "Albérlet", "type" to "EXPENSE", "amountMinor" to 1000L, "currencyCode" to account["currencyCode"],
            "accountId" to account["id"], "categoryId" to null, "note" to "", "frequency" to "MONTHLY", "interval" to 1L,
            "startDate" to far, "nextDueDate" to far, "isActive" to 1L,
        )
        val first = LocalDate.of(2026, 1, 1)
        val second = LocalDate.of(2026, 2, 1)
        val rows = listOf(
            pending(1, first, "PENDING"),
            pending(2, first, "SKIPPED"),
            pending(3, second, "PENDING"),
            pending(4, second, "PENDING"),
        )
        manager.restore(base.copy(dbVersion = 2, tables = base.tables + ("recurring_rules" to listOf(rule)) + ("pending_recurring" to rows)))
        val ids = database.openHelper.readableDatabase.query("SELECT id FROM pending_recurring ORDER BY id").use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }
        assertEquals(listOf(2L, 3L), ids)
    }
}

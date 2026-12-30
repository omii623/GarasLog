package io.github.omii623.garaslog.data.backup

import android.app.Application
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.repository.FavoriteRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * Mentés-regresszió (TERV 5.): egy régi, sima (`format: 1`) mentés és egy jelszavas (`format: 2`, ismert tesztjelszóval)
 * mentés a `src/test/resources/backup` mappából – mindkettő visszaállítható a mostani adatbázisba. A fájlokat nem
 * szabad újragenerálni: épp azt ellenőrzik, hogy a korábban készült mentések is olvashatók maradnak.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BackupFixtureRestoreTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).allowMainThreadQueries().build()
    private var lockEnabled = false
    private val manager = BackupManager(
        database = database,
        settingsRepository = SettingsRepository(context),
        recurringRepository = RecurringRepository(database),
        contentResolver = context.contentResolver,
        appLockEnabled = { lockEnabled },
    )

    @After fun tearDown() = database.close()

    private fun fixture(name: String): Uri {
        val source = checkNotNull(javaClass.classLoader?.getResource("backup/$name")) { name }
        val file = File(context.cacheDir, name)
        file.writeBytes(source.readBytes())
        return Uri.fromFile(file)
    }

    private fun count(table: String) = database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { c ->
        c.moveToFirst()
        c.getInt(0)
    }

    private fun note() = database.openHelper.readableDatabase.query("SELECT note FROM transactions").use { c ->
        c.moveToFirst()
        c.getString(0)
    }

    @Test fun `régi sima mentés és jelszavas mentés visszaállítható`() = runBlocking {
        // Régi, sima mentés (még appLockEnabled nélkül): jelszó nélkül nyílik.
        val plain = manager.open(fixture("regi-mentes-format1.json"))
        assertTrue(plain is BackupFile.Plain)
        assertFalse(manager.restore((plain as BackupFile.Plain).backup))
        assertEquals(5, count("accounts"))
        assertEquals(1, count("transactions"))
        assertEquals("Bevásárlás „Lidl”", note())

        // Jelszavas mentés: a fájlnév megvan, hibás jelszóval nem nyílik, a helyessel igen.
        val encrypted = manager.open(fixture("titkositott-mentes-format2.json"))
        assertTrue(encrypted is BackupFile.Encrypted)
        encrypted as BackupFile.Encrypted
        assertTrue(encrypted.displayName.orEmpty().endsWith("titkositott-mentes-format2.json"))
        val wrong = assertThrows(BackupFormatException::class.java) {
            runBlocking { manager.decrypt(encrypted, "rossz-jelszo".toCharArray()) }
        }
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, wrong.reason)
        val backup = manager.decrypt(encrypted, FIXTURE_PASSWORD.toCharArray())
        assertEquals(16, manager.summarize(backup).categories)
        database.openHelper.writableDatabase.execSQL("DELETE FROM transactions")
        // A mentésben be volt kapcsolva a zár, most nincs PIN → a PIN beállítását fel kell ajánlani (K5).
        assertTrue(manager.restore(backup))
        assertEquals(1, count("transactions"))
        assertEquals("Bevásárlás „Lidl”", note())
        // Ha most is be van kapcsolva a zár, nincs mit felajánlani.
        lockEnabled = true
        assertFalse(manager.restore(backup))
    }

    @Test fun `exportált jelszavas mentés oda-vissza`() = runBlocking {
        val plain = manager.open(fixture("regi-mentes-format1.json")) as BackupFile.Plain
        manager.restore(plain.backup)
        lockEnabled = true
        val out = File(context.cacheDir, "uj-mentes.json")
        val password = "uj-teszt-jelszo".toCharArray()
        manager.exportJson(Uri.fromFile(out), password)
        assertTrue(password.all { it == '\u0000' })
        assertTrue(BackupCrypto.isEncrypted(out.readText()))
        val reopened = manager.open(Uri.fromFile(out)) as BackupFile.Encrypted
        val backup = manager.decrypt(reopened, "uj-teszt-jelszo".toCharArray())
        assertEquals(true.toString(), backup.settings[BackupCodec.SETTING_APP_LOCK])
        assertEquals(1, backup.count("transactions"))
        // Jelszó nélkül a régi, sima formátum készül.
        manager.exportJson(Uri.fromFile(out), null)
        assertTrue(manager.open(Uri.fromFile(out)) is BackupFile.Plain)
    }

    @Test fun `az egyeztetés és a korrekció is átmegy a mentésen`() = runBlocking {
        manager.restore((manager.open(fixture("regi-mentes-format1.json")) as BackupFile.Plain).backup)
        // A régi mentésben nincs egyeztetés: üres tábla, a tételek hivatkozása null.
        assertEquals(0, count("balance_checks"))
        val accountId = database.accountDao().getActive().first().id
        val date = LocalDate.of(2026, 12, 26)
        val expected = checkNotNull(database.accountDao().getBalanceAsOf(accountId, date))
        ReconcileRepository(database).save(listOf(ReconcileRepository.Draft(accountId, date, expected, expected - 4450)))

        val out = File(context.cacheDir, "egyeztetes-mentes.json")
        manager.exportJson(Uri.fromFile(out), null)
        val csv = File(context.cacheDir, "egyeztetes.csv")
        manager.exportCsv(Uri.fromFile(csv))
        assertTrue(csv.readText().contains(";Korrekció;"))
        database.openHelper.writableDatabase.execSQL("DELETE FROM transactions")
        database.openHelper.writableDatabase.execSQL("DELETE FROM balance_checks")
        manager.restore((manager.open(Uri.fromFile(out)) as BackupFile.Plain).backup)
        assertEquals(1, count("balance_checks"))
        assertEquals(1, count("transactions WHERE balanceCheckId IS NOT NULL"))
        assertEquals(expected - 4450, database.accountDao().getBalanceAsOf(accountId, date))
    }

    @Test fun `a kedvencek átmennek a mentésen, a régi mentés pedig nélkülük is visszaáll`() = runBlocking {
        val old = (manager.open(fixture("regi-mentes-format1.json")) as BackupFile.Plain).backup
        manager.restore(old)
        assertEquals(0, count("favorites"))
        val account = database.accountDao().getActive().first()
        val category = database.categoryDao().getActive(CategoryType.EXPENSE).first()
        val favorites = FavoriteRepository(database)
        favorites.save(
            FavoriteEntity(
                name = "Kávé „nagy”", type = TransactionType.EXPENSE, categoryId = category.id, accountId = account.id,
                amountMinor = 890, currencyCode = account.currencyCode,
            ),
        )
        favorites.save(FavoriteEntity(name = "Ebéd", type = TransactionType.EXPENSE, categoryId = category.id))
        val before = database.favoriteDao().getAll()

        val out = File(context.cacheDir, "kedvencek-mentes.json")
        manager.exportJson(Uri.fromFile(out), null)
        favorites.delete(before.first().id)
        manager.restore((manager.open(Uri.fromFile(out)) as BackupFile.Plain).backup)
        assertEquals(before, database.favoriteDao().getAll())

        // A régi mentésben nincs ilyen tábla: a mostani kedvencek sem maradhatnak, mert idegen kategóriákra mutatnának.
        manager.restore(old)
        assertEquals(0, count("favorites"))
    }

    @Test fun `a visszafejtés megszakításakor is nullázódik a jelszó, ha a számítás el sem indul`() = runBlocking {
        val encrypted = manager.open(fixture("titkositott-mentes-format2.json")) as BackupFile.Encrypted
        val password = FIXTURE_PASSWORD.toCharArray()
        launch {
            coroutineContext.job.cancel()
            manager.decrypt(encrypted, password)
        }.join()
        assertTrue(password.all { it == '\u0000' })
    }

    private companion object {
        /** A `titkositott-mentes-format2.json` tesztjelszava (csak teszt-érték). */
        const val FIXTURE_PASSWORD = "garaslog-teszt-2026"
    }
}

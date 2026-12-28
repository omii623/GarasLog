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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** A kiírt mentésfájl ellenőrzése visszaolvasással (#33). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BackupWriteCheckTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).allowMainThreadQueries().build()
    private val manager = BackupManager(database, SettingsRepository(context), RecurringRepository(database), context.contentResolver)

    @After fun tearDown() = database.close()

    private suspend fun sampleBackup(): Backup {
        val file = File(context.cacheDir, "regi.json")
        file.writeBytes(checkNotNull(javaClass.classLoader?.getResource("backup/regi-mentes-format1.json")).readBytes())
        return (manager.open(Uri.fromFile(file)) as BackupFile.Plain).backup
    }

    @Test fun `ha a kiírt fájl csonka, a mentés hibát jelez`() = runBlocking {
        manager.restore(sampleBackup())
        val uri = Uri.parse("content://teszt/csonka.json")
        // A tárhely elnyeli az írást: visszaolvasva üres a fájl.
        shadowOf(context.contentResolver).registerOutputStream(uri, ByteArrayOutputStream())
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(ByteArray(0)))
        assertTrue(runCatching { manager.exportJson(uri, null) }.isFailure)
    }
}

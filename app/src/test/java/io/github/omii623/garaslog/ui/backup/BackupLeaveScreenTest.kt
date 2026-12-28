package io.github.omii623.garaslog.ui.backup

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.backup.Backup
import io.github.omii623.garaslog.data.backup.BackupFile
import io.github.omii623.garaslog.data.backup.BackupManager
import io.github.omii623.garaslog.data.backup.BackupOperations
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A képernyő elhagyása mentés vagy visszaállítás közben: a megkezdett művelet végigfut (#33). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BackupLeaveScreenTest {
    private val dispatcher = StandardTestDispatcher()
    private val uri: Uri = Uri.parse("content://teszt/garaslog-mentes.json")
    private val ops = SlowBackupOperations()
    private val store = ViewModelStore()
    private val vm = BackupViewModel(ops).also { store.put("backup", it) }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `a megkezdett JSON-mentés befejeződik`() = runTest(dispatcher) {
        vm.chooseExportPassword(null)
        vm.onJsonFileChosen(uri)
        runCurrent()
        store.clear()
        ops.gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("json"), ops.finished)
    }

    @Test fun `a megkezdett CSV-export befejeződik`() = runTest(dispatcher) {
        vm.onCsvFileChosen(uri)
        runCurrent()
        store.clear()
        ops.gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("csv"), ops.finished)
    }

    @Test fun `a megkezdett visszaállítás befejeződik`() = runTest(dispatcher) {
        vm.onRestoreFileChosen(uri)
        runCurrent()
        vm.confirmRestore()
        runCurrent()
        store.clear()
        ops.gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("restore"), ops.finished)
    }

    /** Minden írás a [gate] megnyitásáig vár. */
    private class SlowBackupOperations : BackupOperations {
        val gate = CompletableDeferred<Unit>()
        val finished = mutableListOf<String>()

        private suspend fun slowly(name: String) {
            gate.await()
            finished += name
        }

        override suspend fun exportJson(uri: Uri, password: CharArray?) = slowly("json")

        override suspend fun exportCsv(uri: Uri) = slowly("csv")

        override suspend fun open(uri: Uri): BackupFile = BackupFile.Plain(Backup(6, 0, emptyMap(), emptyMap()), null)

        override suspend fun decrypt(file: BackupFile.Encrypted, password: CharArray): Backup = error("nem kell")

        override fun summarize(b: Backup) = BackupManager.Summary(0, 0, 0, 0, 0)

        override suspend fun restore(backup: Backup): Boolean {
            slowly("restore")
            return false
        }
    }
}

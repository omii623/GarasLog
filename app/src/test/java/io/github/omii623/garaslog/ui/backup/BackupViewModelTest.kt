package io.github.omii623.garaslog.ui.backup

import android.app.Application
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.backup.Backup
import io.github.omii623.garaslog.data.backup.BackupFile
import io.github.omii623.garaslog.data.backup.BackupFormatException
import io.github.omii623.garaslog.data.backup.BackupManager
import io.github.omii623.garaslog.data.backup.BackupOperations
import io.github.omii623.garaslog.data.security.ExternalActivityGuard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A mentés képernyő folyamatai hamis [BackupOperations]-szel: titkosított / sima export, import jelszóval. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BackupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val ops = FakeBackupOperations()
    private val guard = CountingGuard()
    private val uri: Uri = Uri.parse("content://teszt/garaslog-mentes.json")

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): BackupViewModel = BackupViewModel(ops, guard).also { runCurrent() }

    // --- Export ---

    @Test fun `titkosított export - a jelszó a fájlválasztó után kerül a mentéshez, utána nullázva`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setExportDialogVisible(true)
        assertTrue(vm.uiState.value.exportDialog)
        val password = "titkos-jelszo".toCharArray()
        vm.chooseExportPassword(password)
        vm.externalActivity.beginExternalActivity()
        assertFalse(vm.uiState.value.exportDialog)
        assertEquals(1, guard.begins)
        vm.onJsonFileChosen(uri)
        runCurrent()
        assertEquals(1, guard.ends)
        assertEquals("titkos-jelszo", ops.exportedPasswords.single())
        assertTrue(password.all { it == '\u0000' })
        assertEquals(BackupMessage.JSON_EXPORTED, vm.uiState.value.message)
    }

    @Test fun `sima export - jelszó nélkül`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setExportDialogVisible(true)
        vm.chooseExportPassword(null)
        vm.onJsonFileChosen(uri)
        runCurrent()
        assertEquals(listOf<String?>(null), ops.exportedPasswords)
        assertEquals(BackupMessage.JSON_EXPORTED, vm.uiState.value.message)
    }

    @Test fun `megszakított fájlválasztó - nincs írás, a jelszó nullázva`() = runTest(dispatcher) {
        val vm = viewModel()
        val password = "titkos-jelszo".toCharArray()
        vm.chooseExportPassword(password)
        vm.onJsonFileChosen(null)
        runCurrent()
        assertTrue(ops.exportedPasswords.isEmpty())
        assertTrue(password.all { it == '\u0000' })
        assertNull(vm.uiState.value.message)
        assertEquals(1, guard.ends)
    }

    @Test fun `jelszó-választás nélkül érkező fájl (újraindult folyamat) - nem ír sima fájlt`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onJsonFileChosen(uri)
        runCurrent()
        assertTrue(ops.exportedPasswords.isEmpty())
        assertEquals(BackupMessage.EXPORT_FAILED, vm.uiState.value.message)
    }

    @Test fun `a jelszó-ablak bezárása - nincs export`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setExportDialogVisible(true)
        vm.setExportDialogVisible(false)
        assertFalse(vm.uiState.value.exportDialog)
        assertTrue(ops.exportedPasswords.isEmpty())
    }

    @Test fun `a jelszó-ablak mezői a ViewModelben élnek, bezáráskor törlődnek`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setExportDialogVisible(true)
        assertEquals(ExportPasswordForm(), vm.uiState.value.exportForm)
        val filled = ExportPasswordForm(password = "titkos-jelszo", repeat = "titkos-jelszo", visible = true)
        vm.passwordInputs.updateExportForm(filled)
        assertEquals(filled, vm.uiState.value.exportForm)
        assertTrue(vm.uiState.value.exportForm!!.valid)
        // A jelszó nem kerül a naplóba / toString-be.
        assertFalse(vm.uiState.value.toString().contains("titkos-jelszo"))
        vm.setExportDialogVisible(false)
        assertNull(vm.uiState.value.exportForm)
        // Bezárt ablakra érkező késői változás nem nyitja újra.
        vm.passwordInputs.updateExportForm(filled)
        assertNull(vm.uiState.value.exportForm)
        vm.setExportDialogVisible(true)
        assertEquals(ExportPasswordForm(), vm.uiState.value.exportForm)
    }

    @Test fun `a jelszó-ablak űrlapjának érvényessége`() {
        assertFalse(ExportPasswordForm().valid)
        assertTrue(ExportPasswordForm(noPassword = true).valid)
        assertFalse(ExportPasswordForm(password = "rovid12", repeat = "rovid12").valid)
        assertFalse(ExportPasswordForm(password = "hosszu-jelszo", repeat = "hosszu-jelsz").valid)
        assertTrue(ExportPasswordForm(password = "hosszu-jelszo", repeat = "hosszu-jelsz").mismatch)
        assertFalse(ExportPasswordForm(password = "hosszu-jelszo").mismatch)
    }

    @Test fun `CSV export`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.externalActivity.beginExternalActivity()
        vm.onCsvFileChosen(uri)
        runCurrent()
        assertEquals(1, ops.csvExports)
        assertEquals(BackupMessage.CSV_EXPORTED, vm.uiState.value.message)
        assertEquals(1, guard.ends)
    }

    // --- Import ---

    @Test fun `sima mentés - jelszó nélkül a megerősítés jön`() = runTest(dispatcher) {
        ops.file = BackupFile.Plain(SAMPLE, "regi.json")
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        assertNull(vm.uiState.value.importPassword)
        assertNotNull(vm.uiState.value.pendingRestore)
        vm.confirmRestore()
        runCurrent()
        assertEquals(1, ops.restores)
        assertEquals(BackupMessage.RESTORED, vm.uiState.value.message)
        assertFalse(vm.uiState.value.offerPinSetup)
    }

    @Test fun `titkosított mentés - hibás jelszó után újrapróbálható, a helyessel megerősítés`() = runTest(dispatcher) {
        ops.file = BackupFile.Encrypted("{}", "garaslog-mentes-2026-12-21.json")
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        assertEquals(ImportPasswordUi("garaslog-mentes-2026-12-21.json"), vm.uiState.value.importPassword)
        assertNull(vm.uiState.value.pendingRestore)

        val wrong = "rossz-jelszo".toCharArray()
        vm.submitImportPassword(wrong)
        runCurrent()
        assertTrue(vm.uiState.value.importPassword?.wrongPassword == true)
        assertFalse(vm.uiState.value.importPassword?.checking == true)
        assertTrue(wrong.all { it == '\u0000' })
        assertNull(vm.uiState.value.pendingRestore)

        vm.submitImportPassword(FakeBackupOperations.PASSWORD.toCharArray())
        runCurrent()
        assertNull(vm.uiState.value.importPassword)
        assertEquals(3, vm.uiState.value.pendingRestore?.accounts)
        vm.confirmRestore()
        runCurrent()
        assertEquals(1, ops.restores)
    }

    @Test fun `titkosított mentés - Mégse után nincs visszaállítás`() = runTest(dispatcher) {
        ops.file = BackupFile.Encrypted("{}", null)
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        vm.cancelRestore()
        assertNull(vm.uiState.value.importPassword)
        vm.submitImportPassword(FakeBackupOperations.PASSWORD.toCharArray())
        runCurrent()
        assertNull(vm.uiState.value.pendingRestore)
        assertEquals(0, ops.restores)
    }

    @Test fun `titkosított mentés - a beírt jelszó és a láthatóság a ViewModelben él, Mégse után törlődik`() = runTest(dispatcher) {
        ops.file = BackupFile.Encrypted("{}", "f.json")
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        vm.passwordInputs.setImportPassword("rossz-jelszo")
        vm.passwordInputs.toggleImportPasswordVisible()
        assertEquals(ImportPasswordUi("f.json", password = "rossz-jelszo", visible = true), vm.uiState.value.importPassword)
        assertFalse(vm.uiState.value.toString().contains("rossz-jelszo"))
        // Hibás jelszó után a mező tartalma marad (javítható).
        vm.submitImportPassword("rossz-jelszo".toCharArray())
        runCurrent()
        assertEquals("rossz-jelszo", vm.uiState.value.importPassword?.password)
        assertTrue(vm.uiState.value.importPassword?.wrongPassword == true)
        vm.cancelRestore()
        assertNull(vm.uiState.value.importPassword)
        vm.passwordInputs.setImportPassword("x")
        assertNull(vm.uiState.value.importPassword)
    }

    @Test fun `titkosított mentés - ellenőrzés közbeni Mégse után az eredmény nem nyit újra ablakot`() = runTest(dispatcher) {
        ops.file = BackupFile.Encrypted("{}", null)
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        ops.decryptGate = gate
        vm.submitImportPassword(FakeBackupOperations.PASSWORD.toCharArray())
        runCurrent()
        assertTrue(vm.uiState.value.importPassword?.checking == true)
        vm.cancelRestore()
        gate.complete(Unit)
        runCurrent()
        assertNull(vm.uiState.value.importPassword)
        assertNull(vm.uiState.value.pendingRestore)
        assertNull(vm.uiState.value.error)

        // Egy új próbálkozás rendesen végigmegy (rossz jelszóval is újrapróbálható marad).
        ops.decryptGate = null
        vm.onRestoreFileChosen(uri)
        runCurrent()
        vm.submitImportPassword("rossz-jelszo".toCharArray())
        runCurrent()
        assertTrue(vm.uiState.value.importPassword?.wrongPassword == true)
        vm.submitImportPassword(FakeBackupOperations.PASSWORD.toCharArray())
        runCurrent()
        assertEquals(3, vm.uiState.value.pendingRestore?.accounts)
    }

    @Test fun `titkosított mentés - más hiba a jelszó után a hibaablakba kerül`() = runTest(dispatcher) {
        ops.file = BackupFile.Encrypted("{}", null)
        ops.decryptFailure = BackupFormatException(BackupFormatException.Reason.NEWER_VERSION)
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        vm.submitImportPassword(FakeBackupOperations.PASSWORD.toCharArray())
        runCurrent()
        assertNull(vm.uiState.value.importPassword)
        assertEquals(BackupError.Format(BackupFormatException.Reason.NEWER_VERSION), vm.uiState.value.error)
    }

    @Test fun `hibás fájl - hibaablak`() = runTest(dispatcher) {
        ops.openFailure = BackupFormatException(BackupFormatException.Reason.NOT_CASHAPP)
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        assertEquals(BackupError.Format(BackupFormatException.Reason.NOT_CASHAPP), vm.uiState.value.error)
        assertFalse(vm.uiState.value.isWorking)
    }

    @Test fun `visszaállítás után PIN-ajánlat, ha a mentésben be volt kapcsolva a zár (K5)`() = runTest(dispatcher) {
        ops.file = BackupFile.Plain(SAMPLE, null)
        ops.offerPinSetup = true
        val vm = viewModel()
        vm.onRestoreFileChosen(uri)
        runCurrent()
        vm.confirmRestore()
        runCurrent()
        assertTrue(vm.uiState.value.offerPinSetup)
        vm.pinSetupOfferHandled()
        assertFalse(vm.uiState.value.offerPinSetup)
    }

    @Test fun `megszakított fájlválasztó visszaállításnál - nincs teendő`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onRestoreFileChosen(null)
        runCurrent()
        assertEquals(0, ops.opens)
        assertEquals(1, guard.ends)
    }

    private class CountingGuard : ExternalActivityGuard {
        var begins = 0
        var ends = 0

        override fun beginExternalActivity() {
            begins++
        }

        override fun endExternalActivity() {
            ends++
        }
    }

    private class FakeBackupOperations : BackupOperations {
        var file: BackupFile = BackupFile.Plain(SAMPLE, null)
        var openFailure: Exception? = null
        var decryptFailure: Exception? = null

        /** Ha nem null, a visszafejtés erre vár (a jelszó-ellenőrzés közbeni események tesztjéhez). */
        var decryptGate: CompletableDeferred<Unit>? = null
        var offerPinSetup = false
        val exportedPasswords = mutableListOf<String?>()
        var csvExports = 0
        var opens = 0
        var restores = 0

        override suspend fun exportJson(uri: Uri, password: CharArray?) {
            exportedPasswords += password?.concatToString()
            password?.fill('\u0000')
        }

        override suspend fun exportCsv(uri: Uri) {
            csvExports++
        }

        override suspend fun open(uri: Uri): BackupFile {
            opens++
            openFailure?.let { throw it }
            return file
        }

        override suspend fun decrypt(file: BackupFile.Encrypted, password: CharArray): Backup {
            decryptGate?.await()
            val ok = password.concatToString() == PASSWORD
            password.fill('\u0000')
            decryptFailure?.let { throw it }
            if (!ok) throw BackupFormatException(BackupFormatException.Reason.WRONG_PASSWORD)
            return SAMPLE
        }

        override fun summarize(b: Backup) = BackupManager.Summary(b.exportedAt, b.count("accounts"), 0, 0, 0)

        override suspend fun restore(backup: Backup): Boolean {
            restores++
            return offerPinSetup
        }

        companion object {
            const val PASSWORD = "helyes-jelszo"
        }
    }

    private companion object {
        val SAMPLE = Backup(
            dbVersion = 5,
            exportedAt = 1_797_811_200_000,
            settings = emptyMap(),
            tables = mapOf("currencies" to listOf(mapOf("code" to "HUF")), "accounts" to List(3) { mapOf("id" to it.toLong()) }),
        )
    }
}

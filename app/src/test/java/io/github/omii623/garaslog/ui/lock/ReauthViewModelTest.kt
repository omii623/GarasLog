package io.github.omii623.garaslog.ui.lock

import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.FakeBiometricAuthenticator
import io.github.omii623.garaslog.data.security.FakeBiometricKeyStore
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.SecurityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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

/** Megerősítés érzékeny műveletek előtt (TERV 2.11) valós [SecurityRepository]-val (memóriabeli DataStore). */
@OptIn(ExperimentalCoroutinesApi::class)
class ReauthViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pepper = FakePepperProvider()
    private val clock = FakeClock()
    private val biometricKey = FakeBiometricKeyStore()
    private val biometrics = FakeBiometricAuthenticator(authenticateResult = BiometricResult.Canceled)
    private var biometricStatus = BiometricStatus.AVAILABLE
    private val security = SecurityRepository(
        store = InMemoryPreferencesStore(),
        pepper = pepper,
        clock = clock,
        hasher = PinHasher(pepper, iterations = 1_000),
        cryptoDispatcher = dispatcher,
        biometricKey = biometricKey,
    )

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): ReauthViewModel {
        val vm = ReauthViewModel(security, biometrics) { biometricStatus }
        runCurrent()
        return vm
    }

    private fun TestScope.type(vm: ReauthViewModel, pin: String) {
        pin.forEach { vm.onDigit(it - '0') }
        runCurrent()
    }

    private fun TestScope.request(vm: ReauthViewModel, action: ReauthAction) {
        vm.request(action)
        runCurrent()
    }

    /** A várakozás lejártatása (különben a visszaszámláló a hamis órával sosem érne véget). */
    private fun TestScope.endLockout() {
        clock.advance(LOCKOUT_MILLIS)
        advanceTimeBy(LOCKOUT_MILLIS + 1)
    }

    @Test fun `kikapcsolt zárnál nincs megerősítés - azonnal jóváhagyva`() = runTest(dispatcher) {
        val vm = viewModel()
        request(vm, ReauthAction.BACKUP_JSON)
        assertNull(vm.state.value.pending)
        assertEquals(ReauthAction.BACKUP_JSON, vm.state.value.approved)
        assertEquals(0, biometrics.authenticateCalls)
        vm.approvalHandled()
        assertNull(vm.state.value.approved)
    }

    @Test fun `helyes PIN után jóváhagyva, minden művelet külön kér`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        request(vm, ReauthAction.EXPORT_CSV)
        with(vm.state.value) {
            assertEquals(ReauthAction.EXPORT_CSV, pending)
            assertNull(approved)
            assertEquals(4, pinLength)
        }
        type(vm, "4821")
        assertNull(vm.state.value.pending)
        assertEquals(ReauthAction.EXPORT_CSV, vm.state.value.approved)
        vm.approvalHandled()
        // Türelmi idő nincs: a következő művelet újra kér.
        request(vm, ReauthAction.RESET_DATA)
        assertEquals(ReauthAction.RESET_DATA, vm.state.value.pending)
        assertEquals(0, vm.state.value.enteredCount)
        assertNull(vm.state.value.approved)
    }

    @Test fun `hibás PIN a közös számlálót növeli, a várakozás itt is érvényes`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        request(vm, ReauthAction.BACKUP_JSON)
        type(vm, "1111")
        assertEquals(1, security.failedAttempts.first())
        assertEquals(LockError.WrongPin(null), vm.state.value.error)
        assertEquals(1, vm.state.value.errorKey)
        assertNull(vm.state.value.approved)
        repeat(3) { type(vm, "1111") }
        assertEquals(LockError.WrongPin(1), vm.state.value.error) // 4. hiba: még 1 próbálkozás
        type(vm, "1111")
        assertEquals(5, security.failedAttempts.first())
        assertNotNull(vm.state.value.lockoutRemainingMillis)
        assertFalse(vm.state.value.keypadEnabled)
        type(vm, "4821") // várakozás alatt a billentyűzet nem fogad jegyet
        assertNull(vm.state.value.approved)
        assertEquals(0, vm.state.value.enteredCount)
        endLockout()
        assertNull(vm.state.value.lockoutRemainingMillis)
        type(vm, "4821")
        assertEquals(ReauthAction.BACKUP_JSON, vm.state.value.approved)
        assertEquals(0, security.failedAttempts.first())
    }

    @Test fun `a zárolóképernyőn indult várakozás a megerősítésnél is érvényes`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        repeat(5) { security.verifyPin("0000".toCharArray()) }
        val vm = viewModel()
        request(vm, ReauthAction.RESTORE)
        assertNotNull(vm.state.value.lockoutRemainingMillis)
        assertFalse(vm.state.value.keypadEnabled)
        endLockout()
    }

    @Test fun `megszakításkor a művelet nem fut`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        request(vm, ReauthAction.RESET_DATA)
        type(vm, "48")
        vm.cancel()
        runCurrent()
        assertNull(vm.state.value.pending)
        assertNull(vm.state.value.approved)
        assertEquals(0, vm.state.value.enteredCount)
        // Egy elkésett jegy sem indít semmit.
        type(vm, "21")
        assertNull(vm.state.value.approved)
        assertEquals(0, security.failedAttempts.first())
    }

    @Test fun `megszakítás közben befejeződő helyes PIN nem hagy jóvá egy újabb kérést`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        request(vm, ReauthAction.EXPORT_CSV)
        "4821".forEach { vm.onDigit(it - '0') } // az ellenőrzés elindul, de még nem futott le
        vm.cancel()
        request(vm, ReauthAction.RESET_DATA)
        runCurrent()
        assertEquals(ReauthAction.RESET_DATA, vm.state.value.pending)
        assertNull(vm.state.value.approved)
        assertFalse(vm.state.value.busy)
        // Az új kérés a saját PIN-jével jóváhagyható.
        type(vm, "4821")
        assertEquals(ReauthAction.RESET_DATA, vm.state.value.approved)
    }

    @Test fun `megszakítás közben befejeződő hibás PIN is számít, de az új kérésen nem jelez hibát`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        request(vm, ReauthAction.EXPORT_CSV)
        "1111".forEach { vm.onDigit(it - '0') }
        vm.cancel()
        request(vm, ReauthAction.RESET_DATA)
        runCurrent()
        assertEquals(1, security.failedAttempts.first())
        assertEquals(ReauthAction.RESET_DATA, vm.state.value.pending)
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.keypadEnabled)
    }

    @Test fun `két gyors kérés közül az első marad`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        vm.request(ReauthAction.EXPORT_CSV)
        vm.request(ReauthAction.RESET_DATA) // az első még töltődik
        runCurrent()
        assertEquals(ReauthAction.EXPORT_CSV, vm.state.value.pending)
    }

    @Test fun `a betöltés közbeni megszakítás után nem jön fel a megerősítés`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        vm.request(ReauthAction.RESET_DATA)
        vm.cancel()
        runCurrent()
        assertNull(vm.state.value.pending)
        assertNull(vm.state.value.approved)
        // A foglalás felszabadult: újra kérhető.
        request(vm, ReauthAction.BACKUP_JSON)
        assertEquals(ReauthAction.BACKUP_JSON, vm.state.value.pending)
    }

    @Test fun `kikapcsolt zárnál a betöltés közbeni megszakítás után sincs jóváhagyás`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.request(ReauthAction.RESET_DATA)
        vm.cancel()
        runCurrent()
        assertNull(vm.state.value.approved)
        request(vm, ReauthAction.BACKUP_JSON)
        assertEquals(ReauthAction.BACKUP_JSON, vm.state.value.approved)
    }

    @Test fun `biometria siker - jóváhagyva, a számláló nullázva`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        security.verifyPin("0000".toCharArray())
        biometrics.authenticateResult = BiometricResult.Success
        val vm = viewModel()
        request(vm, ReauthAction.BACKUP_JSON)
        // Bekapcsolt biometriánál a prompt magától feljön.
        assertEquals(1, biometrics.authenticateCalls)
        assertEquals(ReauthAction.BACKUP_JSON, vm.state.value.approved)
        assertEquals(0, security.failedAttempts.first())
    }

    @Test fun `biometria megszakítva - marad a PIN, a gombbal újra kérhető`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        val vm = viewModel()
        request(vm, ReauthAction.EXPORT_CSV)
        assertEquals(1, biometrics.authenticateCalls)
        assertEquals(ReauthAction.EXPORT_CSV, vm.state.value.pending)
        assertTrue(vm.state.value.biometricAvailable)
        biometrics.authenticateResult = BiometricResult.Success
        vm.onBiometric()
        runCurrent()
        assertEquals(2, biometrics.authenticateCalls)
        assertEquals(ReauthAction.EXPORT_CSV, vm.state.value.approved)
    }

    @Test fun `biometria KeyInvalidated - kikapcsol, a gomb eltűnik`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        biometrics.authenticateResult = BiometricResult.KeyInvalidated
        val vm = viewModel()
        request(vm, ReauthAction.BACKUP_JSON)
        assertFalse(vm.state.value.biometricAvailable)
        assertNull(vm.state.value.approved)
        assertFalse(security.biometricEnabled.first())
        assertTrue(security.biometricInvalidatedNotice.first())
        assertTrue(biometricKey.deletions > 0)
        type(vm, "4821")
        assertEquals(ReauthAction.BACKUP_JSON, vm.state.value.approved)
    }

    @Test fun `nem elérhető biometria - nincs gomb és nincs prompt`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        biometricStatus = BiometricStatus.NONE_ENROLLED
        val vm = viewModel()
        request(vm, ReauthAction.BACKUP_JSON)
        assertFalse(vm.state.value.biometricAvailable)
        assertEquals(0, biometrics.authenticateCalls)
    }

    @Test fun `kevert billentyűzet beállítása itt is érvényes`() = runTest(dispatcher) {
        security.setPin("482193".toCharArray())
        security.setScrambledKeypad(true)
        val vm = viewModel()
        request(vm, ReauthAction.RESTORE)
        assertTrue(vm.state.value.scrambled)
        assertEquals(6, vm.state.value.pinLength)
        type(vm, "48")
        vm.onDelete()
        assertEquals(1, vm.state.value.enteredCount)
        vm.cancel()
    }

    private companion object {
        const val LOCKOUT_MILLIS = 30_000L
    }
}

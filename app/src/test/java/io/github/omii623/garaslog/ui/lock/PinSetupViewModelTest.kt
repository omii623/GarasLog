package io.github.omii623.garaslog.ui.lock

import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.FakeBiometricAuthenticator
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.PinVerifyResult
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

/** A PIN beállítása / módosítása / a zár kikapcsolása valós [SecurityRepository]-val (memóriabeli DataStore). */
@OptIn(ExperimentalCoroutinesApi::class)
class PinSetupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pepper = FakePepperProvider()
    private val clock = FakeClock()
    private val biometrics = FakeBiometricAuthenticator()
    private var biometricStatus = BiometricStatus.AVAILABLE
    private val security = SecurityRepository(
        store = InMemoryPreferencesStore(),
        pepper = pepper,
        clock = clock,
        hasher = PinHasher(pepper, iterations = 1_000),
        cryptoDispatcher = dispatcher,
    )

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(mode: PinSetupMode): PinSetupViewModel {
        val vm = PinSetupViewModel(mode, security, biometrics, { biometricStatus })
        runCurrent()
        return vm
    }

    private fun TestScope.type(vm: PinSetupViewModel, pin: String) {
        pin.forEach { vm.onDigit(it - '0') }
        runCurrent()
    }

    /**
     * A várakozás lejártatása: a visszaszámláló különben a hamis órával sosem érne véget, és a `runTest` a végén a
     * virtuális időt a végtelenségig léptetné.
     */
    private fun TestScope.endLockout() {
        clock.advance(LOCKOUT_MILLIS)
        advanceTimeBy(LOCKOUT_MILLIS + 1)
    }

    private suspend fun verifies(pin: String) = security.verifyPin(pin.toCharArray()) == PinVerifyResult.Success

    // --- Bekapcsolás (create) ---

    @Test fun `create - egyező megerősítés után a PIN beállítva`() = runTest(dispatcher) {
        val vm = viewModel(PinSetupMode.CREATE)
        assertEquals(PinSetupStep.NEW, vm.state.value.step)
        assertEquals(1 to 2, vm.state.value.stepNumber to vm.state.value.stepCount)
        type(vm, "48213")
        assertEquals(5, vm.state.value.dotCount)
        vm.onContinue()
        runCurrent()
        assertEquals(PinSetupStep.CONFIRM, vm.state.value.step)
        assertEquals(5, vm.state.value.dotCount)
        assertEquals(0, vm.state.value.enteredCount)
        type(vm, "48213") // a teljes hossznál magától ellenőriz
        assertTrue(vm.state.value.finished)
        assertTrue(security.lockEnabled.first())
        assertEquals(5, security.pinLength.first())
        assertTrue(verifies("48213"))
    }

    @Test fun `create - a Tovább 4 jegy alatt tiltva, legfeljebb 8 jegy`() = runTest(dispatcher) {
        val vm = viewModel(PinSetupMode.CREATE)
        type(vm, "482")
        assertFalse(vm.state.value.canContinue)
        assertEquals(4, vm.state.value.dotCount) // 4 pötty akkor is, ha még kevesebb a jegy
        vm.onContinue()
        assertEquals(PinSetupStep.NEW, vm.state.value.step)
        type(vm, "1")
        assertTrue(vm.state.value.canContinue)
        type(vm, "567890")
        assertEquals(8, vm.state.value.enteredCount)
    }

    @Test fun `create - eltérő megerősítés - piros pöttyök, majd vissza az 1 lépésre`() = runTest(dispatcher) {
        val vm = viewModel(PinSetupMode.CREATE)
        type(vm, "4821")
        vm.onContinue()
        runCurrent()
        type(vm, "4822")
        with(vm.state.value) {
            assertEquals(PinSetupStep.CONFIRM, step)
            assertEquals(PinSetupError.Mismatch, error)
            assertTrue(mismatchShown)
            assertTrue(dotsError)
            assertFalse(keypadEnabled)
            assertEquals(1, errorKey)
        }
        advanceTimeBy(PinSetupViewModel.MISMATCH_DISPLAY_MILLIS + 1)
        with(vm.state.value) {
            assertEquals(PinSetupStep.NEW, step)
            assertEquals(0, enteredCount)
            assertFalse(mismatchShown)
            assertEquals(PinSetupError.Mismatch, error) // a szöveg az első jegyig marad
        }
        vm.onDigit(1)
        assertNull(vm.state.value.error)
        assertFalse(security.lockEnabled.first())
        assertFalse(vm.state.value.finished)
    }

    @Test fun `create - gyenge PIN figyelmeztet, de beállítható`() = runTest(dispatcher) {
        val vm = viewModel(PinSetupMode.CREATE)
        type(vm, "123")
        assertFalse(vm.state.value.weakPin) // 4 jegy alatt még nem
        type(vm, "4")
        assertTrue(vm.state.value.weakPin)
        type(vm, "7")
        assertFalse(vm.state.value.weakPin) // 12347 már nem szabályos sor
        vm.onDelete()
        assertTrue(vm.state.value.weakPin)
        vm.onContinue()
        runCurrent()
        assertFalse(vm.state.value.weakPin)
        type(vm, "1234")
        assertTrue(vm.state.value.finished)
        assertTrue(verifies("1234"))
    }

    // --- Módosítás (change) ---

    @Test fun `change - hibás jelenlegi PIN a közös számlálót növeli`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel(PinSetupMode.CHANGE)
        assertEquals(PinSetupStep.CURRENT, vm.state.value.step)
        assertEquals(1 to 3, vm.state.value.stepNumber to vm.state.value.stepCount)
        type(vm, "0000")
        assertEquals(PinSetupError.WrongPin(null), vm.state.value.error)
        assertEquals(PinSetupStep.CURRENT, vm.state.value.step)
        assertEquals(1, security.failedAttempts.first())
        type(vm, "0000")
        type(vm, "0000")
        assertEquals(PinSetupError.WrongPin(2), vm.state.value.error)
        type(vm, "0000")
        type(vm, "0000")
        // 5. hiba → várakozás: a billentyűzet letiltva
        assertNotNull(vm.state.value.lockoutRemainingMillis)
        assertFalse(vm.state.value.keypadEnabled)
        vm.onDigit(4)
        assertEquals(0, vm.state.value.enteredCount)
        assertEquals(5, security.failedAttempts.first())
        endLockout()
        assertNull(vm.state.value.lockoutRemainingMillis)
        assertTrue(vm.state.value.keypadEnabled)
    }

    @Test fun `change - jelenlegi, új, megerősítés`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel(PinSetupMode.CHANGE)
        type(vm, "0000")
        type(vm, "4821")
        assertEquals(PinSetupStep.NEW, vm.state.value.step)
        assertEquals(2, vm.state.value.stepNumber)
        assertNull(vm.state.value.error)
        type(vm, "905173")
        vm.onContinue()
        runCurrent()
        assertEquals(3, vm.state.value.stepNumber)
        type(vm, "905173")
        assertTrue(vm.state.value.finished)
        assertEquals(6, security.pinLength.first())
        assertEquals(0, security.failedAttempts.first())
        assertTrue(verifies("905173"))
    }

    @Test fun `change - várakozás alatt indítva a billentyűzet tiltva`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        repeat(5) { security.verifyPin("0000".toCharArray()) }
        val vm = viewModel(PinSetupMode.CHANGE)
        assertNotNull(vm.state.value.lockoutRemainingMillis)
        assertFalse(vm.state.value.keypadEnabled)
        endLockout()
        assertTrue(vm.state.value.keypadEnabled)
    }

    @Test fun `change - betöltés közben a billentyűzet tiltva, a 6 jegyű PIN-ből nem megy el 4 jegy`() = runTest(dispatcher) {
        security.setPin("482193".toCharArray())
        val vm = PinSetupViewModel(PinSetupMode.CHANGE, security, biometrics, { biometricStatus })
        assertFalse(vm.state.value.keypadEnabled)
        type(vm, "4821") // a tárolt PIN hossza még nem ismert: a jegyek elvesznek, nem ellenőrződnek
        assertEquals(0, security.failedAttempts.first())
        assertEquals(PinSetupStep.CURRENT, vm.state.value.step)
        assertEquals(6, vm.state.value.currentPinLength)
        assertEquals(0, vm.state.value.enteredCount)
        assertTrue(vm.state.value.keypadEnabled)
        type(vm, "482193")
        assertEquals(PinSetupStep.NEW, vm.state.value.step)
    }

    // --- Kikapcsolás (disable) ---

    @Test fun `disable - helyes PIN és megerősítés után a zár kikapcsol`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel(PinSetupMode.DISABLE)
        assertEquals(1, vm.state.value.stepCount)
        type(vm, "4821")
        assertTrue(vm.state.value.confirmDisable)
        assertTrue(security.lockEnabled.first()) // még a megerősítés előtt
        vm.confirmDisable()
        runCurrent()
        assertTrue(vm.state.value.finished)
        assertFalse(security.lockEnabled.first())
    }

    @Test fun `disable - a megerősítés elvetésekor a zár marad`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel(PinSetupMode.DISABLE)
        type(vm, "4821")
        vm.dismissDisable()
        runCurrent()
        assertTrue(vm.state.value.finished)
        assertTrue(security.lockEnabled.first())
    }

    @Test fun `disable - hibás PIN-nel nincs megerősítés`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel(PinSetupMode.DISABLE)
        type(vm, "1111")
        assertFalse(vm.state.value.confirmDisable)
        vm.confirmDisable()
        runCurrent()
        assertTrue(security.lockEnabled.first())
        assertEquals(1, security.failedAttempts.first())
    }

    @Test fun `disable - kikapcsolt zárnál azonnal visszalép`() = runTest(dispatcher) {
        val vm = viewModel(PinSetupMode.DISABLE)
        assertTrue(vm.state.value.finished)
    }

    // --- Biometria a kikapcsoláskor (TERV 3.) ---

    @Test fun `disable - biometriával is mehet, siker után megerősítés`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        val vm = viewModel(PinSetupMode.DISABLE)
        assertTrue(vm.state.value.biometricAvailable)
        type(vm, "00") // a félig beírt PIN eldobódik
        vm.onBiometric()
        runCurrent()
        assertEquals(1, biometrics.authenticateCalls)
        assertTrue(vm.state.value.confirmDisable)
        assertEquals(0, vm.state.value.enteredCount)
        vm.confirmDisable()
        runCurrent()
        assertFalse(security.lockEnabled.first())
    }

    @Test fun `disable - megszakított biometria után marad a PIN-kérés`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        biometrics.authenticateResult = BiometricResult.Canceled
        val vm = viewModel(PinSetupMode.DISABLE)
        vm.onBiometric()
        runCurrent()
        assertFalse(vm.state.value.confirmDisable)
        assertEquals(PinSetupStep.CURRENT, vm.state.value.step)
        assertTrue(vm.state.value.keypadEnabled)
    }

    @Test fun `disable - érvénytelen kulcsnál a biometria kikapcsol`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        biometrics.authenticateResult = BiometricResult.KeyInvalidated
        val vm = viewModel(PinSetupMode.DISABLE)
        vm.onBiometric()
        runCurrent()
        assertFalse(vm.state.value.biometricAvailable)
        assertFalse(security.biometricEnabled.first())
        assertTrue(security.biometricInvalidatedNotice.first())
    }

    @Test fun `change - a PIN módosítása csak PIN-nel megy`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        val vm = viewModel(PinSetupMode.CHANGE)
        assertFalse(vm.state.value.biometricAvailable)
        vm.onBiometric()
        runCurrent()
        assertEquals(0, biometrics.authenticateCalls)
        assertEquals(PinSetupStep.CURRENT, vm.state.value.step)
    }

    @Test fun `disable - nem elérhető biometriánál nincs gomb`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        biometricStatus = BiometricStatus.UNAVAILABLE
        val vm = viewModel(PinSetupMode.DISABLE)
        assertFalse(vm.state.value.biometricAvailable)
    }

    private companion object {
        /** Az 5. hiba utáni várakozás (TERV 2.2). */
        const val LOCKOUT_MILLIS = 30_000L
    }
}

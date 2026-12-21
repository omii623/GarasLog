package io.github.omii623.garaslog.ui.lock

import io.github.omii623.garaslog.data.security.AppLockManager
import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.FakeBiometricAuthenticator
import io.github.omii623.garaslog.data.security.FakeBiometricKeyStore
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.LockState
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.SecurityRepository
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlin.coroutines.CoroutineContext

/**
 * A zárolóképernyő logikája valós [SecurityRepository]-val (memóriabeli DataStore, hamis pepper és óra), hamis
 * biometriával és képernyőzárral.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LockViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pepper = FakePepperProvider()
    private val clock = FakeClock()
    private val biometricKey = FakeBiometricKeyStore()
    private val security = SecurityRepository(
        store = InMemoryPreferencesStore(),
        pepper = pepper,
        clock = clock,
        hasher = PinHasher(pepper, iterations = 1_000),
        cryptoDispatcher = dispatcher,
        biometricKey = biometricKey,
    )
    private val biometrics = FakeBiometricAuthenticator()
    private var biometricStatus = BiometricStatus.AVAILABLE
    private var resets = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.setUpLocked(pin: String = "4821", biometric: Boolean = false): Pair<AppLockManager, LockViewModel> {
        security.setPin(pin.toCharArray())
        security.setBiometricEnabled(biometric)
        val (manager, vm) = createLocked(security)
        vm.onShown()
        runCurrent()
        return manager to vm
    }

    /** Zárolt állapot és egy még meg nem jelent zárolóképernyő ViewModelje. */
    private fun TestScope.createLocked(security: SecurityRepository): Pair<AppLockManager, LockViewModel> {
        val manager = AppLockManager(security.lockEnabled, security.autoLockTimeout, backgroundScope)
        manager.start()
        runCurrent()
        val vm = LockViewModel(
            security = security,
            lockManager = manager,
            biometrics = biometrics,
            biometricAvailability = { biometricStatus },
            deviceCredential = biometrics,
            resetAllData = {
                resets++
                security.clearAll()
            },
        )
        return manager to vm
    }

    private fun TestScope.type(vm: LockViewModel, pin: String) {
        pin.forEach { vm.onDigit(it - '0') }
        runCurrent()
    }

    @Test fun `helyes PIN feloldja a zárat`() = runTest(dispatcher) {
        val (manager, vm) = setUpLocked()
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(4, vm.state.value.pinLength)
        type(vm, "4821")
        assertEquals(LockState.Unlocked, manager.state.value)
        assertEquals(0, vm.state.value.enteredCount)
    }

    @Test fun `beírás és törlés`() = runTest(dispatcher) {
        val (_, vm) = setUpLocked()
        vm.onDigit(4)
        vm.onDigit(8)
        assertEquals(2, vm.state.value.enteredCount)
        vm.onDelete()
        assertEquals(1, vm.state.value.enteredCount)
        vm.onDelete()
        vm.onDelete() // üresen nem csinál semmit
        assertEquals(0, vm.state.value.enteredCount)
    }

    @Test fun `hibás PIN - a 3 hibától kiírja a hátralévő próbálkozásokat`() = runTest(dispatcher) {
        val (manager, vm) = setUpLocked()
        type(vm, "0000")
        assertEquals(LockError.WrongPin(null), vm.state.value.error)
        assertEquals(1, vm.state.value.errorKey)
        type(vm, "0000")
        type(vm, "0000")
        assertEquals(LockError.WrongPin(2), vm.state.value.error)
        assertEquals(LockState.Locked, manager.state.value)
        // A következő jegy törli a hibát.
        vm.onDigit(1)
        assertNull(vm.state.value.error)
        assertEquals(1, vm.state.value.enteredCount)
    }

    @Test fun `5 hiba után várakozás, letiltott billentyűzet, majd újra engedi`() = runTest(dispatcher) {
        val (_, vm) = setUpLocked()
        repeat(5) { type(vm, "0000") }
        val locked = vm.state.value
        assertEquals(30_000L, locked.lockoutRemainingMillis)
        assertFalse(locked.keypadEnabled)
        vm.onDigit(1)
        assertEquals(0, vm.state.value.enteredCount)

        clock.advance(10_000)
        advanceTimeBy(10_001)
        assertEquals(20_000L, vm.state.value.lockoutRemainingMillis)

        clock.advance(20_000)
        advanceTimeBy(20_001)
        assertNull(vm.state.value.lockoutRemainingMillis)
        assertTrue(vm.state.value.keypadEnabled)
    }

    @Test fun `újra megjelenéskor tiszta lap`() = runTest(dispatcher) {
        val (_, vm) = setUpLocked()
        type(vm, "0000")
        vm.onDigit(1)
        vm.onShown()
        runCurrent()
        assertEquals(0, vm.state.value.enteredCount)
        assertNull(vm.state.value.error)
    }

    @Test fun `betöltés közben a billentyűzet tiltva - a 6 jegyű PIN-ből nem megy el 4 jegy`() = runTest(dispatcher) {
        security.setPin("482193".toCharArray())
        val (manager, vm) = createLocked(security)
        assertFalse(vm.state.value.keypadEnabled)
        vm.onShown()
        type(vm, "4821") // a PIN hossza még nem ismert: a jegyek elvesznek, nem ellenőrződnek
        assertEquals(0, security.failedAttempts.first())
        assertEquals(6, vm.state.value.pinLength)
        assertTrue(vm.state.value.keypadEnabled)
        assertEquals(0, vm.state.value.enteredCount)
        type(vm, "482193")
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `betöltés után várakozásnál a billentyűzet tiltva marad`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        repeat(5) { security.verifyPin("0000".toCharArray()) }
        val (_, vm) = createLocked(security)
        vm.onShown()
        runCurrent()
        assertNotNull(vm.state.value.lockoutRemainingMillis)
        assertFalse(vm.state.value.keypadEnabled)
        clock.advance(30_000)
        advanceTimeBy(30_001)
    }

    @Test fun `forgatás futó ellenőrzés közben - nincs új jegy, a hiba megmarad, a puffer üres`() = runTest(dispatcher) {
        // Kapuzott hash: az ellenőrzés addig áll, amíg a teszt tovább nem engedi.
        val gate = GateDispatcher()
        val slow = SecurityRepository(
            store = InMemoryPreferencesStore(),
            pepper = pepper,
            clock = clock,
            hasher = PinHasher(pepper, iterations = 1_000),
            cryptoDispatcher = gate,
            biometricKey = biometricKey,
        )
        slow.setPin("4821".toCharArray())
        val (manager, vm) = createLocked(slow)
        vm.onShown()
        runCurrent()
        gate.open = false
        type(vm, "0000") // az ellenőrzés elindul, a hash-re vár
        assertTrue(vm.state.value.verifying)
        vm.onShown() // forgatás: a LaunchedEffect újra lefut
        runCurrent()
        vm.onDigit(1) // a futó ellenőrzés alatt nem fogad jegyet
        assertEquals(0, vm.state.value.enteredCount)
        gate.release()
        runCurrent()
        assertEquals(1, slow.failedAttempts.first())
        assertEquals(LockError.WrongPin(null), vm.state.value.error)
        assertEquals(0, vm.state.value.enteredCount)
        assertTrue(vm.state.value.keypadEnabled)
        // Nem maradt elrejtett jegy a pufferben: a helyes PIN elsőre felold.
        type(vm, "4821")
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    // --- Biometria (TERV 2.4) ---

    @Test fun `bekapcsolt biometriánál a prompt magától feljön, sikerre felold`() = runTest(dispatcher) {
        val (manager, vm) = setUpLocked(biometric = true)
        assertEquals(1, biometrics.authenticateCalls)
        assertEquals(LockState.Unlocked, manager.state.value)
        assertTrue(vm.state.value.biometricAvailable)
    }

    @Test fun `biometrikus siker nullázza a hibás próbálkozások számlálóját`() = runTest(dispatcher) {
        biometrics.authenticateResult = BiometricResult.Canceled
        val (manager, vm) = setUpLocked(biometric = true)
        type(vm, "0000")
        type(vm, "0000")
        assertEquals(2, security.failedAttempts.first())
        biometrics.authenticateResult = BiometricResult.Success
        vm.onBiometric()
        runCurrent()
        assertEquals(0, security.failedAttempts.first())
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `megszakított prompt után zárolva marad, a gombbal újra megnyitható`() = runTest(dispatcher) {
        biometrics.authenticateResult = BiometricResult.Canceled
        val (manager, vm) = setUpLocked(biometric = true)
        assertEquals(LockState.Locked, manager.state.value)
        assertTrue(vm.state.value.biometricAvailable)
        biometrics.authenticateResult = BiometricResult.Failed("túl sok próbálkozás")
        vm.onBiometric()
        runCurrent()
        assertEquals(2, biometrics.authenticateCalls)
        assertEquals(LockState.Locked, manager.state.value)
        // A PIN továbbra is működik.
        type(vm, "4821")
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `várakozás alatt is feloldhat biometriával`() = runTest(dispatcher) {
        biometrics.authenticateResult = BiometricResult.Canceled
        val (manager, vm) = setUpLocked(biometric = true)
        repeat(5) { type(vm, "0000") }
        assertNotNull(vm.state.value.lockoutRemainingMillis)
        biometrics.authenticateResult = BiometricResult.Success
        vm.onBiometric()
        runCurrent()
        assertEquals(LockState.Unlocked, manager.state.value)
        assertNull(vm.state.value.lockoutRemainingMillis)
        assertNull(security.currentLockout())
    }

    @Test fun `érvénytelen kulcs - biometria ki, PIN után egyszeri figyelmeztetés`() = runTest(dispatcher) {
        biometrics.authenticateResult = BiometricResult.KeyInvalidated
        val (manager, vm) = setUpLocked(biometric = true)
        assertFalse(vm.state.value.biometricAvailable)
        assertFalse(security.biometricEnabled.first())
        assertTrue(biometricKey.deletions > 0)
        type(vm, "4821")
        // Előbb a figyelmeztetés, a feloldás csak a nyugtázás után.
        assertTrue(vm.state.value.biometricInvalidatedNotice)
        assertEquals(LockState.Locked, manager.state.value)
        vm.onNoticeAcknowledged()
        runCurrent()
        assertFalse(vm.state.value.biometricInvalidatedNotice)
        assertEquals(LockState.Unlocked, manager.state.value)
        assertFalse(security.biometricInvalidatedNotice.first())

        // Következő zároláskor már nincs figyelmeztetés.
        manager.lock()
        vm.onShown()
        runCurrent()
        type(vm, "4821")
        assertFalse(vm.state.value.biometricInvalidatedNotice)
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `nem elérhető biometriánál nincs prompt és nincs gomb`() = runTest(dispatcher) {
        biometricStatus = BiometricStatus.NONE_ENROLLED
        val (manager, vm) = setUpLocked(biometric = true)
        assertFalse(vm.state.value.biometricAvailable)
        vm.onBiometric()
        runCurrent()
        assertEquals(0, biometrics.authenticateCalls)
        assertEquals(LockState.Locked, manager.state.value)
    }

    // --- Elfelejtett PIN (TERV 2.3) ---

    @Test fun `elfelejtett PIN képernyőzárral - régi PIN törölve, PIN beállítása kérve`() = runTest(dispatcher) {
        val (manager, vm) = setUpLocked()
        vm.onForgot()
        assertEquals(ForgotPinStep.DIALOG, vm.state.value.forgotStep)
        assertTrue(vm.state.value.deviceSecure)
        vm.onResetWithDeviceCredential()
        runCurrent()
        assertEquals(1, biometrics.deviceCredentialCalls)
        assertEquals(ForgotPinStep.NONE, vm.state.value.forgotStep)
        assertEquals(LockState.Unlocked, manager.state.value)
        assertEquals(1, manager.pinSetupRequests.value)
        // A régi PIN törlődött: ha a PIN beállításából új PIN nélkül kilép, a zár kikapcsolva marad.
        assertFalse(security.lockEnabled.first())
        assertEquals(0, resets)
    }

    @Test fun `elfelejtett PIN - megszakított képernyőzár után minden marad`() = runTest(dispatcher) {
        biometrics.deviceCredentialResult = false
        val (manager, vm) = setUpLocked()
        vm.onForgot()
        vm.onResetWithDeviceCredential()
        runCurrent()
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(0, manager.pinSetupRequests.value)
        assertTrue(security.lockEnabled.first())
    }

    @Test fun `elfelejtett PIN képernyőzár nélkül - kétlépéses megerősítés, majd törlés`() = runTest(dispatcher) {
        biometrics.deviceSecure = false
        val (manager, vm) = setUpLocked()
        vm.onForgot()
        assertFalse(vm.state.value.deviceSecure)
        // Megerősítés nélkül nem töröl.
        vm.onResetAllData()
        assertEquals(0, resets)
        vm.onResetDataNext()
        assertEquals(ForgotPinStep.RESET_CONFIRM, vm.state.value.forgotStep)
        vm.onResetDataNext()
        assertEquals(ForgotPinStep.RESET_TYPE_WORD, vm.state.value.forgotStep)
        vm.onResetAllData()
        runCurrent()
        assertEquals(1, resets)
        assertEquals(0, biometrics.deviceCredentialCalls)
        assertFalse(security.lockEnabled.first())
        assertEquals(LockState.Unlocked, manager.state.value)
        assertFalse(vm.state.value.resetting)
    }

    @Test fun `elfelejtett PIN - a párbeszédablak elvethető`() = runTest(dispatcher) {
        val (manager, vm) = setUpLocked()
        vm.onForgot()
        vm.onForgotDismiss()
        assertEquals(ForgotPinStep.NONE, vm.state.value.forgotStep)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `elveszett pepper-kulcsnál az elfelejtett PIN útja jön fel`() = runTest(dispatcher) {
        biometrics.deviceSecure = false
        val (_, vm) = setUpLocked()
        pepper.deleteKey()
        type(vm, "4821")
        assertEquals(LockError.Unavailable, vm.state.value.error)
        assertEquals(ForgotPinStep.DIALOG, vm.state.value.forgotStep)
        assertFalse(vm.state.value.deviceSecure)
        assertFalse(vm.state.value.keypadEnabled)
    }

    /** Zárt állapotban visszatartja a kapott munkát, [release]-re lefuttatja; nyitva azonnal futtat. */
    private class GateDispatcher : CoroutineDispatcher() {
        var open = true
        private val queue = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (open) block.run() else queue.addLast(block)
        }

        fun release() {
            open = true
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }
    }
}

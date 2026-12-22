package io.github.omii623.garaslog.ui.settings

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.DataResetter
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ExchangeRateRepository
import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.FakeBiometricAuthenticator
import io.github.omii623.garaslog.data.security.FakeBiometricKeyStore
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A Beállítások biometria-kapcsolója: csak elérhető biometriánál, és csak sikeres próba-prompt után kapcsol be (TERV 2.4). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SettingsBiometricTest {
    private val dispatcher = StandardTestDispatcher()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).allowMainThreadQueries().build()
    private val pepper = FakePepperProvider()
    private val biometricKey = FakeBiometricKeyStore()
    private val store = InMemoryPreferencesStore()
    private val security = SecurityRepository(
        store = store,
        pepper = pepper,
        clock = FakeClock(),
        hasher = PinHasher(pepper, iterations = 1_000),
        cryptoDispatcher = dispatcher,
        biometricKey = biometricKey,
    )
    private val biometrics = FakeBiometricAuthenticator()
    private var status = BiometricStatus.AVAILABLE

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    private fun TestScope.viewModel(): SettingsViewModel {
        val settings = SettingsRepository(context)
        val rates = ExchangeRateRepository(database.exchangeRateDao(), database.currencyDao())
        val vm = SettingsViewModel(
            settingsRepository = settings,
            currencyRepository = CurrencyRepository(database.currencyDao(), database.exchangeRateDao()),
            dataResetter = DataResetter(database, settings, security, rates),
            security = security,
            biometricAvailability = { status },
            biometrics = biometrics,
        )
        runCurrent()
        return vm
    }

    /**
     * A törlés és a pénznemlista valódi szálon fut (Room, DataStore): a tesztütemezőt léptetve megvárjuk, hogy az
     * egyszeri visszajelzés megjelenjen a [SettingsViewModel.uiState]-ben.
     */
    private fun TestScope.awaitMessage(vm: SettingsViewModel) {
        repeat(AWAIT_ROUNDS) {
            runCurrent()
            if (vm.uiState.value.message != null) return
            Thread.sleep(AWAIT_STEP_MS)
        }
        error("Nem jött egyszeri visszajelzés")
    }

    @Test fun `bekapcsolás sikeres próba-prompt után`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        vm.setBiometricEnabled(true)
        runCurrent()
        assertEquals(1, biometrics.enrollCalls)
        assertTrue(security.biometricEnabled.first())
    }

    @Test fun `megszakított vagy hibás próba után nem kapcsol be`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        biometrics.enrollResult = BiometricResult.Canceled
        vm.setBiometricEnabled(true)
        runCurrent()
        assertFalse(security.biometricEnabled.first())
        biometrics.enrollResult = BiometricResult.Failed("hiba")
        vm.setBiometricEnabled(true)
        runCurrent()
        assertEquals(2, biometrics.enrollCalls)
        assertFalse(security.biometricEnabled.first())
    }

    @Test fun `ha a próba-prompt kivételt dob, nem omlik össze, visszajelez és újrapróbálható`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        biometrics.enrollError = IllegalStateException("Keystore-hiba")
        vm.setBiometricEnabled(true)
        awaitMessage(vm)
        assertFalse(security.biometricEnabled.first())
        assertEquals(SettingsMessage.BIOMETRIC_FAILED, vm.uiState.value.message)
        vm.messageShown()
        biometrics.enrollError = null
        vm.setBiometricEnabled(true)
        runCurrent()
        assertEquals(2, biometrics.enrollCalls)
        assertTrue(security.biometricEnabled.first())
        assertNull(vm.uiState.value.message)
    }

    @Test fun `ha az adattörlés hibára fut, nem ragad be és újrapróbálható`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        store.failNextEdit = true
        vm.resetAllData()
        awaitMessage(vm)
        assertFalse(vm.uiState.value.isResetting)
        assertEquals(SettingsMessage.RESET_FAILED, vm.uiState.value.message)
        assertTrue(security.lockEnabled.first())
        vm.messageShown()
        vm.resetAllData()
        awaitMessage(vm)
        assertEquals(SettingsMessage.RESET_DONE, vm.uiState.value.message)
        assertFalse(security.lockEnabled.first())
    }

    @Test fun `elérhetetlen biometriánál nincs prompt és nem kapcsol be`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        listOf(BiometricStatus.NO_HARDWARE, BiometricStatus.NONE_ENROLLED, BiometricStatus.UNAVAILABLE).forEach { unavailable ->
            status = unavailable
            val vm = viewModel()
            vm.setBiometricEnabled(true)
            runCurrent()
        }
        assertEquals(0, biometrics.enrollCalls)
        assertFalse(security.biometricEnabled.first())
    }

    @Test fun `visszatéréskor újraolvassa az állapotot - felvett ujjlenyomat`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        status = BiometricStatus.NONE_ENROLLED
        val vm = viewModel()
        vm.setBiometricEnabled(true)
        runCurrent()
        assertEquals(0, biometrics.enrollCalls)
        status = BiometricStatus.AVAILABLE
        vm.refreshBiometricStatus()
        vm.setBiometricEnabled(true)
        runCurrent()
        assertEquals(1, biometrics.enrollCalls)
        assertTrue(security.biometricEnabled.first())
    }

    @Test fun `kikapcsolás prompt nélkül, a kulcs törlődik`() = runTest(dispatcher) {
        security.setPin("4821".toCharArray())
        security.setBiometricEnabled(true)
        val vm = viewModel()
        vm.setBiometricEnabled(false)
        runCurrent()
        assertEquals(0, biometrics.enrollCalls)
        assertFalse(security.biometricEnabled.first())
        assertEquals(1, biometricKey.deletions)
    }

    private companion object {
        const val AWAIT_ROUNDS = 250
        const val AWAIT_STEP_MS = 20L
    }
}

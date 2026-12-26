package io.github.omii623.garaslog.ui.settings

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.DataResetter
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ExchangeRateRepository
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
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Az „Összes adat törlése” kétlépéses megerősítése a ViewModelben: forgatás (új képernyő) után is ugyanott folytatódik. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SettingsResetStepTest {
    private val dispatcher = StandardTestDispatcher()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).allowMainThreadQueries().build()
    private val pepper = FakePepperProvider()
    private val biometricKey = FakeBiometricKeyStore()
    private val security = SecurityRepository(
        store = InMemoryPreferencesStore(),
        pepper = pepper,
        clock = FakeClock(),
        hasher = PinHasher(pepper, iterations = 1_000),
        cryptoDispatcher = dispatcher,
        biometricKey = biometricKey,
    )
    private val biometrics = FakeBiometricAuthenticator()
    private val status = BiometricStatus.AVAILABLE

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

    /** Megvárja, hogy a (betöltött) állapot a várt lépést mutassa; ha soha nem ér oda, a teszt időtúllépéssel bukik. */
    private suspend fun SettingsViewModel.awaitStep(expected: ResetStep) {
        assertEquals(expected, uiState.first { !it.isLoading && it.resetStep == expected }.resetStep)
    }

    @Test fun `megerősítés után CONFIRM, majd TYPE_WORD, Mégse után NONE`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.awaitStep(ResetStep.NONE)
        vm.resetConfirmation.start()
        vm.awaitStep(ResetStep.CONFIRM)
        vm.resetConfirmation.next()
        vm.awaitStep(ResetStep.TYPE_WORD)
        vm.resetConfirmation.cancel()
        vm.awaitStep(ResetStep.NONE)
        // A „Tovább” csak az első lépésből visz tovább.
        vm.resetConfirmation.next()
        assertEquals(ResetStep.NONE, vm.uiState.first { !it.isLoading }.resetStep)
    }
}

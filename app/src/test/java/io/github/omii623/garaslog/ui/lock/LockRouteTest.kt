package io.github.omii623.garaslog.ui.lock

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.security.AppLockManager
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.FakeBiometricAuthenticator
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.LockState
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Az átlátszó kis ablak alatt a főablak zárképernyője is él: ujjlenyomatot csak az elöl lévő kérhet. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp", application = Application::class)
class LockRouteTest {
    @get:Rule
    val compose = createComposeRule()

    private class Window : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    private val pepper = FakePepperProvider()
    private val security = SecurityRepository(InMemoryPreferencesStore(), pepper, FakeClock(), hasher = PinHasher(pepper, iterations = 1_000))
    private val biometrics = FakeBiometricAuthenticator()
    private val scope = CoroutineScope(UnconfinedTestDispatcher())

    @After fun tearDown() = scope.cancel()

    @Test fun `a háttérben lévő ablak csak előtérbe kerülve kér ujjlenyomatot`() {
        val manager = AppLockManager(security.lockEnabled, security.autoLockTimeout, scope)
        runBlocking {
            security.setPin("4821".toCharArray())
            security.setBiometricEnabled(true)
            manager.start()
            manager.state.first { it == LockState.Locked }
        }
        val viewModel = LockViewModel(security, manager, biometrics, { BiometricStatus.AVAILABLE }, biometrics, resetAllData = {})
        val window = Window()
        compose.runOnUiThread { window.lifecycle.currentState = Lifecycle.State.STARTED }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides window) { CashAppTheme { LockRoute(onBack = {}, viewModel) } }
        }
        compose.waitForIdle()
        assertEquals(0, biometrics.authenticateCalls)
        compose.runOnUiThread { window.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.waitForIdle()
        assertEquals(1, biometrics.authenticateCalls)
    }
}

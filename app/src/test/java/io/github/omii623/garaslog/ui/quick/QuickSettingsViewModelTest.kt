package io.github.omii623.garaslog.ui.quick

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A Gyors rögzítés oldal kapcsolói a tárolt beállítást módosítják. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class QuickSettingsViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).allowMainThreadQueries().build()
    private val settings = SettingsRepository(context)

    // A DataStore a tesztek között közös: ismert állapotból indulunk.
    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        settings.clear()
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    @Test fun `az animáció nélküli mód alapból ki van kapcsolva, átváltva megmarad`() = runBlocking {
        val security = SecurityRepository(InMemoryPreferencesStore(), FakePepperProvider(), FakeClock())
        val viewModel = QuickSettingsViewModel(settings, security, AccountRepository(db))
        withTimeout(TIMEOUT_MS) {
            assertFalse(viewModel.uiState.first { !it.isLoading }.noMotion)
            viewModel.setNoMotion(true)
            assertTrue(viewModel.uiState.first { it.noMotion }.noMotion)
            assertTrue(settings.quickNoMotion.first())
        }
        viewModel.viewModelScope.cancel()
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}

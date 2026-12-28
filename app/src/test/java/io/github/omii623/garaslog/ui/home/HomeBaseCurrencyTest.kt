package io.github.omii623.garaslog.ui.home

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeBaseCurrencyTest : ReconcileTestBase() {
    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())

    @After fun clearSettings() = runBlocking { settings.clear() }

    /** Félbemaradt visszaállítás után a beállított alap pénznem hiányozhat az adatbázisból (#33). */
    @Test fun `ismeretlen alap pénznemnél sem marad töltő állapotban`() = runBlocking {
        settings.setBaseCurrency("USD")
        val vm = HomeViewModel(settings, currencies, accounts, transactions, recurring, repository).let { it.watched(it.uiState) }
        val state = vm.uiState.await { !it.isLoading }
        assertEquals("HUF", state.baseCurrencyCode)
    }
}

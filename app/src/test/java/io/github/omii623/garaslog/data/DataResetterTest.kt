package io.github.omii623.garaslog.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.remote.RateApi
import io.github.omii623.garaslog.data.repository.ExchangeRateRepository
import io.github.omii623.garaslog.data.security.FakeBiometricKeyStore
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.system.measureTimeMillis

/** Az „Összes adat törlése” lassú vagy hiányzó hálózatnál is azonnal kész (#49). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class DataResetterTest {
    @Test fun `a törlés nem vár az árfolyamokra`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val database = Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java).build()
        val pepper = FakePepperProvider()
        val security = SecurityRepository(
            store = InMemoryPreferencesStore(), pepper = pepper, clock = FakeClock(),
            hasher = PinHasher(pepper, iterations = 1_000), biometricKey = FakeBiometricKeyStore(),
        )
        // A kapcsolat létrejön, de válasz sosem érkezik.
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { silent ->
            val api = RateApi(listOf(RateApi.Source("http://127.0.0.1:${silent.localPort}/") { emptyMap() }), timeoutMs = 6_000)
            val rates = ExchangeRateRepository(database.exchangeRateDao(), database.currencyDao(), api)
            val elapsed = measureTimeMillis { DataResetter(database, SettingsRepository(context), security, rates).resetAll() }
            assertTrue("A törlés $elapsed ms-ig tartott", elapsed < 5_000)
        }
        assertTrue(database.currencyDao().count() > 0)
    }
}

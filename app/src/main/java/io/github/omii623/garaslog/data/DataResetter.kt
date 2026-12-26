package io.github.omii623.garaslog.data

import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.seed.DatabaseSeeder
import io.github.omii623.garaslog.data.repository.ExchangeRateRepository
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * „Összes adat törlése”: minden tábla és beállítás törlődik – a zár is (PIN, Keystore-kulcsok) –, majd az app
 * úgy indul, mint első telepítéskor (alap pénznemek, kategóriák, számlák).
 * Visszafordíthatatlan – a UI kétszer kérdez rá.
 */
class DataResetter(
    private val database: CashDatabase,
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
) {
    suspend fun resetAll() = withContext(Dispatchers.IO) {
        database.clearAllTables()
        settingsRepository.clear()
        securityRepository.clearAll()
        DatabaseSeeder(database).seedIfEmpty()
        exchangeRateRepository.refreshIfStale()
    }
}

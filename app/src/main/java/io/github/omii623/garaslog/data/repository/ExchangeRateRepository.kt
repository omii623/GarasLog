package io.github.omii623.garaslog.data.repository

import io.github.omii623.garaslog.data.local.dao.CurrencyDao
import io.github.omii623.garaslog.data.local.dao.ExchangeRateDao
import io.github.omii623.garaslog.data.local.entity.ExchangeRateEntity
import io.github.omii623.garaslog.data.remote.RateApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Árfolyamok frissítése az internetről. Az eredmény a [CurrencyRepository.observeConverter]-en keresztül látszik. */
class ExchangeRateRepository(
    private val rateDao: ExchangeRateDao,
    private val currencyDao: CurrencyDao,
    private val api: RateApi = RateApi(),
) {
    /** A háttérfeladat az app indulásával egyszerre is kérheti: a második várja meg az elsőt, és ne töltsön le újra. */
    private val staleCheck = Mutex()

    fun observeLastFetchedAt(): Flow<Long?> = rateDao.observeLastFetchedAt()

    fun observeRates(): Flow<List<ExchangeRateEntity>> = rateDao.observeAll()

    /** Lekéri az aktuális árfolyamokat az app pénznemeire. Hiba esetén kivételt dob. */
    suspend fun refresh() {
        val codes = currencyDao.observeAll().first().map { it.code }.toSet() - BASE
        val rates = api.fetchEurRates().filterKeys { it in codes }
        check(rates.isNotEmpty()) { "A válaszban nincs használható árfolyam" }
        rateDao.saveApiRates(BASE, rates, System.currentTimeMillis())
    }

    /**
     * Induláskor hívva: ha nincs árfolyam, vagy a legutóbbi régebbi [maxAgeMs]-nál, csendben frissít.
     * Hálózati hiba nem baj – marad a tárolt érték (offline működés).
     */
    suspend fun refreshIfStale(maxAgeMs: Long = 12 * 60 * 60 * 1000L) {
        staleCheck.withLock {
            val last = rateDao.observeLastFetchedAt().first()
            if (last == null || System.currentTimeMillis() - last > maxAgeMs) {
                runCatching { refresh() }
            }
        }
    }

    private companion object {
        const val BASE = "EUR"
    }
}

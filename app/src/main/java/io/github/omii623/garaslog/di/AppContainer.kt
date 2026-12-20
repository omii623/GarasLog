package io.github.omii623.garaslog.di

import android.content.Context
import io.github.omii623.garaslog.data.DataResetter
import io.github.omii623.garaslog.data.backup.BackupManager
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.seed.DatabaseSeeder
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.BankLoanRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ExchangeRateRepository
import io.github.omii623.garaslog.data.repository.LoanRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.repository.ReportRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.session.SessionDefaults
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Kézi függőség-kezelés: egy helyen jön létre minden singleton.
 * Új repository / service felvétele: itt egy `val`, és a ViewModel factory-ban használható.
 */
class AppContainer(context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: CashDatabase = CashDatabase.build(context)

    val settingsRepository = SettingsRepository(context)

    /** Csak a futó alkalmazásra érvényes alapértékek (pl. a legutóbb választott számla). */
    val sessionDefaults = SessionDefaults()
    val currencyRepository = CurrencyRepository(database.currencyDao(), database.exchangeRateDao())
    val accountRepository = AccountRepository(database)
    val categoryRepository = CategoryRepository(database)
    val exchangeRateRepository = ExchangeRateRepository(database.exchangeRateDao(), database.currencyDao())
    val transactionRepository = TransactionRepository(database.transactionDao())
    val recurringRepository = RecurringRepository(database)
    val reportRepository = ReportRepository(database.transactionDao())
    val loanRepository = LoanRepository(database)
    val bankLoanRepository = BankLoanRepository(database)
    val dataResetter = DataResetter(database, settingsRepository, exchangeRateRepository)
    val backupManager = BackupManager(database, settingsRepository, recurringRepository, context.contentResolver)

    /**
     * Indítási teendők a háttérben: kezdő adatok (csak üres adatbázisba), az esedékes ismétlődő tételek pótlása
     * (a napi háttérfeladat mellett), és az árfolyamok frissítése, ha elavultak (hálózat).
     * Az `Application.onCreate()` hívja; a konstruktor maga nem indít semmit, így a konténer tesztből mellékhatás nélkül
     * is létrehozható.
     */
    fun start(): Job = appScope.launch {
        DatabaseSeeder(database).seedIfEmpty()
        recurringRepository.generateDue()
        exchangeRateRepository.refreshIfStale()
    }
}

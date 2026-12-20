package com.example.cashapp.di

import android.content.Context
import com.example.cashapp.data.DataResetter
import com.example.cashapp.data.backup.BackupManager
import com.example.cashapp.data.local.CashDatabase
import com.example.cashapp.data.local.seed.DatabaseSeeder
import com.example.cashapp.data.repository.AccountRepository
import com.example.cashapp.data.repository.BankLoanRepository
import com.example.cashapp.data.repository.CategoryRepository
import com.example.cashapp.data.repository.CurrencyRepository
import com.example.cashapp.data.repository.ExchangeRateRepository
import com.example.cashapp.data.repository.LoanRepository
import com.example.cashapp.data.repository.RecurringRepository
import com.example.cashapp.data.repository.ReportRepository
import com.example.cashapp.data.repository.TransactionRepository
import com.example.cashapp.data.session.SessionDefaults
import com.example.cashapp.data.settings.SettingsRepository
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

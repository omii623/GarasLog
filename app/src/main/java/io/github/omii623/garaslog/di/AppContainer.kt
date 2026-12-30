package io.github.omii623.garaslog.di

import android.content.Context
import io.github.omii623.garaslog.data.DataResetter
import io.github.omii623.garaslog.data.backup.BackupManager
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.seed.DatabaseSeeder
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.BankLoanRepository
import io.github.omii623.garaslog.data.repository.BudgetRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ExchangeRateRepository
import io.github.omii623.garaslog.data.repository.FavoriteRepository
import io.github.omii623.garaslog.data.repository.LoanRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.repository.ReportRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.security.AndroidBiometricAuthenticator
import io.github.omii623.garaslog.data.security.AndroidBiometricAvailability
import io.github.omii623.garaslog.data.security.AppLockManager
import io.github.omii623.garaslog.data.security.BiometricAvailability
import io.github.omii623.garaslog.data.security.KeystoreBiometricKey
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.session.SessionDefaults
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.notifications.RecurringReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Kézi függőség-kezelés: egy helyen jön létre minden singleton.
 * Új repository / service felvétele: itt egy `val`, és a ViewModel factory-ban használható.
 */
class AppContainer(context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: CashDatabase = CashDatabase.build(context)

    val settingsRepository = SettingsRepository(context)

    /** A biometrikus feloldás Keystore-kulcsa (a konstruktor nem nyúl a Keystore-hoz). */
    private val biometricKey = KeystoreBiometricKey()

    /** Az alkalmazászár adatai (PIN-hash, hibás próbálkozások, zár-beállítások): külön DataStore, mentésen kívül. */
    val securityRepository = SecurityRepository.create(context, biometricKey)

    /**
     * Mikor kell a zárolóképernyő (hidegindítás, visszatérés a háttérből). Zároláskor az összegek elrejtése is visszaáll
     * az alapértékre (K4). Az életciklusra a `CashApplication` köti.
     */
    val appLockManager = AppLockManager(
        lockEnabled = securityRepository.lockEnabled,
        autoLockTimeout = securityRepository.autoLockTimeout,
        scope = appScope,
        onLock = settingsRepository::resetHideAmountsToDefault,
    )

    /** A biometria elérhetősége (`BiometricManager`, csak erős biometria) a Beállításokhoz és a zárolóképernyőhöz. */
    val biometricAvailability: BiometricAvailability = AndroidBiometricAvailability(context)

    /**
     * Biometrikus feloldás (`BiometricPrompt` + `CryptoObject`) és a telefon képernyőzára (elfelejtett PIN). A promptokhoz
     * a `MainActivity` köti rá magát (`attach`/`detach`).
     */
    val biometricAuthenticator = AndroidBiometricAuthenticator(context, biometricKey, appLockManager)

    /** Csak a futó alkalmazásra érvényes alapértékek (pl. a legutóbb választott számla). */
    val sessionDefaults = SessionDefaults()
    val currencyRepository = CurrencyRepository(database.currencyDao(), database.exchangeRateDao())
    val accountRepository = AccountRepository(database)
    val categoryRepository = CategoryRepository(database)
    val exchangeRateRepository = ExchangeRateRepository(database.exchangeRateDao(), database.currencyDao())
    val transactionRepository = TransactionRepository(database.transactionDao())
    val budgetRepository = BudgetRepository(categoryRepository, transactionRepository, currencyRepository)
    val recurringRepository = RecurringRepository(database)
    val recurringReminder = RecurringReminder(database.recurringDao(), settingsRepository)
    val reconcileRepository = ReconcileRepository(database)
    val reportRepository = ReportRepository(database.transactionDao())
    val loanRepository = LoanRepository(database)
    val bankLoanRepository = BankLoanRepository(database)
    val favoriteRepository = FavoriteRepository(database)
    val dataResetter = DataResetter(database, settingsRepository, securityRepository, exchangeRateRepository, appScope)

    /** A JSON-mentésbe csak az kerül, hogy be volt-e kapcsolva a zár (K5); a PIN és a kulcsok soha. */
    val backupManager = BackupManager(
        database = database,
        settingsRepository = settingsRepository,
        recurringRepository = recurringRepository,
        contentResolver = context.contentResolver,
        appLockEnabled = { securityRepository.lockEnabled.first() },
    )

    /**
     * Indítási teendők: a zárkezelő elindítása, majd a háttérben a kezdő adatok (csak üres adatbázisba), az esedékes ismétlődő tételek pótlása
     * (a napi háttérfeladat mellett), és az árfolyamok frissítése, ha elavultak (hálózat).
     * Az `Application.onCreate()` hívja; a konstruktor maga nem indít semmit, így a konténer tesztből mellékhatás nélkül
     * is létrehozható.
     */
    fun start(): Job {
        appLockManager.start()
        return appScope.launch {
            DatabaseSeeder(database).seedIfEmpty()
            settingsRepository.ensureBaseCurrency(database.currencyDao().observeAll().first().map { it.code })
            recurringRepository.generateDue()
            exchangeRateRepository.refreshIfStale()
        }
    }
}

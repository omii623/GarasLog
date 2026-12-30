package io.github.omii623.garaslog

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.ui.lock.AppLockGate
import io.github.omii623.garaslog.ui.lock.LockRoute
import io.github.omii623.garaslog.ui.navigation.AppPage
import io.github.omii623.garaslog.ui.navigation.CashApp
import io.github.omii623.garaslog.ui.navigation.PageRequest
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import io.github.omii623.garaslog.widget.DataWidgets
import io.github.omii623.garaslog.widget.QuickWidgets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * AppCompatActivity, mert az alkalmazásonkénti nyelvváltás (AppCompatDelegate.setApplicationLocales)
 * Android 13 alatt csak így működik. A UI teljesen Compose.
 */
class MainActivity : AppCompatActivity() {

    /**
     * Minden értesítés-koppintásnál nő → a navigáció ilyenkor a jóváhagyás oldalra ugrik. Az Activity újraépítésén
     * (forgatás, nyelvváltás, folyamat-visszaállítás) át megmarad, mert a navigáció „már kezelt” értéke is mentett
     * állapot: így a zárolóképernyőn forgatva sem vész el a még nem kezelt kérés.
     */
    private val openPendingRequests = mutableIntStateOf(0)

    /** A gyors rögzítés „Részletek” gombja: ezt a tételt kell megnyitni. A navigáció törli, ha megnyitotta. */
    private val openTransactionRequest = mutableStateOf<Long?>(null)

    /** Egy widgetről kért oldal. A navigáció törli, ha megnyitotta. */
    private val openPageRequest = mutableStateOf<PageRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openPendingRequests.intValue = savedInstanceState?.getInt(STATE_OPEN_PENDING_REQUESTS) ?: 0
        openTransactionRequest.value = savedInstanceState?.getLong(STATE_OPEN_TRANSACTION, NO_ID)?.takeIf { it != NO_ID }
        openPageRequest.value = pageRequest(savedInstanceState?.getString(STATE_OPEN_PAGE), savedInstanceState?.getLong(STATE_OPEN_ACCOUNT, NO_ID))
        enableEdgeToEdge()
        val container = (application as CashApplication).container
        val settings = container.settingsRepository
        if (savedInstanceState == null) {
            handleIntent(intent)
            // Új indításkor (nem forgatás / nyelvváltás utáni újralétrehozáskor) az összegek elrejtése
            // a Beállításokban megadott alapérték szerint; a szem ikonnal váltott állapot elvész.
            settings.resetHideAmountsToDefault()
            // A futás alatt megjegyzett értékek (pl. a legutóbb választott számla) is elvesznek.
            container.sessionDefaults.reset()
        }
        hideFromRecentsWhileLocked(container.securityRepository.lockEnabled)
        // A biometrikus és a képernyőzáras prompt ezen az Activityn jelenik meg.
        container.biometricAuthenticator.attach(this)
        // Az app nyelvén írt feliratok: nyelvváltáskor az Activity újraépül, így a widgetek is frissülnek.
        lifecycleScope.launch {
            QuickWidgets.refresh(this@MainActivity)
            DataWidgets.refresh(this@MainActivity)
        }
        val lockManager = container.appLockManager
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val lockState by lockManager.state.collectAsStateWithLifecycle()
            val pinSetupRequest by lockManager.pinSetupRequests.collectAsStateWithLifecycle()
            CashAppTheme(themeMode) {
                // A NavController a zár fölött jön létre, így zárolás–feloldás után is ugyanaz (nem iratkozik fel újabb
                // példány az Activity életciklusára), és a back stack megmarad.
                val navController = rememberNavController()
                // A zár a CashApp fölötti réteg: zárolva a CashApp nem kompozícionálódik, de az állapota (back stack)
                // megmarad, és az értesítésből jövő navigáció a feloldás után folytatódik.
                AppLockGate(
                    state = lockState,
                    lockScreen = { LockRoute(onBack = { moveTaskToBack(true) }) },
                ) {
                    CashApp(
                        openPendingRequest = openPendingRequests.intValue,
                        openTransaction = openTransactionRequest.value,
                        findTransaction = container.transactionRepository::get,
                        onTransactionOpened = { openTransactionRequest.value = null },
                        openPage = openPageRequest.value,
                        onPageOpened = { openPageRequest.value = null },
                        openPinSetupRequest = pinSetupRequest,
                        pinSetupToken = lockManager.processToken,
                        navController = navController,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // A gyors rögzítés ablakai közben magukhoz köthették a promptokat. Átlátszóak, ezért onStart ilyenkor nincs.
        (application as CashApplication).container.biometricAuthenticator.attach(this)
    }

    /**
     * Bekapcsolt zárnál a legutóbbi appok nézet ne mutassa a tartalmat (API 33+, TERV 2.6). A képernyőkép és a
     * képernyőfelvétel engedett marad (nincs FLAG_SECURE); API 26–32-n ez elfogadott korlát.
     */
    private fun hideFromRecentsWhileLocked(lockEnabled: Flow<Boolean>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        lifecycleScope.launch {
            lockEnabled.collect { enabled -> setRecentsScreenshotEnabled(!enabled) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_OPEN_PENDING_REQUESTS, openPendingRequests.intValue)
        outState.putLong(STATE_OPEN_TRANSACTION, openTransactionRequest.value ?: NO_ID)
        outState.putString(STATE_OPEN_PAGE, openPageRequest.value?.page?.name)
        outState.putLong(STATE_OPEN_ACCOUNT, openPageRequest.value?.accountId ?: NO_ID)
    }

    override fun onDestroy() {
        (application as CashApplication).container.biometricAuthenticator.detach(this)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(RecurringNotifications.EXTRA_OPEN_PENDING, false) == true) {
            openPendingRequests.intValue++
        }
        // Csak azonosító jön: hogy melyik képernyő való hozzá, azt a tárolt tétel dönti el, nem a hívó.
        val id = intent?.getLongExtra(EXTRA_TRANSACTION_ID, NO_ID) ?: NO_ID
        if (id != NO_ID) openTransactionRequest.value = id
        pageRequest(intent?.getStringExtra(EXTRA_PAGE), intent?.getLongExtra(EXTRA_ACCOUNT_ID, NO_ID))?.let { openPageRequest.value = it }
    }

    companion object {
        private const val STATE_OPEN_PENDING_REQUESTS = "openPendingRequests"
        private const val STATE_OPEN_TRANSACTION = "openTransaction"
        private const val STATE_OPEN_PAGE = "openPage"
        private const val STATE_OPEN_ACCOUNT = "openAccount"
        private const val EXTRA_TRANSACTION_ID = "open_transaction_id"
        private const val EXTRA_PAGE = "open_page"
        private const val EXTRA_ACCOUNT_ID = "open_account_id"
        private const val NO_ID = -1L

        /**
         * A főablak előtérbe hozása. A futó főablakot használja (nem építi újra), így egy félig kitöltött űrlap is megmarad;
         * ami fölötte van (pl. egy widget beállító ablaka), bezárul.
         *
         * Ugyanaz a kérés, mint az app ikonjáé: ha ez indítja az appot, az ikon később ezt hozza vissza, nem nyit fölé másikat.
         */
        fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Egy tétel megnyitása a főablakban. */
        fun openTransactionIntent(context: Context, id: Long): Intent = intent(context).putExtra(EXTRA_TRANSACTION_ID, id)

        /** Egy oldal megnyitása a főablakban. */
        fun openPageIntent(context: Context, page: AppPage): Intent = intent(context).putExtra(EXTRA_PAGE, page.name)

        /** Egy számla oldalának megnyitása a főablakban. */
        fun openAccountIntent(context: Context, id: Long): Intent = openPageIntent(context, AppPage.ACCOUNTS).putExtra(EXTRA_ACCOUNT_ID, id)

        private fun pageRequest(name: String?, accountId: Long?): PageRequest? =
            AppPage.entries.firstOrNull { it.name == name }?.let { PageRequest(it, accountId?.takeIf { id -> id != NO_ID }) }
    }
}

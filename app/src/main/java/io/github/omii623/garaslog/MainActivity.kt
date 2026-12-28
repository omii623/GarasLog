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
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.ui.lock.AppLockGate
import io.github.omii623.garaslog.ui.lock.LockRoute
import io.github.omii623.garaslog.ui.navigation.CashApp
import io.github.omii623.garaslog.ui.navigation.Routes
import io.github.omii623.garaslog.ui.theme.CashAppTheme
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

    /** A gyors rögzítés „Részletek” gombja: ezt a tételt kell megnyitni (útvonal). A navigáció törli, ha megnyitotta. */
    private val openRouteRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openPendingRequests.intValue = savedInstanceState?.getInt(STATE_OPEN_PENDING_REQUESTS) ?: 0
        openRouteRequest.value = savedInstanceState?.getString(STATE_OPEN_ROUTE)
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
        QuickWidgets.refresh(this)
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
                        openRoute = openRouteRequest.value,
                        onRouteOpened = { openRouteRequest.value = null },
                        openPinSetupRequest = pinSetupRequest,
                        pinSetupToken = lockManager.processToken,
                        navController = navController,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // A gyors rögzítés ablaka közben magához köthette a promptokat.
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
        outState.putString(STATE_OPEN_ROUTE, openRouteRequest.value)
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
        val id = intent?.getLongExtra(EXTRA_TRANSACTION_ID, -1L) ?: -1L
        val type = TransactionType.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_TRANSACTION_TYPE) }
        if (id >= 0 && type != null) openRouteRequest.value = Routes.editTransaction(type, id)
    }

    companion object {
        private const val STATE_OPEN_PENDING_REQUESTS = "openPendingRequests"
        private const val STATE_OPEN_ROUTE = "openRoute"
        private const val EXTRA_TRANSACTION_ID = "open_transaction_id"
        private const val EXTRA_TRANSACTION_TYPE = "open_transaction_type"

        /** Egy tétel megnyitása. A futó főablakot használja (nem építi újra), így egy félig kitöltött űrlap is megmarad alatta. */
        fun openTransactionIntent(context: Context, type: TransactionType, id: Long): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_TRANSACTION_ID, id)
            .putExtra(EXTRA_TRANSACTION_TYPE, type.name)
    }
}

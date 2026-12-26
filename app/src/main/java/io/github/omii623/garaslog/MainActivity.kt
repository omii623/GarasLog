package io.github.omii623.garaslog

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.ui.lock.AppLockGate
import io.github.omii623.garaslog.ui.lock.LockRoute
import io.github.omii623.garaslog.ui.navigation.CashApp
import io.github.omii623.garaslog.ui.theme.CashAppTheme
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openPendingRequests.intValue = savedInstanceState?.getInt(STATE_OPEN_PENDING_REQUESTS) ?: 0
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
                        openPinSetupRequest = pinSetupRequest,
                        pinSetupToken = lockManager.processToken,
                        navController = navController,
                    )
                }
            }
        }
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
    }

    private companion object {
        const val STATE_OPEN_PENDING_REQUESTS = "openPendingRequests"
    }
}

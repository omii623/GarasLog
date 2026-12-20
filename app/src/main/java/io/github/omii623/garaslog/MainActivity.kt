package io.github.omii623.garaslog

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.notifications.RecurringNotifications
import io.github.omii623.garaslog.ui.navigation.CashApp
import io.github.omii623.garaslog.ui.theme.CashAppTheme

/**
 * AppCompatActivity, mert az alkalmazásonkénti nyelvváltás (AppCompatDelegate.setApplicationLocales)
 * Android 13 alatt csak így működik. A UI teljesen Compose.
 */
class MainActivity : AppCompatActivity() {

    /** Minden értesítés-koppintásnál nő → a navigáció ilyenkor a jóváhagyás oldalra ugrik. */
    private val openPendingRequests = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            CashAppTheme(themeMode) {
                CashApp(openPendingRequest = openPendingRequests.intValue)
            }
        }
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
}

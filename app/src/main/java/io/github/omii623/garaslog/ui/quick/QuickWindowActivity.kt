package io.github.omii623.garaslog.ui.quick

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.lock.LockRoute
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.flow.combine

/** Átlátszó hátterű kis ablak a kezdőképernyő fölött: a zárat ([quickAccess]) és a témát kezeli, a tartalma a [Window]. */
abstract class QuickWindowActivity : AppCompatActivity() {

    protected val container: AppContainer get() = (application as CashApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Content() }
    }

    override fun onResume() {
        super.onResume()
        // A biometrikus feloldás ablaka azon az Activityn jelenik meg, amelyik éppen elöl van.
        container.biometricAuthenticator.attach(this)
    }

    override fun onDestroy() {
        container.biometricAuthenticator.detach(this)
        super.onDestroy()
    }

    /** Az ablak tartalma, ha a zár engedi ([access]: [QuickAccess.ASK_PIN] vagy [QuickAccess.OPEN]). */
    @Composable
    protected abstract fun Window(access: QuickAccess)

    @Composable
    private fun Content() {
        val themeMode by container.settingsRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
        val security = container.securityRepository
        val accessFlow = remember { combine(container.appLockManager.state, security.lockEnabled, security.quickEntryWithoutPin, ::quickAccess) }
        val access by accessFlow.collectAsStateWithLifecycle(QuickAccess.LOADING)
        val pinReset = pinResetHere()
        val unlocked = access != QuickAccess.LOADING && access != QuickAccess.LOCKED
        // Az elfelejtett PIN visszaállítása kikapcsolta a zárat: az új PIN-t a főablak kéri be, ne maradjon el.
        LaunchedEffect(pinReset, unlocked) {
            if (pinReset && unlocked) {
                startActivity(MainActivity.intent(this@QuickWindowActivity))
                finish()
            }
        }
        CashAppTheme(themeMode) {
            when (if (pinReset && unlocked) QuickAccess.LOADING else access) {
                QuickAccess.LOADING -> Unit
                QuickAccess.LOCKED -> Surface { LockRoute(onBack = ::finish) }
                QuickAccess.ASK_PIN, QuickAccess.OPEN -> Window(access)
            }
        }
    }

    /** Ebben az ablakban történt-e PIN-visszaállítás (a számláló az ablak megnyitása óta nőtt, akár forgatás közben is). */
    @Composable
    private fun pinResetHere(): Boolean {
        val lockManager = container.appLockManager
        val request by lockManager.pinSetupRequests.collectAsStateWithLifecycle()
        // A számláló minden folyamatban 0-ról indul: egy korábbi folyamat mentett értéke nem számít.
        val initial = key(lockManager.processToken) { rememberSaveable { lockManager.pinSetupRequests.value } }
        return request != initial
    }
}

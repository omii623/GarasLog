package io.github.omii623.garaslog.ui.quick

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.lock.LockRoute
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.flow.combine

/**
 * Átlátszó hátterű kis ablak a kezdőképernyő fölött: a zárat ([quickAccess]), a témát és a nyitó-záró animációt
 * ([QuickMotion]) kezeli, a tartalma a [Window].
 */
abstract class QuickWindowActivity : AppCompatActivity() {

    protected val container: AppContainer get() = (application as CashApplication).container

    /** Zárolt appnál ez az ablak „Rögzítés PIN nélkül” mellett is kérje a PIN-t. */
    protected open val alwaysLocked: Boolean = false

    internal lateinit var motion: QuickMotion
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        motion = QuickMotion(animated = ValueAnimator.areAnimatorsEnabled(), settled = savedInstanceState?.getBoolean(STATE_OPENED) == true)
        // A rendszer a még üres ablakot animálná, a sajátunkkal egyszerre. Régebbi Androidon a téma és a finishClosed kapcsolja ki.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        enableEdgeToEdge()
        setContent { Content() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        motion.reopen()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_OPENED, motion.canEnter)
    }

    override fun onResume() {
        super.onResume()
        // A biometrikus feloldás ablaka azon az Activityn jelenik meg, amelyik éppen elöl van.
        container.biometricAuthenticator.attach(this)
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        motion.onWindowReady()
    }

    override fun onStop() {
        // A háttérben az animáció megáll: a bezárt ablak ne várjon a visszatérésig, és forgatás után se nyíljon ki újra.
        if (motion.isClosing) finishClosed()
        super.onStop()
    }

    override fun onDestroy() {
        container.biometricAuthenticator.detach(this)
        super.onDestroy()
    }

    /** Bezárás a záró animációval; többször is hívható. */
    protected fun closeWindow() {
        motion.close()
        // A háttérben (pl. a „Mentve” kártya ideje közben lejárt) nincs képkocka, az animáció nem futna le.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) finishClosed()
    }

    private fun finishClosed() {
        if (isFinishing) return
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION") // az utódja csak API 34-től van
            overridePendingTransition(0, 0)
        }
    }

    /** Az ablak tartalma, ha a zár engedi ([access]: [QuickAccess.ASK_PIN] vagy [QuickAccess.OPEN]). */
    @Composable
    protected abstract fun Window(access: QuickAccess)

    @Composable
    private fun Content() {
        val themeMode by container.settingsRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
        val security = container.securityRepository
        val accessFlow = remember {
            combine(container.appLockManager.state, security.lockEnabled, security.quickEntryWithoutPin) { lock, enabled, withoutPin ->
                if (alwaysLocked) unlockedAccess(lock) else quickAccess(lock, enabled, withoutPin)
            }
        }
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
        LaunchedEffect(Unit) { container.settingsRepository.quickNoMotion.collect { motion.noMotion = it } }
        CashAppTheme(themeMode) {
            QuickMotionHost(motion, onClosed = ::finishClosed) {
                when (if (pinReset && unlocked) QuickAccess.LOADING else access) {
                    // A sötétítés rögtön elindul: ebből látszik, hogy a koppintás megérkezett.
                    QuickAccess.LOADING -> QuickScrim(::closeWindow)
                    QuickAccess.LOCKED -> Box(Modifier.fillMaxSize().quickScrim(motion))
                    QuickAccess.ASK_PIN, QuickAccess.OPEN -> Window(access)
                }
                // A tartalom fölött: feloldáskor így villanás nélkül tűnik át abba. Zároláskor azonnal takar.
                AnimatedVisibility(access == QuickAccess.LOCKED, enter = EnterTransition.None, exit = quickLockExit(motion)) {
                    QuickEntrance { Surface { LockRoute(onBack = ::closeWindow) } }
                }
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

    private companion object {
        const val STATE_OPENED = "quick_opened"
    }
}

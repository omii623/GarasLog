package io.github.omii623.garaslog.ui.quick

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.lock.LockRoute
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * A gyors rögzítés átlátszó hátterű ablaka: widgetről vagy az app ikonjának hosszú nyomásával nyílik, külön feladatban
 * (task), így bezáráskor a felhasználó ott folytatja, ahol volt. Nem exportált.
 */
class QuickEntryActivity : AppCompatActivity() {

    private val viewModel: QuickEntryViewModel by viewModels { AppViewModelProvider.Factory }
    private val container: AppContainer get() = (application as CashApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.start(intent.quickType(), onlyIfNew = true)
        setContent { Content() }
    }

    override fun onStart() {
        super.onStart()
        // A biometrikus feloldás ablaka azon az Activityn jelenik meg, amelyik éppen elöl van.
        container.biometricAuthenticator.attach(this)
    }

    /** Újabb koppintás a widgeten, amíg egy korábbi ablak a háttérben maradt: tiszta lap. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.start(intent.quickType())
    }

    override fun onDestroy() {
        container.biometricAuthenticator.detach(this)
        super.onDestroy()
    }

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
                startActivity(MainActivity.intent(this@QuickEntryActivity))
                finish()
            }
        }
        CashAppTheme(themeMode) {
            when (if (pinReset && unlocked) QuickAccess.LOADING else access) {
                QuickAccess.LOADING -> Unit
                QuickAccess.LOCKED -> Surface { LockRoute(onBack = ::finish) }
                QuickAccess.ASK_PIN -> QuickPinQuestion(
                    onAnswer = { withoutPin -> lifecycleScope.launch { security.setQuickEntryWithoutPin(withoutPin) } },
                    onClose = ::finish,
                )
                QuickAccess.OPEN -> {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    if (!state.isLoading) QuickEntryScreen(state, actions())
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

    private fun actions() = QuickEntryActions(
        onType = viewModel::onType,
        onDigits = viewModel::onDigits,
        onComma = viewModel::onComma,
        onBackspace = viewModel::onBackspace,
        onAccount = viewModel::onAccount,
        onDate = viewModel::onDate,
        onCategory = viewModel::onCategory,
        onSave = viewModel::save,
        onSubcategory = viewModel::onSubcategory,
        onUndo = viewModel::undo,
        onDetails = { saved ->
            startActivity(MainActivity.openTransactionIntent(this, saved.id))
            finish()
        },
        onClose = ::finish,
    )

    companion object {
        /** A parancsikonok (`res/xml/shortcuts.xml`) is ezt a kulcsot és a [TransactionType] nevét használják. */
        const val EXTRA_TYPE = "quick_type"

        fun intent(context: Context, type: TransactionType): Intent = Intent(context, QuickEntryActivity::class.java)
            .setAction(Intent.ACTION_INSERT)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_TYPE, type.name)

        private fun Intent.quickType(): TransactionType =
            if (getStringExtra(EXTRA_TYPE) == TransactionType.INCOME.name) TransactionType.INCOME else TransactionType.EXPENSE
    }
}

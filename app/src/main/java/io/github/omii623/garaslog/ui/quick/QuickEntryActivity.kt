package io.github.omii623.garaslog.ui.quick

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.AppViewModelProvider
import kotlinx.coroutines.launch

/**
 * A gyors rögzítés átlátszó hátterű ablaka: widgetről vagy az app ikonjának hosszú nyomásával nyílik, külön feladatban
 * (task), így bezáráskor a felhasználó ott folytatja, ahol volt. Nem exportált.
 */
class QuickEntryActivity : QuickWindowActivity() {

    private val viewModel: QuickEntryViewModel by viewModels { AppViewModelProvider.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.start(intent.quickType(), intent.widgetId(), onlyIfNew = true)
    }

    /** Újabb koppintás a widgeten, amíg egy korábbi ablak a háttérben maradt: tiszta lap. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.start(intent.quickType(), intent.widgetId())
    }

    @Composable
    override fun Window(access: QuickAccess) {
        if (access == QuickAccess.ASK_PIN) {
            QuickPinQuestion(
                onAnswer = { withoutPin -> lifecycleScope.launch { container.securityRepository.setQuickEntryWithoutPin(withoutPin) } },
                onClose = ::closeWindow,
            )
        } else {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            if (state.isLoading) QuickScrim(::closeWindow) else QuickEntryScreen(state, actions())
        }
    }

    private fun actions() = QuickEntryActions(
        onDigits = viewModel::onDigits,
        onComma = viewModel::onComma,
        onBackspace = viewModel::onBackspace,
        onAccount = viewModel::onAccount,
        onDate = viewModel::onDate,
        onCategory = viewModel::onCategory,
        onClearCategory = viewModel::onClearCategory,
        onSave = viewModel::save,
        onSubcategory = viewModel::onSubcategory,
        onUndo = viewModel::undo,
        onDetails = { saved ->
            startActivity(MainActivity.openTransactionIntent(this, saved.id))
            finish()
        },
        onClose = ::closeWindow,
    )

    companion object {
        /** A parancsikonok (`res/xml/shortcuts.xml`) is ezt a kulcsot és a [TransactionType] nevét használják. */
        const val EXTRA_TYPE = "quick_type"

        /** @param widgetId a widget azonosítója, ha arról nyílik */
        fun intent(context: Context, type: TransactionType, widgetId: Int? = null): Intent = Intent(context, QuickEntryActivity::class.java)
            .setAction(Intent.ACTION_INSERT)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_TYPE, type.name)
            .apply { if (widgetId != null) putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId) }

        private fun Intent.quickType(): TransactionType =
            if (getStringExtra(EXTRA_TYPE) == TransactionType.INCOME.name) TransactionType.INCOME else TransactionType.EXPENSE

        private fun Intent.widgetId(): Int? =
            getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID).takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
    }
}

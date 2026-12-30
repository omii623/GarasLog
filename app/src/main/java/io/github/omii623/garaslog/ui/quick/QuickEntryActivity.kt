package io.github.omii623.garaslog.ui.quick

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.os.BundleCompat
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
        // Leállított app után a rendszer az ablak első kérését adja vissza, nem a legutóbbit (onNewIntent).
        savedInstanceState?.let { BundleCompat.getParcelable(it, STATE_INTENT, Intent::class.java) }?.let { setIntent(it) }
        super.onCreate(savedInstanceState)
        start(onlyIfNew = true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable(STATE_INTENT, intent)
    }

    /** Újabb koppintás a widgeten, amíg egy korábbi ablak a háttérben maradt: tiszta lap. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        start(onlyIfNew = false)
    }

    private fun start(onlyIfNew: Boolean) =
        viewModel.start(intent.quickType(), intent.widgetId(), intent.id(EXTRA_CATEGORY), intent.id(EXTRA_FAVORITE), onlyIfNew)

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

        private const val EXTRA_CATEGORY = "quick_category"
        private const val EXTRA_FAVORITE = "quick_favorite"
        private const val STATE_INTENT = "quick_intent"
        private const val NO_ID = -1L

        /**
         * @param widgetId a widget azonosítója, ha a gombjához választott számlával kell nyílnia
         * @param categoryId előre kiválasztott kategória
         * @param favoriteId kedvenc, amely az űrlapot kitölti; a tartalmát az ablak olvassa be, a kérésben összeg nem lehet
         */
        fun intent(context: Context, type: TransactionType, widgetId: Int? = null, categoryId: Long? = null, favoriteId: Long? = null): Intent =
            Intent(context, QuickEntryActivity::class.java)
                .setAction(Intent.ACTION_INSERT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_TYPE, type.name)
                .apply {
                    if (widgetId != null) putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    // Az extrák nem különböztetik meg a widgetek kéréseit, a cím igen: e nélkül minden sor ugyanazt nyitná.
                    if (categoryId != null) {
                        putExtra(EXTRA_CATEGORY, categoryId)
                        data = Uri.fromParts("garaslog", "category/$categoryId", null)
                    }
                    if (favoriteId != null) {
                        putExtra(EXTRA_FAVORITE, favoriteId)
                        data = Uri.fromParts("garaslog", "favorite/$favoriteId", null)
                    }
                }

        private fun Intent.id(extra: String): Long? = getLongExtra(extra, NO_ID).takeIf { it != NO_ID }

        private fun Intent.quickType(): TransactionType =
            if (getStringExtra(EXTRA_TYPE) == TransactionType.INCOME.name) TransactionType.INCOME else TransactionType.EXPENSE

        private fun Intent.widgetId(): Int? =
            getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID).takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
    }
}

package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.SubcategoryChips
import kotlinx.coroutines.delay

/** Ennyi ideig marad kint a kártya az utolsó koppintás után. */
internal const val SAVED_CARD_MILLIS = 8_000L

/** „Mentve” kártya: alkategória, visszavonás, részletek. Magától bezárul; hibánál és futó műveletnél marad. */
@Composable
internal fun QuickSavedCard(saved: SavedQuickEntry, isBusy: Boolean, failed: Boolean, actions: QuickEntryActions) {
    // A telefon kisegítő beállítása („műveletre szánt idő”) meghosszabbíthatja.
    val timeout = LocalAccessibilityManager.current
        ?.calculateRecommendedTimeoutMillis(SAVED_CARD_MILLIS, containsIcons = true, containsText = true, containsControls = true) ?: SAVED_CARD_MILLIS
    val close by rememberUpdatedState(actions.onClose)
    LaunchedEffect(saved, isBusy, failed) {
        if (!isBusy && !failed) {
            delay(timeout)
            close()
        }
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 480.dp).fillMaxWidth()
            .testTag(TestTags.QUICK_SAVED),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SavedHeader(saved)
            if (saved.subcategories.isNotEmpty()) {
                val accent = if (saved.type == TransactionType.INCOME) CashTheme.colors.income else CashTheme.colors.expense
                SubcategoryChips(saved.subcategories, saved.selectedSubcategoryId, accent, actions.onSubcategory)
            }
            if (failed) Text(stringResource(R.string.quick_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = actions.onUndo, enabled = !isBusy, modifier = Modifier.testTag(TestTags.QUICK_UNDO)) {
                    Text(stringResource(R.string.chk_undo))
                }
                TextButton(onClick = { actions.onDetails(saved) }, enabled = !isBusy, modifier = Modifier.testTag(TestTags.QUICK_DETAILS)) {
                    Text(stringResource(R.string.quick_details))
                }
            }
        }
    }
}

@Composable
private fun SavedHeader(saved: SavedQuickEntry) {
    val date = saved.date?.let { formatDate(it, R.string.fmt_short_date) } ?: stringResource(R.string.quick_today)
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.CheckCircle, null, Modifier.size(32.dp), tint = CashTheme.colors.income)
        Column {
            Text(stringResource(R.string.quick_saved, saved.amountText), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "${saved.categoryName} · ${saved.accountName} · $date",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

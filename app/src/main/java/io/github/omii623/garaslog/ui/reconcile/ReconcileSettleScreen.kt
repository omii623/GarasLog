package io.github.omii623.garaslog.ui.reconcile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.BalanceBadge
import io.github.omii623.garaslog.ui.components.CategoryBadge
import io.github.omii623.garaslog.ui.components.ConfirmDialog
import io.github.omii623.garaslog.ui.components.ExchangeBadge
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.theme.CashTheme

/** 2. lépés: az eltérés megmagyarázása. Ugyanez nyílik meg egy korábbi korrekcióra koppintva. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconcileSettleScreen(state: ReconcileUiState, actions: SettleActions) {
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Column {
                        val title = when (state.direction) {
                            DiffDirection.LESS -> R.string.chk_settle_less
                            DiffDirection.MORE -> R.string.chk_settle_more
                            else -> R.string.chk_settle
                        }
                        Text(stringResource(title), fontWeight = FontWeight.Bold)
                        Text(
                            "${state.accountName} · ${formatDate(state.date, R.string.fmt_date)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = { BackButton(actions.onBack) },
                actions = {
                    if (state.canReveal) RevealButton(state.amountsHidden, actions.onToggleReveal)
                    if (state.isResolving) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    }
                },
            )
        },
        bottomBar = {
            PrimaryButton(
                stringResource(R.string.chk_save), actions.onSave, Modifier.padding(16.dp).testTag(TestTags.REC_SAVE),
                // Utólagos rendezésnél tétel nélkül nincs mit menteni.
                enabled = !state.isLoading && !state.isSaving && !(state.isResolving && state.items.isEmpty()),
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProgressCard(state)
            if (state.items.isNotEmpty()) ItemList(state.items, actions.onRemove)
            SecondaryButton(stringResource(R.string.chk_add_item), Icons.Filled.Add, actions.onAdd, Modifier.testTag(TestTags.REC_ADD_ITEM))
            // Korábbi korrekciónál tétel nélkül még nincs maradék: maga a korrekció látszik.
            val hasRest = state.remainingDirection != DiffDirection.MATCH && !(state.isResolving && state.items.isEmpty())
            if (hasRest) RestCard(state.remainingText)
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.tx_delete_title),
            text = stringResource(R.string.tx_delete_text),
            onConfirm = { confirmDelete = false; actions.onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun ProgressCard(state: ReconcileUiState) = ReconcileCard {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabelValue(stringResource(R.string.chk_difference), state.differenceText)
        state.progress?.let {
            LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().height(8.dp), color = MaterialTheme.colorScheme.secondary)
        }
        val done = state.remainingDirection == DiffDirection.MATCH
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (done) R.string.chk_all_explained else R.string.chk_remaining),
                Modifier.weight(1f),
                fontWeight = FontWeight.Bold,
                color = if (done) CashTheme.colors.income else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                state.remainingText,
                Modifier.testTag(TestTags.REC_REMAINING),
                color = if (done) CashTheme.colors.income else CashTheme.colors.warning,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun ItemList(items: List<SettleItemUi>, onRemove: (Int) -> Unit) = ReconcileCard {
    Column {
        items.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val c = CashTheme.colors
                if (item.kind.isTransfer) ExchangeBadge(c.exchange) else CategoryBadge(item.icon, item.color?.let { Color(it) } ?: c.expense, item.title)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val title = if (item.kind.isTransfer) "${stringResource(R.string.chk_transfer)} · ${item.title}" else item.title
                    Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(formatDate(item.date, R.string.fmt_short_date), item.note).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                val amountColor = when {
                    item.kind.isTransfer -> c.exchange
                    item.kind.isIncoming -> c.income
                    else -> c.expense
                }
                Text(item.amountText, color = amountColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { onRemove(i) }) { Icon(Icons.Filled.Close, stringResource(R.string.chk_remove_item)) }
            }
        }
    }
}

@Composable
private fun RestCard(remaining: String) = ReconcileCard {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BalanceBadge()
        Spacer(Modifier.width(12.dp))
        Column {
            Text(stringResource(R.string.chk_rest_title, remaining), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.chk_rest_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

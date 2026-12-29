package io.github.omii623.garaslog.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.BalanceIcon
import io.github.omii623.garaslog.ui.components.CategoryBadge
import io.github.omii623.garaslog.ui.components.TransactionRow
import io.github.omii623.garaslog.ui.components.TransactionRowUi
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.reconcile.HintText
import io.github.omii623.garaslog.ui.reconcile.SecondaryButton
import io.github.omii623.garaslog.ui.theme.CashTheme
import kotlinx.coroutines.flow.first
import java.time.LocalDate

@Composable
fun AccountDetailRoute(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onReconcile: () -> Unit,
    onTransaction: (TransactionRowUi) -> Unit,
    viewModel: AccountDetailViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Ha a számlát közben törölték (szerkesztőből), ez az oldal is bezárul.
    LaunchedEffect(state.notFound) { if (state.notFound) onBack() }
    AccountDetailScreen(state, onBack, onEdit, onReconcile, onTransaction, viewModel::loadMore)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    state: AccountDetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onReconcile: () -> Unit = {},
    onTransaction: (TransactionRowUi) -> Unit = {},
    onLoadMore: () -> Unit = {},
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(state.account?.name ?: "", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    IconButton(onClick = onEdit, enabled = state.account != null) {
                        Icon(Icons.Filled.Edit, stringResource(R.string.cat_edit))
                    }
                },
            )
        },
    ) { padding ->
        val account = state.account
        if (state.isLoading || account == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val listState = rememberLazyListState()
        LoadMoreEffect(listState, state.transactions.size, onLoadMore)
        // Nincs közös térköz (spacedBy): a tételek sorai külön listaelemek, és hézag nélkül egy kártyának kell látszaniuk.
        LazyColumn(modifier = Modifier.padding(padding), state = listState, contentPadding = PaddingValues(16.dp)) {
            item { BalanceHeader(state, account) }
            if (!state.isArchived) item { ReconcileEntry(state.lastCheck, onReconcile, Modifier.padding(top = SPACING)) }
            item {
                Text(
                    stringResource(R.string.acc_transactions),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = SPACING),
                )
            }
            if (state.transactions.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.acc_no_transactions),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            } else {
                itemsIndexed(state.transactions, key = { _, row -> row.id }, contentType = { _, _ -> "tx" }) { i, row ->
                    CardRow(isFirst = i == 0, isLast = i == state.transactions.lastIndex) {
                        TransactionRow(row, onClick = { onTransaction(row) })
                    }
                }
            }
        }
    }
}

private val SPACING = 12.dp

/** Ennyi sorral a betöltött rész vége előtt már kéri a következőket, hogy görgetés közben ne kelljen várni. */
private const val PREFETCH_ROWS = 30

/** Szól, ha a látható rész a [loaded] betöltött tétel végéhez közeledik. */
@Composable
private fun LoadMoreEffect(listState: LazyListState, loaded: Int, onLoadMore: () -> Unit) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, loaded) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.first { it >= loaded - PREFETCH_ROWS }
        currentOnLoadMore()
    }
}

/** Egy lekerekített kártya egyik sora külön listaelemként: csak az első és az utolsó sor sarka kerek, köztük elválasztó. */
@Composable
private fun CardRow(isFirst: Boolean, isLast: Boolean, content: @Composable () -> Unit) {
    val top = if (isFirst) 12.dp else 0.dp
    val bottom = if (isLast) 12.dp else 0.dp
    Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            if (!isFirst) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            content()
        }
    }
}

@Composable
private fun ReconcileEntry(lastCheck: LocalDate?, onReconcile: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SecondaryButton(stringResource(R.string.chk_action), BalanceIcon.vector, onReconcile, Modifier.testTag(TestTags.REC_OPEN))
        if (lastCheck != null) {
            val text = if (lastCheck == LocalDate.now()) stringResource(R.string.chk_today)
            else stringResource(R.string.chk_last, formatDate(lastCheck, R.string.fmt_short_date))
            HintText(text)
        }
    }
}

@Composable
private fun BalanceHeader(state: AccountDetailUiState, account: AccountItemUi) {
    val c = CashTheme.colors
    Surface(color = c.hero, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(account.icon, Color(account.color), account.name, size = 48.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${stringResource(R.string.acc_balance)} (${account.currencyCode})", color = c.onHeroMuted, style = MaterialTheme.typography.bodySmall)
                    if (state.isArchived) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.acc_archived_badge),
                            color = c.warningOnHero,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    account.balance,
                    color = if (account.isNegative) c.expense else c.onHero,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.acc_initial_balance_info, state.initialBalance), color = c.onHeroMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

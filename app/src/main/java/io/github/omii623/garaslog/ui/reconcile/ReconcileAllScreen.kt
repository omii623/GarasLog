package io.github.omii623.garaslog.ui.reconcile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.BalanceBadge
import io.github.omii623.garaslog.ui.components.BalanceIcon
import io.github.omii623.garaslog.ui.components.CategoryBadge
import io.github.omii623.garaslog.ui.components.CategorySymbol
import io.github.omii623.garaslog.ui.components.DateField
import io.github.omii623.garaslog.ui.components.SaveErrorDialog
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.CategoryGrid
import io.github.omii623.garaslog.ui.transaction.CategoryOption

@Composable
fun ReconcileAllRoute(
    onBack: () -> Unit,
    onSaved: (List<Long>) -> Unit,
    viewModel: ReconcileAllViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    LaunchedEffect(saved) { saved?.let(onSaved) }
    if (state.saveFailed) SaveErrorDialog(viewModel::dismissMessage)
    if (state.balanceChanged) BalanceChangedDialog(viewModel::dismissMessage)

    val back = { if (!viewModel.onBack()) onBack() }
    BackHandler(enabled = state.step == ReconcileStep.SETTLE, onBack = back)
    ReconcileAllScreen(
        state,
        ReconcileAllActions(
            onBack = back,
            onToggleReveal = viewModel::onToggleReveal,
            onDate = viewModel::onDateSelect,
            onAmount = viewModel::onAmountChange,
            onSign = viewModel::onToggleSign,
            onContinue = viewModel::onContinue,
            onCommon = viewModel::onCommon,
            onOpenPicker = viewModel::onOpenPicker,
            onSave = viewModel::save,
        ),
    )
    state.picker?.let { CategoryPickerSheet(it, viewModel::onPick, viewModel::onClosePicker) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconcileAllScreen(state: ReconcileAllUiState, actions: ReconcileAllActions) {
    val entering = state.step == ReconcileStep.ENTER
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(if (entering) R.string.chk_all_title else R.string.chk_all_settle), fontWeight = FontWeight.Bold) },
                navigationIcon = { BackButton(actions.onBack) },
                actions = { if (state.canReveal) RevealButton(state.amountsHidden, actions.onToggleReveal) },
            )
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars)).padding(16.dp)) {
                if (entering) EnterBar(state, actions.onContinue)
                else PrimaryButton(stringResource(R.string.chk_all_save), actions.onSave, Modifier.testTag(TestTags.REC_SAVE), enabled = !state.isSaving)
            }
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (entering) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateField(state.date, actions.onDate, Modifier.fillMaxWidth(), maxDate = state.today)
                        HintText(stringResource(R.string.chk_all_hint))
                        if (state.amountsHidden) HintText(stringResource(R.string.chk_hidden))
                    }
                }
                items(state.rows, key = { it.accountId }) { EnterRow(it, actions) }
            } else {
                if (state.hasShortfall) item { CommonTarget(state, actions) }
                items(state.filled, key = { it.accountId }) { SettleRow(it) { actions.onOpenPicker(it.accountId) } }
                item { HintText(stringResource(R.string.chk_all_counts), Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

@Composable
private fun EnterBar(state: ReconcileAllUiState, onContinue: () -> Unit) {
    val filled = state.filled.size
    val differs = state.differing
    if (filled > 0) {
        HintText(
            pluralStringResource(R.plurals.chk_all_filled, filled, filled) + " · " + pluralStringResource(R.plurals.chk_all_differs, differs, differs),
            Modifier.padding(bottom = 8.dp),
        )
    }
    PrimaryButton(
        stringResource(if (state.canContinue && differs == 0) R.string.chk_match_save else R.string.chk_next),
        onContinue,
        Modifier.testTag(TestTags.REC_ALL_NEXT),
        enabled = state.canContinue && !state.isSaving,
    )
}

@Composable
private fun EnterRow(row: ReconcileAllRowUi, actions: ReconcileAllActions) = ReconcileCard {
    Column(Modifier.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountLabel(row, stringResource(R.string.chk_all_recorded, row.expectedText), Modifier.weight(1f))
            SignButton({ actions.onSign(row.accountId) }, Modifier.size(40.dp))
            OutlinedTextField(
                value = row.amountText,
                onValueChange = { actions.onAmount(row.accountId, it) },
                placeholder = {
                    Text(
                        stringResource(R.string.chk_all_unchanged),
                        Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                suffix = { Text(row.currencySymbol, Modifier.padding(start = 4.dp)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End, fontWeight = FontWeight.Bold),
                singleLine = true,
                isError = row.amountError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.width(148.dp).testTag(TestTags.recAllAmount(row.accountId)),
            )
        }
        if (row.amountError) {
            Text(
                stringResource(R.string.chk_amount_error),
                Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.End,
            )
        }
        row.direction?.let { direction ->
            Row(Modifier.fillMaxWidth().padding(start = 48.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (direction == DiffDirection.MATCH) MatchLabel()
                else {
                    val color = directionColor(direction)
                    Text(stringResource(R.string.chk_difference), Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyMedium)
                    Text(row.differenceText, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        row.laterCheck?.let {
            HintText(stringResource(R.string.chk_later_check, formatDate(it, R.string.fmt_short_date)), Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun AccountLabel(row: ReconcileAllRowUi, subtitle: String, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(row.icon, Color(row.color), row.name, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(row.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MatchLabel() = Row(verticalAlignment = Alignment.CenterVertically) {
    val color = CashTheme.colors.income
    Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = color)
    Spacer(Modifier.width(4.dp))
    Text(stringResource(R.string.chk_match_short), color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
}

/** „Mindet ugyanoda?” – a hiányok közös kategóriája vagy korrekció. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommonTarget(state: ReconcileAllUiState, actions: ReconcileAllActions) {
    Column {
        Text(stringResource(R.string.chk_all_same), fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.common?.let {
                FilterChip(
                    selected = true,
                    onClick = { actions.onOpenPicker(null) },
                    label = { Text(it.name) },
                    leadingIcon = { CategorySymbol(it.icon, Color(it.color), it.name) },
                )
            }
            FilterChip(
                selected = state.common == null,
                onClick = { actions.onCommon(null) },
                label = { Text(stringResource(R.string.tx_adjustment)) },
                leadingIcon = { Icon(BalanceIcon.vector, null, Modifier.size(18.dp)) },
            )
            FilterChip(
                selected = false,
                onClick = { actions.onOpenPicker(null) },
                label = { Text(stringResource(R.string.chk_all_other)) },
                modifier = Modifier.testTag(TestTags.REC_ALL_CATEGORY),
            )
        }
        // Rejtett összegeknél a szöveg elárulná, hogy van többlet.
        if (state.hasSurplus && !state.amountsHidden) {
            Text(stringResource(R.string.chk_all_income_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettleRow(row: ReconcileAllRowUi, onChange: () -> Unit) = ReconcileCard {
    Column {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val direction = row.direction ?: return@Row
            AccountLabel(row, "${row.expectedText} → ${row.actualText}", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            if (direction == DiffDirection.MATCH) MatchLabel()
            else Text(row.differenceText, color = directionColor(direction), fontWeight = FontWeight.Bold)
        }
        if (row.direction == DiffDirection.MATCH) return@Column
        HorizontalDivider(Modifier.padding(horizontal = 12.dp))
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TargetLabel(row.target, Modifier.weight(1f))
            TextButton(onClick = onChange) { Text(stringResource(R.string.chk_all_change)) }
        }
    }
}

@Composable
private fun TargetLabel(target: CategoryOption?, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    if (target == null) BalanceBadge() else CategoryBadge(target.icon, Color(target.color), target.name)
    Spacer(Modifier.width(12.dp))
    Text(target?.name ?: stringResource(R.string.tx_adjustment), style = MaterialTheme.typography.bodyMedium)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPickerSheet(state: CategoryPickerUi, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    val accent = if (state.isIncome) CashTheme.colors.income else CashTheme.colors.expense
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SecondaryButton(stringResource(R.string.tx_adjustment), BalanceIcon.vector, { onPick(null) })
            CategoryGrid(state.categories, state.selectedId, accent) { onPick(it) }
        }
    }
}

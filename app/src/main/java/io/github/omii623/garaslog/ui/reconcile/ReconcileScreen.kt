package io.github.omii623.garaslog.ui.reconcile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import io.github.omii623.garaslog.ui.components.CategoryBadge
import io.github.omii623.garaslog.ui.components.DateField
import io.github.omii623.garaslog.ui.components.SaveErrorDialog
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.ErrorText
import java.time.LocalDate

/**
 * Egy számla egyeztetése: beírás, majd (ha kell) rendezés. A két lépés egy képernyő, közös ViewModellel.
 *
 * @param onSaved a rögzített egyeztetések azonosítóival (utólagos rendezésnél üres listával)
 */
@Composable
fun ReconcileRoute(
    onBack: () -> Unit,
    onSaved: (List<Long>) -> Unit,
    onPending: () -> Unit,
    viewModel: ReconcileViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    LaunchedEffect(saved) { saved?.let(onSaved) }
    LaunchedEffect(state.isGone) { if (state.isGone) onBack() }
    if (state.saveFailed) SaveErrorDialog(viewModel::dismissMessage)
    if (state.balanceChanged) BalanceChangedDialog(viewModel::dismissMessage)

    val back = { if (!viewModel.onBack()) onBack() }
    if (state.step == ReconcileStep.SETTLE) {
        // Új egyeztetésnél a rendszer Vissza gombja is a beíráshoz visz, nem dobja el a felvett tételeket.
        BackHandler(enabled = !state.isResolving, onBack = back)
        ReconcileSettleScreen(
            state,
            SettleActions(
                onBack = back,
                onToggleReveal = viewModel::onToggleReveal,
                onAdd = viewModel::onOpenSheet,
                onRemove = viewModel::onRemoveItem,
                onSave = viewModel::save,
                onDelete = viewModel::deleteAdjustment,
            ),
        )
        state.sheet?.let {
            ReconcileItemSheet(
                it,
                ItemSheetActions(
                    onDismiss = viewModel::onCloseSheet,
                    onKind = viewModel::onItemKind,
                    onTransfer = viewModel::onItemTransfer,
                    onAmount = viewModel::onItemAmount,
                    onCategory = viewModel::onItemCategory,
                    onSubcategory = viewModel::onItemSubcategory,
                    onOtherAccount = viewModel::onItemOtherAccount,
                    onDate = viewModel::onItemDate,
                    onNote = viewModel::onItemNote,
                    onAdd = viewModel::onAddItem,
                ),
            )
        }
    } else {
        ReconcileScreen(
            state,
            ReconcileActions(
                onBack = back,
                onAmount = viewModel::onAmountChange,
                onSign = viewModel::onToggleSign,
                onDate = viewModel::onDateSelect,
                onToggleReveal = viewModel::onToggleReveal,
                onPending = onPending,
                onExplain = viewModel::onExplain,
                onSave = viewModel::save,
            ),
        )
    }
}

/** 1. lépés: a tényleges összeg beírása, élő eltéréssel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconcileScreen(state: ReconcileUiState, actions: ReconcileActions) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.chk_title), fontWeight = FontWeight.Bold) },
                navigationIcon = { BackButton(actions.onBack) },
                actions = { if (state.canReveal) RevealButton(state.amountsHidden, actions.onToggleReveal) },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (state.isGone) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccountAndDate(state, actions.onDate)
            ActualAmount(state, actions)
            DifferenceCard(state)
            if (state.amountsHidden) HintText(stringResource(R.string.chk_hidden))
            Notices(state, actions.onPending)
            EnterButtons(state, actions)
        }
    }
}

@Composable
private fun AccountAndDate(state: ReconcileUiState, onDate: (LocalDate) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(state.accountIcon, Color(state.accountColor), state.accountName, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(state.accountName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state.currencyCode, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        DateField(state.date, onDate, maxDate = state.today)
    }
}

@Composable
private fun ActualAmount(state: ReconcileUiState, actions: ReconcileActions) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.chk_question), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SignButton(actions.onSign, Modifier.testTag(TestTags.REC_SIGN))
            TextField(
                value = state.amountText,
                onValueChange = actions.onAmount,
                textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                suffix = { Text(state.currencySymbol, style = MaterialTheme.typography.headlineSmall) },
                singleLine = true,
                isError = state.amountError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    errorContainerColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus).testTag(TestTags.REC_AMOUNT),
            )
            // Az összeg a képernyő közepén maradjon a bal oldali gomb ellenére.
            Spacer(Modifier.width(48.dp))
        }
        if (state.amountError) ErrorText(stringResource(R.string.chk_amount_error))
    }
}

@Composable
private fun DifferenceCard(state: ReconcileUiState) = ReconcileCard {
    Column {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            LabelValue(stringResource(R.string.chk_recorded), state.expectedText)
            // A visszaírt, megformázott összegen kiderül az elírás (pl. EUR-nál a „12.500” 12,50 €).
            LabelValue(stringResource(R.string.chk_actual), state.actualText ?: "–")
        }
        val direction = state.direction ?: return@Column
        val color = directionColor(direction)
        Row(
            Modifier.fillMaxWidth().background(color.copy(alpha = 0.12f)).padding(horizontal = 16.dp, vertical = 12.dp).testTag(TestTags.REC_DIFFERENCE),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (direction == DiffDirection.MATCH) {
                Icon(Icons.Filled.Check, null, tint = color)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.chk_match), color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            } else {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.chk_difference), color = color, fontWeight = FontWeight.Bold)
                    val hint = when (direction) {
                        DiffDirection.LESS -> R.string.chk_less
                        DiffDirection.MORE -> R.string.chk_more
                        else -> R.string.chk_differs
                    }
                    Text(stringResource(hint), color = color, style = MaterialTheme.typography.bodySmall)
                }
                Text(state.differenceText, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/** Ami az eltérés oka lehet, vagy amire figyelni kell. */
@Composable
private fun Notices(state: ReconcileUiState, onPending: () -> Unit) {
    val c = CashTheme.colors
    if (state.pendingNames.isNotEmpty()) {
        val count = state.pendingNames.size
        Surface(
            onClick = onPending,
            color = c.warningContainer,
            contentColor = c.warning,
            border = BorderStroke(1.dp, c.warning),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(pluralStringResource(R.plurals.chk_pending, count, count), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.chk_pending_hint, state.pendingNames.joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
    }
    if (state.futureCount > 0) InfoRow(pluralStringResource(R.plurals.chk_future, state.futureCount, state.futureCount))
    state.laterCheck?.let { InfoRow(stringResource(R.string.chk_later_check, formatDate(it, R.string.fmt_short_date))) }
}

@Composable
private fun InfoRow(text: String) = ReconcileCard {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Event, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EnterButtons(state: ReconcileUiState, actions: ReconcileActions) {
    val direction = state.direction
    when {
        // Már vannak felvett tételek: csak a rendezésen át lehet rögzíteni, hogy ne vesszenek el.
        state.items.isNotEmpty() ->
            PrimaryButton(stringResource(R.string.chk_next), actions.onExplain, Modifier.testTag(TestTags.REC_EXPLAIN), enabled = direction != null)
        direction == DiffDirection.MATCH -> {
            HintText(stringResource(R.string.chk_match_hint))
            PrimaryButton(stringResource(R.string.chk_match_save), actions.onSave, Modifier.testTag(TestTags.REC_SAVE), enabled = !state.isSaving)
        }
        else -> {
            val (explain, hint) = when (direction) {
                DiffDirection.LESS -> R.string.chk_explain_less to R.string.chk_adjustment_hint_less
                DiffDirection.MORE -> R.string.chk_explain_more to R.string.chk_adjustment_hint_more
                else -> R.string.chk_explain to R.string.chk_adjustment_hint
            }
            if (direction != null) {
                SecondaryButton(
                    stringResource(explain), Icons.AutoMirrored.Filled.CallSplit, actions.onExplain, Modifier.testTag(TestTags.REC_EXPLAIN),
                )
            }
            PrimaryButton(
                stringResource(R.string.chk_save_adjustment), actions.onSave, Modifier.testTag(TestTags.REC_SAVE),
                enabled = direction != null && !state.isSaving,
            )
            HintText(stringResource(hint))
        }
    }
}

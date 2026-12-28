package io.github.omii623.garaslog.ui.reconcile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.DateField
import io.github.omii623.garaslog.ui.components.DropdownSelector
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.CategoryGrid
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.ErrorText
import io.github.omii623.garaslog.ui.transaction.SectionLabel
import io.github.omii623.garaslog.ui.transaction.SubcategoryChips

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconcileItemSheet(state: ItemSheetUi, actions: ItemSheetActions) {
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // A lap külön ablak: a gyökér beállítása (Maestro azonosítók) ide nem ér el.
        modifier = Modifier.semantics { testTagsAsResourceId = true },
    ) { ItemSheetContent(state, actions) }
}

/** A lap tartalma (külön, hogy képernyőkép-teszttel is ellenőrizhető legyen). */
@Composable
fun ItemSheetContent(state: ItemSheetUi, actions: ItemSheetActions) {
    val c = CashTheme.colors
    val accent = when {
        state.kind.isTransfer -> c.exchange
        state.kind.isIncoming -> c.income
        else -> c.expense
    }
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.chk_add_item), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            KindSelector(state, accent, actions)
            ItemAmount(state, actions.onAmount)
            if (state.kind.isTransfer) TransferFields(state, actions) else CategoryFields(state, accent, actions)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DateField(state.date, actions.onDate, Modifier.weight(1f), maxDate = state.maxDate)
                OutlinedTextField(
                    value = state.note,
                    onValueChange = actions.onNote,
                    label = { Text(stringResource(R.string.form_note)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        PrimaryButton(stringResource(R.string.chk_add), actions.onAdd, Modifier.padding(16.dp).testTag(TestTags.REC_ITEM_SAVE))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindSelector(state: ItemSheetUi, accent: Color, actions: ItemSheetActions) {
    val options = buildList {
        add(Triple(R.string.action_expense, state.kind == SettleKind.EXPENSE) { actions.onKind(SettleKind.EXPENSE) })
        add(Triple(R.string.action_income, state.kind == SettleKind.INCOME) { actions.onKind(SettleKind.INCOME) })
        if (state.otherAccounts.isNotEmpty()) add(Triple(R.string.chk_transfer, state.kind.isTransfer, actions.onTransfer))
    }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (label, selected, onClick) ->
            SegmentedButton(
                selected = selected,
                onClick = onClick,
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = accent, activeContentColor = CashTheme.colors.onAccent),
                icon = {},
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

@Composable
private fun ItemAmount(state: ItemSheetUi, onAmount: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextField(
            value = state.amountText,
            onValueChange = onAmount,
            textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            suffix = { Text(state.currencySymbol, style = MaterialTheme.typography.titleLarge) },
            singleLine = true,
            isError = state.amountError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().testTag(TestTags.REC_ITEM_AMOUNT),
        )
        if (state.amountError) ErrorText(stringResource(R.string.form_amount_error))
        HintText("${stringResource(R.string.chk_remaining)}: ${state.remainingText}", Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun CategoryFields(state: ItemSheetUi, accent: Color, actions: ItemSheetActions) {
    SectionLabel(stringResource(R.string.form_category))
    if (state.categoryError) ErrorText(stringResource(R.string.form_category_error))
    ShortCategoryGrid(state.categories, state.categoryId, accent, actions.onCategory)
    if (state.subcategories.isNotEmpty()) {
        SectionLabel(stringResource(R.string.form_subcategory))
        SubcategoryChips(state.subcategories, state.subcategoryId, accent, actions.onSubcategory)
    }
}

/** Kategóriarács, elsőre csak két sorral, hogy a dátum és a megjegyzés is elérhető maradjon. */
@Composable
internal fun ShortCategoryGrid(categories: List<CategoryOption>, selectedId: Long?, accent: Color, onSelect: (Long) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val short = categories.take(SHORT_GRID)
    val collapsed = !showAll && categories.size > SHORT_GRID && (selectedId == null || short.any { it.id == selectedId })
    CategoryGrid(if (collapsed) short else categories, selectedId, accent, onSelect)
    if (collapsed) {
        TextButton(onClick = { showAll = true }, Modifier.fillMaxWidth()) { Text("${stringResource(R.string.chk_all_categories)} ▾") }
    }
}

private const val SHORT_GRID = 6

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferFields(state: ItemSheetUi, actions: ItemSheetActions) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(SettleKind.TRANSFER_OUT to R.string.chk_transfer_out, SettleKind.TRANSFER_IN to R.string.chk_transfer_in).forEach { (kind, label) ->
            FilterChip(selected = state.kind == kind, onClick = { actions.onKind(kind) }, label = { Text(stringResource(label)) })
        }
    }
    DropdownSelector(
        label = stringResource(R.string.chk_other_account),
        value = state.otherAccounts.find { it.id == state.otherAccountId }?.name ?: "–",
        options = state.otherAccounts,
        optionLabel = { it.name },
        onSelect = { actions.onOtherAccount(it.id) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.otherAccountError) ErrorText(stringResource(R.string.chk_other_account_error))
    HintText(stringResource(R.string.chk_transfer_hint))
}

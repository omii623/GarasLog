package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.DatePickerModal
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryGrid
import java.time.LocalDate

/** Ennyi kategória látszik azonnal, a Kategóriák oldalon beállított sorrendben; a többi egy koppintásra van. */
private const val VISIBLE_CATEGORIES = 6
private const val SCRIM_ALPHA = 0.5f

/** Alacsony ablakban (kis telefon, fekvő tájolás) kisebbek a billentyűk, hogy a kategóriáknak is maradjon hely. */
private val LowWindow = 640.dp
private val MaxSheetWidth = 480.dp

/** Elsötétített háttér, alul a tartalommal; a tartalom mellé koppintva bezárul. */
@Composable
fun QuickScrim(onClose: () -> Unit, content: @Composable (lowWindow: Boolean) -> Unit) {
    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        // Külön réteg a lap mögött: így a lap üres részére koppintva nem záródik be az ablak.
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = SCRIM_ALPHA))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.quick_close), onClick = onClose)
                .testTag(TestTags.QUICK_SCRIM),
        )
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.BottomCenter) { content(maxHeight < LowWindow) }
    }
}

/** Alulról felnyúló lap. */
@Composable
internal fun QuickSheet(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.widthIn(max = MaxSheetWidth).fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding(), content = content)
    }
}

@Composable
fun QuickEntryScreen(state: QuickEntryUiState, actions: QuickEntryActions) {
    QuickScrim(actions.onClose) { lowWindow ->
        when {
            state.saved != null -> QuickSavedCard(state.saved, state.isSaving, state.failed, actions)
            state.noAccount -> QuickSheet { NoAccount(actions.onClose) }
            else -> QuickSheet { EntryForm(state, actions, lowWindow) }
        }
    }
}

@Composable
private fun NoAccount(onClose: () -> Unit) {
    Text(stringResource(R.string.quick_no_account), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
    TextButton(onClick = onClose, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(stringResource(R.string.quick_close)) }
}

@Composable
private fun ColumnScope.EntryForm(state: QuickEntryUiState, actions: QuickEntryActions, lowWindow: Boolean) {
    val accent = if (state.type == TransactionType.INCOME) CashTheme.colors.income else CashTheme.colors.expense
    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TypeSwitch(state.type, accent, actions.onType, Modifier.weight(1f))
        IconButton(onClick = actions.onClose, Modifier.testTag(TestTags.QUICK_CLOSE)) {
            Icon(Icons.Filled.Close, stringResource(R.string.quick_close))
        }
    }
    // Az összeg mindig látszik; ha kevés a hely, a kategóriák görgethetők, a billentyűzet pedig alul marad.
    Text(
        state.amountText,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        color = if (state.hasAmount) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.StartEllipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag(TestTags.QUICK_AMOUNT)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountChip(state, actions.onAccount, Modifier.weight(1f, fill = false))
            DateChip(state.date, actions.onDate)
        }
        Hint(state)
        Categories(state, accent, actions.onCategory)
    }
    QuickKeypad(
        hasDecimals = state.hasDecimals,
        canSave = state.canSave,
        accent = accent,
        keyHeight = if (lowWindow) 44.dp else 52.dp,
        actions = actions,
        modifier = Modifier.padding(12.dp),
    )
}

@Composable
private fun TypeSwitch(selected: TransactionType, accent: Color, onSelect: (TransactionType) -> Unit, modifier: Modifier) {
    val options = listOf(TransactionType.EXPENSE to R.string.home_month_expense, TransactionType.INCOME to R.string.home_month_income)
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { i, (type, label) ->
            SegmentedButton(
                selected = selected == type,
                onClick = { onSelect(type) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = accent, activeContentColor = CashTheme.colors.onAccent),
                icon = {},
                modifier = Modifier.testTag(TestTags.quickType(type.name)),
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

@Composable
private fun AccountChip(state: QuickEntryUiState, onSelect: (Long) -> Unit, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(state.account?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Payments, stringResource(R.string.form_account)) },
            modifier = Modifier.testTag(TestTags.QUICK_ACCOUNT),
        )
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            state.accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(accountLabel(account)) },
                    onClick = {
                        expanded = false
                        onSelect(account.id)
                    },
                )
            }
        }
    }
}

internal fun accountLabel(account: AccountOption) = "${account.name} (${account.currencyCode})"

@Composable
private fun DateChip(date: LocalDate?, onSelect: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    AssistChip(
        onClick = { open = true },
        label = { Text(date?.let { formatDate(it, R.string.fmt_short_date) } ?: stringResource(R.string.quick_today), maxLines = 1) },
        leadingIcon = { Icon(Icons.Filled.CalendarToday, stringResource(R.string.form_date)) },
        modifier = Modifier.testTag(TestTags.QUICK_DATE),
    )
    if (open) {
        DatePickerModal(
            initial = date ?: LocalDate.now(),
            onConfirm = {
                open = false
                onSelect(it)
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun Hint(state: QuickEntryUiState) {
    val text = when {
        state.failed -> R.string.quick_failed
        state.hasAmount && state.selectedCategoryId == null -> R.string.quick_hint_category
        state.selectedCategoryId != null && !state.hasAmount -> R.string.quick_hint_amount
        state.selectedCategoryId != null -> R.string.quick_hint_save
        else -> R.string.quick_hint_start
    }
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Categories(state: QuickEntryUiState, accent: Color, onSelect: (Long) -> Unit) {
    var showAll by rememberSaveable(state.type) { mutableStateOf(false) }
    // A nem látható, de kijelölt kategória miatt is kinyílik: a kijelölés sose legyen rejtve.
    val selectedHidden = state.categories.indexOfFirst { it.id == state.selectedCategoryId } >= VISIBLE_CATEGORIES
    val all = showAll || selectedHidden
    CategoryGrid(if (all) state.categories else state.categories.take(VISIBLE_CATEGORIES), state.selectedCategoryId, accent, onSelect)
    if (!all && state.categories.size > VISIBLE_CATEGORIES) {
        TextButton(onClick = { showAll = true }, Modifier.testTag(TestTags.QUICK_ALL_CATEGORIES)) { Text(stringResource(R.string.quick_all_categories)) }
    }
}

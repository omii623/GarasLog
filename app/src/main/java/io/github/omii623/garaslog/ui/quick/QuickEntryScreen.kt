package io.github.omii623.garaslog.ui.quick

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.DatePickerModal
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryRows
import io.github.omii623.garaslog.ui.transaction.categoryRowCount
import java.time.LocalDate

private val LowWindow = 640.dp

/** Ennél alacsonyabb ablakban a billentyűzet fölött már nem maradna hely a kategóriáknak. */
private val VeryLowWindow = 480.dp
private val SideBySideWidth = 560.dp
private val MaxSheetWidth = 480.dp
private val MaxWideSheetWidth = 840.dp

/** Hogyan fér el a rögzítés az ablakban. */
enum class QuickLayout {
    NORMAL,

    /** Kis telefon: kisebb billentyűk, hogy a kategóriáknak is maradjon hely. */
    SMALL_KEYS,

    /** Fekvő telefon: balra az összeg és a kategóriák, jobbra a billentyűzet. */
    SIDE_BY_SIDE,

    /** Alacsony és keskeny (osztott képernyő): az egész lap görgethető. */
    SCROLLING,
}

private fun quickLayout(width: Dp, height: Dp): QuickLayout = when {
    height >= LowWindow -> QuickLayout.NORMAL
    height >= VeryLowWindow -> QuickLayout.SMALL_KEYS
    width >= SideBySideWidth -> QuickLayout.SIDE_BY_SIDE
    else -> QuickLayout.SCROLLING
}

/** Elsötétített háttér, alul a tartalommal ([content]; betöltés közben `null`); a tartalom mellé koppintva bezárul. */
@Composable
fun QuickScrim(onClose: () -> Unit, content: (@Composable (QuickLayout) -> Unit)? = null) {
    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        // Külön réteg a lap mögött: így a lap üres részére koppintva nem záródik be az ablak.
        Box(
            Modifier.fillMaxSize().quickScrim(LocalQuickMotion.current)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.quick_close), onClick = onClose)
                .testTag(TestTags.QUICK_SCRIM),
        )
        if (content != null) {
            BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.BottomCenter) {
                val layout = quickLayout(maxWidth, maxHeight)
                QuickEntrance { content(layout) }
            }
        }
    }
}

/** Alulról felnyúló lap. */
@Composable
internal fun QuickSheet(maxWidth: Dp = MaxSheetWidth, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding(), content = content)
    }
}

/** Mi látszik a lapon: csak ezek váltása animált, a gépelés nem. */
private enum class EntryPage { SAVED, NO_ACCOUNT, FORM }

private val QuickEntryUiState.page: EntryPage
    get() = when {
        saved != null -> EntryPage.SAVED
        noAccount -> EntryPage.NO_ACCOUNT
        else -> EntryPage.FORM
    }

@Composable
fun QuickEntryScreen(state: QuickEntryUiState, actions: QuickEntryActions) {
    val motion = LocalQuickMotion.current
    QuickScrim(actions.onClose) { layout ->
        AnimatedContent(
            state,
            transitionSpec = { quickSwap(motion) },
            contentAlignment = Alignment.BottomCenter,
            label = "QuickEntryPage",
            contentKey = { it.page },
        ) { shown ->
            when {
                // A távozó kártya órája és gombjai már ne működjenek: az új űrlapot zárnák be.
                shown.saved != null -> QuickSavedCard(shown.saved, shown.isSaving || state.saved == null, shown.failed, actions)
                shown.noAccount -> QuickSheet { NoAccount(actions.onClose) }
                else -> QuickSheet(if (layout == QuickLayout.SIDE_BY_SIDE) MaxWideSheetWidth else MaxSheetWidth) { EntryForm(shown, actions, layout) }
            }
        }
    }
}

@Composable
private fun NoAccount(onClose: () -> Unit) {
    Text(stringResource(R.string.quick_no_account), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
    TextButton(onClick = onClose, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(stringResource(R.string.quick_close)) }
}

@Composable
private fun ColumnScope.EntryForm(state: QuickEntryUiState, actions: QuickEntryActions, layout: QuickLayout) {
    val accent = if (state.type == TransactionType.INCOME) CashTheme.colors.income else CashTheme.colors.expense
    val scroll = rememberScrollState()
    // Az összeg mindig látszik; ha kevés a hely, a kategóriák görgethetők, a billentyűzet pedig alul (fekve jobbra) marad.
    when (layout) {
        QuickLayout.NORMAL, QuickLayout.SMALL_KEYS -> {
            EntryHeader(state, accent, actions.onClose)
            EntryChoices(state, accent, actions, Modifier.weight(1f, fill = false).verticalScroll(scroll))
            EntryKeypad(state, accent, actions, if (layout == QuickLayout.NORMAL) 52.dp else 44.dp)
        }
        QuickLayout.SIDE_BY_SIDE -> Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                EntryHeader(state, accent, actions.onClose)
                EntryChoices(state, accent, actions, Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(bottom = 12.dp))
            }
            EntryKeypad(state, accent, actions, 44.dp, Modifier.weight(1f).verticalScroll(rememberScrollState()))
        }
        QuickLayout.SCROLLING -> Column(Modifier.verticalScroll(scroll)) {
            EntryHeader(state, accent, actions.onClose)
            EntryChoices(state, accent, actions, Modifier)
            EntryKeypad(state, accent, actions, 44.dp)
        }
    }
}

/** A cím, az összeg és a hiba. */
@Composable
private fun EntryHeader(state: QuickEntryUiState, accent: Color, onClose: () -> Unit) {
    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // A típust a widget gombja vagy a parancsikon dönti el, itt nem váltható.
        Text(
            stringResource(if (state.type == TransactionType.INCOME) R.string.form_title_income else R.string.form_title_expense),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
        IconButton(onClick = onClose, Modifier.testTag(TestTags.QUICK_CLOSE)) {
            Icon(Icons.Filled.Close, stringResource(R.string.quick_close))
        }
    }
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
    EntryError(state)
}

/** Számla, dátum, kategória és alkategória. */
@Composable
private fun EntryChoices(state: QuickEntryUiState, accent: Color, actions: QuickEntryActions, modifier: Modifier) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountChip(state, actions.onAccount, Modifier.weight(1f, fill = false))
            DateChip(state.date, actions.onDate)
        }
        val selected = state.categories.firstOrNull { it.id == state.selectedCategoryId }
        if (selected == null) {
            CategoryRows(state.categories, null, accent, actions.onCategory)
        } else {
            QuickSelectedCategory(selected, categoryRowCount(state.categories.size), state, accent, actions)
        }
    }
}

@Composable
private fun EntryKeypad(state: QuickEntryUiState, accent: Color, actions: QuickEntryActions, keyHeight: Dp, modifier: Modifier = Modifier) {
    QuickKeypad(state.canSave, state.isSaving, accent, keyHeight, actions, modifier.padding(12.dp))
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

/** Szöveg csak hibánál van: ha a mentés nem sikerült, vagy hiányzott hozzá valami. */
@Composable
private fun EntryError(state: QuickEntryUiState) {
    val text = when {
        state.failed -> R.string.quick_failed
        state.missing == QuickMissing.AMOUNT -> R.string.quick_missing_amount
        state.missing == QuickMissing.CATEGORY -> R.string.quick_missing_category
        state.missing == QuickMissing.BOTH -> R.string.quick_missing_both
        else -> return
    }
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp).testTag(TestTags.QUICK_ERROR)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

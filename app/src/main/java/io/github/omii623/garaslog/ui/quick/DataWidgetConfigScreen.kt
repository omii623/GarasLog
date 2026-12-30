package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.CategoryBadge
import io.github.omii623.garaslog.ui.navigation.AppPage
import io.github.omii623.garaslog.ui.settings.Divider
import io.github.omii623.garaslog.ui.settings.SwitchRow
import io.github.omii623.garaslog.widget.DataWidget
import io.github.omii623.garaslog.widget.WidgetChoice

/** Mi látszódjon a widgeten: a választható elemek, és ahol van, az összegek és a nevek kapcsolója. */
@Composable
fun DataWidgetConfigScreen(state: DataWidgetConfigUiState, actions: DataWidgetConfigActions) {
    QuickScrim(actions.onClose) {
        QuickSheet {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(state.widget.label),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                )
                if (state.choices.isNotEmpty()) {
                    Column {
                        state.choices.forEach { ChoiceRow(it, state, actions.onItem) }
                    }
                    if (!state.isSingleChoice && state.choices.size > state.widget.maxItems) {
                        Note(stringResource(R.string.widget_config_max, state.widget.maxItems))
                    }
                }
                AddRow(state, actions.onPage)
                if (state.widget.hasCountOnly) {
                    SwitchRow(
                        stringResource(R.string.widget_config_count_only), stringResource(R.string.widget_config_count_only_hint),
                        state.countOnly, actions.onCountOnly, Modifier.testTag(TestTags.WIDGET_CONFIG_COUNT_ONLY),
                    )
                }
                if (state.widget.hasAmounts) {
                    if (state.choices.isNotEmpty() || state.widget.hasCountOnly) Divider()
                    val hint = if (state.amountsBlocked) R.string.widget_config_amounts_blocked else R.string.widget_config_amounts_hint
                    SwitchRow(
                        stringResource(R.string.widget_config_amounts), stringResource(hint), state.showAmounts, actions.onAmounts,
                        Modifier.testTag(TestTags.WIDGET_CONFIG_AMOUNTS), enabled = !state.amountsBlocked && !state.countOnly,
                    )
                }
                Button(actions.onDone, Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(TestTags.WIDGET_CONFIG_DONE)) {
                    Text(stringResource(R.string.widget_config_done))
                }
            }
        }
    }
}

/** Ahol a felhasználó maga veszi fel a widget tartalmát, ott innen is eljut oda. */
@Composable
private fun AddRow(state: DataWidgetConfigUiState, onPage: (AppPage) -> Unit) {
    val (label, page) = when (state.widget) {
        DataWidget.BUDGETS -> R.string.widget_budgets_empty_action to AppPage.CATEGORIES
        DataWidget.FAVORITES -> R.string.widget_favorites_edit to AppPage.FAVORITES
        DataWidget.BALANCE -> R.string.widget_balance_empty_action to AppPage.ACCOUNTS
        DataWidget.RATES, DataWidget.DUE -> return
    }
    if (state.widget == DataWidget.FAVORITES || state.choices.isEmpty()) {
        TextButton({ onPage(page) }, Modifier.padding(horizontal = 4.dp).testTag(TestTags.WIDGET_CONFIG_ADD)) { Text(stringResource(label)) }
    }
}

@Composable
private fun ChoiceRow(choice: WidgetChoice, state: DataWidgetConfigUiState, onChange: (String, Boolean) -> Unit) {
    val checked = choice.key in state.selected
    val enabled = state.canChange(choice.key)
    val change = if (state.isSingleChoice) {
        Modifier.selectable(checked, role = Role.RadioButton) { onChange(choice.key, true) }
    } else {
        Modifier.toggleable(checked, enabled = enabled, role = Role.Checkbox) { onChange(choice.key, it) }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).then(change)
            .padding(horizontal = 16.dp).testTag(TestTags.widgetItem(choice.key)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(choice.icon, Color(choice.color), choice.name)
        Text(choice.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (state.isSingleChoice) RadioButton(checked, onClick = null) else Checkbox(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 16.dp),
)

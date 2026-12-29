package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.settings.DropdownRow
import io.github.omii623.garaslog.widget.PlacedWidget

/** Egy widget beállítása: gombonként egy számla. A kis ablakkal azonos lapon, a kezdőképernyő fölött. */
@Composable
fun QuickWidgetConfigScreen(
    placed: PlacedWidget,
    state: QuickWidgetConfigUiState,
    onAccount: (TransactionType, Long?) -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    QuickScrim(onClose) {
        QuickSheet {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.widget_config_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                )
                val default = stringResource(R.string.widget_config_default)
                placed.widget.types.forEach { type ->
                    DropdownRow(
                        label = stringResource(if (type == TransactionType.INCOME) R.string.widget_config_income else R.string.widget_config_expense),
                        value = state.chosen[WidgetButton(placed.id, type)]?.name ?: default,
                        options = listOf(null) + state.accounts,
                        optionLabel = { account -> account?.let(::accountLabel) ?: default },
                        onSelect = { onAccount(type, it?.id) },
                        modifier = Modifier.testTag(TestTags.widgetAccount(type.name)),
                    )
                }
                Text(
                    stringResource(R.string.widget_config_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Button(onDone, Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(TestTags.WIDGET_CONFIG_DONE)) {
                    Text(stringResource(R.string.widget_config_done))
                }
            }
        }
    }
}

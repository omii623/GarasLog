package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags

/** Első használat bekapcsolt zárnál: kérjen-e PIN-t a gyors rögzítés. Alapból a biztonságosabb válasz van kijelölve. */
@Composable
fun QuickPinQuestion(onAnswer: (withoutPin: Boolean) -> Unit, onClose: () -> Unit) {
    var withoutPin by rememberSaveable { mutableStateOf(false) }
    QuickScrim(onClose) {
        QuickSheet {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.quick_pin_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Option(
                        stringResource(R.string.quick_pin_no), stringResource(R.string.quick_pin_no_hint), withoutPin,
                        { withoutPin = true }, Modifier.testTag(TestTags.QUICK_PIN_NO),
                    )
                    Option(
                        stringResource(R.string.quick_pin_yes), stringResource(R.string.quick_pin_yes_hint), !withoutPin,
                        { withoutPin = false }, Modifier.testTag(TestTags.QUICK_PIN_YES),
                    )
                }
                Button(onClick = { onAnswer(withoutPin) }, Modifier.fillMaxWidth().testTag(TestTags.QUICK_PIN_CONTINUE)) {
                    Text(stringResource(R.string.quick_pin_continue))
                }
                Text(
                    stringResource(R.string.quick_pin_later),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Option(title: String, hint: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (selected) 2.dp else 1.dp, color),
        modifier = modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(selected, onClick = null)
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

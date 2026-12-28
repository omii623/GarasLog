package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashTheme

private val KeyGap = 6.dp
private val KeyShape = RoundedCornerShape(14.dp)
private const val COMMA = ","

/** A gyors rögzítés billentyűzete: számok, „00” és „000” (tizedes pénznemnél vessző és „00”), törlés és Mentés. */
@Composable
fun QuickKeypad(
    hasDecimals: Boolean,
    canSave: Boolean,
    accent: Color,
    keyHeight: Dp,
    actions: QuickEntryActions,
    modifier: Modifier = Modifier,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        if (hasDecimals) listOf(COMMA, "0", "00") else listOf("00", "0", "000"),
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
        Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                    row.forEach { key ->
                        NumberKey(key, Modifier.weight(1f).height(keyHeight)) {
                            if (key == COMMA) actions.onComma() else actions.onDigits(key)
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
            Surface(
                onClick = actions.onBackspace,
                shape = KeyShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().height(keyHeight).testTag(TestTags.QUICK_BACKSPACE),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.quick_backspace))
                }
            }
            SaveKey(canSave, accent, Modifier.fillMaxWidth().height(keyHeight * 3 + KeyGap * 2), actions.onSave)
        }
    }
}

@Composable
private fun NumberKey(label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = KeyShape, color = MaterialTheme.colorScheme.surface, modifier = modifier.testTag(TestTags.quickKey(label))) {
        Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1) }
    }
}

@Composable
private fun SaveKey(enabled: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = KeyShape,
        color = if (enabled) accent else Color.Transparent,
        contentColor = if (enabled) CashTheme.colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (enabled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag(TestTags.QUICK_SAVE),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Filled.Check, null)
            Text(
                stringResource(R.string.form_save),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                // A gomb keskeny: nagy betűméretnél a felirat kisebb lesz, nem csonkul.
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

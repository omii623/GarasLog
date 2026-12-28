package io.github.omii623.garaslog.ui.reconcile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashTheme

@Composable
internal fun BackButton(onBack: () -> Unit) =
    IconButton(onClick = onBack, Modifier.testTag(TestTags.BACK)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }

/** Szem ikon: csak ezen a képernyőn mutatja meg a rejtett összegeket. */
@Composable
internal fun RevealButton(hidden: Boolean, onToggle: () -> Unit) = IconButton(onClick = onToggle) {
    Icon(
        if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
        stringResource(if (hidden) R.string.home_show_amounts else R.string.home_hide_amounts),
    )
}

@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = Button(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.buttonColors(containerColor = CashTheme.colors.hero, contentColor = Color.White),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
) { Text(text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }

/** Másodlagos, keretes gomb ikonnal. */
@Composable
internal fun SecondaryButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) = OutlinedButton(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
) {
    Icon(icon, contentDescription = null, Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
}

/** Az összeg melletti „±” gomb. */
@Composable
internal fun SignButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.chk_sign)
    IconButton(onClick = onClick, modifier = modifier) {
        Text("±", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = label })
    }
}

/** Számla / tétel kártyája a háttértől elütő felületen. */
@Composable
internal fun ReconcileCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth(), content = content)

/** Címke bal oldalon, érték jobb oldalon. */
@Composable
internal fun LabelValue(label: String, value: String, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }

@Composable
internal fun HintText(text: String, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    modifier = modifier.fillMaxWidth(),
)

@Composable
internal fun directionColor(direction: DiffDirection): Color = when (direction) {
    DiffDirection.MATCH, DiffDirection.MORE -> CashTheme.colors.income
    DiffDirection.LESS -> CashTheme.colors.expense
    DiffDirection.HIDDEN -> CashTheme.colors.warning
}

@Composable
internal fun BalanceChangedDialog(onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.chk_changed_title)) },
    text = { Text(stringResource(R.string.chk_changed)) },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
)

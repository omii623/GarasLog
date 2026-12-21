package io.github.omii623.garaslog.ui.backup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashTheme

/** A mentés jelszavának legkisebb hossza (TERV 2.12); felső korlát nincs. */
const val MIN_BACKUP_PASSWORD_LENGTH = 8

/**
 * A jelszavas ablakok kerete: élesben `AlertDialog`. A képernyőkép-tesztek a tartalmat ablak nélkül rajzolják, mert
 * Robolectricben egy dialógusablakban lévő szövegmező mellett a Compose sosem lesz „tétlen”.
 */
typealias PasswordDialogFrame = @Composable (
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) -> Unit

private val AlertDialogFrame: PasswordDialogFrame = { onDismissRequest, title, text, confirmButton, dismissButton ->
    AlertDialog(onDismissRequest = onDismissRequest, confirmButton = confirmButton, dismissButton = dismissButton, title = title, text = text)
}

/**
 * „Mentés titkosítása” (mockup 12, 13): jelszó kétszer (szem ikonnal láthatóvá tehető), vagy „Jelszó nélkül” (a mezők
 * letiltva, narancs figyelmeztetés). Alapból titkosított, a választást az app nem jegyzi meg (K11). A „Mentés…” csak
 * akkor aktív, ha a két jelszó egyezik és elég hosszú, vagy ha jelszó nélkül ment.
 *
 * A mezők szövege csak a párbeszédablak életéig él (`remember`, nem a mentett állapotban); a [onConfirm] `CharArray`-t
 * kap, amelyet a mentés a használat után kinulláz (a beviteli mező saját `String`-je nem nullázható).
 * Az [initialPassword] és a [frame] csak a képernyőkép-tesztekhez van.
 */
@Composable
fun ExportPasswordDialog(
    onConfirm: (password: CharArray?) -> Unit,
    onDismiss: () -> Unit,
    initialPassword: String = "",
    frame: PasswordDialogFrame = AlertDialogFrame,
) {
    var password by remember { mutableStateOf(initialPassword) }
    var repeat by remember { mutableStateOf(initialPassword) }
    var visible by remember { mutableStateOf(false) }
    var noPassword by remember { mutableStateOf(false) }
    val mismatch = repeat.isNotEmpty() && password != repeat
    val valid = noPassword || (password.length >= MIN_BACKUP_PASSWORD_LENGTH && password == repeat)

    frame(
        onDismiss,
        { Text(stringResource(R.string.bk_pw_title)) },
        {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.bk_pw_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                PasswordField(
                    value = if (noPassword) "" else password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.bk_pw_password),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                    enabled = !noPassword,
                    modifier = Modifier.testTag(TestTags.BACKUP_PASSWORD),
                )
                PasswordField(
                    value = if (noPassword) "" else repeat,
                    onValueChange = { repeat = it },
                    label = stringResource(R.string.bk_pw_repeat),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                    enabled = !noPassword,
                    isError = mismatch && !noPassword,
                    supportingText = if (mismatch && !noPassword) stringResource(R.string.bk_pw_mismatch) else null,
                    modifier = Modifier.testTag(TestTags.BACKUP_PASSWORD_REPEAT),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = noPassword, role = Role.Checkbox, onValueChange = { noPassword = it })
                        .testTag(TestTags.BACKUP_NO_PASSWORD),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = noPassword, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.bk_pw_none), style = MaterialTheme.typography.bodyLarge)
                }
                if (noPassword) {
                    Text(
                        stringResource(R.string.bk_pw_none_warning),
                        color = CashTheme.colors.warning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CashTheme.colors.warningContainer, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag(TestTags.BACKUP_NO_PASSWORD_WARNING)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                } else {
                    Text(
                        pluralStringResource(R.plurals.bk_pw_hint, MIN_BACKUP_PASSWORD_LENGTH, MIN_BACKUP_PASSWORD_LENGTH),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        {
            TextButton(
                onClick = { onConfirm(if (noPassword) null else password.toCharArray()) },
                enabled = valid,
                modifier = Modifier.testTag(TestTags.BACKUP_PASSWORD_CONFIRM),
            ) { Text(stringResource(R.string.bk_pw_save)) }
        },
        { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * „Titkosított mentés” (mockup 14): a fájl neve, a jelszó, és hibás jelszó esetén „Hibás jelszó, vagy a fájl sérült.”
 * Újrapróbálható; az ellenőrzés (kulcsszármaztatás) alatt a gomb letiltva, mellette folyamatjelző. Az
 * [initialPassword] és a [frame] csak a képernyőkép-tesztekhez van.
 */
@Composable
fun ImportPasswordDialog(
    state: ImportPasswordUi,
    onSubmit: (CharArray) -> Unit,
    onDismiss: () -> Unit,
    initialPassword: String = "",
    frame: PasswordDialogFrame = AlertDialogFrame,
) {
    var password by remember { mutableStateOf(initialPassword) }
    var visible by remember { mutableStateOf(false) }
    frame(
        onDismiss,
        { Text(stringResource(R.string.bk_import_pw_title)) },
        {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    state.fileName?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    Text(stringResource(R.string.bk_import_pw_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.bk_pw_password),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                    enabled = !state.checking,
                    isError = state.wrongPassword,
                    supportingText = if (state.wrongPassword) stringResource(R.string.bk_import_pw_wrong) else null,
                    supportingTag = TestTags.BACKUP_IMPORT_ERROR,
                    modifier = Modifier.testTag(TestTags.BACKUP_IMPORT_PASSWORD),
                )
            }
        },
        {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.checking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                TextButton(
                    onClick = { onSubmit(password.toCharArray()) },
                    enabled = password.isNotEmpty() && !state.checking,
                    modifier = Modifier.testTag(TestTags.BACKUP_IMPORT_OPEN),
                ) { Text(stringResource(R.string.bk_import_pw_open)) }
            }
        },
        { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    supportingTag: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = onToggleVisible, enabled = enabled) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(if (visible) R.string.bk_pw_hide else R.string.bk_pw_show),
                )
            }
        },
        supportingText = supportingText?.let { text ->
            {
                Text(
                    text,
                    modifier = Modifier
                        .then(supportingTag?.let { Modifier.testTag(it) } ?: Modifier)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

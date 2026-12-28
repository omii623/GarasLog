package io.github.omii623.garaslog.ui.backup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.backup.BackupFormatException
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.formatDate
import io.github.omii623.garaslog.ui.lock.ReauthAction
import io.github.omii623.garaslog.ui.lock.ReauthGate
import io.github.omii623.garaslog.ui.lock.ReauthViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Export / import. Bekapcsolt zárnál mindhárom művelet előtt megerősítés kell (TERV 2.11, K8): a [ReauthGate] a
 * jóváhagyás után indítja a műveletet. A fájlválasztók idejére a zárolás rövid kivételt kap ([BackupViewModel.externalActivity]).
 *
 * @param onPinSetup visszaállítás után, ha a mentésben be volt kapcsolva a zár (K5): a PIN beállítása
 */
@Composable
fun BackupRoute(
    onBack: () -> Unit,
    onPinSetup: () -> Unit = {},
    viewModel: BackupViewModel = viewModel(factory = AppViewModelProvider.Factory),
    reauth: ReauthViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today = LocalDate.now()

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        viewModel.onJsonFileChosen(uri)
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        viewModel.onCsvFileChosen(uri)
    }
    // Néhány fájlkezelő a .json-t nem application/json-ként adja → minden fájl választható, a tartalmat ellenőrizzük.
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onRestoreFileChosen(uri)
    }

    ReauthGate(
        viewModel = reauth,
        onApproved = { action ->
            when (action) {
                ReauthAction.BACKUP_JSON -> viewModel.setExportDialogVisible(true)
                ReauthAction.EXPORT_CSV -> {
                    viewModel.externalActivity.beginExternalActivity()
                    exportCsv.launch("garaslog-tetelek-$today.csv")
                }
                ReauthAction.RESTORE -> {
                    viewModel.externalActivity.beginExternalActivity()
                    pickBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                }
                ReauthAction.RESET_DATA -> Unit
            }
        },
    ) {
        BackupScreen(
            state = state,
            actions = BackupActions(
                onBack = onBack,
                onExportJson = { reauth.request(ReauthAction.BACKUP_JSON) },
                onExportCsv = { reauth.request(ReauthAction.EXPORT_CSV) },
                onRestore = { reauth.request(ReauthAction.RESTORE) },
                onExportPassword = { password ->
                    viewModel.chooseExportPassword(password)
                    viewModel.externalActivity.beginExternalActivity()
                    exportJson.launch("garaslog-mentes-$today.json")
                },
                onExportDialogDismiss = { viewModel.setExportDialogVisible(false) },
                onExportFormChange = viewModel.passwordInputs::updateExportForm,
                onImportPasswordChange = viewModel.passwordInputs::setImportPassword,
                onImportPasswordVisible = viewModel.passwordInputs::toggleImportPasswordVisible,
                onImportPassword = viewModel::submitImportPassword,
                onImportPasswordDismiss = viewModel::cancelRestore,
                onConfirmRestore = viewModel::confirmRestore,
                onCancelRestore = viewModel::cancelRestore,
                onPinSetup = {
                    viewModel.pinSetupOfferHandled()
                    onPinSetup()
                },
                onPinSetupLater = viewModel::pinSetupOfferHandled,
                onMessageShown = viewModel::messageShown,
                onErrorShown = viewModel::errorShown,
            ),
        )
    }
}

data class BackupActions(
    val onBack: () -> Unit = {},
    val onExportJson: () -> Unit = {},
    val onExportCsv: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onExportPassword: (CharArray?) -> Unit = {},
    val onExportDialogDismiss: () -> Unit = {},
    val onExportFormChange: (ExportPasswordForm) -> Unit = {},
    val onImportPasswordChange: (String) -> Unit = {},
    val onImportPasswordVisible: () -> Unit = {},
    val onImportPassword: (CharArray) -> Unit = {},
    val onImportPasswordDismiss: () -> Unit = {},
    val onConfirmRestore: () -> Unit = {},
    val onCancelRestore: () -> Unit = {},
    val onPinSetup: () -> Unit = {},
    val onPinSetupLater: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onErrorShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(state: BackupUiState, actions: BackupActions) {
    val snackbar = remember { SnackbarHostState() }
    val messageText = state.message?.let {
        stringResource(
            when (it) {
                BackupMessage.JSON_EXPORTED -> R.string.bk_msg_json_done
                BackupMessage.CSV_EXPORTED -> R.string.bk_msg_csv_done
                BackupMessage.RESTORED -> R.string.bk_msg_restored
                BackupMessage.EXPORT_FAILED -> R.string.bk_msg_export_failed
            }
        )
    }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }

    // Mentés és visszaállítás közben nincs visszalépés: az eredményről szóló üzenet elveszne.
    BackHandler(enabled = state.isWorking) {}

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.bk_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, Modifier.testTag(TestTags.BACK), enabled = !state.isWorking) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ActionCard(
                icon = Icons.Filled.Save,
                title = stringResource(R.string.bk_json_title),
                text = stringResource(R.string.bk_json_text),
                button = stringResource(R.string.bk_json_button),
                enabled = !state.isWorking,
                onClick = actions.onExportJson,
                buttonTag = TestTags.BACKUP_JSON,
            )
            ActionCard(
                icon = Icons.Filled.Restore,
                title = stringResource(R.string.bk_restore_title),
                text = stringResource(R.string.bk_restore_text),
                button = stringResource(R.string.bk_restore_button),
                enabled = !state.isWorking,
                danger = true,
                onClick = actions.onRestore,
                buttonTag = TestTags.BACKUP_RESTORE,
            )
            ActionCard(
                icon = Icons.Filled.TableChart,
                title = stringResource(R.string.bk_csv_title),
                text = stringResource(R.string.bk_csv_text),
                button = stringResource(R.string.bk_csv_button),
                enabled = !state.isWorking,
                onClick = actions.onExportCsv,
                buttonTag = TestTags.BACKUP_CSV,
            )
            if (state.isWorking) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.bk_working), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    BackupDialogs(state, actions)
}

/** A képernyő párbeszédablakai: jelszó (export / import), visszaállítás megerősítése, hiba, PIN-ajánlat. */
@Composable
private fun BackupDialogs(state: BackupUiState, actions: BackupActions) {
    state.exportForm?.let { form ->
        ExportPasswordDialog(
            form = form,
            onFormChange = actions.onExportFormChange,
            onConfirm = actions.onExportPassword,
            onDismiss = actions.onExportDialogDismiss,
        )
    }
    state.importPassword?.let { prompt ->
        ImportPasswordDialog(
            state = prompt,
            onPasswordChange = actions.onImportPasswordChange,
            onToggleVisible = actions.onImportPasswordVisible,
            onSubmit = actions.onImportPassword,
            onDismiss = actions.onImportPasswordDismiss,
        )
    }
    state.pendingRestore?.let { s ->
        AlertDialog(
            onDismissRequest = actions.onCancelRestore,
            title = { Text(stringResource(R.string.bk_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.bk_confirm_text,
                        formatDate(Instant.ofEpochMilli(s.exportedAt).atZone(ZoneId.systemDefault()), R.string.fmt_date_time),
                        s.accounts, s.transactions, s.categories, s.rules,
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = actions.onConfirmRestore, Modifier.testTag(TestTags.BACKUP_CONFIRM_RESTORE)) {
                    Text(stringResource(R.string.bk_confirm_button), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = actions.onCancelRestore) { Text(stringResource(R.string.cancel)) } },
        )
    }
    state.error?.let { e ->
        AlertDialog(
            onDismissRequest = actions.onErrorShown,
            title = { Text(stringResource(R.string.bk_error_title)) },
            text = { Text(stringResource(R.string.bk_error_text, errorReason(e))) },
            confirmButton = { TextButton(onClick = actions.onErrorShown) { Text(stringResource(R.string.ok)) } },
        )
    }
    if (state.offerPinSetup && state.pendingRestore == null && state.error == null) {
        AlertDialog(
            onDismissRequest = actions.onPinSetupLater,
            title = { Text(stringResource(R.string.bk_pin_offer_title)) },
            text = { Text(stringResource(R.string.bk_pin_offer_text)) },
            confirmButton = {
                TextButton(onClick = actions.onPinSetup, Modifier.testTag(TestTags.BACKUP_PIN_OFFER)) {
                    Text(stringResource(R.string.bk_pin_offer_button))
                }
            },
            dismissButton = { TextButton(onClick = actions.onPinSetupLater) { Text(stringResource(R.string.bk_pin_offer_later)) } },
        )
    }
}

@Composable
private fun errorReason(e: BackupError): String = stringResource(
    when (e) {
        BackupError.Unknown -> R.string.bk_err_unknown
        is BackupError.Format -> when (e.reason) {
            BackupFormatException.Reason.NOT_JSON -> R.string.bk_err_not_json
            BackupFormatException.Reason.NOT_CASHAPP -> R.string.bk_err_not_cashapp
            BackupFormatException.Reason.UNKNOWN_FORMAT -> R.string.bk_err_unknown_format
            BackupFormatException.Reason.NEWER_VERSION -> R.string.bk_err_newer_version
            BackupFormatException.Reason.CORRUPT -> R.string.bk_err_corrupt
            BackupFormatException.Reason.UNREADABLE -> R.string.bk_err_unreadable
            BackupFormatException.Reason.EMPTY -> R.string.bk_err_empty
            BackupFormatException.Reason.BROKEN_REFERENCE -> R.string.bk_err_broken_reference
            BackupFormatException.Reason.WRONG_PASSWORD -> R.string.bk_import_pw_wrong
        }
    }
)

@Composable
private fun ActionCard(
    icon: ImageVector,
    title: String,
    text: String,
    button: String,
    enabled: Boolean,
    onClick: () -> Unit,
    buttonTag: String,
    danger: Boolean = false,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (danger) {
                OutlinedButton(
                    onClick = onClick,
                    enabled = enabled,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag(buttonTag),
                ) { Text(button) }
            } else {
                Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag(buttonTag)) { Text(button) }
            }
        }
    }
}

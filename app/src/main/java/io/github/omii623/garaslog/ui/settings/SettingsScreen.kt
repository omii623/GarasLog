package io.github.omii623.garaslog.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.security.AutoLockTimeout
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.settings.AppLanguage
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.ConfirmDialog
import io.github.omii623.garaslog.ui.components.currencyLabel
import io.github.omii623.garaslog.ui.lock.PinSetupMode
import io.github.omii623.garaslog.ui.lock.ReauthAction
import io.github.omii623.garaslog.ui.lock.ReauthGate
import io.github.omii623.garaslog.ui.lock.ReauthViewModel

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onAccounts: () -> Unit,
    onCategories: () -> Unit,
    onCurrencies: () -> Unit,
    onBackup: () -> Unit,
    onQuickEntry: () -> Unit,
    onAbout: () -> Unit,
    onPinSetup: (PinSetupMode) -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
    reauth: ReauthViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Visszatéréskor (pl. a rendszer beállításaiból) a biometria állapota megváltozhatott.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshBiometricStatus()
        onPauseOrDispose { }
    }
    // Az „Összes adat törlése” bekapcsolt zárnál megerősítéssel indul (TERV 2.11); utána jön a kétlépéses megerősítés.
    ReauthGate(viewModel = reauth, onApproved = { if (it == ReauthAction.RESET_DATA) viewModel.resetConfirmation.start() }) {
        SettingsScreen(
            state = state,
            actions = SettingsActions(
                onBack = onBack,
                onAccounts = onAccounts,
                onCategories = onCategories,
                onCurrencies = onCurrencies,
                onBackup = onBackup,
                onQuickEntry = onQuickEntry,
                onAbout = onAbout,
                onLanguage = viewModel::setLanguage,
                onTheme = viewModel::setThemeMode,
                onBaseCurrency = viewModel::setBaseCurrency,
                onHideAmounts = viewModel::setHideAmounts,
                onRecurringNotifications = viewModel::setRecurringNotifications,
                // A zár be- és kikapcsolása a PIN-képernyőn át történik (új PIN, ill. a jelenlegi PIN + megerősítés).
                onAppLock = { enable -> onPinSetup(if (enable) PinSetupMode.CREATE else PinSetupMode.DISABLE) },
                onChangePin = { onPinSetup(PinSetupMode.CHANGE) },
                onBiometric = viewModel::setBiometricEnabled,
                onBiometricEnroll = { openBiometricEnrollment(context) },
                onAutoLockTimeout = viewModel::setAutoLockTimeout,
                onScrambledKeypad = viewModel::setScrambledKeypad,
                onResetStart = { reauth.request(ReauthAction.RESET_DATA) },
                onResetNext = viewModel.resetConfirmation::next,
                onResetCancel = viewModel.resetConfirmation::cancel,
                onResetAll = viewModel::resetAllData,
                onMessageShown = viewModel::messageShown,
            ),
        )
    }
}

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onAccounts: () -> Unit = {},
    val onCategories: () -> Unit = {},
    val onCurrencies: () -> Unit = {},
    val onBackup: () -> Unit = {},
    val onQuickEntry: () -> Unit = {},
    val onAbout: () -> Unit = {},
    val onLanguage: (AppLanguage) -> Unit = {},
    val onTheme: (ThemeMode) -> Unit = {},
    val onBaseCurrency: (String) -> Unit = {},
    val onHideAmounts: (Boolean) -> Unit = {},
    val onRecurringNotifications: (Boolean) -> Unit = {},
    val onAppLock: (Boolean) -> Unit = {},
    val onChangePin: () -> Unit = {},
    val onBiometric: (Boolean) -> Unit = {},
    val onBiometricEnroll: () -> Unit = {},
    val onAutoLockTimeout: (AutoLockTimeout) -> Unit = {},
    val onScrambledKeypad: (Boolean) -> Unit = {},
    /** Az „Összes adat törlése” sor: megerősítés (bekapcsolt zárnál), utána a kétlépéses törlés-megerősítés. */
    val onResetStart: () -> Unit = {},
    /** „Tovább” az első megerősítő ablakban. */
    val onResetNext: () -> Unit = {},
    /** A törlés-megerősítés elvetése. */
    val onResetCancel: () -> Unit = {},
    val onResetAll: () -> Unit = {},
    /** Az egyszeri visszajelzés (snackbar) megjelent. */
    val onMessageShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(state: SettingsUiState, actions: SettingsActions) {
    val snackbar = remember { SnackbarHostState() }
    val messageText = when (state.message) {
        SettingsMessage.RESET_DONE -> stringResource(R.string.set_reset_done)
        SettingsMessage.RESET_FAILED -> stringResource(R.string.set_reset_failed)
        SettingsMessage.BIOMETRIC_FAILED -> stringResource(R.string.set_biometric_failed)
        null -> null
    }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.set_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Section(R.string.set_section_appearance) {
                DropdownRow(
                    label = stringResource(R.string.set_language),
                    value = languageLabel(state.language),
                    options = AppLanguage.entries,
                    optionLabel = { languageLabel(it) },
                    onSelect = actions.onLanguage,
                )
                Divider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.set_theme), style = MaterialTheme.typography.bodyLarge)
                    ThemeSelector(state.themeMode, actions.onTheme)
                }
                Divider()
                SwitchRow(
                    stringResource(R.string.set_hide_amounts),
                    stringResource(R.string.set_hide_amounts_hint),
                    state.hideAmounts,
                    actions.onHideAmounts,
                    Modifier.testTag(TestTags.SETTINGS_HIDE_AMOUNTS),
                )
            }

            SecuritySection(state.security, actions)

            Section(R.string.set_section_currency) {
                DropdownRow(
                    label = stringResource(R.string.set_base_currency),
                    value = state.baseCurrency,
                    options = state.currencies,
                    optionLabel = { currencyLabel(it) },
                    onSelect = { actions.onBaseCurrency(it.code) },
                    hint = stringResource(R.string.set_base_currency_hint),
                )
                Divider()
                LinkRow(stringResource(R.string.more_currencies), actions.onCurrencies)
            }

            Section(R.string.set_section_notifications) {
                SwitchRow(
                    stringResource(R.string.set_notify_recurring),
                    stringResource(R.string.set_notify_recurring_hint),
                    state.recurringNotifications,
                    actions.onRecurringNotifications,
                )
            }

            Section(R.string.set_section_features) {
                LinkRow(stringResource(R.string.more_accounts), actions.onAccounts)
                Divider()
                LinkRow(stringResource(R.string.more_categories), actions.onCategories)
                Divider()
                LinkRow(stringResource(R.string.quick_title), actions.onQuickEntry, Modifier.testTag(TestTags.SETTINGS_QUICK_ENTRY))
            }

            Section(R.string.set_section_data) {
                LinkRow(stringResource(R.string.set_export_import), actions.onBackup)
                Divider()
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = !state.isResetting, onClick = actions.onResetStart)
                        .testTag(TestTags.SETTINGS_RESET_ALL)
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.set_reset_all),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.isResetting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }

            Section(R.string.set_section_about) {
                LinkRow(stringResource(R.string.set_about), actions.onAbout, Modifier.testTag(TestTags.SETTINGS_ABOUT))
            }

            Text(
                stringResource(R.string.set_version, appVersion()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    when (state.resetStep) {
        ResetStep.CONFIRM -> ConfirmDialog(
            title = stringResource(R.string.set_reset_title),
            text = stringResource(R.string.set_reset_text),
            confirmLabel = stringResource(R.string.set_reset_next),
            onConfirm = actions.onResetNext,
            onDismiss = actions.onResetCancel,
        )
        ResetStep.TYPE_WORD -> TypeToConfirmDialog(
            word = stringResource(R.string.set_reset_word),
            onConfirm = actions.onResetAll,
            onDismiss = actions.onResetCancel,
        )
        ResetStep.NONE -> Unit
    }
}

/** BIZTONSÁG (TERV 3., mockup 01): kikapcsolt zárnál csak az „Alkalmazászár” sor látszik. */
@Composable
private fun SecuritySection(security: SecuritySettingsUi, actions: SettingsActions) {
    Section(R.string.set_section_security) {
        SwitchRow(
            stringResource(R.string.set_app_lock),
            stringResource(R.string.set_app_lock_hint),
            security.lockEnabled,
            actions.onAppLock,
            Modifier.testTag(TestTags.SETTINGS_APP_LOCK),
        )
        if (security.lockEnabled) LockOptionRows(security, actions)
    }
}

/** A bekapcsolt zár további sorai (PIN módosítása, biometria, időkorlát, kevert billentyűzet). */
@Composable
private fun LockOptionRows(security: SecuritySettingsUi, actions: SettingsActions) {
    Divider()
    LinkRow(stringResource(R.string.set_change_pin), actions.onChangePin, Modifier.testTag(TestTags.SETTINGS_CHANGE_PIN))
    Divider()
    SwitchRow(
        label = stringResource(R.string.set_biometric),
        hint = stringResource(biometricHint(security.biometricStatus)),
        checked = security.biometricEnabled && security.biometricAvailable,
        onChange = actions.onBiometric,
        modifier = Modifier.testTag(TestTags.SETTINGS_BIOMETRIC),
        enabled = security.biometricAvailable,
    )
    if (security.biometricStatus == BiometricStatus.NONE_ENROLLED) {
        // Van érzékelő, de nincs felvett ujjlenyomat/arc: a rendszer beállításaihoz visz.
        LinkRow(
            stringResource(R.string.set_biometric_enroll),
            actions.onBiometricEnroll,
            Modifier.testTag(TestTags.SETTINGS_BIOMETRIC_ENROLL),
        )
    }
    Divider()
    DropdownRow(
        label = stringResource(R.string.set_auto_lock),
        value = autoLockLabel(security.autoLockTimeout),
        options = AutoLockTimeout.entries,
        optionLabel = { autoLockLabel(it) },
        onSelect = actions.onAutoLockTimeout,
        hint = stringResource(R.string.set_auto_lock_hint),
        modifier = Modifier.testTag(TestTags.SETTINGS_AUTO_LOCK),
    )
    Divider()
    SwitchRow(
        stringResource(R.string.set_scrambled_keypad),
        stringResource(R.string.set_scrambled_keypad_hint),
        security.scrambledKeypad,
        actions.onScrambledKeypad,
        Modifier.testTag(TestTags.SETTINGS_SCRAMBLED),
    )
}

private fun biometricHint(status: BiometricStatus): Int = when (status) {
    BiometricStatus.AVAILABLE -> R.string.set_biometric_hint
    BiometricStatus.NO_HARDWARE -> R.string.set_biometric_no_hardware
    BiometricStatus.NONE_ENROLLED -> R.string.set_biometric_none_enrolled
    BiometricStatus.UNAVAILABLE -> R.string.set_biometric_unavailable
}

@Composable
private fun autoLockLabel(timeout: AutoLockTimeout): String = stringResource(
    when (timeout) {
        AutoLockTimeout.IMMEDIATE -> R.string.set_auto_lock_immediately
        AutoLockTimeout.ONE_MINUTE -> R.string.set_auto_lock_one_minute
        AutoLockTimeout.FIVE_MINUTES -> R.string.set_auto_lock_five_minutes
    },
)

@Composable
internal fun appVersion(): String {
    val context = LocalContext.current
    return remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
}

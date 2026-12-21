package io.github.omii623.garaslog.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.ConfirmDialog
import io.github.omii623.garaslog.ui.theme.CashTheme
import java.security.SecureRandom
import java.util.Random

/** A PIN beállítása / módosítása / a zár kikapcsolása; [onDone] a végén (vagy megszakításkor) visszavisz. */
@Composable
fun PinSetupRoute(onDone: () -> Unit, viewModel: PinSetupViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    PinSetupScreen(
        state = state,
        actions = PinSetupActions(
            onBack = onDone,
            onDigit = viewModel::onDigit,
            onDelete = viewModel::onDelete,
            onBiometric = viewModel::onBiometric,
            onContinue = viewModel::onContinue,
            onConfirmDisable = viewModel::confirmDisable,
            onDismissDisable = viewModel::dismissDisable,
        ),
    )
}

data class PinSetupActions(
    val onBack: () -> Unit = {},
    val onDigit: (Int) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onBiometric: () -> Unit = {},
    val onContinue: () -> Unit = {},
    val onConfirmDisable: () -> Unit = {},
    val onDismissDisable: () -> Unit = {},
)

/**
 * Teljes képernyős PIN-beállítás (mockup 02, 03, 09): felső sáv, lépésjelző („1. LÉPÉS / 2”), lakat, cím, a közös
 * [PinPad] (a kevert billentyűzet beállítása itt is érvényes, lépésenként újrakeveredik), alul a „Tovább” gomb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinSetupScreen(state: PinSetupUiState, actions: PinSetupActions, random: Random = remember { SecureRandom() }) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        modifier = Modifier.testTag(TestTags.PIN_SETUP_SCREEN),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(state.mode.titleRes()), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PinSetupHeader(state)
                Spacer(Modifier.height(24.dp))
                // Lépésváltáskor új billentyűzet: kevert módban így minden lépés újrakeveredik.
                key(state.step) {
                    PinPad(
                        dotCount = state.dotCount,
                        enteredCount = state.enteredCount,
                        onDigit = actions.onDigit,
                        onDelete = actions.onDelete,
                        error = state.dotsError,
                        errorKey = state.errorKey,
                        enabled = state.keypadEnabled,
                        scrambled = state.scrambled,
                        random = random,
                        onBiometric = actions.onBiometric.takeIf { state.biometricAvailable && state.step == PinSetupStep.CURRENT },
                    ) {
                        PinSetupStatus(state)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            Button(
                onClick = actions.onContinue,
                enabled = state.canContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
                    .height(52.dp)
                    .testTag(TestTags.PIN_SETUP_CONTINUE),
            ) {
                Text(stringResource(R.string.pin_setup_continue), fontWeight = FontWeight.Bold)
            }
        }
    }
    if (state.confirmDisable) {
        ConfirmDialog(
            title = stringResource(R.string.pin_disable_confirm_title),
            text = stringResource(R.string.pin_disable_confirm_text),
            confirmLabel = stringResource(R.string.pin_disable_confirm),
            onConfirm = actions.onConfirmDisable,
            onDismiss = actions.onDismissDisable,
        )
    }
}

@Composable
private fun PinSetupHeader(state: PinSetupUiState) {
    Spacer(Modifier.height(8.dp))
    if (state.stepCount > 1) {
        Text(
            stringResource(R.string.pin_setup_step, state.stepNumber, state.stepCount),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(TestTags.PIN_SETUP_STEP),
        )
        Spacer(Modifier.height(16.dp))
    }
    Box(
        Modifier
            .size(60.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = HEADER_ICON_BACKGROUND_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
    }
    Spacer(Modifier.height(16.dp))
    val (title, subtitle) = state.texts()
    Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Spacer(Modifier.height(4.dp))
    Text(stringResource(subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** A pöttyök alatti sáv: hiba (piros), várakozás (narancs doboz) vagy a gyenge PIN figyelmeztetése (narancs). */
@Composable
private fun PinSetupStatus(state: PinSetupUiState) {
    val remaining = state.lockoutRemainingMillis
    val error = state.error
    when {
        remaining != null -> LockoutBox(remaining)
        error != null -> Text(
            text = when (error) {
                PinSetupError.Mismatch -> stringResource(R.string.pin_setup_mismatch)
                is PinSetupError.WrongPin -> error.remainingAttempts?.let {
                    pluralStringResource(R.plurals.lock_wrong_pin_remaining, it, it)
                } ?: stringResource(R.string.lock_wrong_pin)
                PinSetupError.Unavailable -> stringResource(R.string.pin_setup_unavailable)
            },
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .testTag(TestTags.PIN_SETUP_ERROR)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        state.weakPin -> Text(
            stringResource(R.string.pin_setup_weak),
            color = CashTheme.colors.warning,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .testTag(TestTags.PIN_SETUP_WEAK)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private fun PinSetupMode.titleRes(): Int = when (this) {
    PinSetupMode.CREATE -> R.string.pin_setup_title_create
    PinSetupMode.CHANGE -> R.string.pin_setup_title_change
    PinSetupMode.DISABLE -> R.string.pin_setup_title_disable
}

/** A lépés címe és alcíme. */
private fun PinSetupUiState.texts(): Pair<Int, Int> = when (step) {
    PinSetupStep.CURRENT -> R.string.pin_setup_current_title to
        if (mode == PinSetupMode.DISABLE) R.string.pin_setup_current_hint_disable else R.string.pin_setup_current_hint_change
    PinSetupStep.NEW -> R.string.pin_setup_new_title to R.string.pin_setup_new_hint
    PinSetupStep.CONFIRM -> R.string.pin_setup_confirm_title to R.string.pin_setup_confirm_hint
}

private const val HEADER_ICON_BACKGROUND_ALPHA = 0.12f

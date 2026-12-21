package io.github.omii623.garaslog.ui.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import java.security.SecureRandom
import java.util.Random

/**
 * Megerősítés érzékeny műveletek előtt (TERV 2.11): amíg a [viewModel] megerősítést vár, a [content] helyett a teljes
 * képernyős „Megerősítés” oldal látszik. A tartalom közben nem kompozícionálódik, de a mentett állapota (görgetés,
 * `rememberSaveable`) megmarad, mint az alkalmazászárnál. Sikeres megerősítés után az [onApproved] egyszer lefut a
 * művelettel; megszakításkor (nyíl / Vissza) nem.
 */
@Composable
fun ReauthGate(viewModel: ReauthViewModel, onApproved: (ReauthAction) -> Unit, content: @Composable () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnApproved by rememberUpdatedState(onApproved)
    val approved = state.approved
    LaunchedEffect(approved) {
        if (approved != null) {
            viewModel.approvalHandled()
            currentOnApproved(approved)
        }
    }
    val holder = rememberSaveableStateHolder()
    if (state.pending != null) {
        BackHandler(onBack = viewModel::cancel)
        ReauthScreen(
            state = state,
            actions = ReauthActions(
                onBack = viewModel::cancel,
                onDigit = viewModel::onDigit,
                onDelete = viewModel::onDelete,
                onBiometric = viewModel::onBiometric,
            ),
        )
    } else {
        holder.SaveableStateProvider(CONTENT_KEY) { content() }
    }
}

private const val CONTENT_KEY = "reauth_content"

data class ReauthActions(
    val onBack: () -> Unit = {},
    val onDigit: (Int) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onBiometric: () -> Unit = {},
)

/**
 * A „Megerősítés” oldal (mockup 11): felső sáv nyíllal, lakat, „Add meg a PIN-kódot”, alatta a művelet neve, a közös
 * [PinPad] (a kevert billentyűzet beállítása itt is érvényes) biometria gombbal. Elfelejtett PIN link itt nincs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReauthScreen(state: ReauthUiState, actions: ReauthActions, random: Random = remember { SecureRandom() }) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        modifier = Modifier.testTag(TestTags.REAUTH_SCREEN),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.reauth_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(32.dp))
            Box(
                Modifier
                    .size(60.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = HEADER_ICON_BACKGROUND_ALPHA), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.lock_prompt), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            state.pending?.let {
                Text(
                    stringResource(it.reasonRes()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(TestTags.REAUTH_REASON),
                )
            }
            Spacer(Modifier.height(24.dp))
            PinPad(
                dotCount = state.pinLength,
                enteredCount = state.enteredCount,
                onDigit = actions.onDigit,
                onDelete = actions.onDelete,
                error = state.error is LockError.WrongPin,
                errorKey = state.errorKey,
                enabled = state.keypadEnabled,
                scrambled = state.scrambled,
                random = random,
                onBiometric = actions.onBiometric.takeIf { state.biometricAvailable },
            ) {
                ReauthStatus(state)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** A pöttyök alatti sáv: hibás PIN (piros) vagy a várakozás narancs doboza. */
@Composable
private fun ReauthStatus(state: ReauthUiState) {
    val remaining = state.lockoutRemainingMillis
    val error = state.error
    when {
        remaining != null -> LockoutBox(remaining)
        error != null -> Text(
            text = when (error) {
                is LockError.WrongPin -> error.remainingAttempts?.let {
                    pluralStringResource(R.plurals.lock_wrong_pin_remaining, it, it)
                } ?: stringResource(R.string.lock_wrong_pin)
                LockError.Unavailable -> stringResource(R.string.reauth_pin_unavailable)
            },
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .testTag(TestTags.REAUTH_ERROR)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** A művelet neve az alcímben („A mentés fájlba írásához szükséges”). */
private fun ReauthAction.reasonRes(): Int = when (this) {
    ReauthAction.BACKUP_JSON -> R.string.reauth_reason_backup
    ReauthAction.EXPORT_CSV -> R.string.reauth_reason_csv
    ReauthAction.RESTORE -> R.string.reauth_reason_restore
    ReauthAction.RESET_DATA -> R.string.reauth_reason_reset
}

private const val HEADER_ICON_BACKGROUND_ALPHA = 0.12f

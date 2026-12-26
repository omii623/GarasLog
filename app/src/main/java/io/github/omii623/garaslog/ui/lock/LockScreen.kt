package io.github.omii623.garaslog.ui.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.ConfirmDialog
import io.github.omii623.garaslog.ui.settings.TypeToConfirmDialog
import io.github.omii623.garaslog.ui.theme.CashTheme
import java.security.SecureRandom
import java.util.Locale
import java.util.Random

/** A hibaüzenet a pöttyök alatt. */
sealed interface LockError {
    /** Hibás PIN; [remainingAttempts] csak akkor, ha ki kell írni (3 hiba után, TERV 2.2). */
    data class WrongPin(val remainingAttempts: Int?) : LockError

    /** A PIN nem ellenőrizhető (elveszett a Keystore-kulcs): csak az elfelejtett PIN útja marad. */
    data object Unavailable : LockError
}

/** Az elfelejtett PIN útja (TERV 2.3, mockup 08): párbeszédablak, képernyőzár nélkül a kétlépéses törlés-megerősítés. */
enum class ForgotPinStep { NONE, DIALOG, RESET_CONFIRM, RESET_TYPE_WORD }

/**
 * A zárolóképernyő állapota.
 *
 * @param enteredCount a beírt jegyek száma (maguk a jegyek a ViewModelben vannak, nem az állapotban)
 * @param errorKey minden hibás próbálkozásnál nő (rázás, rezgés, kevert módban újrakeverés)
 * @param lockoutRemainingMillis ha nem null, várakozás tart ennyi ideig: a billentyűzet le van tiltva
 * @param biometricAvailable a biometria be van kapcsolva és elérhető: ujjlenyomat-gomb a billentyűzeten
 * @param deviceSecure van-e a telefonon képernyőzár (az elfelejtett PIN párbeszédablak ehhez igazodik)
 * @param biometricInvalidatedNotice a PIN-es feloldás után: „új ujjlenyomatot adtak a telefonhoz” figyelmeztetés
 * @param resetting az „Összes adat törlése” fut (az elfelejtett PIN miatt)
 * @param loading a PIN hossza és a várakozás még töltődik: addig a billentyűzet le van tiltva (különben egy 6 jegyű PIN
 *   esetén az alapértelmezett 4 jegy után elküldené a félkész PIN-t)
 */
data class LockUiState(
    val pinLength: Int = DEFAULT_PIN_LENGTH,
    val enteredCount: Int = 0,
    val error: LockError? = null,
    val errorKey: Int = 0,
    val lockoutRemainingMillis: Long? = null,
    val verifying: Boolean = false,
    val scrambled: Boolean = false,
    val biometricAvailable: Boolean = false,
    val forgotStep: ForgotPinStep = ForgotPinStep.NONE,
    val deviceSecure: Boolean = false,
    val biometricInvalidatedNotice: Boolean = false,
    val resetting: Boolean = false,
    val loading: Boolean = false,
) {
    val keypadEnabled: Boolean
        get() = !loading && lockoutRemainingMillis == null && !verifying && !resetting && error != LockError.Unavailable

    companion object {
        const val DEFAULT_PIN_LENGTH = 4
    }
}

/**
 * A zárolóképernyő eseményei.
 *
 * @param onResetWithDeviceCredential az elfelejtett PIN párbeszédablak „Képernyőzár” gombja (ha van képernyőzár)
 * @param onResetDataNext képernyőzár nélkül az „Adatok törlése…”, majd a megerősítés „Tovább” gombja
 * @param onResetAllData a begépelt szóval megerősített törlés
 */
data class LockActions(
    val onDigit: (Int) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onBiometric: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onForgot: () -> Unit = {},
    val onForgotDismiss: () -> Unit = {},
    val onResetWithDeviceCredential: () -> Unit = {},
    val onResetDataNext: () -> Unit = {},
    val onResetAllData: () -> Unit = {},
    val onNoticeAcknowledged: () -> Unit = {},
)

/**
 * A zárolóképernyő (TERV 3. „Zárolóképernyő”, mockup 04–08, 10): a `CashApp` fölötti teljes képernyős réteg, nem
 * navigációs célpont. A Vissza gomb az appot a háttérbe küldi ([LockActions.onBack]).
 */
@Composable
fun LockScreen(
    state: LockUiState,
    actions: LockActions,
    modifier: Modifier = Modifier,
    random: Random = remember { SecureRandom() },
) {
    BackHandler(onBack = actions.onBack)
    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(TestTags.LOCK_SCREEN)
            .semantics { testTagsAsResourceId = true },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            LockHeader()
            Spacer(Modifier.height(32.dp))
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
                LockStatus(state)
            }
            Spacer(Modifier.height(32.dp))
            TextButton(onClick = actions.onForgot, enabled = !state.resetting, modifier = Modifier.testTag(TestTags.LOCK_FORGOT)) {
                Text(
                    stringResource(R.string.lock_forgot),
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    LockDialogs(state, actions)
}

/** Az elfelejtett PIN párbeszédablakai és a biometria érvénytelenné válásának figyelmeztetése. */
@Composable
private fun LockDialogs(state: LockUiState, actions: LockActions) {
    when (state.forgotStep) {
        ForgotPinStep.DIALOG -> ForgotPinDialog(state.deviceSecure, actions)
        ForgotPinStep.RESET_CONFIRM -> ConfirmDialog(
            title = stringResource(R.string.set_reset_title),
            text = stringResource(R.string.set_reset_text),
            confirmLabel = stringResource(R.string.set_reset_next),
            onConfirm = actions.onResetDataNext,
            onDismiss = actions.onForgotDismiss,
        )
        ForgotPinStep.RESET_TYPE_WORD -> TypeToConfirmDialog(
            word = stringResource(R.string.set_reset_word),
            onConfirm = actions.onResetAllData,
            onDismiss = actions.onForgotDismiss,
        )
        ForgotPinStep.NONE -> Unit
    }
    if (state.biometricInvalidatedNotice) {
        AlertDialog(
            onDismissRequest = actions.onNoticeAcknowledged,
            title = { Text(stringResource(R.string.lock_biometric_invalidated_title)) },
            text = { Text(stringResource(R.string.lock_biometric_invalidated_text)) },
            confirmButton = {
                TextButton(onClick = actions.onNoticeAcknowledged, modifier = Modifier.testTag(TestTags.LOCK_BIOMETRIC_NOTICE_OK)) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}

@Composable
private fun LockHeader() {
    Box(
        Modifier
            .size(68.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(36.dp))
    }
    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.lock_prompt), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A pöttyök alatti sáv: hibaüzenet vagy a várakozás doboza (a felolvasó magától bemondja: liveRegion). */
@Composable
private fun LockStatus(state: LockUiState) {
    val remaining = state.lockoutRemainingMillis
    val error = state.error
    when {
        remaining != null -> LockoutBox(remaining)
        error != null -> Text(
            text = when (error) {
                is LockError.WrongPin -> error.remainingAttempts?.let {
                    pluralStringResource(R.plurals.lock_wrong_pin_remaining, it, it)
                } ?: stringResource(R.string.lock_wrong_pin)
                LockError.Unavailable -> stringResource(R.string.lock_pin_unavailable)
            },
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .testTag(TestTags.LOCK_ERROR)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
internal fun LockoutBox(remainingMillis: Long) {
    val colors = CashTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.warningContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(TestTags.LOCK_LOCKOUT)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(R.string.lock_lockout_title), color = colors.warning, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.lock_lockout_retry, formatCountdown(remainingMillis)),
            color = colors.warning,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Elfelejtett PIN (mockup 08). Képernyőzárral: új PIN a telefon képernyőzárával, az adatok megmaradnak. Képernyőzár
 * nélkül: csak az összes adat törlése segít (a meglévő kétlépéses megerősítéssel), utána a mentés visszaállítható.
 */
@Composable
private fun ForgotPinDialog(deviceSecure: Boolean, actions: LockActions) {
    AlertDialog(
        onDismissRequest = actions.onForgotDismiss,
        title = { Text(stringResource(R.string.lock_forgot_title)) },
        text = { Text(stringResource(if (deviceSecure) R.string.lock_forgot_text else R.string.lock_forgot_text_no_device_lock)) },
        confirmButton = {
            if (deviceSecure) {
                TextButton(onClick = actions.onResetWithDeviceCredential, modifier = Modifier.testTag(TestTags.LOCK_FORGOT_DEVICE_CREDENTIAL)) {
                    Text(stringResource(R.string.lock_forgot_device_credential))
                }
            } else {
                TextButton(onClick = actions.onResetDataNext, modifier = Modifier.testTag(TestTags.LOCK_FORGOT_RESET)) {
                    Text(stringResource(R.string.lock_forgot_reset_data), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = actions.onForgotDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60

/** Visszaszámlálás „m:ss” alakban, felfelé kerekítve (0:28, majd a végén 0:01). */
fun formatCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0) + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    return String.format(Locale.ROOT, "%d:%02d", totalSeconds / SECONDS_PER_MINUTE, totalSeconds % SECONDS_PER_MINUTE)
}

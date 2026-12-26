package io.github.omii623.garaslog.ui.lock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import java.security.SecureRandom
import java.util.Random
import kotlin.math.roundToInt

/** A betűk sorának tagje (csak tesztekhez: a felolvasó elől el vannak rejtve). */
internal fun pinLettersTag(digit: Int) = "pin_letters_$digit"

private val KeySize = 64.dp
private val KeyGapH = 26.dp
private val KeyGapV = 12.dp
private val DotSize = 14.dp
private const val DISABLED_ALPHA = 0.4f
private const val SHAKE_OFFSET_DP = 12f
private const val SHAKE_STEP_MILLIS = 50

/**
 * Újrahasznosítható PIN-billentyűzet (zárolóképernyő, PIN beállítása, megerősítés): pöttyök, alattuk egy állapotsáv
 * ([status], pl. hibaüzenet vagy a várakozás doboza), majd a 3×4-es billentyűzet. A beírt jegyeket nem tárolja: a hívó
 * kapja meg őket ([onDigit]), és csak a darabszámot ([enteredCount]) adja vissza.
 *
 * @param dotCount hány pötty látszik (a PIN hossza)
 * @param error hibás állapot: piros pöttyök; az [errorKey] növelésekor a pöttyök megráznak és a telefon rezeg
 * @param errorKey minden hibás próbálkozásnál nő; kevert módban ekkor újrakeveredik a billentyűzet is
 * @param enabled letiltva a számok és a törlés nem nyomható (a biometria gomb igen)
 * @param scrambled kevert billentyűzet (TERV 2.10): a számok sorrendje megjelenéskor és minden hiba után véletlen, betűk nélkül
 * @param random a keveréshez (tesztben rögzített magú `Random`, élesben `SecureRandom`)
 * @param onBiometric ha nem null, bal alul ujjlenyomat-gomb jelenik meg
 */
@Composable
fun PinPad(
    dotCount: Int,
    enteredCount: Int,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    errorKey: Int = 0,
    enabled: Boolean = true,
    scrambled: Boolean = false,
    random: Random = remember { SecureRandom() },
    onBiometric: (() -> Unit)? = null,
    status: @Composable BoxScope.() -> Unit = {},
) {
    val order = remember(scrambled, errorKey) { if (scrambled) PinKeyOrder.scrambled(random) else PinKeyOrder.NORMAL }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PinDots(dotCount, enteredCount, error, errorKey)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
            content = status,
        )
        val rows = order.chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(KeyGapV)) {
            rows.take(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(KeyGapH)) {
                    row.forEach { digit -> DigitKey(digit, showLetters = !scrambled, enabled = enabled) { onDigit(digit) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(KeyGapH)) {
                if (onBiometric != null) BiometricKey(onBiometric) else Spacer(Modifier.size(KeySize))
                DigitKey(order.last(), showLetters = !scrambled, enabled = enabled) { onDigit(order.last()) }
                DeleteKey(enabled = enabled, onDelete)
            }
        }
    }
}

/** A pöttyök: annyi, amennyi jegyből a PIN áll; a beírtak kitöltve. Hibánál pirosak és megráznak. */
@Composable
private fun PinDots(dotCount: Int, enteredCount: Int, error: Boolean, errorKey: Int) {
    val shake = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(errorKey) {
        if (errorKey > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
            for (target in listOf(1f, -1f, 0.6f, -0.6f, 0f)) shake.animateTo(target, tween(SHAKE_STEP_MILLIS))
        }
    }
    val description = pluralStringResource(R.plurals.pin_dots_description, dotCount, enteredCount.coerceAtMost(dotCount), dotCount)
    val filled = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Row(
        modifier = Modifier
            .offset { IntOffset((shake.value * SHAKE_OFFSET_DP * density).roundToInt(), 0) }
            .testTag(TestTags.PIN_DOTS)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(dotCount) { index ->
            val isFilled = error || index < enteredCount
            Box(
                Modifier
                    .size(DotSize)
                    .then(
                        if (isFilled) {
                            Modifier.background(filled, CircleShape)
                        } else {
                            Modifier.border(BorderStroke(1.5.dp, outline), CircleShape)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun DigitKey(digit: Int, showLetters: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .size(KeySize)
            .testTag(TestTags.pinKey(digit)),
    ) {
        Column(
            Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(digit.toString(), fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurface)
            val letters = PinKeyOrder.letters(digit)
            if (showLetters && letters != null) {
                Text(
                    stringResource(letters),
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // A felolvasó csak a számjegyet mondja (a tag csak a tesztekhez marad).
                    modifier = Modifier.clearAndSetSemantics { testTag = pinLettersTag(digit) },
                )
            }
        }
    }
}

@Composable
private fun BiometricKey(onClick: () -> Unit) {
    val description = stringResource(R.string.pin_key_biometric)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        modifier = Modifier
            .size(KeySize)
            .testTag(TestTags.PIN_BIOMETRIC)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        }
    }
}

@Composable
private fun DeleteKey(enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier
            .size(KeySize)
            .testTag(TestTags.PIN_DELETE),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.AutoMirrored.Outlined.Backspace,
                contentDescription = stringResource(R.string.pin_key_delete),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
            )
        }
    }
}

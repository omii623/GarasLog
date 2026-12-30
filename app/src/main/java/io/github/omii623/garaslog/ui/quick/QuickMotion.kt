package io.github.omii623.garaslog.ui.quick

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Legfeljebb ennyit várunk arra, hogy a rendszer a helyére tegye az ablakot; nem minden eszköz szól. */
private const val WINDOW_WAIT_MILLIS = 400L

private const val SCRIM_ALPHA = 0.5f
private const val SCRIM_IN_MILLIS = 150
private const val SLIDE_IN_MILLIS = 280
private const val FADE_IN_MILLIS = 150
private const val CLOSE_MILLIS = 200
private const val FADE_OUT_MILLIS = 120
private const val SWAP_MILLIS = 220

/** A vissza-gesztus végén ennyivel lejjebb van a lap (a magassága arányában), és ennyivel világosabb a háttér. */
private const val BACK_SHEET_SHIFT = 0.15f
private const val BACK_SCRIM_SHIFT = 0.3f

/**
 * A kis ablak nyitó és záró animációjának állapota. Az Activity tartja, hogy a zárolás, a betöltés és a tartalom közös
 * animáción osztozzon; a mozgást a [QuickMotionHost] hajtja.
 *
 * @param animated ha a telefonon ki vannak kapcsolva az animációk, minden azonnal megjelenik és bezárul
 * @param settled az ablak már nyitva volt (forgatás, témaváltás): a nyitás ne játszódjon le újra
 */
@Stable
internal class QuickMotion(val animated: Boolean, settled: Boolean = false) {
    private val scrim = Animatable(if (settled || !animated) 1f else 0f)
    private val sheet = Animatable(if (settled || !animated) 1f else 0f)

    /** Az „Animáció nélküli mód” beállítás; `null`, amíg nem ismert: a lap addig vár, különben rossz animációval indulna. */
    var noMotion: Boolean? by mutableStateOf(null)

    private var hasContent by mutableStateOf(settled)

    /** A kezdőképernyő a gombtól nagyítva nyitja az ablakot: amíg nincs a helyén, a sötétítésnek látszana a széle. */
    private var windowReady by mutableStateOf(settled)

    var isClosing by mutableStateOf(false)
        private set

    /** Elindulhat-e a lap: van mit mutatni, és tudjuk, hogyan. */
    val canEnter: Boolean get() = windowReady && hasContent && noMotion != null

    /** 0: nincs sötétítés, 1: teljes. Csak rajzoláskor olvassuk, hogy ne kelljen képkockánként újrakomponálni. */
    val scrimFraction: Float get() = scrim.value

    /** 0: a lap még nem látszik, 1: a helyén van. */
    val sheetFraction: Float get() = sheet.value

    fun onWindowReady() {
        windowReady = true
    }

    fun onContent() {
        hasContent = true
    }

    /** Többször is hívható; az ablak a záró animáció végén, egyszer záródik be. */
    fun close() {
        isClosing = true
    }

    /** Újabb koppintás a widgeten, miközben az ablak épp záródik: maradjon nyitva. */
    fun reopen() {
        isClosing = false
    }

    suspend fun showScrim() {
        withTimeoutOrNull(WINDOW_WAIT_MILLIS) { snapshotFlow { windowReady }.first { it } }
        windowReady = true
        if (animated) scrim.animateTo(1f, tween(SCRIM_IN_MILLIS, easing = LinearEasing)) else scrim.snapTo(1f)
    }

    suspend fun showSheet() {
        if (!animated) {
            sheet.snapTo(1f)
            return
        }
        val fades = noMotion == true
        sheet.animateTo(1f, tween(if (fades) FADE_IN_MILLIS else SLIDE_IN_MILLIS, easing = if (fades) LinearEasing else LinearOutSlowInEasing))
    }

    suspend fun hide() {
        if (!animated) {
            // Kirajzolva is üres legyen az ablak, különben a rendszer a lappal és a sötétítéssel együtt csúsztatná ki.
            sheet.snapTo(0f)
            scrim.snapTo(0f)
            repeat(2) { withFrameNanos {} }
            return
        }
        val fades = noMotion == true
        coroutineScope {
            launch { scrim.animateTo(0f, tween(CLOSE_MILLIS, easing = LinearEasing)) }
            launch { sheet.animateTo(0f, tween(if (fades) FADE_OUT_MILLIS else CLOSE_MILLIS, easing = if (fades) LinearEasing else FastOutLinearInEasing)) }
        }
    }

    /** A lap követi az ujjat; [progress] a gesztus állása (0–1), [from] a lap helye a gesztus kezdetén. */
    suspend fun followBack(progress: Float, from: Float) {
        if (!animated || noMotion != false || isClosing) return
        sheet.snapTo(from * (1f - BACK_SHEET_SHIFT * progress))
        scrim.snapTo(1f - BACK_SCRIM_SHIFT * progress)
    }

    /** Megszakított vissza-gesztus után minden visszaugrik a helyére. */
    suspend fun springBack() {
        if (!animated || isClosing) return
        coroutineScope {
            launch { scrim.animateTo(1f) }
            if (canEnter) launch { sheet.animateTo(1f) }
        }
    }
}

/** Alapból minden a helyén van és semmi nem mozog: így egy képernyő magában (teszt, képernyőkép) is teljesen látszik. */
internal val LocalQuickMotion = staticCompositionLocalOf { QuickMotion(animated = false, settled = true) }

/** Lejátssza a [motion] nyitó és záró animációját, és kezeli a vissza-gesztust. [onClosed]: a záró animáció véget ért. */
@Composable
internal fun QuickMotionHost(motion: QuickMotion, onClosed: () -> Unit, content: @Composable () -> Unit) {
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(motion, motion.isClosing) {
        if (motion.isClosing) {
            motion.hide()
            // Az utolsó képkockában még érkezhetett új koppintás a widgetről.
            if (motion.isClosing) closed()
        } else {
            motion.showScrim()
        }
    }
    LaunchedEffect(motion, motion.isClosing, motion.canEnter) {
        if (!motion.isClosing && motion.canEnter) motion.showSheet()
    }

    // Külön scope: a megszakított gesztus coroutine-ja már nem tud animálni.
    val scope = rememberCoroutineScope()
    PredictiveBackHandler { events ->
        try {
            val from = motion.sheetFraction
            events.collect { motion.followBack(it.progress, from) }
            motion.close()
        } catch (e: CancellationException) {
            scope.launch { motion.springBack() }
            throw e
        }
    }

    CompositionLocalProvider(LocalQuickMotion provides motion) {
        Box(
            Modifier.fillMaxSize()
                .onPreviewKeyEvent { motion.isClosing }
                .pointerInput(motion) {
                    // Záródás közben a lap már nem fogad koppintást.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (motion.isClosing) event.changes.forEach { it.consume() }
                        }
                    }
                },
        ) { content() }
    }
}

/** Az ablak tartalma, amely a [LocalQuickMotion] szerint úszik vagy tűnik be; a megjelenése indítja a nyitó animációt. */
@Composable
internal fun QuickEntrance(content: @Composable () -> Unit) {
    val motion = LocalQuickMotion.current
    LaunchedEffect(motion) { motion.onContent() }
    Box(
        Modifier.graphicsLayer {
            if (motion.noMotion == true) {
                alpha = motion.sheetFraction
            } else {
                translationY = (1f - motion.sheetFraction) * size.height
            }
        },
        contentAlignment = Alignment.BottomCenter,
    ) { content() }
}

internal fun Modifier.quickScrim(motion: QuickMotion): Modifier = drawBehind { drawRect(Color.Black, alpha = SCRIM_ALPHA * motion.scrimFraction) }

/** Az űrlap és a „Mentve” kártya váltása: a lap összemegy (vagy visszanő), animáció nélküli módban csak áttűnik. */
internal fun AnimatedContentTransitionScope<*>.quickSwap(motion: QuickMotion): ContentTransform {
    if (!motion.animated) return EnterTransition.None togetherWith ExitTransition.None using null
    val size = if (motion.noMotion == true) null else SizeTransform { _, _ -> tween(SWAP_MILLIS) }
    return fadeIn(tween(SWAP_MILLIS)) togetherWith fadeOut(tween(SWAP_MILLIS)) using size
}

/** Feloldás után a zárolóképernyő a már kész tartalom fölött tűnik el. */
internal fun quickLockExit(motion: QuickMotion): ExitTransition = if (motion.animated) fadeOut(tween(FADE_IN_MILLIS)) else ExitTransition.None

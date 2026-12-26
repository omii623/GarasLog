package io.github.omii623.garaslog.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavBackStackEntry

/**
 * Az app egységes képernyőváltásai.
 *
 * A Navigation Compose alapértelmezése 700 ms-os áttűnés, a prediktív vissza-gesztusnál pedig
 * a távozó oldalt a közepe felé 70%-ra zsugorítja – ez a „középre ugrik, úgy tűnik el” élmény.
 * Helyette:
 * - mélyebb oldal megnyitása: az új oldal jobbról becsúszik, az előző kissé balra húzódik;
 * - visszalépés (gomb, felső nyíl, gesztus): ennek a tükörképe – a gesztus ezt az animációt
 *   „tekeri” az ujj után, a kép nem zsugorodik és nem ugrik középre;
 * - az alsó sáv fő oldalai között: rövid áttűnés, mert ezek egy szinten vannak.
 */
internal object NavTransitions {

    private const val SLIDE_MS = 300
    private const val FADE_OUT_MS = 90
    private const val FADE_IN_MS = 210

    /** Az alatta lévő oldal ennyit mozdul (a szélesség hányada) – „parallax”, nem teljes csúszás. */
    private const val UNDERLAY_SHIFT_DIVISOR = 4

    /** Két fő (alsó sávos) oldal közti váltás-e: ott nincs mélység, így nincs oldalirányú csúszás. */
    fun isTopLevelSwitch(fromRoute: String?, toRoute: String?): Boolean =
        fromRoute in topLevelRoutes && toRoute in topLevelRoutes

    private val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet()

    private val AnimatedContentTransitionScope<NavBackStackEntry>.isTopLevelSwitch: Boolean
        get() = isTopLevelSwitch(initialState.destination.route, targetState.destination.route)

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTopLevelSwitch) {
            fadeThroughIn()
        } else {
            slideIntoContainer(SlideDirection.Start, tween(SLIDE_MS, easing = FastOutSlowInEasing))
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTopLevelSwitch) {
            fadeThroughOut()
        } else {
            slideOutOfContainer(
                SlideDirection.Start,
                tween(SLIDE_MS, easing = FastOutSlowInEasing),
                targetOffset = { it / UNDERLAY_SHIFT_DIVISOR },
            )
        }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTopLevelSwitch) {
            fadeThroughIn()
        } else {
            slideIntoContainer(
                SlideDirection.End,
                tween(SLIDE_MS, easing = FastOutSlowInEasing),
                initialOffset = { it / UNDERLAY_SHIFT_DIVISOR },
            )
        }
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTopLevelSwitch) {
            fadeThroughOut()
        } else {
            slideOutOfContainer(SlideDirection.End, tween(SLIDE_MS, easing = FastOutSlowInEasing))
        }
    }

    /** A prediktív gesztus ugyanazt a visszalépést „tekeri”, mint a gomb – nincs külön zsugorítás. */
    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { popEnter() }

    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { popExit() }

    private fun fadeThroughIn(): EnterTransition =
        fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS, easing = LinearOutSlowInEasing))

    private fun fadeThroughOut(): ExitTransition = fadeOut(tween(FADE_OUT_MS, easing = FastOutSlowInEasing))
}

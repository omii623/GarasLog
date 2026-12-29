package io.github.omii623.garaslog.domain.quick

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * A gyors rögzítés saját billentyűzetén beírt összeg. A [text] mindig szabályos: nincs vezető nulla, legfeljebb egy
 * tizedesvessző, és korlátozott számú tizedesjegy; a hibás billentyűnek egyszerűen nincs hatása.
 *
 * Tizedes nélküli pénznemnél (forint) is beírható két tizedes: a [minor] egészre kerekít, és az [isRounded] jelzi, hogy a
 * rögzített összeg más lesz, mint a beírt.
 */
data class QuickAmount(val decimals: Int, val text: String = "") {

    private val exact: BigDecimal get() = text.removeSuffix(COMMA).replace(COMMA, ".").toBigDecimalOrNull() ?: BigDecimal.ZERO

    private val rounded: BigDecimal get() = exact.setScale(decimals, RoundingMode.HALF_UP)

    private val typedDecimals: Int get() = maxOf(decimals, MIN_TYPED_DECIMALS)

    /** Legkisebb egységben, a pénznem tizedeseire kerekítve; `null`, ha még nincs pozitív összeg. */
    val minor: Long? get() = rounded.movePointRight(decimals).longValueExact().takeIf { it > 0 }

    /** A [minor] nem pontosan a beírt összeg. */
    val isRounded: Boolean get() = rounded.compareTo(exact) != 0

    /** Számjegyek: „7”, „00” vagy „000”. Ami nem fér el (hossz, tizedesjegyek), kimarad. */
    fun digits(digits: String): QuickAmount = digits.fold(this) { amount, digit -> amount.digit(digit) }

    private fun digit(digit: Char): QuickAmount {
        val (whole, fraction) = parts()
        return when {
            fraction != null -> if (fraction.length < typedDecimals) copy(text = text + digit) else this
            whole == "0" || whole.isEmpty() -> copy(text = if (digit == '0' && whole.isEmpty()) "" else digit.toString())
            whole.length < MAX_WHOLE_DIGITS -> copy(text = text + digit)
            else -> this
        }
    }

    /** Tizedesvessző (egy lehet). */
    fun comma(): QuickAmount = if (COMMA in text) this else copy(text = text.ifEmpty { "0" } + COMMA)

    fun backspace(): QuickAmount = copy(text = text.dropLast(1).let { if (it == "0") "" else it })

    /** Másik pénznem (számlaváltás): a beírt szám marad, legfeljebb a be sem írható tizedesjegyek maradnak el. */
    fun withDecimals(newDecimals: Int): QuickAmount {
        val (whole, fraction) = parts()
        val limit = maxOf(newDecimals, MIN_TYPED_DECIMALS)
        return QuickAmount(newDecimals, if (fraction == null) whole else whole + COMMA + fraction.take(limit))
    }

    /** Megjelenítéshez: ezres tagolás, a félig beírt tizedes is látszik („1 250,5”). */
    fun display(): String {
        val (whole, fraction) = parts()
        val grouped = whole.ifEmpty { "0" }.reversed().chunked(GROUP).joinToString(NBSP).reversed()
        return if (fraction == null) grouped else grouped + COMMA + fraction
    }

    private fun parts(): Pair<String, String?> =
        text.substringBefore(COMMA) to if (COMMA in text) text.substringAfter(COMMA) else null

    private companion object {
        const val COMMA = ","
        const val NBSP = "\u00A0"
        const val GROUP = 3
        const val MIN_TYPED_DECIMALS = 2

        /** 999 milliárd: elírásnál se lehessen értelmetlenül nagy összeget rögzíteni. */
        const val MAX_WHOLE_DIGITS = 12
    }
}

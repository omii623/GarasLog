package io.github.omii623.garaslog.domain.quick

import io.github.omii623.garaslog.domain.money.AmountParser

/**
 * A gyors rögzítés saját billentyűzetén beírt összeg. A [text] mindig szabályos: nincs vezető nulla, legfeljebb egy
 * tizedesvessző, és legfeljebb [decimals] tizedesjegy; a hibás billentyűnek egyszerűen nincs hatása.
 */
data class QuickAmount(val decimals: Int, val text: String = "") {

    /** Legkisebb egységben; `null`, ha még nincs pozitív összeg. */
    val minor: Long? get() = AmountParser.parseAmount(text.removeSuffix(COMMA), decimals)

    /** Számjegyek: „7”, „00” vagy „000”. Ami nem fér el (hossz, tizedesjegyek), kimarad. */
    fun digits(digits: String): QuickAmount = digits.fold(this) { amount, digit -> amount.digit(digit) }

    private fun digit(digit: Char): QuickAmount {
        val (whole, fraction) = parts()
        return when {
            fraction != null -> if (fraction.length < decimals) copy(text = text + digit) else this
            whole == "0" || whole.isEmpty() -> copy(text = if (digit == '0' && whole.isEmpty()) "" else digit.toString())
            whole.length < MAX_WHOLE_DIGITS -> copy(text = text + digit)
            else -> this
        }
    }

    /** Tizedesvessző (tizedes nélküli pénznemnél nincs hatása). */
    fun comma(): QuickAmount = if (decimals == 0 || COMMA in text) this else copy(text = text.ifEmpty { "0" } + COMMA)

    fun backspace(): QuickAmount = copy(text = text.dropLast(1).let { if (it == "0") "" else it })

    /** Másik pénznem (számlaváltás): a fölösleges tizedesjegyek elmaradnak. */
    fun withDecimals(newDecimals: Int): QuickAmount {
        val (whole, fraction) = parts()
        val kept = if (newDecimals == 0) null else fraction?.take(newDecimals)
        val newText = if (kept == null) whole else whole + COMMA + kept
        return QuickAmount(newDecimals, if (newText == "0") "" else newText)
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

        /** 999 milliárd: elírásnál se lehessen értelmetlenül nagy összeget rögzíteni. */
        const val MAX_WHOLE_DIGITS = 12
    }
}

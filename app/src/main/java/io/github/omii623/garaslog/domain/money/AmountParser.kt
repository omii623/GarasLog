package io.github.omii623.garaslog.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

/** Felhasználó által beírt összegek / árfolyamok értelmezése. */
object AmountParser {

    /** Ezen kívül az árfolyam (vagy a fordítottja) már nem számolható értelmesen. */
    private const val MIN_RATE = 1e-9
    private const val MAX_RATE = 1e9

    private const val NBSP = ' '
    private const val UNICODE_MINUS = '−'

    /** Szabályos ezres tagolás, végig ugyanazzal a jellel: „12.500”, „1,234,567”. */
    private val GROUPED = Regex("""\d{1,3}(\.\d{3})+|\d{1,3}(,\d{3})+""")

    /**
     * Összeg → legkisebb egység. `null`, ha érvénytelen, nem pozitív,
     * vagy több tizedesjegy van benne, mint amit a pénznem enged.
     *
     * - Szóközök (sima és nem törhető) elhagyva: „12 500” → 12500
     * - Tizedes nélküli pénznemnél (HUF, RSD) a „.” és „,” ezres tagolás, de csak szabályos hármas csoportokkal:
     *   „12.500” → 12500; „1500,50” és „12,5” érvénytelen (nem 150050, illetve 125)
     * - Tizedes pénznemnél a „,” és a „.” is tizedesjel: „250,63” = „250.63”; az ezres tagolásnak látszó „1.000”
     *   érvénytelen (nem 1,00)
     */
    fun parseAmount(text: String, decimals: Int): Long? =
        parseUnsigned(text, decimals)?.takeIf { it > 0 }

    /**
     * Előjeles összeg (pl. kezdő egyenleg): üres → 0, a „-” / „−” előjel és a 0 is megengedett.
     * `null`, ha érvénytelen.
     */
    fun parseSignedAmount(text: String, decimals: Int): Long? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        val negative = trimmed.startsWith('-') || trimmed.startsWith(UNICODE_MINUS)
        val value = parseUnsigned(if (negative) trimmed.drop(1) else trimmed, decimals) ?: return null
        return if (negative) -value else value
    }

    /** Nem negatív összeg (a 0 is) → legkisebb egység; `null`, ha érvénytelen. */
    private fun parseUnsigned(text: String, decimals: Int): Long? {
        val cleaned = text.filterNot { it.isWhitespace() || it == NBSP }
        if (cleaned.isEmpty()) return null
        val normalized = when {
            decimals > 0 -> cleaned.replace(',', '.')
            GROUPED.matches(cleaned) -> cleaned.filter { it.isDigit() }
            else -> cleaned
        }
        if (normalized.count { it == '.' } > 1) return null
        // Csak számjegyek és legfeljebb egy pont (pl. „1e30” tudományos alak nem).
        if (!normalized.all { it.isDigit() || it == '.' }) return null
        val value = normalized.toBigDecimalOrNull() ?: return null
        // A beírt tizedesjegyek számítanak, a záró nullák is: az „1.000” € így hiba, nem 1,00 €.
        if (value.scale() > decimals) return null
        // Túl nagy szám (nem fér el Long-ban) → érvénytelen, nem összeomlás.
        return runCatching { value.movePointRight(decimals).longValueExact() }.getOrNull()
    }

    /** Árfolyam („399,5” vagy „399.5”) → Double; `null`, ha nem szám, vagy az ésszerű tartományon kívül esik. */
    fun parseRate(text: String): Double? = text.trim().replace(',', '.')
        .takeIf { t -> t.all { it.isDigit() || it == '.' } } // „1e30” tudományos alak nem
        ?.toBigDecimalOrNull()?.toDouble()?.takeIf { it in MIN_RATE..MAX_RATE }

    /** Szerkeszthető szöveg egy legkisebb egységben tárolt összegből (pl. 25063, 2 → „250,63”). */
    fun toEditText(amountMinor: Long, decimals: Int): String =
        BigDecimal.valueOf(amountMinor, decimals).toPlainString().replace('.', ',')

    /** Árfolyam szerkeszthető szövegként, legfeljebb 4 tizedessel, felesleges nullák nélkül. */
    fun rateToEditText(rate: Double): String =
        BigDecimal.valueOf(rate).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')
}

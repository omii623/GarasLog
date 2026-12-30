package io.github.omii623.garaslog.ui.reconcile

import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.money.AmountParser
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.domain.reconcile.ReconcileCalculator
import io.github.omii623.garaslog.ui.home.HomeViewModel

/** Az egy- és a többszámlás egyeztetés közös szabályai. */
internal object ReconcileFormat {

    /** A beírt tényleges egyenleg, ha az [expectedMinor] nyilvántartott egyenleggel összevethető. Az üres mező nem 0, hanem hiányzó érték. */
    fun parseActual(text: String, currency: Currency, expectedMinor: Long): Long? {
        if (text.none { it.isDigit() } || !ReconcileCalculator.isComparable(expectedMinor)) return null
        return AmountParser.parseSignedAmount(text, currency.decimals)?.takeIf(ReconcileCalculator::isAcceptable)
    }

    /** Nincs beírva semmi (az árva előjel még nem számít). */
    fun isBlank(text: String): Boolean = text.all { it.isWhitespace() || it == '-' || it == '−' }

    /** Van valami beírva, de nem érvényes összeg. */
    fun isInvalid(text: String, currency: Currency, expectedMinor: Long): Boolean =
        !isBlank(text) && parseActual(text, currency, expectedMinor) == null

    /** A „±” gomb: nem minden számbillentyűzeten van mínusz. */
    fun toggleSign(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.startsWith('-') || trimmed.startsWith('−')) trimmed.drop(1) else "−$trimmed"
    }

    fun money(minor: Long, currency: Currency, hidden: Boolean = false, plus: Boolean = false): String =
        if (hidden) HomeViewModel.MASK else MoneyFormatter.format(minor, currency, plus)

    fun direction(differenceMinor: Long, hidden: Boolean): DiffDirection = when {
        differenceMinor == 0L -> DiffDirection.MATCH
        hidden -> DiffDirection.HIDDEN
        differenceMinor < 0 -> DiffDirection.LESS
        else -> DiffDirection.MORE
    }
}

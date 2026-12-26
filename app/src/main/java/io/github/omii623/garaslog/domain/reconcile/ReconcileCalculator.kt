package io.github.omii623.garaslog.domain.reconcile

/** Egy tétel hatása a számlára az egyeztetés rendezésekor. */
enum class SettleKind {
    EXPENSE,
    INCOME,

    /** Átvezetés erről a számláról egy másikra. */
    TRANSFER_OUT,

    /** Átvezetés egy másik számláról erre. */
    TRANSFER_IN,
    ;

    val isIncoming: Boolean get() = this == INCOME || this == TRANSFER_IN
    val isTransfer: Boolean get() = this == TRANSFER_OUT || this == TRANSFER_IN
}

/**
 * Egyenleg-egyeztetés számításai. Minden összeg a számla pénznemében, a legkisebb egységben van.
 * Androidtól független, unit tesztelt.
 */
object ReconcileCalculator {

    /** Ennél nagyobb összeget nem fogadunk el (elírás); így a különbségek és összegek biztosan elférnek a Long-ban. */
    const val MAX_AMOUNT_MINOR = 1_000_000_000_000_000L

    private const val MAX_EXPECTED_MINOR = Long.MAX_VALUE / 2

    fun isAcceptable(amountMinor: Long): Boolean = amountMinor in -MAX_AMOUNT_MINOR..MAX_AMOUNT_MINOR

    /** A nyilvántartott egyenleggel lehet-e számolni: ezen túl az eltérés és a maradék már nem férne el a Long-ban. */
    fun isComparable(expectedMinor: Long): Boolean = expectedMinor in -MAX_EXPECTED_MINOR..MAX_EXPECTED_MINOR

    /** Eltérés: negatív, ha kevesebb van a számlán a nyilvántartottnál. */
    fun difference(expectedMinor: Long, actualMinor: Long): Long = Math.subtractExact(actualMinor, expectedMinor)

    /** Egy (pozitív összegű) tétel előjeles hatása a számlára. */
    fun effect(kind: SettleKind, amountMinor: Long): Long = if (kind.isIncoming) amountMinor else -amountMinor

    /** A tételek után megmaradó, megmagyarázatlan eltérés; ebből lesz a korrekció. Előjelet is válthat. */
    fun remaining(differenceMinor: Long, effects: List<Long>): Long =
        effects.fold(differenceMinor) { rest, effect -> Math.subtractExact(rest, effect) }

    /** Az eltérés megmagyarázott része 0..1 között (a haladásjelzőhöz). */
    fun progress(differenceMinor: Long, remainingMinor: Long): Float = when {
        remainingMinor == 0L -> 1f
        differenceMinor == 0L || (remainingMinor < 0) != (differenceMinor < 0) -> 0f
        else -> (1.0 - remainingMinor.toDouble() / differenceMinor).coerceIn(0.0, 1.0).toFloat()
    }
}

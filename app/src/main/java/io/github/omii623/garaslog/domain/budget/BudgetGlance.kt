package io.github.omii623.garaslog.domain.budget

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil

/** Egy keret állása egy pillantásra (a widgethez). */
data class BudgetGlance(
    /** Az elköltött rész. 100 csak pontosan elfogyott, 100 fölötti csak túllépett keretnél. */
    val percent: Int,
    /** A maradék; túllépésnél negatív. */
    val leftMinor: Long,
    /** Hány nap van még a hónapból, a mai is. */
    val daysLeft: Int,
    /** Ennyi jut egy napra; nincs, ha a keret elfogyott. */
    val perDayMinor: Long?,
) {
    companion object {
        fun of(status: BudgetCalculator.Status, today: LocalDate): BudgetGlance {
            val left = status.limitMinor - status.spentMinor
            val percent = if (status.limitMinor > 0) status.spentMinor * PERCENT / status.limitMinor else 0.0
            val daysLeft = YearMonth.from(today).lengthOfMonth() - today.dayOfMonth + 1
            return BudgetGlance(
                // Kerekítve a 99,6% már 100-nak, a 100,2% még 100-nak látszana.
                percent = (if (status.level == BudgetCalculator.Level.OVER) ceil(percent) else percent).toInt().coerceAtLeast(0),
                leftMinor = left,
                daysLeft = daysLeft,
                perDayMinor = (left / daysLeft).takeIf { it > 0 },
            )
        }

        private const val PERCENT = 100.0
    }
}

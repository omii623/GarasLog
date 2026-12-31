package io.github.omii623.garaslog.domain.budget

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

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
            val daysLeft = YearMonth.from(today).lengthOfMonth() - today.dayOfMonth + 1
            return BudgetGlance(
                percent = percent(status),
                leftMinor = left,
                daysLeft = daysLeft,
                perDayMinor = (left / daysLeft).takeIf { it > 0 },
            )
        }

        /** Pontosan számol, és túllépésnél felfelé kerekít: különben a 99,6% már 100-nak, a 100,2% még 100-nak látszana. */
        private fun percent(status: BudgetCalculator.Status): Int {
            if (status.limitMinor <= 0) return 0
            val rounding = if (status.spentMinor > status.limitMinor) RoundingMode.CEILING else RoundingMode.DOWN
            return BigDecimal(status.spentMinor).movePointRight(2).divide(BigDecimal(status.limitMinor), 0, rounding)
                .coerceIn(BigDecimal.ZERO, BigDecimal(Int.MAX_VALUE)).toInt()
        }
    }
}

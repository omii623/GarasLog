package io.github.omii623.garaslog.domain.recurring

import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Egy létrejött, még el nem bírált tétel. [date] az, ami számít (elhalasztásnál az új nap), [dueDate] az eredeti esedékesség. */
data class PendingDue<T>(val ruleId: Long, val dueDate: LocalDate, val date: LocalDate, val item: T)

/** Egy szabály ütemezése, a [Recurrence] szerint. */
data class RuleDue<T>(
    val ruleId: Long,
    val startDate: LocalDate,
    val frequency: RecurrenceFrequency,
    val interval: Int,
    val nextDueDate: LocalDate,
    val endDate: LocalDate?,
    val isActive: Boolean,
    val item: T,
)

data class DueItem<T>(val date: LocalDate, val item: T)

/**
 * @param waiting jóváhagyásra vár: ma vagy korábban esedékes
 * @param soon a következő [DueItems.SOON_DAYS] napban esedékes (a mai nélkül)
 * @param items dátum szerint: a várók és az elhalasztottak mind, a szabályokból csak a következő alkalom
 */
data class DueOverview<T>(val waiting: Int, val soon: Int, val items: List<DueItem<T>>)

/** Mi vár jóváhagyásra, és mi következik. */
object DueItems {
    const val SOON_DAYS = 7

    fun <T> overview(pending: List<PendingDue<T>>, rules: List<RuleDue<T>>, today: LocalDate): DueOverview<T> {
        val lastSoon = today.plusDays(SOON_DAYS.toLong())
        val created = pending.map { it.ruleId to it.dueDate }.toSet()
        val upcoming = rules.filter { it.isActive }.map { rule -> rule to rule.occurrencesAfter(today).filter { (rule.ruleId to it) !in created } }
        val items = pending.map { DueItem(it.date, it.item) } +
            upcoming.mapNotNull { (rule, dates) -> dates.firstOrNull()?.let { DueItem(it, rule.item) } }
        return DueOverview(
            waiting = pending.count { !it.date.isAfter(today) },
            soon = pending.count { it.date.isAfter(today) && !it.date.isAfter(lastSoon) } +
                upcoming.sumOf { (_, dates) -> dates.takeWhile { !it.isAfter(lastSoon) }.count() },
            items = items.sortedBy { it.date },
        )
    }

    /**
     * Csak a [today] utáni alkalmak. A korábbiakból már van függő tétel, vagy a felhasználó elbírálta: a banki hitel szabálya
     * átmenetileg egy kihagyott részletre is visszaállhat, az nem vár jóváhagyásra.
     */
    private fun RuleDue<*>.occurrencesAfter(today: LocalDate): Sequence<LocalDate> =
        generateSequence(Recurrence.firstOnOrAfter(startDate, frequency, interval, maxOf(nextDueDate, today.plusDays(1)))) {
            Recurrence.nextAfter(startDate, frequency, interval, it)
        }.takeWhile { endDate == null || !it.isAfter(endDate) }
}

/** Mikor esedékes, a mai naphoz képest: ez dönti el a szövegét. */
sealed interface DueWhen {
    /** @param days legalább 1; az 1 a tegnapi */
    data class Overdue(val days: Int) : DueWhen
    data object Today : DueWhen
    data object Tomorrow : DueWhen

    /** @param days legalább 2 */
    data class Later(val date: LocalDate, val days: Int) : DueWhen

    val isUrgent: Boolean get() = this is Overdue || this is Today

    companion object {
        fun of(date: LocalDate, today: LocalDate): DueWhen {
            val days = ChronoUnit.DAYS.between(today, date).toInt()
            return when {
                days < 0 -> Overdue(-days)
                days == 0 -> Today
                days == 1 -> Tomorrow
                else -> Later(date, days)
            }
        }
    }
}

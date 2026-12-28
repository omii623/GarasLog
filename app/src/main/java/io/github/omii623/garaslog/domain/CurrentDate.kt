package io.github.omii623.garaslog.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Legfeljebb ennyi időnként újranézzük a dátumot, hogy az átállított óra vagy időzóna is számítson. */
private val MAX_WAIT: Duration = Duration.ofHours(1)

/**
 * A mai nap; éjfélkor magától az újra vált. Minden feliratkozáskor friss: a képernyőre visszatérve akkor is a valódi
 * nap látszik, ha a telefon közben aludt (olyankor a várakozás is áll).
 */
fun currentDateFlow(now: () -> LocalDateTime = LocalDateTime::now): Flow<LocalDate> = flow {
    while (true) {
        val time = now()
        emit(time.toLocalDate())
        val untilMidnight = Duration.between(time, time.toLocalDate().plusDays(1).atStartOfDay())
        delay(minOf(untilMidnight, MAX_WAIT).toMillis() + 1)
    }
}.distinctUntilChanged()

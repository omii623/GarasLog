package io.github.omii623.garaslog.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class CurrentDateTest {
    @Test fun `éjfélkor új napot ad, közben nem ismétel`() = runTest {
        val start = LocalDateTime.of(2026, 12, 31, 21, 30)
        val days = mutableListOf<LocalDate>()
        val job = launch { currentDateFlow { start.plus(Duration.ofMillis(currentTime)) }.toList(days) }
        advanceTimeBy(Duration.ofMinutes(149).toMillis())
        assertEquals(listOf(LocalDate.of(2026, 12, 31)), days)
        advanceTimeBy(Duration.ofMinutes(1).toMillis() + 1)
        runCurrent()
        assertEquals(listOf(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1)), days)
        job.cancel()
    }
}

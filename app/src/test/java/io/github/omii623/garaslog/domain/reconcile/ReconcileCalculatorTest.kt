package io.github.omii623.garaslog.domain.reconcile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconcileCalculatorTest {
    private fun rest(difference: Long, vararg items: Pair<SettleKind, Long>) =
        ReconcileCalculator.remaining(difference, items.map { (kind, amount) -> ReconcileCalculator.effect(kind, amount) })

    @Test fun `hiány, többlet, egyezés és mínuszos egyenleg`() {
        assertEquals(-12_450L, ReconcileCalculator.difference(84_300, 71_850))
        assertEquals(5_520L, ReconcileCalculator.difference(612_480, 618_000))
        assertEquals(0L, ReconcileCalculator.difference(100, 100))
        assertEquals(-8_200L, ReconcileCalculator.difference(-30_000, -38_200))
        assertEquals(500L, ReconcileCalculator.difference(-500, 0))
    }

    @Test fun `a tételek csökkentik a megmagyarázatlan részt`() {
        assertEquals(-4_450L, rest(-12_450, SettleKind.EXPENSE to 6_500, SettleKind.EXPENSE to 1_500))
        assertEquals(0L, rest(-12_450, SettleKind.EXPENSE to 15_000, SettleKind.INCOME to 2_550))
        assertEquals(0L, rest(-20_000, SettleKind.TRANSFER_OUT to 20_000))
        assertEquals(0L, rest(20_000, SettleKind.TRANSFER_IN to 20_000))
    }

    @Test fun `túllépésnél a maradék előjelet vált`() = assertEquals(2_550L, rest(-12_450, SettleKind.EXPENSE to 15_000))

    @Test fun `haladás`() {
        assertEquals(0f, ReconcileCalculator.progress(-100, -100))
        assertEquals(0.75f, ReconcileCalculator.progress(-100, -25))
        assertEquals(1f, ReconcileCalculator.progress(-100, 0))
        assertEquals(0f, ReconcileCalculator.progress(-100, 50))
        assertEquals(0f, ReconcileCalculator.progress(-100, -150))
    }

    @Test fun `irreálisan nagy összeg nem fogadható el`() {
        assertTrue(ReconcileCalculator.isAcceptable(-ReconcileCalculator.MAX_AMOUNT_MINOR))
        assertFalse(ReconcileCalculator.isAcceptable(Long.MAX_VALUE))
        assertTrue(ReconcileCalculator.isComparable(-ReconcileCalculator.MAX_AMOUNT_MINOR))
        assertFalse(ReconcileCalculator.isComparable(Long.MAX_VALUE))
        assertFalse(ReconcileCalculator.isComparable(Long.MIN_VALUE))
    }
}

package io.github.omii623.garaslog.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinStrengthTest {
    private fun weak(pin: String) = PinStrength.isWeak(pin.toCharArray())

    @Test fun `azonos jegyek`() {
        listOf("0000", "1111", "99999999").forEach { assertTrue(it, weak(it)) }
    }

    @Test fun `növekvő és csökkenő sor`() {
        listOf("1234", "0123", "3456789", "4321", "9876", "876543").forEach { assertTrue(it, weak(it)) }
    }

    @Test fun `ismétlődő pár és közismert minták`() {
        listOf("1212", "707070", "2580", "1122").forEach { assertTrue(it, weak(it)) }
    }

    @Test fun `erős PIN-ek`() {
        listOf("4821", "905173", "12347", "13579", "2468", "48213").forEach { assertFalse(it, weak(it)) }
    }

    @Test fun `csak a megadott hosszt nézi`() {
        val buffer = "1234xxxx".toCharArray()
        assertTrue(PinStrength.isWeak(buffer, 4))
        assertFalse(PinStrength.isWeak(buffer, 5))
    }
}

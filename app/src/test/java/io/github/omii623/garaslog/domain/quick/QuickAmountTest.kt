package io.github.omii623.garaslog.domain.quick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickAmountTest {
    private fun typed(decimals: Int, vararg keys: String) = keys.fold(QuickAmount(decimals)) { amount, key ->
        when (key) {
            "," -> amount.comma()
            "<" -> amount.backspace()
            else -> amount.digits(key)
        }
    }

    @Test fun `forint - ezres gombbal és tagolva`() {
        val amount = typed(0, "1", "2", "000")
        assertEquals(12_000L, amount.minor)
        assertEquals("12\u00A0000", amount.display())
    }

    @Test fun `üresen és csupa nullával nincs összeg`() {
        assertNull(QuickAmount(0).minor)
        assertNull(typed(0, "000", "0", "00").minor)
        assertEquals("0", typed(0, "000").display())
        assertNull(typed(2, "0", ",", "00").minor)
    }

    @Test fun `nincs vezető nulla`() = assertEquals("5", typed(0, "0", "5").text)

    @Test fun `forintnál a tizedes beírható, és egészre kerekítve rögzül`() {
        val up = typed(0, "1", "2", "3", "4", ",", "5")
        assertEquals("1\u00A0234,5", up.display())
        assertEquals(1_235L, up.minor)
        assertEquals(1_234L, typed(0, "1", "2", "3", "4", ",", "4", "9").minor)
    }

    @Test fun `fél forint alatt nincs összeg`() = assertNull(typed(0, ",", "4").minor)

    @Test fun `euró - legfeljebb két tizedes és egy vessző`() {
        val amount = typed(2, "1", "2", ",", "5", ",", "0", "9")
        assertEquals("12,50", amount.text)
        assertEquals(1_250L, amount.minor)
    }

    @Test fun `félig beírt tizedes is érvényes összeg`() {
        assertEquals(1_200L, typed(2, "1", "2", ",").minor)
        assertEquals("12,", typed(2, "1", "2", ",").display())
        assertEquals(1_250L, typed(2, "1", "2", ",", "5").minor)
        assertEquals(50L, typed(2, ",", "5").minor)
    }

    @Test fun `törlés jegyenként, üresen is`() {
        assertEquals("12", typed(2, "1", "2", ",", "<").text)
        assertEquals("", typed(0, "5", "<", "<").text)
        assertEquals("", typed(2, ",", "<").text)
    }

    @Test fun `túl hosszú számnál a további jegyek kimaradnak`() {
        val amount = typed(0, "999", "999", "999", "999", "9", "000")
        assertEquals(999_999_999_999L, amount.minor)
    }

    @Test fun `számlaváltás - a beírt szám marad, az új pénznem szerint kerekít`() {
        val forint = typed(2, "1", "2", ",", "5").withDecimals(0)
        assertEquals("12,5", forint.text)
        assertEquals(13L, forint.minor)
        assertEquals(1_250L, forint.withDecimals(2).minor)
        assertEquals("12", typed(0, "1", "2").withDecimals(2).text)
    }

    @Test fun `kész összeg úgy folytatható és törölhető, mintha beírták volna`() {
        assertEquals("890", QuickAmount.of(890, 0).text)
        assertEquals("12,50", QuickAmount.of(1_250, 2).text)
        assertEquals("12", QuickAmount.of(1_200, 2).text)
        assertEquals("0,05", QuickAmount.of(5, 2).text)
        listOf(1L, 99L, 1_200L, 1_250L, 1_205L).forEach { assertEquals(it, QuickAmount.of(it, 2).minor) }
        assertEquals(8_905L, QuickAmount.of(890, 0).digits("5").minor)
        assertEquals(89L, QuickAmount.of(890, 0).backspace().minor)
        assertNull(QuickAmount.of(0, 0).minor)
    }

    @Test fun `az ábrázolhatónál nagyobbra szerkesztett összeg nem érvényes`() {
        val largest = QuickAmount.of(Long.MAX_VALUE, 0)
        assertEquals(Long.MAX_VALUE, largest.minor)
        assertNull("a kerekítés viszi túl", largest.comma().digits("5").minor)
        assertNull("a több tizedes viszi túl", largest.withDecimals(2).minor)
    }
}

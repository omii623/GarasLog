package io.github.omii623.garaslog.ui.about

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Az appba csomagolt licencszöveg és a tördelése. */
class LicenseTextTest {
    private val text = File("src/main/res/raw/license_gpl_3.txt").readText()

    private fun words(text: String) = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }

    @Test fun `az app licence megegyezik a repó LICENSE fájljával`() {
        assertEquals(File("../LICENSE").readText().replace("\r\n", "\n"), text.replace("\r\n", "\n"))
    }

    @Test fun `a tördelés egy szót sem változtat`() {
        assertEquals(words(text), words(licenseParagraphs(text).joinToString(" ")))
    }

    @Test fun `üres sornál új bekezdés, a többi sortörés szóköz`() {
        val wrapped = listOf("", "  Első sor", "folytatás", "", "", "  második", "").joinToString("\n")
        assertEquals(listOf("Első sor folytatás", "második"), licenseParagraphs(wrapped))
    }
}

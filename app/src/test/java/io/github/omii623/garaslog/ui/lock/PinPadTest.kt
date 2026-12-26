package io.github.omii623.garaslog.ui.lock

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Random

/** A [PinPad] Compose UI tesztjei: beírás, törlés, pöttyök, letiltás, kevert elrendezés. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class PinPadTest {

    @get:Rule
    val compose = createComposeRule()

    private val typed = StringBuilder()

    private fun setPad(enabled: Boolean = true, scrambled: Boolean = false, random: Random = Random(1)) {
        compose.setContent {
            var count by remember { mutableIntStateOf(0) }
            CashAppTheme {
                PinPad(
                    dotCount = 4,
                    enteredCount = count,
                    onDigit = {
                        typed.append(it)
                        count++
                    },
                    onDelete = {
                        if (count > 0) {
                            typed.setLength(typed.length - 1)
                            count--
                        }
                    },
                    enabled = enabled,
                    scrambled = scrambled,
                    random = random,
                )
            }
        }
    }

    @Test fun `beírás, törlés és a pöttyök felolvasása`() {
        setPad()
        compose.onNodeWithTag(TestTags.PIN_DOTS).assertContentDescriptionEquals("0 / 4 számjegy megadva")
        listOf(7, 0, 3).forEach { compose.onNodeWithTag(TestTags.pinKey(it)).performClick() }
        assertEquals("703", typed.toString())
        compose.onNodeWithTag(TestTags.PIN_DOTS).assertContentDescriptionEquals("3 / 4 számjegy megadva")
        compose.onNodeWithTag(TestTags.PIN_DELETE).performClick()
        assertEquals("70", typed.toString())
        compose.onNodeWithTag(TestTags.PIN_DOTS).assertContentDescriptionEquals("2 / 4 számjegy megadva")
    }

    @Test fun `normál elrendezésben a betűk látszanak`() {
        setPad()
        compose.onNodeWithTag(pinLettersTag(2), useUnmergedTree = true).assertExists()
    }

    @Test fun `letiltott billentyűzet nem fogad jegyet`() {
        setPad(enabled = false)
        compose.onNodeWithTag(TestTags.pinKey(5)).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.PIN_DELETE).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.pinKey(5)).performClick()
        assertEquals("", typed.toString())
    }

    @Test fun `kevert módban minden jegy egyszer, betűk nélkül, és a gombok a számjegyhez kötöttek`() {
        setPad(scrambled = true)
        (0..9).forEach { compose.onNodeWithTag(TestTags.pinKey(it)).assertExists() }
        compose.onNodeWithTag(pinLettersTag(2), useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.pinKey(4)).performClick()
        assertEquals("4", typed.toString())
    }

    @Test fun `a keverés rögzített Random mellett determinisztikus, és minden jegy pontosan egyszer szerepel`() {
        val first = PinKeyOrder.scrambled(Random(42))
        assertEquals(first, PinKeyOrder.scrambled(Random(42)))
        assertEquals((0..9).toList(), first.sorted())
        assertNotEquals(PinKeyOrder.NORMAL, first)
    }

    @Test fun `hiba után újrakeveredik`() {
        val random = Random(7)
        var errorKey by mutableStateOf(0)
        val orders = mutableListOf<List<Int>>()
        compose.setContent {
            CashAppTheme {
                PinPad(4, 0, {}, {}, errorKey = errorKey, scrambled = true, random = random)
            }
        }
        compose.waitForIdle()
        orders += positions()
        errorKey = 1
        compose.waitForIdle()
        orders += positions()
        assertNotEquals(orders[0], orders[1])
    }

    /** A jegyek a képernyőn balról jobbra, fentről le. */
    private fun positions(): List<Int> = (0..9).sortedWith(
        compareBy(
            { compose.onNodeWithTag(TestTags.pinKey(it)).fetchSemanticsNode().boundsInRoot.top },
            { compose.onNodeWithTag(TestTags.pinKey(it)).fetchSemanticsNode().boundsInRoot.left },
        ),
    )
}

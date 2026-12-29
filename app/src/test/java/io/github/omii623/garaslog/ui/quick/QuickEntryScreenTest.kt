package io.github.omii623.garaslog.ui.quick

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import io.github.omii623.garaslog.ui.transaction.categoryRowCount
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Az ablak koppintásai: mit hív meg, és mikor zárul be. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class QuickEntryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = QuickEntryActions(
        onDigits = { calls += it },
        onComma = { calls += "," },
        onBackspace = { calls += "<" },
        onCategory = { calls += "kat$it" },
        onClearCategory = { calls += "másik" },
        onSave = { calls += "mentés" },
        onSubcategory = { calls += "alkat$it" },
        onUndo = { calls += "vissza" },
        onDetails = { calls += "részletek${it.id}" },
        onClose = { calls += "bezár" },
    )

    private fun show(state: QuickEntryUiState) = compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performClick()

    @Test fun `a billentyűzet gombjai, forintnál is van vessző`() {
        show(QuickSamples.empty)
        listOf("1", "0", "00", "000").forEach { tap(TestTags.quickKey(it)) }
        tap(TestTags.QUICK_BACKSPACE)
        tap(TestTags.quickKey(","))
        assertEquals(listOf("1", "0", "00", "000", "<", ","), calls)
    }

    @Test fun `szöveg csak hibánál van, és megmondja, mi hiányzik`() {
        var state by mutableStateOf(QuickSamples.empty)
        compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }
        listOf(QuickSamples.empty, QuickSamples.amount, QuickSamples.categoryFirst).forEach {
            state = it
            compose.onNodeWithTag(TestTags.QUICK_ERROR).assertDoesNotExist()
        }
        mapOf(
            QuickMissing.AMOUNT to "Írj be összeget",
            QuickMissing.CATEGORY to "Válassz kategóriát",
            QuickMissing.BOTH to "Írj be összeget, és válassz kategóriát",
        ).forEach { (missing, text) ->
            state = QuickSamples.empty.copy(missing = missing)
            compose.onNodeWithText(text).assertIsDisplayed()
        }
    }

    @Test fun `a Mentés hiányos tételnél is koppintható, mentés közben nem`() {
        var state by mutableStateOf(QuickSamples.empty)
        compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }
        compose.onNodeWithTag(TestTags.QUICK_SAVE).assertIsEnabled().performClick()
        assertEquals(listOf("mentés"), calls)
        state = QuickSamples.categoryFirst.copy(isSaving = true)
        compose.onNodeWithTag(TestTags.QUICK_SAVE).assertIsNotEnabled()
    }

    @Test fun `minden kategória elérhető oldalra görgetve`() {
        show(QuickSamples.amount)
        compose.onNodeWithText("Lakhatás").assertIsDisplayed()
        compose.onNodeWithText("Utazás").assertIsNotDisplayed()
        compose.onNodeWithText("Utazás").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("kat10"), calls)
    }

    @Test
    @Config(qualifiers = "hu-rHU-w640dp-h360dp-land-xhdpi")
    fun `fekvő kis telefonon is teljes kategóriacsempék látszanak, és a billentyűzet is kifér`() {
        show(QuickSamples.missingCategory)
        val name = compose.onNodeWithText("Lakhatás").performScrollTo().assertIsDisplayed()
        // A getBoundsInRoot a látható (levágott) rész: a teljes csempének ki kell férnie.
        assertEquals(72f, name.getBoundsInRoot().let { it.bottom - it.top }.value, 1f)
        name.performClick()
        tap(TestTags.quickKey("000"))
        tap(TestTags.QUICK_SAVE)
        assertEquals(listOf("kat1", "000", "mentés"), calls)
    }

    @Test
    @Config(qualifiers = "hu-rHU-w400dp-h380dp-xhdpi")
    fun `osztott képernyőn görgetve minden elérhető`() {
        show(QuickSamples.missingCategory)
        compose.onNodeWithText("Számlák").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag(TestTags.quickKey("000")).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag(TestTags.QUICK_SAVE).performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("kat2", "000", "mentés"), calls)
    }

    @Test fun `alkategória csak a kategória után választható`() {
        var state by mutableStateOf(QuickSamples.amount)
        compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }
        compose.onNodeWithText("Étterem").assertDoesNotExist()
        state = QuickSamples.withSubcategories
        compose.onNodeWithText("Étterem").performClick()
        assertEquals(listOf("alkat12"), calls)
    }

    @Test fun `négy kategóriáig egy sor, öttől kettő`() {
        assertEquals(listOf(1, 1, 1, 2, 2), listOf(1, 3, 4, 5, 12).map(::categoryRowCount))
        show(QuickSamples.incomeFour)
        val tops = QuickSamples.incomeFour.categories.map { compose.onNodeWithText(it.name).assertIsDisplayed().getBoundsInRoot().top }
        assertEquals(1, tops.distinct().size)
    }

    @Test fun `választás után csak a kiválasztott kategória marad, rákoppintva visszajön a többi`() {
        show(QuickSamples.withSubcategories)
        compose.onNodeWithText("Lakhatás").assertDoesNotExist()
        compose.onNodeWithText("Élelmiszer").assertIsDisplayed()
        tap(TestTags.QUICK_SELECTED_CATEGORY)
        assertEquals(listOf("másik"), calls)
    }

    @Test fun `sok alkategória - oldalra görgetve mind elérhető, a kategória csempéje közben a helyén marad`() {
        show(QuickSamples.manySubcategories)
        compose.onNodeWithText("Kávézó").assertIsNotDisplayed()
        val before = compose.onNodeWithTag(TestTags.QUICK_SELECTED_CATEGORY).getBoundsInRoot()
        compose.onNodeWithText("Kávézó").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(before, compose.onNodeWithTag(TestTags.QUICK_SELECTED_CATEGORY).getBoundsInRoot())
        assertEquals(listOf("alkat24"), calls)
    }

    @Test fun `a cím mutatja a típust, az ablakban nem váltható`() {
        show(QuickSamples.empty.copy(type = TransactionType.INCOME))
        compose.onNodeWithText("Új bevétel").assertIsDisplayed()
        compose.onNodeWithText("Kiadás").assertDoesNotExist()
    }

    @Test fun `mellé koppintva bezárul, a lapra koppintva nem`() {
        show(QuickSamples.amount)
        compose.onNodeWithTag(TestTags.QUICK_AMOUNT).performTouchInput { down(center); up() }
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag(TestTags.QUICK_SCRIM).performTouchInput { down(topCenter); up() }
        assertEquals(listOf("bezár"), calls)
    }

    @Test fun `Mentve kártya - kiírja az alkategóriát, de itt már nem módosítható`() {
        show(QuickSamples.saved)
        compose.onNodeWithText("Élelmiszer · Étterem · Készpénz · Ma").assertIsDisplayed()
        compose.onNodeWithText("Bevásárlás").assertDoesNotExist()
        tap(TestTags.QUICK_UNDO)
        tap(TestTags.QUICK_DETAILS)
        assertEquals(listOf("vissza", "részletek42"), calls)
    }

    @Test fun `a kártya magától bezárul`() {
        compose.mainClock.autoAdvance = false
        show(QuickSamples.saved)
        compose.mainClock.advanceTimeBy(SAVED_CARD_MILLIS - 1_000)
        assertEquals(emptyList<String>(), calls)
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(listOf("bezár"), calls)
    }

    @Test fun `hiba után a kártya kint marad`() {
        compose.mainClock.autoAdvance = false
        show(QuickSamples.saved.copy(failed = true))
        compose.mainClock.advanceTimeBy(SAVED_CARD_MILLIS * 3)
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun `PIN-kérdés - alapból kér PIN-t`() {
        val answers = mutableListOf<Boolean>()
        compose.setContent { CashAppTheme { QuickPinQuestion({ answers += it }, {}) } }
        tap(TestTags.QUICK_PIN_CONTINUE)
        tap(TestTags.QUICK_PIN_NO)
        tap(TestTags.QUICK_PIN_CONTINUE)
        assertEquals(listOf(false, true), answers)
    }
}

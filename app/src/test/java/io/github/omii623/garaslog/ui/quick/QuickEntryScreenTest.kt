package io.github.omii623.garaslog.ui.quick

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
        onType = { calls += it.name },
        onDigits = { calls += it },
        onComma = { calls += "," },
        onBackspace = { calls += "<" },
        onCategory = { calls += "kat$it" },
        onSave = { calls += "mentés" },
        onSubcategory = { calls += "alkat$it" },
        onUndo = { calls += "vissza" },
        onDetails = { calls += "részletek${it.id}" },
        onClose = { calls += "bezár" },
    )

    private fun show(state: QuickEntryUiState) = compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performClick()

    @Test fun `forint billentyűzete`() {
        show(QuickSamples.empty)
        listOf("1", "0", "00", "000").forEach { tap(TestTags.quickKey(it)) }
        tap(TestTags.QUICK_BACKSPACE)
        compose.onNodeWithTag(TestTags.quickKey(",")).assertDoesNotExist()
        assertEquals(listOf("1", "0", "00", "000", "<"), calls)
    }

    @Test fun `eurónál van vessző`() {
        show(QuickSamples.empty.copy(hasDecimals = true))
        tap(TestTags.quickKey(","))
        assertEquals(listOf(","), calls)
    }

    @Test fun `a Mentés csak összeggel és kategóriával aktív`() {
        var state by mutableStateOf(QuickSamples.amount)
        compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }
        compose.onNodeWithTag(TestTags.QUICK_SAVE).assertIsNotEnabled()
        state = QuickSamples.categoryFirst
        compose.onNodeWithTag(TestTags.QUICK_SAVE).assertIsEnabled().performClick()
        assertEquals(listOf("mentés"), calls)
    }

    @Test fun `hat kategória látszik, a többi egy koppintásra`() {
        show(QuickSamples.amount)
        compose.onNodeWithText("Hetedik").assertDoesNotExist()
        compose.onNodeWithTag(TestTags.QUICK_ALL_CATEGORIES).performScrollTo().performClick()
        compose.onNodeWithText("Hetedik").performScrollTo().performClick()
        assertEquals(listOf("kat7"), calls)
    }

    @Test fun `kijelölt, de nem látható kategóriánál kinyílik a lista`() {
        show(QuickSamples.amount.copy(selectedCategoryId = 7))
        compose.onNodeWithText("Hetedik").performScrollTo().assertIsDisplayed()
    }

    @Test fun `típusváltó`() {
        show(QuickSamples.empty)
        tap(TestTags.quickType(TransactionType.INCOME.name))
        assertEquals(listOf("INCOME"), calls)
    }

    @Test fun `mellé koppintva bezárul, a lapra koppintva nem`() {
        show(QuickSamples.amount)
        compose.onNodeWithTag(TestTags.QUICK_AMOUNT).performTouchInput { down(center); up() }
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag(TestTags.QUICK_SCRIM).performTouchInput { down(topCenter); up() }
        assertEquals(listOf("bezár"), calls)
    }

    @Test fun `Mentve kártya gombjai`() {
        show(QuickSamples.saved)
        compose.onNodeWithText("Bevásárlás").performClick()
        tap(TestTags.QUICK_UNDO)
        tap(TestTags.QUICK_DETAILS)
        assertEquals(listOf("alkat11", "vissza", "részletek42"), calls)
    }

    @Test fun `a kártya magától bezárul, alkategória-választás után újraindul az idő`() {
        compose.mainClock.autoAdvance = false
        var state by mutableStateOf(QuickSamples.saved)
        compose.setContent { CashAppTheme { QuickEntryScreen(state, actions) } }
        compose.mainClock.advanceTimeBy(SAVED_CARD_MILLIS - 1_000)
        state = state.copy(saved = state.saved?.copy(selectedSubcategoryId = 11))
        // Álló óránál az állapotváltás csak így jut el az újrarajzolásig.
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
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

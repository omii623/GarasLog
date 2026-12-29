package io.github.omii623.garaslog.ui.quick

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import io.github.omii623.garaslog.widget.PlacedWidget
import io.github.omii623.garaslog.widget.QuickWidget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A widget beállító ablaka: gombonként egy számla. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class QuickWidgetConfigTest {
    @get:Rule
    val compose = createComposeRule()

    private val accounts = QuickSamples.empty.accounts
    private val chosen = mutableListOf<Pair<TransactionType, Long?>>()
    private var done = 0

    private fun show(widget: QuickWidget, state: QuickWidgetConfigUiState) = compose.setContent {
        CashAppTheme {
            QuickWidgetConfigScreen(PlacedWidget(7, widget), state, { type, id -> chosen += type to id }, { done++ }, {})
        }
    }

    @Test fun `a Kiadás widgetnek egy számlája van`() {
        show(QuickWidget.EXPENSE, QuickWidgetConfigUiState(isLoading = false, accounts = accounts))
        compose.onNodeWithTag(TestTags.widgetAccount("EXPENSE")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.widgetAccount("INCOME")).assertDoesNotExist()
        compose.onNodeWithText("Alapszámla ▾").assertIsDisplayed()
    }

    @Test fun `a két gombnak külön számla választható`() {
        show(QuickWidget.EXPENSE_INCOME, QuickWidgetConfigUiState(isLoading = false, accounts = accounts))
        compose.onNodeWithText("Bevétel számlája").performClick()
        compose.onNodeWithText("Bankszámla (HUF)").performClick()
        assertEquals(listOf<Pair<TransactionType, Long?>>(TransactionType.INCOME to 2L), chosen)
    }

    @Test fun `vissza lehet állítani az alapszámlára`() {
        val state = QuickWidgetConfigUiState(isLoading = false, accounts, mapOf(WidgetButton(7, TransactionType.EXPENSE) to accounts[1]))
        show(QuickWidget.EXPENSE, state)
        compose.onNodeWithText("Bankszámla ▾").performClick()
        compose.onNodeWithText("Alapszámla").performClick()
        assertEquals(listOf<Pair<TransactionType, Long?>>(TransactionType.EXPENSE to null), chosen)
    }

    @Test fun `a Kész bezár`() {
        show(QuickWidget.EXPENSE, QuickWidgetConfigUiState(isLoading = false, accounts = accounts))
        compose.onNodeWithTag(TestTags.WIDGET_CONFIG_DONE).performClick()
        assertEquals(1, done)
    }
}

package io.github.omii623.garaslog.ui.quick

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A Beállítások → Gyors rögzítés oldal sorai. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class QuickSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val noMotion = mutableListOf<Boolean>()

    private var favoritesOpened = 0

    private fun show(state: QuickSettingsUiState) = compose.setContent {
        CashAppTheme {
            QuickSettingsScreen(state, canPinWidget = true, QuickSettingsActions(onNoMotion = { noMotion += it }, onFavorites = { favoritesOpened++ }))
        }
    }

    @Test fun `innen nyílik a kedvencek listája`() {
        show(QuickSettingsUiState(isLoading = false))
        compose.onNodeWithTag(TestTags.QUICK_SETTINGS_FAVORITES).performScrollTo().performClick()
        assertEquals(1, favoritesOpened)
    }

    @Test fun `az animáció nélküli mód számla és zár nélkül is bekapcsolható`() {
        show(QuickSettingsUiState(isLoading = false))
        compose.onNodeWithTag(TestTags.QUICK_SETTINGS_PIN).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.QUICK_SETTINGS_NO_MOTION).performScrollTo().performClick()
        assertEquals(listOf(true), noMotion)
    }

    @Test fun `a bekapcsolt mód ugyanott kikapcsolható`() {
        show(QuickSettingsUiState(isLoading = false, noMotion = true, lockEnabled = true))
        compose.onNodeWithTag(TestTags.QUICK_SETTINGS_NO_MOTION).performScrollTo().performClick()
        assertEquals(listOf(false), noMotion)
    }
}

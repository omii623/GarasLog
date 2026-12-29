package io.github.omii623.garaslog.ui.about

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class AboutScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var licenseOpened = 0

    private fun show(context: Context) = compose.setContent {
        CompositionLocalProvider(LocalContext provides context) {
            CashAppTheme { AboutRoute(onBack = {}, onLicense = { licenseOpened++ }) }
        }
    }

    /** A [failure] hibával (vagy sikeresen) induló böngésző. */
    private class BrowserContext(private val failure: RuntimeException? = null) :
        ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        val started = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            failure?.let { throw it }
            started += intent
        }
    }

    @Test fun `az app licence a GPL`() {
        show(BrowserContext())
        compose.onNodeWithTag(TestTags.ABOUT_LICENSE).assertTextContains("GPL-3.0-or-later").performClick()
        assertEquals(1, licenseOpened)
    }

    @Test fun `böngésző nélkül üzenet jelenik meg a címmel`() {
        show(BrowserContext(ActivityNotFoundException()))
        compose.onNodeWithTag(TestTags.ABOUT_SOURCE).performClick()
        compose.onNodeWithText("Nem nyitható meg böngésző. A cím: https://github.com/omii623/GarasLog").assertIsDisplayed()
    }

    @Test fun `a forráskód linkje a böngészőben nyílik`() {
        val context = BrowserContext()
        show(context)
        compose.onNodeWithTag(TestTags.ABOUT_SOURCE).performClick()
        assertEquals(Intent.ACTION_VIEW, context.started.single().action)
        assertEquals("https://github.com/omii623/GarasLog", context.started.single().dataString)
    }

    @Test fun `böngésző nélkül vagy tiltott indításnál nincs összeomlás`() {
        assertFalse(openLink(BrowserContext(ActivityNotFoundException()), SOURCE_URL))
        assertFalse(openLink(BrowserContext(SecurityException()), SOURCE_URL))
    }
}

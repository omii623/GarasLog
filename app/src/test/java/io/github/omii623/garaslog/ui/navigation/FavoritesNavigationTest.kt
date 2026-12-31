package io.github.omii623.garaslog.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.reconcile.FlowTestApplication
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Beállítások → Gyors rögzítés → Kedvencek → új kedvenc, a teljes appban. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = FlowTestApplication::class)
class FavoritesNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    @Before fun start() = compose.setContent {
        navController = rememberNavController()
        CashAppTheme { CashApp(navController = navController) }
    }

    private fun await(matcher: SemanticsMatcher) = compose.waitUntil(matcher.description, 8_000) {
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(tag: String, scroll: Boolean = false) {
        await(hasTestTag(tag))
        val node = compose.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        node.performClick()
        compose.waitForIdle()
    }

    private val route get() = navController.currentDestination?.route

    @Test fun `a felvett kedvenc megjelenik a listában, és onnan szerkeszthető`() {
        await(hasTestTag(TestTags.nav(Routes.MORE)))
        compose.runOnUiThread { navController.navigate(Routes.QUICK_ENTRY) }
        tap(TestTags.QUICK_SETTINGS_FAVORITES, scroll = true)
        assertEquals(Routes.FAVORITES, route)
        tap(TestTags.FAVORITE_NEW)
        assertEquals(Routes.FAVORITE_EDIT, route)

        await(hasTestTag(TestTags.FAVORITE_NAME))
        compose.onNodeWithTag(TestTags.FAVORITE_NAME).performTextInput("Kávé")
        await(hasText("Élelmiszer"))
        compose.onNode(hasText("Élelmiszer")).performScrollTo().performClick()
        compose.waitForIdle()
        tap(TestTags.FAVORITE_SAVE)
        await(hasTestTag(TestTags.favorite(1)))
        assertEquals(Routes.FAVORITES, route)

        tap(TestTags.favorite(1))
        assertEquals(Routes.FAVORITE_EDIT, route)
        await(hasText("Kávé"))
    }
}

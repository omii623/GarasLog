package io.github.omii623.garaslog.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/** Beállítások → Névjegy → licenc szövege, és vissza a nyíllal és a rendszer vissza gombjával. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = FlowTestApplication::class)
class AboutNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    @Before fun start() = compose.setContent {
        navController = rememberNavController()
        CashAppTheme { CashApp(navController = navController) }
    }

    private fun await(tag: String) = compose.waitUntil(tag, 8_000) {
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(tag: String, scroll: Boolean = false) {
        await(tag)
        val node = compose.onNode(hasTestTag(tag))
        if (scroll) node.performScrollTo()
        node.performClick()
        compose.waitForIdle()
    }

    private val route get() = navController.currentDestination?.route

    @Test fun `a névjegy és a licenc megnyílik, a vissza oda visz, ahonnan jött`() {
        tap(TestTags.nav(Routes.MORE))
        tap(TestTags.menu("settings"))
        tap(TestTags.SETTINGS_ABOUT, scroll = true)
        assertEquals(Routes.ABOUT, route)

        tap(TestTags.ABOUT_LICENSE)
        assertEquals(Routes.LICENSE_TEXT, route)
        await(TestTags.LICENSE_TEXT)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(Routes.ABOUT, route)

        tap(TestTags.BACK)
        assertEquals(Routes.SETTINGS, route)
    }
}

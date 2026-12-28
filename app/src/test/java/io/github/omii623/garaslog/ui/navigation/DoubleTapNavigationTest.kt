package io.github.omii623.garaslog.ui.navigation

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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

/** Gyors dupla koppintás a képernyőváltás animációja közben (#41). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = FlowTestApplication::class)
class DoubleTapNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var navController: NavHostController

    @Before fun start() = compose.setContent {
        navController = rememberNavController()
        CashAppTheme { CashApp(navController = navController) }
    }

    private fun await(tag: String) = compose.waitUntil(tag, 8_000) {
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    /** Két koppintás ugyanarra a gombra, közben az animáció épp csak elindul. */
    private fun doubleTap(tag: String) {
        await(tag)
        compose.mainClock.autoAdvance = false
        val button = compose.onAllNodes(hasTestTag(tag)).onFirst()
        button.performClick()
        compose.mainClock.advanceTimeByFrame()
        button.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private val route get() = navController.currentDestination?.route

    @Test fun `vissza nyíl - a főoldal marad, nem üres képernyő`() {
        await(TestTags.HOME_INCOME)
        compose.onNode(hasTestTag(TestTags.HOME_INCOME)).performClick()
        doubleTap(TestTags.BACK)
        assertEquals(Routes.HOME, route)
        await(TestTags.HOME_INCOME)
    }

    @Test fun `bevétel gomb - csak egy űrlap nyílik`() {
        doubleTap(TestTags.HOME_INCOME)
        assertEquals(Routes.TRANSACTION_FORM, route)
        assertEquals(Routes.HOME, navController.previousBackStackEntry?.destination?.route)
    }
}

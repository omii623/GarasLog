package io.github.omii623.garaslog.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.reconcile.FlowTestApplication
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Az Egyenleg widget a saját számláját nyitja meg, akkor is, ha éppen egy másik számla oldala van nyitva. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = FlowTestApplication::class)
class OpenAccountTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController
    private var request by mutableStateOf<PageRequest?>(null)

    private fun open(accountId: Long) {
        compose.runOnUiThread { request = PageRequest(AppPage.ACCOUNTS, accountId) }
        compose.waitForIdle()
        compose.waitUntil("a kérés teljesült", 8_000) { request == null }
        compose.waitForIdle()
    }

    private fun await(text: String) = compose.waitUntil(text, 8_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `másik számla új oldalon nyílik, ugyanaz nem nyílik meg kétszer`() {
        compose.setContent {
            navController = rememberNavController()
            CashAppTheme { CashApp(navController = navController, openPage = request, onPageOpened = { request = null }) }
        }
        compose.waitUntil("a főoldal betöltött", 8_000) { compose.onAllNodes(hasTestTag(TestTags.nav(Routes.MORE))).fetchSemanticsNodes().isNotEmpty() }
        open(1)
        await("Készpénz")
        open(2)
        await("Bankszámla")
        assertEquals(2L, navController.currentBackStackEntry?.arguments?.getLong(Routes.ARG_ID))
        open(2)
        compose.runOnUiThread { navController.popBackStack() }
        compose.waitForIdle()
        assertEquals("a 2-es csak egyszer nyílt meg", 1L, navController.currentBackStackEntry?.arguments?.getLong(Routes.ARG_ID))
    }
}

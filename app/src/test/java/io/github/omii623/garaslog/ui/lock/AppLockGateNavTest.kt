package io.github.omii623.garaslog.ui.lock

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.security.LockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Az [AppLockGate] a zár fölé emelt NavControllerrel (mint a `MainActivity`-ben): zárolás és feloldás után ugyanaz a
 * NavController marad (nem jön létre új, amely az Activity életciklusára iratkozna), és a back stack is megmarad.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class AppLockGateNavTest {

    @get:Rule
    val compose = createComposeRule()

    @Test fun `zárolás és feloldás után ugyanaz a NavController és a back stack`() {
        var state by mutableStateOf<LockState>(LockState.Unlocked)
        val controllers = mutableSetOf<NavHostController>()
        lateinit var hoisted: NavHostController
        compose.setContent {
            val navController = rememberNavController()
            hoisted = navController
            AppLockGate(state = state, lockScreen = { Text("ZÁR") }) {
                controllers += navController
                NavHost(navController, startDestination = "home") {
                    composable("home") { Text("FŐOLDAL") }
                    composable("settings") { Text("BEÁLLÍTÁSOK") }
                }
            }
        }
        compose.runOnIdle { hoisted.navigate("settings") }
        compose.onNodeWithText("BEÁLLÍTÁSOK").assertExists()

        repeat(2) {
            state = LockState.Locked
            compose.onNodeWithText("ZÁR").assertExists()
            compose.onNodeWithText("BEÁLLÍTÁSOK").assertDoesNotExist()
            state = LockState.Unlocked
            compose.onNodeWithText("BEÁLLÍTÁSOK").assertExists()
        }

        assertEquals(1, controllers.size)
        assertSame(hoisted, controllers.single())
        compose.runOnIdle {
            assertEquals("settings", hoisted.currentDestination?.route)
            hoisted.popBackStack()
        }
        compose.onNodeWithText("FŐOLDAL").assertExists()
    }
}

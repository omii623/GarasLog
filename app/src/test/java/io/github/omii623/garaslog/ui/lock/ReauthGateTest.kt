package io.github.omii623.garaslog.ui.lock

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.FakeBiometricAuthenticator
import io.github.omii623.garaslog.data.security.FakeClock
import io.github.omii623.garaslog.data.security.FakePepperProvider
import io.github.omii623.garaslog.data.security.InMemoryPreferencesStore
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A [ReauthGate]: a művelet csak sikeres megerősítés után, pontosan egyszer fut; megszakításkor nem. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp", application = Application::class)
class ReauthGateTest {

    @get:Rule
    val compose = createComposeRule()

    private val pepper = FakePepperProvider()
    private val security = SecurityRepository(
        store = InMemoryPreferencesStore(),
        pepper = pepper,
        clock = FakeClock(),
        hasher = PinHasher(pepper, iterations = 1_000),
    )
    private val approved = mutableListOf<ReauthAction>()
    private lateinit var viewModel: ReauthViewModel

    private fun setGate() {
        viewModel = ReauthViewModel(security, FakeBiometricAuthenticator()) { BiometricStatus.NONE_ENROLLED }
        compose.setContent {
            CashAppTheme {
                ReauthGate(viewModel, onApproved = { approved += it }) {
                    Text("tartalom", Modifier.testTag(CONTENT))
                }
            }
        }
    }

    /**
     * Valós időben vár: a PIN ellenőrzése a `Dispatchers.Default`-on fut, a `waitUntil` viszont Robolectricben a
     * virtuális órát lépteti, így a határideje azonnal lejárna.
     */
    private fun await(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (true) {
            compose.waitForIdle()
            if (condition()) return
            check(System.currentTimeMillis() < deadline) { "Nem teljesült $TIMEOUT ms alatt" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun waitFor(tag: String) = await { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `kikapcsolt zárnál a művelet azonnal, egyszer fut`() {
        setGate()
        compose.runOnIdle { viewModel.request(ReauthAction.EXPORT_CSV) }
        await { approved.isNotEmpty() }
        compose.waitForIdle()
        assertEquals(listOf(ReauthAction.EXPORT_CSV), approved)
        compose.onNodeWithTag(CONTENT).assertExists()
    }

    @Test fun `a nyíl megszakítja, a művelet nem fut`() {
        runBlocking { security.setPin("4821".toCharArray()) }
        setGate()
        compose.runOnIdle { viewModel.request(ReauthAction.RESET_DATA) }
        waitFor(TestTags.REAUTH_SCREEN)
        compose.onNodeWithTag(CONTENT).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.BACK).performClick()
        waitFor(CONTENT)
        compose.waitForIdle()
        assertEquals(emptyList<ReauthAction>(), approved)
    }

    @Test fun `helyes PIN után a művelet egyszer fut`() {
        runBlocking { security.setPin("4821".toCharArray()) }
        setGate()
        compose.runOnIdle { viewModel.request(ReauthAction.RESET_DATA) }
        waitFor(TestTags.REAUTH_SCREEN)
        compose.onNodeWithTag(CONTENT).assertDoesNotExist()
        waitFor(TestTags.REAUTH_SCREEN)
        "4821".forEach { compose.onNodeWithTag(TestTags.pinKey(it - '0')).performClick() }
        await { approved.isNotEmpty() }
        waitFor(CONTENT)
        assertEquals(listOf(ReauthAction.RESET_DATA), approved)
    }

    private companion object {
        const val CONTENT = "content"
        const val TIMEOUT = 5_000L
        const val POLL_MILLIS = 20L
    }
}

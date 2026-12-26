package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.data.security.AutoLockTimeout
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.lock.PinSetupActions
import io.github.omii623.garaslog.ui.lock.PinSetupError
import io.github.omii623.garaslog.ui.lock.PinSetupMode
import io.github.omii623.garaslog.ui.lock.PinSetupScreen
import io.github.omii623.garaslog.ui.lock.PinSetupStep
import io.github.omii623.garaslog.ui.lock.PinSetupUiState
import io.github.omii623.garaslog.ui.settings.SecuritySettingsUi
import io.github.omii623.garaslog.ui.settings.SettingsActions
import io.github.omii623.garaslog.ui.settings.SettingsScreen
import io.github.omii623.garaslog.ui.settings.SettingsUiState
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Random

/**
 * A Beállítások bekapcsolt zárral (mockup 01) és a PIN beállítása / módosítása (mockup 02, 03, 09), világos és sötét
 * témában; a mintát lásd: [ScreenshotTest].
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class PinSetupScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, theme: ThemeMode, content: @Composable () -> Unit) {
        compose.setContent { CashAppTheme(theme) { Surface { content() } } }
        compose.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/$name.png",
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f),
            ),
        )
    }

    private val settings = SettingsUiState(
        isLoading = false,
        baseCurrency = "HUF",
        currencies = listOf(Currency("HUF", "Magyar forint", "Ft", 0)),
        security = SecuritySettingsUi(
            lockEnabled = true,
            biometricEnabled = true,
            biometricStatus = BiometricStatus.AVAILABLE,
            autoLockTimeout = AutoLockTimeout.ONE_MINUTE,
        ),
    )

    private val create = PinSetupUiState(mode = PinSetupMode.CREATE, enteredCount = 4)
    private val mismatch = PinSetupUiState(
        mode = PinSetupMode.CREATE,
        step = PinSetupStep.CONFIRM,
        newPinLength = 4,
        enteredCount = 4,
        error = PinSetupError.Mismatch,
        mismatchShown = true,
    )
    private val change = PinSetupUiState(mode = PinSetupMode.CHANGE, currentPinLength = 4, enteredCount = 2)

    private fun settings(theme: ThemeMode) = capture(if (theme == ThemeMode.DARK) "beallitasok_biztonsag_sotet" else "beallitasok_biztonsag", theme) {
        SettingsScreen(settings, SettingsActions())
    }

    private fun pin(name: String, state: PinSetupUiState, theme: ThemeMode) = capture(name, theme) {
        PinSetupScreen(state, PinSetupActions(), random = Random(SEED))
    }

    @Test fun beallitasok_biztonsag() = settings(ThemeMode.LIGHT)

    @Test fun beallitasok_biztonsag_sotet() = settings(ThemeMode.DARK)

    @Test fun pin_beallitasa() = pin("pin_beallitasa", create, ThemeMode.LIGHT)

    @Test fun pin_beallitasa_sotet() = pin("pin_beallitasa_sotet", create, ThemeMode.DARK)

    @Test fun pin_megerosites_hiba() = pin("pin_megerosites_hiba", mismatch, ThemeMode.LIGHT)

    @Test fun pin_megerosites_hiba_sotet() = pin("pin_megerosites_hiba_sotet", mismatch, ThemeMode.DARK)

    @Test fun pin_modositasa() = pin("pin_modositasa", change, ThemeMode.LIGHT)

    @Test fun pin_modositasa_sotet() = pin("pin_modositasa_sotet", change, ThemeMode.DARK)

    private companion object {
        const val SEED = 2026L
    }
}

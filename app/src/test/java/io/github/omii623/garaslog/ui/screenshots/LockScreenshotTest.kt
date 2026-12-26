package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.lock.ForgotPinStep
import io.github.omii623.garaslog.ui.lock.LockActions
import io.github.omii623.garaslog.ui.lock.LockError
import io.github.omii623.garaslog.ui.lock.LockScreen
import io.github.omii623.garaslog.ui.lock.LockUiState
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Random

/**
 * A zárolóképernyő állapotai (mockup 04, 05, 06, 08, 10) világos és sötét témában; a mintát lásd: [ScreenshotTest].
 * A kevert billentyűzet rögzített magú `Random`-mal determinisztikus. A párbeszédablakos képek a teljes képernyőt
 * rögzítik (a dialógus külön ablak).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class LockScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f))

    private fun capture(name: String, state: LockUiState, theme: ThemeMode) {
        compose.setContent { CashAppTheme(theme) { LockScreen(state, LockActions(), random = Random(SEED)) } }
        if (state.forgotStep == ForgotPinStep.NONE && !state.biometricInvalidatedNotice) {
            compose.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png", roborazziOptions = options)
        } else {
            compose.waitForIdle()
            captureScreenRoboImage(filePath = "src/test/screenshots/$name.png", roborazziOptions = options)
        }
    }

    // Bekapcsolt és elérhető biometriával: ujjlenyomat-gomb a billentyűzeten (mockup 04).
    private val base = LockUiState(pinLength = 4, biometricAvailable = true)
    private val wrong = base.copy(error = LockError.WrongPin(remainingAttempts = 2))
    private val lockout = base.copy(lockoutRemainingMillis = 28_000)
    private val scrambled = base.copy(scrambled = true, enteredCount = 1)
    private val forgot = base.copy(forgotStep = ForgotPinStep.DIALOG, deviceSecure = true)
    private val forgotNoDeviceLock = base.copy(forgotStep = ForgotPinStep.DIALOG, deviceSecure = false)
    private val invalidated = base.copy(biometricAvailable = false, biometricInvalidatedNotice = true)

    @Test fun zarolas() = capture("zarolas", base, ThemeMode.LIGHT)

    @Test fun zarolas_sotet() = capture("zarolas_sotet", base, ThemeMode.DARK)

    @Test fun zarolas_hibas_pin() = capture("zarolas_hibas_pin", wrong, ThemeMode.LIGHT)

    @Test fun zarolas_hibas_pin_sotet() = capture("zarolas_hibas_pin_sotet", wrong, ThemeMode.DARK)

    @Test fun zarolas_varakozas() = capture("zarolas_varakozas", lockout, ThemeMode.LIGHT)

    @Test fun zarolas_varakozas_sotet() = capture("zarolas_varakozas_sotet", lockout, ThemeMode.DARK)

    @Test fun zarolas_kevert() = capture("zarolas_kevert", scrambled, ThemeMode.LIGHT)

    @Test fun zarolas_kevert_sotet() = capture("zarolas_kevert_sotet", scrambled, ThemeMode.DARK)

    @Test fun zarolas_elfelejtett_pin() = capture("zarolas_elfelejtett_pin", forgot, ThemeMode.LIGHT)

    @Test fun zarolas_elfelejtett_pin_sotet() = capture("zarolas_elfelejtett_pin_sotet", forgot, ThemeMode.DARK)

    @Test fun zarolas_elfelejtett_pin_torles() = capture("zarolas_elfelejtett_pin_torles", forgotNoDeviceLock, ThemeMode.LIGHT)

    @Test fun zarolas_elfelejtett_pin_torles_sotet() =
        capture("zarolas_elfelejtett_pin_torles_sotet", forgotNoDeviceLock, ThemeMode.DARK)

    @Test fun zarolas_biometria_kikapcsolva() = capture("zarolas_biometria_kikapcsolva", invalidated, ThemeMode.LIGHT)

    @Test fun zarolas_biometria_kikapcsolva_sotet() = capture("zarolas_biometria_kikapcsolva_sotet", invalidated, ThemeMode.DARK)

    private companion object {
        const val SEED = 2026L
    }
}

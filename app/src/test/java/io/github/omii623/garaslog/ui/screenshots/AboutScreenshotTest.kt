package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.about.AboutScreen
import io.github.omii623.garaslog.ui.about.LicenseTextRoute
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A Névjegy és a licenc szövege, világos és sötét témában; a mintát lásd: [ScreenshotTest]. A verzió rögzített. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class AboutScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(theme: ThemeMode, content: @Composable () -> Unit) = compose.setContent { CashAppTheme(theme) { Surface { content() } } }

    private fun capture(name: String) = compose.onRoot().captureRoboImage(
        filePath = "src/test/screenshots/$name.png",
        roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
    )

    private fun about(theme: ThemeMode) = show(theme) { AboutScreen("2.2.0", onBack = {}, onLicense = {}, onOpenSource = {}) }

    private fun license(theme: ThemeMode) = show(theme) { LicenseTextRoute(onBack = {}) }

    @Test fun `névjegy világos témában`() {
        about(ThemeMode.LIGHT)
        capture("nevjegy")
    }

    @Test fun `névjegy sötét témában`() {
        about(ThemeMode.DARK)
        capture("nevjegy_sotet")
    }

    @Test
    @Config(qualifiers = "en-rUS-w400dp-h880dp-xhdpi")
    fun `névjegy angolul`() {
        about(ThemeMode.LIGHT)
        capture("nevjegy_angol")
    }

    @Test fun `licenc világos témában`() {
        license(ThemeMode.LIGHT)
        capture("licenc")
    }

    @Test fun `licenc sötét témában`() {
        license(ThemeMode.DARK)
        capture("licenc_sotet")
    }
}

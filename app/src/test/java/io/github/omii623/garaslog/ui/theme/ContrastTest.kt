package io.github.omii623.garaslog.ui.theme

import android.app.Application
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.domain.model.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A saját színpárok olvashatósága: normál szövegnél legalább 4,5:1 (WCAG AA), mindkét témában (#42). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class ContrastTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun `világos téma`() = check(ThemeMode.LIGHT)

    @Test fun `sötét téma`() = check(ThemeMode.DARK)

    private fun check(mode: ThemeMode) {
        lateinit var c: CashColors
        lateinit var scheme: ColorScheme
        compose.setContent {
            CashAppTheme(mode) {
                c = CashTheme.colors
                scheme = MaterialTheme.colorScheme
            }
        }
        compose.waitForIdle()
        val pairs = mapOf(
            "bevétel gomb" to (c.onAccent to c.income),
            "kiadás gomb" to (c.onAccent to c.expense),
            "váltás gomb" to (c.onAccent to c.exchange),
            "figyelmeztetés" to (c.warning to c.warningContainer),
            "figyelmeztetés a háttéren" to (c.warning to scheme.surface),
            "figyelmeztetés a főkártyán" to (c.warningOnHero to c.hero),
            "főkártya" to (c.onHero to c.hero),
            "főkártya, halvány" to (c.onHeroMuted to c.hero),
            "másodlagos szöveg" to (scheme.onSurfaceVariant to scheme.surface),
            "másodlagos szöveg kártyán" to (scheme.onSurfaceVariant to scheme.surfaceContainer),
        )
        val weak = pairs.mapValues { (_, p) -> contrast(p.first, p.second) }.filterValues { it < 4.5f }
        assertTrue("$mode: $weak", weak.isEmpty())
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}

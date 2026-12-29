package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickEntryActions
import io.github.omii623.garaslog.ui.quick.QuickEntryScreen
import io.github.omii623.garaslog.ui.quick.QuickPinQuestion
import io.github.omii623.garaslog.ui.quick.QuickSamples
import io.github.omii623.garaslog.ui.quick.QuickSettingsActions
import io.github.omii623.garaslog.ui.quick.QuickSettingsScreen
import io.github.omii623.garaslog.ui.quick.QuickSettingsUiState
import io.github.omii623.garaslog.ui.quick.QuickWidgetConfigScreen
import io.github.omii623.garaslog.ui.quick.QuickWidgetConfigUiState
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import io.github.omii623.garaslog.widget.PlacedWidget
import io.github.omii623.garaslog.widget.QuickWidget
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A gyors rögzítés képernyői (design/gyors-rogzites/v2). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class QuickEntryScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, theme: ThemeMode = ThemeMode.LIGHT, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                CashAppTheme(theme) { Surface { content() } }
            }
        }
        compose.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/$name.png",
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        )
    }

    @Test fun `beírt összeg`() = capture("gyors_osszeg") { QuickEntryScreen(QuickSamples.amount, QuickEntryActions()) }

    @Test fun `beírt összeg sötét témában`() = capture("gyors_osszeg_sotet", ThemeMode.DARK) { QuickEntryScreen(QuickSamples.amount, QuickEntryActions()) }

    @Test fun `négy kategória egy sorban`() = capture("gyors_negy_kategoria") { QuickEntryScreen(QuickSamples.incomeFour, QuickEntryActions()) }

    @Test fun `mentés kategória nélkül`() = capture("gyors_hianyzo_kategoria") { QuickEntryScreen(QuickSamples.missingCategory, QuickEntryActions()) }

    @Test fun `bevétel kevés kategóriával`() = capture("gyors_bevetel") { QuickEntryScreen(QuickSamples.income, QuickEntryActions()) }

    @Test fun `előbb a kategória kijelölve`() = capture("gyors_kategoria_elobb") { QuickEntryScreen(QuickSamples.categoryFirst, QuickEntryActions()) }

    @Test
    @Config(qualifiers = "hu-rHU-w320dp-h568dp-xhdpi")
    fun `kis telefonon nagy betűvel is minden elfér`() = capture("gyors_kis_telefon_nagy_betu", fontScale = 1.5f) {
        QuickEntryScreen(QuickSamples.amount, QuickEntryActions())
    }

    @Test
    @Config(qualifiers = "hu-rHU-w640dp-h360dp-land-xhdpi")
    fun `fekvő kis telefonon két hasáb`() = capture("gyors_fekvo") { QuickEntryScreen(QuickSamples.missingCategory, QuickEntryActions()) }

    @Test fun `sok alkategória oldalra görgethető`() = capture("gyors_sok_alkategoria") {
        QuickEntryScreen(QuickSamples.manySubcategories, QuickEntryActions())
    }

    @Test fun `alkategória nélküli kategória kijelölve`() = capture("gyors_alkategoria_nelkul") {
        QuickEntryScreen(QuickSamples.noSubcategories, QuickEntryActions())
    }

    @Test fun `alkategóriák a kategória után`() = capture("gyors_alkategoria") { QuickEntryScreen(QuickSamples.withSubcategories, QuickEntryActions()) }

    @Test
    @Config(qualifiers = "hu-rHU-w320dp-h568dp-xhdpi")
    fun `kis telefonon nagy betűvel az alkategóriák`() = capture("gyors_kis_telefon_alkategoria", fontScale = 1.5f) {
        QuickEntryScreen(QuickSamples.withSubcategories, QuickEntryActions())
    }

    @Test fun `mentve kártya`() = capture("gyors_mentve") { QuickEntryScreen(QuickSamples.saved, QuickEntryActions()) }

    @Test fun `mentve kártya sötét témában`() = capture("gyors_mentve_sotet", ThemeMode.DARK) { QuickEntryScreen(QuickSamples.saved, QuickEntryActions()) }

    @Test fun `PIN kérdés`() = capture("gyors_pin_kerdes") { QuickPinQuestion({}, {}) }

    @Test fun `widget beállítása`() = capture("gyors_widget_beallitasa") {
        val accounts = QuickSamples.empty.accounts
        QuickWidgetConfigScreen(
            PlacedWidget(7, QuickWidget.EXPENSE_INCOME),
            QuickWidgetConfigUiState(isLoading = false, accounts, mapOf(WidgetButton(7, TransactionType.INCOME) to accounts[1])),
            { _, _ -> }, {}, {},
        )
    }

    @Test fun `gyors rögzítés beállításai`() = capture("gyors_beallitasok") {
        val sample = QuickSamples.empty
        QuickSettingsScreen(
            QuickSettingsUiState(
                isLoading = false, accounts = sample.accounts, account = sample.account, lockEnabled = true, askPin = true,
                placed = listOf(PlacedWidget(7, QuickWidget.EXPENSE), PlacedWidget(8, QuickWidget.EXPENSE_INCOME)),
                chosen = mapOf(WidgetButton(7, TransactionType.EXPENSE) to sample.accounts[1]),
            ),
            canPinWidget = true,
            QuickSettingsActions(),
        )
    }
}

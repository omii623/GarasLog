package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.data.settings.AppLanguage
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.components.TransactionRowUi
import io.github.omii623.garaslog.ui.home.HomeActions
import io.github.omii623.garaslog.ui.home.HomeScreen
import io.github.omii623.garaslog.ui.home.HomeUiState
import io.github.omii623.garaslog.ui.settings.SettingsActions
import io.github.omii623.garaslog.ui.settings.SettingsScreen
import io.github.omii623.garaslog.ui.settings.SettingsUiState
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Képernyőkép-tesztek emulátor nélkül (Robolectric + Roborazzi). A referencia képek a `src/test/screenshots`
 * mappában vannak; a CI (`verifyRoborazziDebug`) ezekhez hasonlít, eltérésnél elbukik és feltölti a különbséget.
 * Szándékos változás után: `./gradlew :app:recordRoborazziDebug`, és a frissült képeket is commitold.
 *
 * Az állapotok rögzítettek (dátum, hónap, összegek), így a képek nem függnek a mai naptól.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// Üres Application: a CashApplication adatbázist és háttérfeladatot indítana, a képekhez nem kell.
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, theme: ThemeMode = ThemeMode.LIGHT, content: @Composable () -> Unit) {
        compose.setContent { CashAppTheme(theme) { Surface { content() } } }
        // A Windowson és Linuxon rögzített képek között apró élsimítási eltérés lehet: 0,5% alatt nem hiba.
        compose.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/$name.png",
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f),
            ),
        )
    }

    private val day = LocalDate.of(2026, 3, 14)

    private fun row(
        id: Long,
        type: TransactionType,
        date: LocalDate,
        category: String?,
        subcategory: String?,
        color: Long?,
        icon: String?,
        amount: String,
    ) = TransactionRowUi(
        id = id,
        type = type,
        date = date,
        categoryName = category,
        subcategoryName = subcategory,
        categoryColor = color,
        categoryIcon = icon,
        accountName = "Bankszámla",
        fromCurrency = "HUF",
        toCurrency = null,
        rateText = null,
        amountText = amount,
    )

    private val home = HomeUiState(
        isLoading = false,
        month = YearMonth.of(2026, 3),
        baseCurrencyCode = "HUF",
        totalBalance = "1 245 300 Ft",
        balancesByCurrency = listOf("820 000 Ft", "650,00 €", "45 000 din.", "300,00 $"),
        monthIncome = "+620 000",
        monthExpense = "−410 500",
        monthNet = "+209 500",
        pendingCount = 2,
        canReconcile = true,
        daysSinceCheck = 26,
        recent = listOf(
            row(1, TransactionType.EXPENSE, day, "Élelmiszer", "Bevásárlás", 0xFFEF5350, "food", "−12 500 Ft"),
            row(2, TransactionType.EXCHANGE, day.minusDays(1), null, null, null, null, "250,63 €")
                .copy(toCurrency = "EUR", rateText = "1 € = 399 Ft"),
            row(3, TransactionType.INCOME, day.minusDays(5), "Fizetés", "Alapbér", 0xFF2E7D32, "work", "+620 000 Ft"),
        ),
    )

    @Test
    fun fooldal() = capture("fooldal") { HomeScreen(home, HomeActions()) }

    @Test
    fun fooldal_sotet() = capture("fooldal_sotet", ThemeMode.DARK) { HomeScreen(home, HomeActions()) }

    @Test
    fun fooldal_rejtett_osszegekkel() = capture("fooldal_rejtett") {
        HomeScreen(
            home.copy(
                amountsHidden = true,
                totalBalance = "*****",
                balancesByCurrency = emptyList(),
                monthIncome = "*****",
                monthExpense = "*****",
                monthNet = "*****",
            ),
            HomeActions(),
        )
    }

    @Test
    fun fooldal_ures() = capture("fooldal_ures") {
        HomeScreen(
            HomeUiState(
                isLoading = false,
                month = YearMonth.of(2026, 3),
                baseCurrencyCode = "HUF",
                totalBalance = "0 Ft",
                monthIncome = "0",
                monthExpense = "0",
                monthNet = "0",
            ),
            HomeActions(),
        )
    }

    @Test
    fun beallitasok() = capture("beallitasok") {
        SettingsScreen(
            SettingsUiState(
                isLoading = false,
                language = AppLanguage.SYSTEM,
                themeMode = ThemeMode.SYSTEM,
                baseCurrency = "HUF",
                currencies = listOf(Currency("HUF", "Magyar forint", "Ft", 0), Currency("EUR", "Euró", "€", 2)),
                hideAmounts = true,
            ),
            SettingsActions(),
        )
    }
}

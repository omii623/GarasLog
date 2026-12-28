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
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.account.AccountDetailScreen
import io.github.omii623.garaslog.ui.account.AccountDetailUiState
import io.github.omii623.garaslog.ui.account.AccountItemUi
import io.github.omii623.garaslog.ui.components.TransactionRowUi
import io.github.omii623.garaslog.ui.reconcile.DiffDirection
import io.github.omii623.garaslog.ui.reconcile.ItemSheetActions
import io.github.omii623.garaslog.ui.reconcile.ItemSheetContent
import io.github.omii623.garaslog.ui.reconcile.ItemSheetUi
import io.github.omii623.garaslog.ui.reconcile.ReconcileActions
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllActions
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllRowUi
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllScreen
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllUiState
import io.github.omii623.garaslog.ui.reconcile.ReconcileScreen
import io.github.omii623.garaslog.ui.reconcile.ReconcileSettleScreen
import io.github.omii623.garaslog.ui.reconcile.ReconcileStep
import io.github.omii623.garaslog.ui.reconcile.ReconcileUiState
import io.github.omii623.garaslog.ui.reconcile.SettleActions
import io.github.omii623.garaslog.ui.reconcile.SettleItemUi
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.SubcategoryOption
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Az egyenleg-egyeztetés képernyői. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class ReconcileScreenshotTest {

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

    private val day = LocalDate.of(2026, 3, 14)
    private val food = CategoryOption(3, "Élelmiszer", 0xFFEF5350, "food")
    private val vacation = CategoryOption(7, "Nyaralás", 0xFF26C6DA, "vacation")
    private val categories = listOf(
        CategoryOption(1, "Lakhatás", 0xFF5C6BC0, "home"),
        CategoryOption(2, "Számlák", 0xFFFFA726, "bills"),
        food,
        CategoryOption(4, "Közlekedés", 0xFF26A69A, "transport"),
        CategoryOption(5, "Szórakozás", 0xFFAB47BC, "movie"),
        CategoryOption(6, "Vásárlás", 0xFFFF7043, "shopping"),
        vacation,
    )

    private val shortfall = ReconcileUiState(
        isLoading = false,
        accountName = "Készpénz",
        accountIcon = "cash",
        accountColor = 0xFF2E7D32,
        currencyCode = "HUF",
        currencySymbol = "Ft",
        date = day,
        today = day,
        amountText = "71850",
        expectedText = "84 300 Ft",
        actualText = "71 850 Ft",
        differenceText = "−12 450 Ft",
        direction = DiffDirection.LESS,
    )

    private val split = shortfall.copy(
        step = ReconcileStep.SETTLE,
        items = listOf(
            SettleItemUi(SettleKind.EXPENSE, "Élelmiszer · Bevásárlás", "food", 0xFFEF5350, day.minusDays(2), "piac", "−6 500 Ft"),
            SettleItemUi(SettleKind.TRANSFER_OUT, "Bankszámla", null, null, day, "", "−1 500 Ft"),
        ),
        remainingText = "−4 450 Ft",
        remainingDirection = DiffDirection.LESS,
        progress = 0.64f,
    )

    private val sheet = ItemSheetUi(
        kind = SettleKind.EXPENSE,
        amountText = "6500",
        currencySymbol = "Ft",
        amountError = false,
        remainingText = "−12 450 Ft",
        categories = categories,
        categoryId = 3,
        categoryError = false,
        subcategories = listOf(SubcategoryOption(1, "Bevásárlás"), SubcategoryOption(2, "Étterem"), SubcategoryOption(3, "Rendelés")),
        subcategoryId = 1,
        otherAccounts = listOf(AccountOption(2, "Bankszámla", "HUF")),
        otherAccountId = 2,
        otherAccountError = false,
        date = day,
        maxDate = day,
        note = "piac",
    )

    private val rows = listOf(
        ReconcileAllRowUi(
            1, "Készpénz", "cash", 0xFF2E7D32, "Ft", "71850", false, "84 300 Ft", "71 850 Ft", "−12 450 Ft", DiffDirection.LESS, vacation,
        ),
        ReconcileAllRowUi(
            2, "Bankszámla", "bank", 0xFF1565C0, "Ft", "612480", false, "612 480 Ft", "612 480 Ft", "0 Ft", DiffDirection.MATCH, null,
        ),
        ReconcileAllRowUi(
            3, "Készpénz EUR", "cash", 0xFF29B6F6, "€", "250", false, "240,00 €", "250,00 €", "+10,00 €", DiffDirection.MORE, null,
        ),
        ReconcileAllRowUi(4, "Készpénz USD", "cash", 0xFF66BB6A, "$", "", false, "120,00 $", "", "", null, null),
    )
    private val all = ReconcileAllUiState(
        isLoading = false, date = day, today = day, rows = rows, common = vacation, hasShortfall = true, hasSurplus = true, canContinue = true,
    )

    @Test fun hiany() = capture("egyeztetes_hiany") { ReconcileScreen(shortfall, ReconcileActions()) }

    @Test fun hiany_sotet() = capture("egyeztetes_hiany_sotet", ThemeMode.DARK) { ReconcileScreen(shortfall, ReconcileActions()) }

    @Test fun hiany_nagy_betukkel() = capture("egyeztetes_hiany_nagy_betu", fontScale = 1.6f) { ReconcileScreen(shortfall, ReconcileActions()) }

    @Test fun egyezik() = capture("egyeztetes_egyezik") {
        ReconcileScreen(
            shortfall.copy(amountText = "84300", actualText = "84 300 Ft", differenceText = "0 Ft", direction = DiffDirection.MATCH), ReconcileActions(),
        )
    }

    @Test fun tobblet_jelzesekkel() = capture("egyeztetes_tobblet_jelzesek") {
        ReconcileScreen(
            shortfall.copy(
                amountText = "90000", actualText = "90 000 Ft", differenceText = "+5 700 Ft", direction = DiffDirection.MORE,
                pendingNames = listOf("Netflix", "Edzőterem"), futureCount = 1, laterCheck = day.plusDays(9),
            ),
            ReconcileActions(),
        )
    }

    @Test fun rejtett() = capture("egyeztetes_rejtett") {
        ReconcileScreen(
            shortfall.copy(
                canReveal = true, amountsHidden = true, expectedText = "*****", differenceText = "*****", direction = DiffDirection.HIDDEN,
            ),
            ReconcileActions(),
        )
    }

    @Test fun felosztas() = capture("egyeztetes_felosztas") { ReconcileSettleScreen(split, SettleActions()) }

    @Test fun felosztas_sotet() = capture("egyeztetes_felosztas_sotet", ThemeMode.DARK) { ReconcileSettleScreen(split, SettleActions()) }

    @Test fun tetel_lap() = capture("egyeztetes_tetel") { ItemSheetContent(sheet, ItemSheetActions()) }

    @Test fun tetel_lap_atvezetes() = capture("egyeztetes_atvezetes") {
        ItemSheetContent(sheet.copy(kind = SettleKind.TRANSFER_OUT), ItemSheetActions())
    }

    @Test fun tobb_szamla() = capture("egyeztetes_tobb_szamla") { ReconcileAllScreen(all, ReconcileAllActions()) }

    @Test fun `több számlánál a későbbi egyeztetés jelzése az eltérő sorban látszik`() = capture("egyeztetes_tobb_szamla_kesobbi") {
        ReconcileAllScreen(all.copy(rows = listOf(rows[0].copy(laterCheck = day.plusDays(9))) + rows.drop(1)), ReconcileAllActions())
    }

    @Test fun tobb_szamla_nagy_betukkel() = capture("egyeztetes_tobb_szamla_nagy_betu", fontScale = 1.6f) {
        ReconcileAllScreen(all, ReconcileAllActions())
    }

    @Test fun tobb_szamla_rendezes() = capture("egyeztetes_tobb_szamla_rendezes") {
        ReconcileAllScreen(all.copy(step = ReconcileStep.SETTLE), ReconcileAllActions())
    }

    @Test fun tobb_szamla_rendezes_sotet() = capture("egyeztetes_tobb_szamla_rendezes_sotet", ThemeMode.DARK) {
        ReconcileAllScreen(all.copy(step = ReconcileStep.SETTLE), ReconcileAllActions())
    }

    private val account = AccountDetailUiState(
        isLoading = false,
        account = AccountItemUi(1, "Készpénz", "cash", 0xFF2E7D32, "HUF", "71 850 Ft", false),
        initialBalance = "50 000 Ft",
        lastCheck = day,
        transactions = listOf(
            TransactionRowUi(
                id = 1, type = TransactionType.EXPENSE, date = day, categoryName = null, subcategoryName = null, categoryColor = null,
                categoryIcon = null, accountName = "Készpénz", fromCurrency = "HUF", toCurrency = null, rateText = null,
                amountText = "−4 450 Ft", isAdjustment = true,
            ),
            TransactionRowUi(
                id = 2, type = TransactionType.EXCHANGE, date = day, categoryName = null, subcategoryName = null, categoryColor = null,
                categoryIcon = null, accountName = "Készpénz", fromCurrency = "HUF", toCurrency = "HUF", rateText = null,
                amountText = "−1 500 Ft", targetAccountName = "Bankszámla",
            ),
        ),
    )

    @Test fun szamla_oldala() = capture("egyeztetes_szamla_oldala") { AccountDetailScreen(account, onBack = {}, onEdit = {}) }

    /** Képernyőnél hosszabb lista: a sorok egy összefüggő kártyának látszanak. */
    @Test fun szamla_oldala_hosszu() = capture("szamla_oldala_hosszu") {
        AccountDetailScreen(account.copy(transactions = longList), onBack = {}, onEdit = {})
    }

    @Test fun szamla_oldala_hosszu_sotet() = capture("szamla_oldala_hosszu_sotet", ThemeMode.DARK) {
        AccountDetailScreen(account.copy(transactions = longList), onBack = {}, onEdit = {})
    }

    @Test fun szamla_oldala_ures() = capture("szamla_oldala_ures") {
        AccountDetailScreen(account.copy(transactions = emptyList(), lastCheck = null, isArchived = true), onBack = {}, onEdit = {})
    }

    private val longList = List(40) { i ->
        account.transactions[i % 2].copy(id = i + 1L, date = day.minusDays(i / 3L), amountText = "−${i + 1} 500 Ft")
    }
}

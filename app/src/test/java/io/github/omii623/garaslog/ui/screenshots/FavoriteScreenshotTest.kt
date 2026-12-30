package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.favorite.FavoriteEditActions
import io.github.omii623.garaslog.ui.favorite.FavoriteEditScreen
import io.github.omii623.garaslog.ui.favorite.FavoriteEditUiState
import io.github.omii623.garaslog.ui.favorite.FavoriteUi
import io.github.omii623.garaslog.ui.favorite.FavoritesScreen
import io.github.omii623.garaslog.ui.favorite.FavoritesUiState
import io.github.omii623.garaslog.ui.quick.QuickSamples
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A kedvencek listája és szerkesztője. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class FavoriteScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, theme: ThemeMode = ThemeMode.LIGHT, content: @Composable () -> Unit) {
        compose.setContent { CashAppTheme(theme) { Surface { content() } } }
        compose.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/$name.png",
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        )
    }

    private val list = FavoritesUiState(
        isLoading = false,
        items = listOf(
            FavoriteUi(1, "Kávé", TransactionType.EXPENSE, "coffee", 0xFFEF5350, "Élelmiszer · Kávézó · Készpénz", "−890 Ft"),
            FavoriteUi(2, "Ebéd", TransactionType.EXPENSE, "food", 0xFFEF5350, "Élelmiszer · Étterem", "−2 400 Ft"),
            FavoriteUi(3, "Edzés", TransactionType.EXPENSE, "sport", 0xFF26A69A, "Sport", null, categoryArchived = true),
            FavoriteUi(4, "Borravaló", TransactionType.INCOME, "money", 0xFF66BB6A, "Egyéb bevétel · Készpénz", "+1 000 Ft"),
        ),
    )

    private val new = QuickSamples.withSubcategories.let {
        FavoriteEditUiState(isLoading = false, categories = it.categories, accounts = it.accounts, currency = Currency("HUF", "Magyar forint", "Ft", 0))
    }

    private val edited = new.copy(
        isNew = false, name = "Kávé", amountText = "890", account = new.accounts.first(), selectedCategoryId = 3,
        subcategories = QuickSamples.withSubcategories.subcategories, selectedSubcategoryId = 12,
    )

    @Composable
    private fun ListScreen(state: FavoritesUiState) = FavoritesScreen(state, {}, {}, {}, { _, _ -> })

    @Test fun `lista`() = capture("kedvencek_lista") { ListScreen(list) }

    @Test fun `lista sötét témában`() = capture("kedvencek_lista_sotet", ThemeMode.DARK) { ListScreen(list) }

    @Test fun `üres lista`() = capture("kedvencek_ures") { ListScreen(FavoritesUiState(isLoading = false)) }

    @Test fun `szerkesztő`() = capture("kedvenc_szerkeszto") { FavoriteEditScreen(edited, FavoriteEditActions()) }

    @Test fun `szerkesztő sötét témában`() = capture("kedvenc_szerkeszto_sotet", ThemeMode.DARK) { FavoriteEditScreen(edited, FavoriteEditActions()) }

    @Test fun `új kedvenc hiányos adatokkal`() = capture("kedvenc_hianyos") {
        FavoriteEditScreen(new.copy(amountText = "12,5", nameError = true, categoryError = true, amountError = true), FavoriteEditActions())
    }
}

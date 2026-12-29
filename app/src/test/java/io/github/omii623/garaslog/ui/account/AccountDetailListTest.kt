package io.github.omii623.garaslog.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.TransactionRowUi
import io.github.omii623.garaslog.ui.navigation.CashApp
import io.github.omii623.garaslog.ui.reconcile.FlowTestApplication
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** A számla tétellistája: csak a látható sorok készülnek el, és a görgetési hely megmarad. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = FlowTestApplication::class)
class AccountDetailListTest {

    @get:Rule
    val compose = createComposeRule()

    private fun row(id: Long) = TransactionRowUi(
        id = id, type = TransactionType.EXPENSE, date = LocalDate.of(2026, 3, 14), categoryName = "Tétel $id", subcategoryName = null,
        categoryColor = null, categoryIcon = null, accountName = "Készpénz", fromCurrency = "HUF", toCurrency = null, rateText = null,
        amountText = "−$id Ft",
    )

    private fun state(ids: LongProgression) = AccountDetailUiState(
        isLoading = false, account = AccountItemUi(1, "Készpénz", "cash", 0xFF2E7D32, "HUF", "0 Ft", false), transactions = ids.map(::row),
    )

    private fun rowCount() = compose.onAllNodes(hasTestTag(TestTags.TX_ROW)).fetchSemanticsNodes().size

    /** Régen minden sor egyszerre elkészült: ez néhány ezer tételnél több másodperc fagyás, majd összeomlás volt. */
    @Test fun `több ezer tételnél is csak a látható sorok készülnek el`() {
        var loadMore = 0
        compose.setContent { CashAppTheme { AccountDetailScreen(state(5000L downTo 1L), {}, {}, onLoadMore = { loadMore++ }) } }
        assertTrue("${rowCount()} sor", rowCount() in 5..30)
        assertEquals(0, loadMore)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(4990)
        compose.waitForIdle()
        assertTrue("${rowCount()} sor", rowCount() in 5..40)
        assertEquals(1, loadMore)
    }

    @Test fun `új tétel nem mozdítja el a görgetett listát`() {
        var state by mutableStateOf(state(200L downTo 1L))
        compose.setContent { CashAppTheme { AccountDetailScreen(state, {}, {}) } }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(103)
        compose.onNode(hasText("Tétel 100")).assertIsDisplayed()
        state = state(205L downTo 1L)
        compose.waitForIdle()
        compose.onNode(hasText("Tétel 100")).assertIsDisplayed()
    }

    @Test fun `koppintás közben megérkező újabb tételek nem nyelik el a koppintást`() {
        var state by mutableStateOf(state(200L downTo 1L))
        val opened = mutableListOf<Long>()
        compose.setContent { CashAppTheme { AccountDetailScreen(state, {}, {}, onTransaction = { opened += it.id }) } }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(202)
        // Az utolsó betöltött sor: ennek a kártyán elfoglalt helye is változik, amikor utána újabbak jönnek.
        val last = compose.onNode(hasText("Tétel 1") and hasTestTag(TestTags.TX_ROW))
        last.performTouchInput { down(center) }
        state = state(200L downTo -200L)
        compose.waitForIdle()
        last.performTouchInput { up() }
        assertEquals(listOf(1L), opened)
    }

    @Test fun `a teljes appban - görgetésre továbbtölt, és szerkesztésből visszalépve ugyanott marad`() {
        val container = ApplicationProvider.getApplicationContext<FlowTestApplication>().container
        runBlocking {
            val bank = container.accountRepository.observeAllWithBalance().first().single { it.account.name == "Bankszámla" }.account.id
            repeat(250) {
                container.transactionRepository.saveIncomeOrExpense(
                    TransactionEntity(
                        type = TransactionType.EXPENSE, date = LocalDate.now().minusDays(it.toLong()), amountMinor = 1L + it, currencyCode = "HUF",
                        accountId = bank, accountAmountMinor = 1L + it,
                    ),
                )
            }
        }
        compose.setContent { CashAppTheme { CashApp() } }
        click(TestTags.nav("more"))
        click(TestTags.menu("accounts"))
        await(hasText("Bankszámla")).onFirst().performClick()
        await(hasTestTag(TestTags.REC_OPEN))
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(95)
        // Az első 100 tétel után a 200. is elérhető lesz.
        compose.waitUntil(TIMEOUT) { runCatching { list.performScrollToIndex(200) }.isSuccess }
        // Mind a 250 betöltődött (3 elem van a tételek előtt): innentől a háttérben már nem változik a lista.
        compose.waitUntil(TIMEOUT) { runCatching { list.performScrollToIndex(252) }.isSuccess }
        list.performScrollToIndex(200)
        val target = hasText("−198\u00A0Ft")
        await(target).onFirst().performClick()
        await(hasTestTag(TestTags.TX_AMOUNT) and hasSetTextAction())
        await(hasContentDescription("Vissza")).onFirst().performClick()
        await(hasTestTag(TestTags.REC_OPEN).not() and target).onFirst().assertIsDisplayed()
    }

    private fun await(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).also { nodes ->
        compose.waitUntil(matcher.description, TIMEOUT) { nodes.fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(tag: String) = await(hasTestTag(tag)).onFirst().performClick()

    private companion object {
        const val TIMEOUT = 10_000L
    }
}

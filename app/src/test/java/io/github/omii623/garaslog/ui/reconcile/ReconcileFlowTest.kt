package io.github.omii623.garaslog.ui.reconcile

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.seed.DatabaseSeeder
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.navigation.CashApp
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A valódi app a kezdő adatokkal, de hálózat, háttérfeladat és alkalmazászár nélkül. */
class FlowTestApplication : CashApplication() {
    override fun startUp() = runBlocking {
        val database = CashDatabase.build(this@FlowTestApplication)
        DatabaseSeeder(database).seedIfEmpty()
        database.close()
    }
}

/** Az egyeztetés végigkattintva a teljes appban: navigáció, képernyők, ViewModelek és adatbázis együtt. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = FlowTestApplication::class)
class ReconcileFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<FlowTestApplication>().container

    @Before fun start() = compose.setContent { CashAppTheme { CashApp() } }

    private fun await(matcher: SemanticsMatcher) = compose.waitUntil(matcher.description, TIMEOUT) {
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun awaitGone(matcher: SemanticsMatcher) = compose.waitUntil("eltűnik: ${matcher.description}", TIMEOUT) {
        compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()
    }

    private fun click(matcher: SemanticsMatcher) {
        await(matcher)
        compose.onAllNodes(matcher).onFirst().performClick()
    }

    private fun click(tag: String) = click(hasTestTag(tag))

    private fun scrollAndClick(matcher: SemanticsMatcher) {
        await(matcher)
        compose.onAllNodes(matcher).onFirst().performScrollTo().performClick()
    }

    private fun type(tag: String, text: String) {
        await(hasTestTag(tag))
        compose.onNode(hasTestTag(tag) and hasSetTextAction()).performTextReplacement(text)
    }

    private fun openBankAccount() {
        click(TestTags.nav("more"))
        click(TestTags.menu("accounts"))
        click(hasText("Bankszámla"))
        await(hasTestTag(TestTags.REC_OPEN))
    }

    private fun balance(name: String): Long = runBlocking {
        container.accountRepository.observeAllWithBalance().first().single { it.account.name == name }.balanceMinor
    }

    @Test fun `egy számla - korrekció, visszavonás`() {
        openBankAccount()
        click(TestTags.REC_OPEN)
        type(TestTags.REC_AMOUNT, "5000")
        click(TestTags.REC_SIGN)
        await(hasText("Ennyivel kevesebb van"))
        scrollAndClick(hasTestTag(TestTags.REC_SAVE))
        await(hasText("Rendben, a számla egyezik."))
        await(hasText("Ma egyeztetve"))
        assertEquals(-5_000L, balance("Bankszámla"))
        click(hasText("Visszavonás"))
        awaitGone(hasText("Korrekció"))
        awaitGone(hasText("Ma egyeztetve"))
        assertEquals(0L, balance("Bankszámla"))
    }

    @Test fun `egy számla - felosztás, majd a korrekció utólagos rendezése és törlése`() {
        openBankAccount()
        click(TestTags.REC_OPEN)
        type(TestTags.REC_AMOUNT, "-5000")
        scrollAndClick(hasTestTag(TestTags.REC_EXPLAIN))
        // Kategória nélkül nem adható hozzá.
        click(TestTags.REC_ITEM_SAVE)
        await(hasText("Válassz kategóriát"))
        type(TestTags.REC_ITEM_AMOUNT, "3000")
        click(hasText("Élelmiszer"))
        click(TestTags.REC_ITEM_SAVE)
        await(hasText("A maradék −2\u00A0000\u00A0Ft"))
        // Vissza a beíráshoz: a tétel megmarad, onnan csak a rendezésen át lehet továbbmenni.
        click(TestTags.BACK)
        await(hasText("Mennyi van rajta valójában?"))
        click(hasText("Tovább"))
        click(TestTags.REC_SAVE)
        await(hasText("Rendben, a számla egyezik."))
        assertEquals(-5_000L, balance("Bankszámla"))

        click(hasText("Korrekció"))
        await(hasText("Mire ment el?"))
        awaitGone(hasText("Rendben, a számla egyezik.")) // különben eltakarná a gombot
        compose.onNode(hasTestTag(TestTags.REC_SAVE)).assertIsNotEnabled()
        click(TestTags.REC_ADD_ITEM)
        click(hasText("Átvezetés"))
        type(TestTags.REC_ITEM_AMOUNT, "500")
        click(TestTags.REC_ITEM_SAVE)
        await(hasText("Átvezetés · Készpénz"))
        click(TestTags.REC_SAVE)
        await(hasTestTag(TestTags.REC_OPEN))
        await(hasText("Bankszámla → Készpénz", substring = true))
        assertEquals(-5_000L to 500L, balance("Bankszámla") to balance("Készpénz"))

        click(hasText("Korrekció"))
        click(hasContentDescription("Törlés"))
        click(hasText("Törlés"))
        awaitGone(hasText("Korrekció"))
        await(hasTestTag(TestTags.REC_OPEN))
        assertEquals(-3_500L, balance("Bankszámla"))
    }

    @Test fun `több számla a főoldalról - közös kategória`() {
        await(hasText("Még nem volt"))
        click(TestTags.REC_OPEN_ALL)
        await(hasText("Csak azt írd be, amelyik eltér. Az üresen hagyott változatlan."))
        // Kitöltés nélkül is lezárható: minden változatlan.
        await(hasText("Kész, egyezik"))
        compose.onNode(hasTestTag(TestTags.REC_ALL_NEXT)).assertIsEnabled()
        type(TestTags.recAllAmount(1), "-1000")
        type(TestTags.recAllAmount(2), "-2500")
        await(hasText("2 számla kitöltve · 2 eltér"))
        click(TestTags.REC_ALL_NEXT)
        await(hasText("Mindet ugyanoda?"))
        click(TestTags.BACK)
        await(hasTestTag(TestTags.REC_ALL_NEXT))
        click(TestTags.REC_ALL_NEXT)
        click(TestTags.REC_ALL_CATEGORY)
        scrollAndClick(hasText("Nyaralás"))
        await(hasText("Nyaralás"))
        click(TestTags.REC_SAVE)
        await(hasText("Rendben, 5 számla egyeztetve."))
        await(hasText("Ma egyeztetve"))
        assertEquals(-1_000L to -2_500L, balance("Készpénz") to balance("Bankszámla"))
        // A számlák listájáról is elérhető.
        click(TestTags.nav("more"))
        click(TestTags.menu("accounts"))
        click(TestTags.REC_OPEN_ALL)
        await(hasText("Csak azt írd be, amelyik eltér. Az üresen hagyott változatlan.") and !hasScrollAction())
    }

    @Test fun `dátumválasztó, és üzenet, ha közben változott az egyenleg`() {
        openBankAccount()
        click(TestTags.REC_OPEN)
        // A dátumválasztó megnyílik, és Mégse után marad a mai nap.
        click(hasText("Dátum"))
        click(hasText("Mégse"))
        click(hasText("Dátum"))
        click(hasText("OK"))
        type(TestTags.REC_AMOUNT, "-700")
        await(hasText("Ennyivel kevesebb van"))
        // Egy másik kapcsolaton át módosul az egyenleg: erről a képernyő nem értesül, a mentés viszont észreveszi.
        updateBankInitialBalance(100)
        scrollAndClick(hasTestTag(TestTags.REC_SAVE))
        await(hasText("Megváltozott az egyenleg"))
        assertEquals(100L, balance("Bankszámla"))
        click(hasText("OK"))
        awaitGone(hasText("Megváltozott az egyenleg"))
    }

    @Test fun `a kimutatásban látszik a korrekció, a hibás összeg jelzést kap`() {
        click(TestTags.REC_OPEN_ALL)
        type(TestTags.recAllAmount(3), "1,234")
        await(hasText("Érvénytelen összeg"))
        compose.onNode(hasTestTag(TestTags.REC_ALL_NEXT)).assertIsNotEnabled()
        type(TestTags.recAllAmount(3), "")
        type(TestTags.recAllAmount(1), "-700")
        click(TestTags.REC_ALL_NEXT)
        click(TestTags.REC_SAVE)
        await(hasText("Rendben, 5 számla egyeztetve."))
        click(TestTags.nav("reports"))
        await(hasText("Korrekció"))
    }

    private fun updateBankInitialBalance(minor: Long) {
        val database = CashDatabase.build(ApplicationProvider.getApplicationContext())
        database.openHelper.writableDatabase.execSQL("UPDATE accounts SET initialBalanceMinor = $minor WHERE name = 'Bankszámla'")
        database.close()
    }

    private companion object {
        const val TIMEOUT = 8_000L
    }
}

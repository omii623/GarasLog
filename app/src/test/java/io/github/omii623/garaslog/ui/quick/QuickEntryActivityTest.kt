package io.github.omii623.garaslog.ui.quick

import android.os.Bundle
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.seed.DatabaseSeeder
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.TestTags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Az Application hálózat és háttérfeladat nélkül: csak a zárkezelő indul el. */
class QuickTestApplication : CashApplication() {
    override fun startUp() = container.appLockManager.start()
}

/** Az egész út a valódi ablakkal: indítás a kért típussal, rögzítés, majd a Részletek a főablakban. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = QuickTestApplication::class)
class QuickEntryActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<QuickTestApplication>()

    @Before fun seed() = runBlocking {
        val database = CashDatabase.build(app)
        DatabaseSeeder(database).seedIfEmpty()
        database.close()
    }

    @Test fun `bevétel felvétele, majd Részletek`() {
        ActivityScenario.launch<QuickEntryActivity>(QuickEntryActivity.intent(app, TransactionType.INCOME)).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasText("Fizetés"), TIMEOUT)
            compose.onNodeWithTag(TestTags.quickKey("5")).performClick()
            compose.onNodeWithTag(TestTags.quickKey("000")).performClick()
            compose.waitUntilAtLeastOneExists(hasText("+5\u00A0000\u00A0Ft"), TIMEOUT)
            compose.onNodeWithText("Fizetés").performClick()
            compose.onNodeWithTag(TestTags.QUICK_SAVE).performClick()
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.QUICK_SAVED), TIMEOUT)

            val saved = runBlocking { app.container.transactionRepository.observeRecent(5).first() }.single()
            assertEquals(TransactionType.INCOME, saved.type)
            assertEquals(5_000L, saved.amountMinor)

            compose.onNodeWithTag(TestTags.QUICK_DETAILS).performClick()
            compose.waitForIdle()
            assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component?.className)
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test fun `az ujjlenyomat ablaka mindig az elöl lévő Activityn jelenik meg`() {
        val main = Robolectric.buildActivity(MainActivity::class.java).setup()
        val authenticator = app.container.biometricAuthenticator
        main.pause()
        val quick = Robolectric.buildActivity(QuickEntryActivity::class.java, QuickEntryActivity.intent(app, TransactionType.EXPENSE)).setup()
        assertSame(quick.get(), authenticator.host)
        // Az átlátszó ablak alatt a főablak nem állt le: visszatéréskor csak onResume jön, a másik leépítése pedig utána.
        quick.pause()
        main.resume()
        quick.stop().destroy()
        assertSame(main.get(), authenticator.host)
        main.pause().stop().destroy()
    }

    @Test fun `ha a rendszer közben leállította az appot, a bevétel ablaka bevételként tér vissza`() {
        // Mentett állapottal, de új ViewModellel indul: ez történik a folyamat leállítása után.
        Robolectric.buildActivity(QuickEntryActivity::class.java, QuickEntryActivity.intent(app, TransactionType.INCOME)).use {
            it.setup(Bundle())
            compose.waitUntilAtLeastOneExists(hasText("Fizetés"), TIMEOUT)
        }
    }

    /** Két kedvenc a valódi adatbázisban; visszaadja az azonosítójukat. */
    private fun twoFavorites(): List<Long> = runBlocking {
        val container = app.container
        val category = container.categoryRepository.observeCategories(CategoryType.EXPENSE).first().first()
        listOf(890L, 2_400L).map {
            container.favoriteRepository.save(
                FavoriteEntity(name = "Kedvenc $it", type = TransactionType.EXPENSE, categoryId = category.id, amountMinor = it, currencyCode = "HUF"),
            )
        }
    }

    private fun favoriteIntent(id: Long) = QuickEntryActivity.intent(app, TransactionType.EXPENSE, favoriteId = id)

    @Test fun `a kedvenc kitöltve nyílik, magától nem ment`() {
        val (coffee, _) = twoFavorites()
        ActivityScenario.launch<QuickEntryActivity>(favoriteIntent(coffee)).use {
            compose.waitUntilAtLeastOneExists(hasText("−890\u00A0Ft"), TIMEOUT)
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.QUICK_SELECTED_CATEGORY), TIMEOUT)
            assertTrue(runBlocking { app.container.transactionRepository.observeRecent(5).first() }.isEmpty())
        }
    }

    @Test fun `ha a rendszer közben leállította az appot, a legutóbb megnyitott kedvenc tér vissza, nem az első`() {
        val (coffee, lunch) = twoFavorites()
        val state = Bundle()
        Robolectric.buildActivity(QuickEntryActivity::class.java, favoriteIntent(coffee)).use {
            it.setup()
            compose.waitUntilAtLeastOneExists(hasText("−890\u00A0Ft"), TIMEOUT)
            it.newIntent(favoriteIntent(lunch))
            compose.waitUntilAtLeastOneExists(hasText("−2\u00A0400\u00A0Ft"), TIMEOUT)
            it.pause().stop().saveInstanceState(state)
        }
        // A rendszer az első kérést adja vissza, a mentett állapottal és új ViewModellel.
        Robolectric.buildActivity(QuickEntryActivity::class.java, favoriteIntent(coffee)).use {
            it.setup(state)
            compose.waitUntilAtLeastOneExists(hasText("−2\u00A0400\u00A0Ft"), TIMEOUT)
        }
    }

    @Test fun `az elfelejtett PIN visszaállítása után a főablak nyílik meg, ott állítható be az új PIN`() {
        ActivityScenario.launch<QuickEntryActivity>(QuickEntryActivity.intent(app, TransactionType.EXPENSE)).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.quickKey("5")), TIMEOUT)
            app.container.appLockManager.requestPinSetup()
            compose.waitForIdle()
            assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component?.className)
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test fun `korábbi, már lezárt PIN-visszaállítás miatt nem lép ki`() {
        app.container.appLockManager.requestPinSetup()
        ActivityScenario.launch<QuickEntryActivity>(QuickEntryActivity.intent(app, TransactionType.EXPENSE)).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.quickKey("5")), TIMEOUT)
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }

    @Test fun `forgatás után nem játszódik le újra a nyitás`() {
        ActivityScenario.launch<QuickEntryActivity>(QuickEntryActivity.intent(app, TransactionType.EXPENSE)).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.quickKey("5")), TIMEOUT)
            compose.waitUntil(TIMEOUT) { scenario.sheetFraction() == 1f }
            compose.mainClock.autoAdvance = false
            scenario.recreate()
            assertEquals(1f, scenario.sheetFraction())
        }
    }

    private fun ActivityScenario<QuickEntryActivity>.sheetFraction(): Float {
        var fraction = -1f
        onActivity { fraction = it.motion.sheetFraction }
        return fraction
    }

    @Test fun `az X a záró animáció után bezárja az ablakot`() {
        ActivityScenario.launch<QuickEntryActivity>(QuickEntryActivity.intent(app, TransactionType.EXPENSE)).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.QUICK_CLOSE), TIMEOUT)
            compose.onNodeWithTag(TestTags.QUICK_CLOSE).performClick()
            compose.waitForIdle()
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test fun `a háttérben lejárt Mentve kártya ablaka is bezárul`() {
        ActivityScenario.launch<QuickEntryActivity>(QuickEntryActivity.intent(app, TransactionType.INCOME)).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasText("Fizetés"), TIMEOUT)
            compose.onNodeWithTag(TestTags.quickKey("5")).performClick()
            compose.onNodeWithText("Fizetés").performClick()
            // Megállított órával: különben a kártya ideje még az előtérben lejárna.
            compose.mainClock.autoAdvance = false
            compose.onNodeWithTag(TestTags.QUICK_SAVE).performClick()
            compose.waitUntil(TIMEOUT) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithTag(TestTags.QUICK_SAVED).fetchSemanticsNodes().isNotEmpty()
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.onActivity { assertFalse(it.isFinishing) }
            compose.mainClock.advanceTimeBy(2 * SAVED_CARD_MILLIS)
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test fun `záródás közben újra megnyitva nem záródik be`() {
        Robolectric.buildActivity(QuickEntryActivity::class.java, QuickEntryActivity.intent(app, TransactionType.EXPENSE)).use {
            it.setup()
            compose.waitUntilAtLeastOneExists(hasTestTag(TestTags.quickKey("5")), TIMEOUT)
            it.get().motion.close()
            it.newIntent(QuickEntryActivity.intent(app, TransactionType.INCOME))
            compose.waitUntilAtLeastOneExists(hasText("Fizetés"), TIMEOUT)
            compose.waitForIdle()
            assertFalse(it.get().isFinishing)
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}

package io.github.omii623.garaslog.widget

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Parcelable
import android.util.SparseArray
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.navigation.AppPage
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/** Mi látszik a Keretek widgeten, és mit nyit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class BudgetsWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val large = WidgetSize(320, 220)
    private val small = WidgetSize(150, 150)

    private fun texts(
        frame: WidgetFrame, renderer: BudgetsRenderer = WidgetSamples.budgets, context: Context = app,
    ) = renderer.views(context, frame).allTexts(app).filter { it.isNotEmpty() }

    private fun rows(size: WidgetSize, context: Context = app) =
        WidgetSamples.budgets.views(context, WidgetFrame(1, size)).apply(app, null).findViewById<ViewGroup>(R.id.widget_rows)

    private fun context(change: Configuration.() -> Unit) = app.createConfigurationContext(Configuration(app.resources.configuration).apply(change))

    @Test fun `összegek nélkül sehol nincs összeg, a felolvasónak sem`() {
        listOf(large, small).forEach { size ->
            val texts = texts(WidgetFrame(1, size))
            assertTrue("$texts", texts.none { "Ft" in it || "€" in it || "\u00A0" in it })
            assertTrue("$texts", "85%" in texts)
        }
    }

    @Test fun `összegekkel a maradék és a túllépés látszik`() {
        val texts = texts(WidgetFrame(1, large, showAmounts = true))
        assertTrue("$texts", texts.containsAll(listOf("Keretek", "december", "18\u00A0400\u00A0Ft maradt", "3\u00A0200\u00A0Ft túllépés")))
        assertTrue("$texts", "Élelmiszer, 18\u00A0400\u00A0Ft maradt" in texts)
    }

    @Test fun `kis méretben egy keret és a napi összeg`() {
        val texts = texts(WidgetFrame(1, small, showAmounts = true))
        assertTrue("$texts", texts.containsAll(listOf("Élelmiszer", "18\u00A0400\u00A0Ft", "maradt", "4 napra, napi 4\u00A0600\u00A0Ft")))
        assertTrue("$texts", "Közlekedés" !in texts)
        assertTrue("még 4 nap" in texts(WidgetFrame(1, small)))
    }

    @Test fun `kis méretben ami nem fér ki, az egészben marad el`() {
        fun bottom(height: Int) = WidgetSamples.budgets.views(app, WidgetFrame(1, WidgetSize(150, height))).apply(app, null)
            .findViewById<View>(R.id.widget_bottom).visibility
        assertEquals(View.VISIBLE, bottom(150))
        assertEquals(View.GONE, bottom(120))
    }

    @Test fun `hiányzó árfolyamnál a szám csak határ`() {
        val renderer = BudgetsRenderer(listOf(WidgetSamples.incompleteBudget), WidgetSamples.today)
        assertTrue("legfeljebb 18\u00A0400\u00A0Ft maradt" in texts(WidgetFrame(1, large, showAmounts = true), renderer))
        assertTrue("legalább 85%" in texts(WidgetFrame(1, large), renderer))
        assertTrue("a napi összeg is bizonytalan", texts(WidgetFrame(1, small, showAmounts = true), renderer).none { "napi" in it })
    }

    @Test fun `csak a választott kategóriák látszanak, törölt választás helyett nem kerül ki más`() {
        val chosen = texts(WidgetFrame(1, large, WidgetOptions(listOf("2"))))
        assertTrue("Közlekedés" in chosen && "Élelmiszer" !in chosen)
        assertTrue("Keret megadása" in texts(WidgetFrame(1, large, WidgetOptions(listOf("99")))))
        assertTrue("Keret megadása" in texts(WidgetFrame(1, large), BudgetsRenderer(emptyList(), WidgetSamples.today)))
    }

    @Test fun `annyi sor, amennyi elfér, nagy betűnél kevesebb és ikon nélkül`() {
        assertEquals(1, rows(WidgetSize(320, 90)).childCount)
        assertEquals(2, rows(WidgetSize(320, 150)).childCount)
        assertEquals(3, rows(large).childCount)
        val big = rows(WidgetSize(320, 180), context { fontScale = 2f })
        assertEquals(1, big.childCount)
        assertEquals(View.GONE, big.getChildAt(0).findViewById<View>(R.id.widget_icon).visibility)
    }

    @Test fun `túllépésnél a szín mellett jel is van`() {
        val rows = rows(large)
        assertEquals(listOf(View.GONE, View.GONE, View.VISIBLE), (0..2).map { rows.getChildAt(it).findViewById<View>(R.id.widget_alert).visibility })
    }

    /** A kezdőképernyő így építi újra a widgetet, pl. sötét témára váltáskor. A sorok sávjainak közös az azonosítója. */
    @Test fun `a sávok a kezdőképernyő újraépítése után is a saját értéküket mutatják`() {
        fun View.bars() = findViewById<ViewGroup>(R.id.widget_rows).let { rows ->
            listOf(R.id.widget_bar_warning, R.id.widget_bar_ok, R.id.widget_bar_over)
                .mapIndexed { row, bar -> rows.getChildAt(row).findViewById<ProgressBar>(bar) }
                .onEach { assertEquals(View.VISIBLE, it.visibility) }
                .map { it.progress }
        }
        fun view() = WidgetSamples.budgets.views(app, WidgetFrame(1, large)).apply(app, null)
        val before = view()
        val state = SparseArray<Parcelable>().also(before::saveHierarchyState)
        val after = view().apply { restoreHierarchyState(state) }
        assertTrue("${before.bars()}", before.bars().all { it > 0 })
        assertEquals(before.bars(), after.bars())
    }

    @Test fun `angolul angolul ír`() {
        val texts = texts(WidgetFrame(1, large, showAmounts = true), context = context { setLocale(Locale.ENGLISH) })
        assertTrue("$texts", texts.containsAll(listOf("Budgets", "December", "18\u00A0400\u00A0Ft left")))
    }

    @Test fun `minden sor a saját kategóriájával nyit, a fejléc a Kategóriák oldalt`() {
        val view = WidgetSamples.budgets.views(app, WidgetFrame(1, large)).apply(app, null)
        val rows = view.findViewById<ViewGroup>(R.id.widget_rows)
        val opened = (0..1).map { rows.getChildAt(it).performClick(); checkNotNull(shadowOf(app).nextStartedActivity) }
        val expected = listOf(1L, 2L).map { QuickEntryActivity.intent(app, TransactionType.EXPENSE, categoryId = it) }
        expected.zip(opened).forEach { (wanted, intent) -> assertSameTarget(wanted, intent) }
        view.performClick()
        assertSameTarget(MainActivity.openPageIntent(app, AppPage.CATEGORIES), shadowOf(app).nextStartedActivity)
    }

    @Test fun `a hónap a mai napé`() {
        val january = WidgetSamples.budgets.copy(today = LocalDate.of(2027, 1, 1))
        assertTrue("január" in texts(WidgetFrame(1, large), january))
    }
}

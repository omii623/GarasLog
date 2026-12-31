package io.github.omii623.garaslog.widget

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.domain.recurring.DueItem
import io.github.omii623.garaslog.domain.recurring.DueOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/** Mi látszik az Esedékes tételek widgeten; összeg és név csak engedéllyel kerülhet a kezdőképernyőhöz. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class DueWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val large = WidgetSize(320, 260)
    private val small = WidgetSize(150, 150)
    private val sizes = listOf(large, small, WidgetSize(320, 70), WidgetSize(110, 40))
    private val today = WidgetSamples.today
    private val names = listOf("Villanyszámla", "Lakbér", "Edzőterem", "Fizetés")

    private fun apply(frame: WidgetFrame, renderer: DueRenderer = WidgetSamples.due, context: Context = app): View =
        renderer.views(context, frame).apply(app, null)

    private fun texts(frame: WidgetFrame, renderer: DueRenderer = WidgetSamples.due, context: Context = app) =
        apply(frame, renderer, context).allTexts().filter { it.isNotEmpty() }

    private fun context(change: Configuration.() -> Unit) = app.createConfigurationContext(Configuration(app.resources.configuration).apply(change))

    /** Egyetlen tétel, [days] nap múlva. */
    private fun single(days: Long): DueRenderer {
        val item = DueItem(today.plusDays(days), WidgetSamples.dueLine)
        return DueRenderer(DueOverview(if (days <= 0) 1 else 0, 0, listOf(item)), today)
    }

    @Test fun `a tételek neve és napja, a várók száma a fejlécben`() {
        val texts = texts(WidgetFrame(1, large))
        assertTrue("$texts", texts.containsAll(listOf("Esedékes", "2 vár jóváhagyásra") + names))
        assertTrue("$texts", texts.containsAll(listOf("tegnap lejárt", "ma", "holnap", "január 5., 8 nap múlva")))
    }

    @Test fun `jóváhagyás után a várók felirata a már kitett widgetről is eltűnik`() {
        val view = apply(WidgetFrame(1, large))
        val alert = view.findViewById<View>(R.id.widget_side_alert)
        assertEquals(View.VISIBLE, alert.visibility)
        single(3).views(app, WidgetFrame(1, large)).reapply(app, view)
        assertEquals(View.GONE, alert.visibility)
    }

    @Test fun `összegek nélkül sehol nincs összeg, a felolvasónak sem`() {
        for (size in sizes) for (scale in listOf(1f, 2f)) {
            val texts = texts(WidgetFrame(1, size), context = context { fontScale = scale })
            assertTrue("$texts", texts.none { "Ft" in it || "\u00A0" in it })
        }
    }

    @Test fun `összegekkel előjelesen látszik`() {
        val texts = texts(WidgetFrame(1, large, showAmounts = true))
        assertTrue("$texts", texts.containsAll(listOf("−150\u00A0000\u00A0Ft", "+420\u00A0000\u00A0Ft")))
    }

    @Test fun `csak darabszámnál se név, se összeg nem jut ki, bekapcsolt összegekkel sem`() {
        for (size in sizes) for (scale in listOf(1f, 2f)) {
            val frame = WidgetFrame(1, size, WidgetOptions(countOnly = true), showAmounts = true)
            val texts = texts(frame, context = context { fontScale = scale })
            assertTrue("$texts", texts.none { text -> "Ft" in text || names.any { it in text } })
        }
        val texts = texts(WidgetFrame(1, large, WidgetOptions(countOnly = true)))
        assertEquals(listOf("Esedékes", "2 vár jóváhagyásra", "1 jön 7 napon belül"), texts)
    }

    @Test fun `a lejárt és a mai figyelmeztető színű, a későbbi nem`() {
        fun urgent(days: Long): Boolean {
            val view = apply(WidgetFrame(1, large), single(days))
            val (shown, hidden) = listOf(R.id.widget_due_urgent, R.id.widget_due_later).map { view.findViewById<View>(it) }
                .partition { it.visibility == View.VISIBLE }
            assertEquals(1, shown.size)
            assertEquals("a rejtett nézet üres", "", (hidden.single() as TextView).text.toString())
            return shown.single().id == R.id.widget_due_urgent
        }
        assertEquals(listOf(true, true, true, false, false), listOf(-3L, -1L, 0L, 1L, 8L).map(::urgent))
    }

    @Test fun `az esedékesség szövege`() {
        fun text(days: Long, context: Context = app) = texts(WidgetFrame(1, large), single(days), context).last()
        assertEquals("3 napja lejárt", text(-3))
        assertEquals("2 napja lejárt", text(-2))
        assertEquals("december 30., 2 nap múlva", text(2))
        assertEquals("2028.01.02., 370 nap múlva", text(370))
        val english = context { setLocale(Locale.ENGLISH) }
        assertEquals(
            listOf("3 days overdue", "due yesterday", "today", "tomorrow", "January 5, in 8 days"),
            listOf(-3L, -1L, 0L, 1L, 8L).map { text(it, english) },
        )
        assertTrue("2 awaiting approval" in texts(WidgetFrame(1, large), context = english))
    }

    @Test fun `kis méretben a várók száma és a legközelebbi tétel`() {
        val view = apply(WidgetFrame(1, small))
        assertEquals("2 vár", view.findViewById<TextView>(R.id.widget_value_warning).text)
        assertEquals("Villanyszámla", view.findViewById<TextView>(R.id.widget_name).text)
        assertEquals("tegnap lejárt", view.findViewById<TextView>(R.id.widget_due_urgent).text)
        assertEquals("2 vár jóváhagyásra, Villanyszámla, tegnap lejárt", view.contentDescription)
        val count = apply(WidgetFrame(1, small, WidgetOptions(countOnly = true)))
        assertEquals("2 vár jóváhagyásra, tegnap lejárt", count.contentDescription)
    }

    @Test fun `alacsony kis widgeten előbb a cím, aztán a név marad el`() {
        fun visible(height: Int) = apply(WidgetFrame(1, WidgetSize(150, height))).let { view ->
            listOf(R.id.widget_title, R.id.widget_name, R.id.widget_due_urgent).map { view.findViewById<View>(it).visibility == View.VISIBLE }
        }
        assertEquals(listOf(true, true, true), visible(100))
        assertEquals(listOf(false, true, true), visible(76))
        assertEquals(listOf(false, false, true), visible(60))
        assertEquals(listOf(false, false, false), visible(40))
    }

    @Test fun `ha semmi nem vár, a fejlécben nincs figyelmeztetés`() {
        val view = apply(WidgetFrame(1, large), single(3))
        assertEquals(View.GONE, view.findViewById<View>(R.id.widget_side_alert).visibility)
        assertEquals(View.VISIBLE, apply(WidgetFrame(1, small), single(3)).findViewById<View>(R.id.widget_value_ok).visibility)
    }

    @Test fun `üresen egy mondat`() {
        val empty = DueRenderer(DueOverview(0, 0, emptyList()), today)
        sizes.forEach { assertEquals(listOf("Nincs esedékes tétel", "Ismétlődő tételek"), texts(WidgetFrame(1, it), empty)) }
    }

    @Test fun `annyi sor, amennyi elfér, nagy betűnél kevesebb, ikon és napszám nélkül`() {
        fun rows(size: WidgetSize, showAmounts: Boolean = false, context: Context = app) =
            apply(WidgetFrame(1, size, showAmounts = showAmounts), context = context).findViewById<ViewGroup>(R.id.widget_rows)
        assertEquals(1, rows(WidgetSize(320, 110)).childCount)
        assertEquals(3, rows(WidgetSize(320, 200)).childCount)
        assertEquals(4, rows(large).childCount)
        val big = rows(large, showAmounts = true, context { fontScale = 2f })
        assertEquals(1, big.childCount)
        assertEquals(View.GONE, big.getChildAt(0).findViewById<View>(R.id.widget_icon).visibility)
        assertEquals("−18\u00A0400\u00A0Ft", big.getChildAt(0).findViewById<TextView>(R.id.widget_amount_expense).text)
        val later = DueRenderer(DueOverview(0, 0, listOf(DueItem(LocalDate.of(2027, 1, 5), WidgetSamples.dueLine))), today)
        assertTrue("jan. 5." in texts(WidgetFrame(1, large), later, context { fontScale = 2f }))
    }

    @Test fun `koppintásra a főablak nyílik`() {
        listOf(large, small).forEach { size ->
            apply(WidgetFrame(1, size)).performClick()
            assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component?.className)
        }
    }
}

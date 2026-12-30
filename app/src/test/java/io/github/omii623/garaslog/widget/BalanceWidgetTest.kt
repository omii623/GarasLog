package io.github.omii623.garaslog.widget

import android.app.Application
import android.content.res.Configuration
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Az egyenleg csak engedéllyel kerülhet a kezdőképernyőhöz, és csak a választott számláé. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class BalanceWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val size = WidgetSize(160, 84)
    private val bank = WidgetOptions(items = listOf("2"))

    private fun apply(frame: WidgetFrame, renderer: BalanceRenderer = WidgetSamples.balances) = renderer.views(app, frame).apply(app, null)

    @Test fun `engedély nélkül csillagok, és semmi nem árulja el az összeget`() {
        for (size in listOf(size, WidgetSize(330, 180), WidgetSize(110, 40))) for (scale in listOf(1f, 2f)) {
            val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
            val view = WidgetSamples.balances.views(context, WidgetFrame(1, size, bank)).apply(app, null)
            val texts = view.allTexts()
            assertTrue("$texts", texts.none { "Ft" in it || "−" in it || "312" in it })
            assertTrue("$texts", texts.containsAll(listOf("Bankszámla", "*****", "Bankszámla, az egyenleg rejtve")))
            assertEquals("a színe se árulkodjon", View.GONE, view.findViewById<View>(R.id.widget_value_over).visibility)
        }
    }

    @Test fun `engedéllyel a választott számla egyenlege, a mínusz piros`() {
        val view = apply(WidgetFrame(1, size, bank, showAmounts = true))
        val value = view.findViewById<TextView>(R.id.widget_value_over)
        assertEquals("−1\u00A0312\u00A0500\u00A0Ft", value.text.toString())
        assertEquals(View.VISIBLE, value.visibility)
        assertEquals("Bankszámla, −1\u00A0312\u00A0500\u00A0Ft", view.contentDescription)
        assertTrue(view.allTexts().none { "Készpénz" in it })
    }

    @Test fun `az engedély visszavonása után a kitett widgeten sem marad ott az összeg`() {
        val view = apply(WidgetFrame(1, size, bank, showAmounts = true))
        WidgetSamples.balances.views(app, WidgetFrame(1, size, bank)).reapply(app, view)
        val texts = view.allTexts()
        assertTrue("$texts", texts.none { "Ft" in it })
    }

    @Test fun `választás előtt az első számla`() {
        assertTrue(apply(WidgetFrame(1, size)).allTexts().contains("Készpénz"))
    }

    @Test fun `ha a választott számla megszűnt, nem kerül ki helyette másik`() {
        val texts = apply(WidgetFrame(1, size, WidgetOptions(items = listOf("9")), showAmounts = true)).allTexts()
        assertEquals(listOf("Nincs megjeleníthető számla", "Számlák megnyitása"), texts.filter { it.isNotEmpty() })
    }
}

package io.github.omii623.garaslog.widget

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.model.FavoriteItem
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Mi látszik a Kedvencek widgeten, és mit nyit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class FavoritesWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val wide = WidgetSize(330, 90)

    private fun texts(frame: WidgetFrame, renderer: FavoritesRenderer = WidgetSamples.favorites) =
        renderer.views(app, frame).allTexts(app).filter { it.isNotEmpty() }

    private fun buttons(size: WidgetSize, showAmounts: Boolean = false, context: Context = app): List<View> {
        val views = WidgetSamples.favorites.views(context, WidgetFrame(1, size, showAmounts = showAmounts))
        val row = views.apply(app, null).findViewById<ViewGroup>(R.id.widget_rows)
        return (0 until row.childCount).map(row::getChildAt)
    }

    private fun View.shows(id: Int) = findViewById<View>(id).visibility == View.VISIBLE

    @Test fun `összegek nélkül sehol nincs összeg, a felolvasónak sem`() {
        listOf(wide, WidgetSize(330, 40), WidgetSize(160, 200)).forEach { size ->
            val texts = texts(WidgetFrame(1, size))
            assertTrue("$texts", texts.none { text -> "Ft" in text || "\u00A0" in text || text.any(Char::isDigit) })
            assertTrue("$texts", "Kávé" in texts)
        }
    }

    @Test fun `összegekkel a név alatt az összeg, ahol van`() {
        val texts = texts(WidgetFrame(1, wide, showAmounts = true))
        assertTrue("$texts", texts.containsAll(listOf("Kávé", "890\u00A0Ft", "Kávé, 890\u00A0Ft", "Ebéd, 2\u00A0400\u00A0Ft", "Vásárlás")))
        assertEquals(listOf(true, true, true, false), buttons(wide, showAmounts = true).map { it.shows(R.id.widget_amount) })
    }

    @Test fun `a szélesség dönti el, hány gomb fér ki, legfeljebb négy`() {
        assertEquals(listOf(1, 2, 3, 4, 4), listOf(110, 160, 250, 330, 600).map { buttons(WidgetSize(it, 90)).size })
    }

    @Test fun `alacsony widgeten előbb az ikon, aztán az összeg marad el, a felolvasónak megmarad`() {
        assertTrue(buttons(WidgetSize(330, 80), showAmounts = true).all { it.shows(R.id.widget_icon) })
        val low = buttons(WidgetSize(330, 60), showAmounts = true).first()
        assertEquals(listOf(false, true), listOf(low.shows(R.id.widget_icon), low.shows(R.id.widget_amount)))
        val lowest = buttons(WidgetSize(330, 40), showAmounts = true).first()
        assertEquals(listOf(false, false), listOf(lowest.shows(R.id.widget_icon), lowest.shows(R.id.widget_amount)))
        assertEquals("Kávé, 890\u00A0Ft", lowest.contentDescription)
    }

    @Test fun `nagy betűnél az ikon elmarad`() {
        val big = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = 1.5f })
        assertTrue(buttons(WidgetSize(330, 200), context = big).none { it.shows(R.id.widget_icon) })
    }

    @Test fun `csak a választott kedvencek látszanak, törölt választás helyett nem kerül ki más`() {
        val chosen = texts(WidgetFrame(1, wide, WidgetOptions(listOf("2"))))
        assertTrue("$chosen", "Ebéd" in chosen && "Kávé" !in chosen)
        val gone = texts(WidgetFrame(1, wide, WidgetOptions(listOf("99"))))
        assertTrue("$gone", gone.containsAll(listOf("Nincs megjeleníthető kedvenc", "Kedvencek szerkesztése")))
    }

    @Test fun `kedvenc nélkül a felvételét ajánlja, és a listát nyitja`() {
        val view = FavoritesRenderer(emptyList()).views(app, WidgetFrame(1, wide)).apply(app, null)
        assertTrue("Még nincs kedvenced" in view.allTexts())
        view.performClick()
        assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component?.className)
    }

    @Test fun `minden gomb a saját kedvencével nyit, összeg a kérésben sincs`() {
        val opened = buttons(wide, showAmounts = true).map { it.performClick(); checkNotNull(shadowOf(app).nextStartedActivity) }
        opened.forEach { intent ->
            assertEquals(QuickEntryActivity::class.java.name, intent.component?.className)
            val extras = checkNotNull(intent.extras)
            @Suppress("DEPRECATION") // típustól független kiolvasás
            assertTrue(extras.keySet().none { "Ft" in extras.get(it).toString() || extras.get(it) == 890L })
        }
        val expected = (1L..4L).map { QuickEntryActivity.intent(app, TransactionType.EXPENSE, favoriteId = it) }
        assertEquals(expected.size, opened.size)
        expected.zip(opened).forEach { (wanted, intent) -> assertSameTarget(wanted, intent) }
    }

    @Test fun `archivált kategória kedvence nem látszik, hiányzó pénznemnél nincs összeg`() {
        fun item(id: Long, currency: String?, archived: Boolean = false) = FavoriteItem(
            FavoriteEntity(id, "Kedvenc $id", TransactionType.EXPENSE, categoryId = 1, amountMinor = 100, currencyCode = currency),
            "Élelmiszer", "food", 0, archived, null, null,
        )
        val lines = favoriteLines(listOf(item(1, "HUF"), item(2, "HUF", archived = true), item(3, "USD"), item(4, null)), mapOf("HUF" to WidgetSamples.forint))
        assertEquals(listOf(1L to "100\u00A0Ft", 3L to null, 4L to null), lines.map { it.id to it.amount })
    }
}

package io.github.omii623.garaslog.widget

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.domain.money.CurrencyConverter
import io.github.omii623.garaslog.domain.money.CurrencyConverter.ExchangeRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/** Mi látszik az Árfolyam widgeten, és milyen korúnak mondja az árfolyamot. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class RatesWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val large = WidgetSize(320, 220)
    private val small = WidgetSize(150, 80)
    private val today = WidgetSamples.today

    @Before fun use24Hours() = set24Hours(true)

    private fun set24Hours(on: Boolean) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, if (on) "24" else "12")
    }

    private fun apply(size: WidgetSize, renderer: RatesRenderer = WidgetSamples.rates, options: WidgetOptions = WidgetOptions(), context: Context = app) =
        renderer.views(context, WidgetFrame(1, size, options)).apply(app, null)

    private fun fetched(date: LocalDate) = WidgetSamples.rates.copy(fetchedAt = WidgetSamples.fetchedAt(date))

    /** A látszó felirat a letöltés idejéről, és hogy figyelmeztető-e. */
    private fun age(renderer: RatesRenderer, size: WidgetSize = large, context: Context = app): Pair<String, Boolean> {
        val view = apply(size, renderer, context = context)
        val alert = view.findViewById<TextView>(R.id.widget_side_alert)
        val normal = view.findViewById<TextView>(R.id.widget_side)
        assertTrue("pontosan az egyik látszik", (alert.visibility == View.VISIBLE) != (normal.visibility == View.VISIBLE))
        val isOld = alert.visibility == View.VISIBLE
        return (if (isOld) alert else normal).text.toString() to isOld
    }

    private fun context(change: Configuration.() -> Unit) = app.createConfigurationContext(Configuration(app.resources.configuration).apply(change))

    @Test fun `nagy méretben név, árfolyam és a letöltés ideje`() {
        val texts = apply(large).allTexts()
        assertTrue("$texts", texts.containsAll(listOf("Árfolyam", "Euró", "1 € = 399 Ft", "1 $ = 367,1 Ft", "1 din. = 3,41 Ft", "ma, 8:12")))
    }

    @Test fun `két napos kortól figyelmeztet, addig a nap neve látszik`() {
        assertEquals("ma, 8:12" to false, age(fetched(today)))
        assertEquals("tegnap, 8:12" to false, age(fetched(today.minusDays(1))))
        assertEquals("2 napos, dec. 26." to true, age(fetched(today.minusDays(2))))
        assertEquals("3 napos, dec. 25." to true, age(fetched(today.minusDays(3)), small))
        assertEquals("visszaállított óra", "dec. 29., 8:12" to false, age(fetched(today.plusDays(1))))
    }

    @Test fun `angolul, 12 órás idővel`() {
        set24Hours(false)
        val english = context { setLocale(Locale.ENGLISH) }
        // Az idő és a napszak közti szóköz fajtája Android-verziónként más.
        assertEquals("today, 8:12 AM", age(fetched(today), context = english).first.replace(Regex("[\\u202F\\u00A0]"), " "))
        assertEquals("3 days old, Dec 25", age(fetched(today.minusDays(3)), context = english).first)
        val texts = apply(large, context = english).allTexts()
        assertTrue("$texts", texts.containsAll(listOf("Exchange rates", "Euro")))
    }

    @Test fun `kis méretben egy pénznem, a felolvasónak a teljes árfolyam`() {
        val view = apply(small)
        assertEquals("399 Ft", view.findViewById<TextView>(R.id.widget_rate).text)
        assertEquals("Euró, 1 € = 399 Ft, ma, 8:12", view.contentDescription)
        assertTrue(view.allTexts().none { "$" in it })
        assertEquals("egy sor magasan is", "399 Ft", apply(WidgetSize(320, 70)).findViewById<TextView>(R.id.widget_rate).text)
    }

    @Test fun `jelvény nélkül a kis méretben is ott az egyenlet bal oldala`() {
        assertEquals("1 € = 399 Ft", apply(WidgetSize(120, 80)).findViewById<TextView>(R.id.widget_rate).text)
        val big = apply(small, context = context { fontScale = 2f })
        assertEquals("1 € = 399 Ft", big.findViewById<TextView>(R.id.widget_rate).text)
        assertEquals(View.GONE, big.findViewById<View>(R.id.widget_icon).visibility)
    }

    @Test fun `hiányzó árfolyam helyett szám nem látszik`() {
        val missing = WidgetSamples.rates.copy(rows = listOf(WidgetSamples.rateRows.first().copy(value = null)))
        listOf(large, small).forEach { size ->
            val view = apply(size, missing)
            assertEquals("nincs árfolyam", view.findViewById<TextView>(R.id.widget_rate_none).text)
            assertEquals(View.GONE, view.findViewById<View>(R.id.widget_rate).visibility)
            assertTrue(view.allTexts().none { "=" in it })
        }
    }

    @Test fun `letöltés előtt és pénznem nélkül a teendő látszik`() {
        assertEquals(listOf("Még nincs árfolyam", "Letöltés"), apply(large, WidgetSamples.rates.copy(fetchedAt = null)).allTexts())
        val none = listOf("Nincs megjeleníthető pénznem", "Pénznemek megnyitása")
        assertEquals(none, apply(large, WidgetSamples.rates.copy(rows = emptyList())).allTexts())
        assertEquals("a választott pénznemet törölték", none, apply(large, options = WidgetOptions(listOf("CHF"))).allTexts())
    }

    @Test fun `csak a választott pénznem látszik`() {
        val texts = apply(large, options = WidgetOptions(listOf("USD"))).allTexts()
        assertTrue("$texts", "1 $ = 367,1 Ft" in texts && texts.none { "€" in it })
    }

    @Test fun `annyi sor, amennyi elfér, nagy betűnél kevesebb és ikon nélkül`() {
        fun rows(size: WidgetSize, context: Context = app) = apply(size, context = context).findViewById<ViewGroup>(R.id.widget_rows)
        assertEquals(1, rows(WidgetSize(320, 92)).childCount)
        assertEquals(2, rows(WidgetSize(320, 140)).childCount)
        assertEquals(3, rows(large).childCount)
        val big = rows(large, context { fontScale = 2f })
        assertEquals(1, big.childCount)
        assertEquals(View.GONE, big.getChildAt(0).findViewById<View>(R.id.widget_icon).visibility)
        assertEquals("1 € = 399 Ft", big.getChildAt(0).findViewById<TextView>(R.id.widget_rate).text)
    }

    @Test fun `az irány és a kerekítés a Pénznemek oldalé, az alap pénznem változhat`() {
        val currencies = listOf(WidgetSamples.forint, WidgetSamples.euro, WidgetSamples.dinar).associateBy { it.code }
        val converter = CurrencyConverter(listOf(ExchangeRate("EUR", "HUF", 399.0), ExchangeRate("EUR", "RSD", 117.0))) { currencies.getValue(it).decimals }
        val forint = RatesWidgetContent.rows("HUF", currencies, converter)
        assertEquals(listOf("EUR", "RSD"), forint.map { it.currency.code })
        assertEquals(RateRow(WidgetSamples.euro, "€", "Ft", "399"), forint.first())
        val euro = RatesWidgetContent.rows("EUR", currencies, converter)
        assertEquals("a drágább marad balra", RateRow(WidgetSamples.forint, "€", "Ft", "399"), euro.first())
    }

    @Test fun `koppintásra a főablak nyílik`() {
        listOf(large, small).forEach { size ->
            apply(size).performClick()
            assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component?.className)
        }
    }
}

package io.github.omii623.garaslog.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** A widgetek gombjai és a parancsikonok a gyors rögzítést nyitják, a megfelelő típussal. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU", application = Application::class)
class QuickWidgetsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = AppWidgetManager.getInstance(app)

    private fun place(widget: QuickWidget): Int = shadowOf(manager).createWidget(widget.provider, widget.layout)

    private fun view(id: Int): View = shadowOf(manager).getViewFor(id)

    private fun openedType(): String? {
        val intent = checkNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(QuickEntryActivity::class.java.name, intent.component?.className)
        return intent.getStringExtra(QuickEntryActivity.EXTRA_TYPE)
    }

    @Test fun `a Kiadás widget csak kiadást nyit`() {
        val view = view(place(QuickWidget.EXPENSE))
        assertNull(view.findViewById<View>(R.id.widget_income))
        assertEquals("Kiadás", view.findViewById<TextView>(R.id.widget_expense_label).text)
        view.findViewById<View>(R.id.widget_expense).performClick()
        assertEquals(TransactionType.EXPENSE.name, openedType())
    }

    @Test fun `a két gomb két külön típust nyit`() {
        val view = view(place(QuickWidget.EXPENSE_INCOME))
        view.findViewById<View>(R.id.widget_income).performClick()
        assertEquals(TransactionType.INCOME.name, openedType())
        view.findViewById<View>(R.id.widget_expense).performClick()
        assertEquals(TransactionType.EXPENSE.name, openedType())
    }

    @Test fun `keskenyen csak ikon, de a felolvasó tudja a nevét`() {
        val id = place(QuickWidget.EXPENSE_INCOME)
        manager.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 120) })
        QuickWidgets.update(app, manager, QuickWidget.EXPENSE_INCOME, id)
        assertEquals(View.GONE, view(id).findViewById<View>(R.id.widget_income_texts).visibility)
        assertEquals("Új bevétel", view(id).findViewById<View>(R.id.widget_income).contentDescription)
        manager.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) })
        QuickWidgets.update(app, manager, QuickWidget.EXPENSE_INCOME, id)
        assertEquals(View.VISIBLE, view(id).findViewById<View>(R.id.widget_income_texts).visibility)
    }

    @Test fun `a választott számla neve a gombon és a felolvasásban is benne van, a másik gombon nem`() {
        val id = place(QuickWidget.EXPENSE_INCOME)
        QuickWidgets.update(app, manager, QuickWidget.EXPENSE_INCOME, id, mapOf(WidgetButton(id, TransactionType.EXPENSE) to "Bankkártya"))
        val name = view(id).findViewById<TextView>(R.id.widget_expense_account)
        assertEquals("Bankkártya", name.text)
        assertEquals(View.VISIBLE, name.visibility)
        assertEquals("Új kiadás: Bankkártya", view(id).findViewById<View>(R.id.widget_expense).contentDescription)
        assertEquals(View.GONE, view(id).findViewById<View>(R.id.widget_income_account).visibility)
    }

    @Test fun `két egyforma widget külön azonosítóval nyit`() {
        val first = place(QuickWidget.EXPENSE)
        val second = place(QuickWidget.EXPENSE)
        listOf(first, second).forEach { id ->
            view(id).findViewById<View>(R.id.widget_expense).performClick()
            assertEquals(id, shadowOf(app).nextStartedActivity.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
        }
    }

    @Test fun `a gyors ablakot más app nem nyithatja meg`() {
        val info = app.packageManager.getActivityInfo(ComponentName(app, QuickEntryActivity::class.java), 0)
        assertFalse(info.exported)
    }

    /** Az XML-ben szöveg a cél osztálya és a típus: átnevezéskor ez a teszt szól. */
    @Test fun `a parancsikonok létező képernyőre és típusra mutatnak`() {
        val types = mutableListOf<String>()
        val parser = app.resources.getXml(R.xml.shortcuts)
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "intent" -> {
                    assertEquals(app.packageName, parser.getAttributeValue(ANDROID, "targetPackage"))
                    assertEquals(QuickEntryActivity::class.java.name, parser.getAttributeValue(ANDROID, "targetClass"))
                }
                "extra" -> {
                    assertEquals(QuickEntryActivity.EXTRA_TYPE, parser.getAttributeValue(ANDROID, "name"))
                    types += parser.getAttributeValue(ANDROID, "value")
                }
            }
        }
        assertEquals(listOf(TransactionType.EXPENSE.name, TransactionType.INCOME.name), types)
    }

    @Test fun `a részletek a futó főablakot használja`() {
        val intent = MainActivity.openTransactionIntent(app, 42)
        // SINGLE_TOP nélkül a CLEAR_TOP újraépítené a főablakot.
        val reuse = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        assertEquals(reuse, intent.flags and reuse)
        // Ha nem egyezne az ikon kérésével, az ikon egy második főablakot nyitna a futó fölé.
        val icon = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName(app, MainActivity::class.java))
        assertTrue(icon.filterEquals(intent))
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}

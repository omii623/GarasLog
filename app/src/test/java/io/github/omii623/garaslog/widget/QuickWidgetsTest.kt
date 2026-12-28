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
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickEntryActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(View.GONE, view(id).findViewById<View>(R.id.widget_income_label).visibility)
        assertEquals("Új bevétel", view(id).findViewById<View>(R.id.widget_income).contentDescription)
        manager.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) })
        QuickWidgets.update(app, manager, QuickWidget.EXPENSE_INCOME, id)
        assertEquals(View.VISIBLE, view(id).findViewById<View>(R.id.widget_income_label).visibility)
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
        val intent = MainActivity.openTransactionIntent(app, TransactionType.EXPENSE, 42)
        assertNotNull(intent.component)
        assertEquals(Intent.FLAG_ACTIVITY_SINGLE_TOP, intent.flags and (Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}

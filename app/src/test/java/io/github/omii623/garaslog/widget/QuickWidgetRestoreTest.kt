package io.github.omii623.garaslog.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.quick.QuickTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Új telefonra költözés: a rendszer fajtánként külön üzenetben közli a widgetek új azonosítóit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = QuickTestApplication::class)
class QuickWidgetRestoreTest {
    private val app = ApplicationProvider.getApplicationContext<QuickTestApplication>()

    private fun restore(widget: QuickWidget, old: Int, new: Int) {
        app.sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_RESTORED)
                .setComponent(ComponentName(app, widget.provider))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, intArrayOf(old))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(new)),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun `mindkét widget megtartja a saját számláját`() = runBlocking {
        val installation = File(app.noBackupFilesDir, "installation_id").apply { parentFile?.mkdirs() }
        installation.writeText("régi telefon")
        val oldPhone = SettingsRepository(app).widgetAccounts
        oldPhone.set(QuickWidget.EXPENSE.name, WidgetButton(7, TransactionType.EXPENSE), 1)
        oldPhone.set(QuickWidget.EXPENSE_INCOME.name, WidgetButton(8, TransactionType.EXPENSE), 3)
        // A beállítások átjönnek a mentéssel, a telepítés azonosítója nem.
        installation.writeText("új telefon")
        val accounts = app.container.settingsRepository.widgetAccounts
        restore(QuickWidget.EXPENSE, old = 7, new = 8)
        restore(QuickWidget.EXPENSE_INCOME, old = 8, new = 9)
        val expected = mapOf(WidgetButton(8, TransactionType.EXPENSE) to 1L, WidgetButton(9, TransactionType.EXPENSE) to 3L)
        assertEquals(expected, withTimeout(10_000) { accounts.all.first { it == expected } })
    }
}

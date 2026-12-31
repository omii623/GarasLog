package io.github.omii623.garaslog.data.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A gyors rögzítés beállításai (alapszámla, animáció nélküli mód) az app mentésével együtt mozognak. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class QuickAccountBackupTest {
    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext())

    @Test fun `mentve és visszaállítva megmarad, régi mentésnél az alapérték jön`() = runBlocking {
        settings.setQuickEntryAccount(3)
        val backup = settings.snapshot()
        settings.setQuickEntryAccount(8)
        settings.restore(backup)
        assertEquals(3L, settings.quickEntryAccountId.first())
        settings.restore(emptyMap())
        assertNull(settings.quickEntryAccountId.first())
    }

    @Test fun `az animáció nélküli mód mentve és visszaállítva megmarad`() = runBlocking {
        settings.setQuickNoMotion(true)
        val backup = settings.snapshot()
        settings.setQuickNoMotion(false)
        settings.restore(backup)
        assertTrue(settings.quickNoMotion.first())
    }

    @Test fun `régi mentésnél vagy hibás értéknél az ablak animál`() = runBlocking {
        listOf(emptyMap<String, String>(), mapOf("quickNoMotion" to "igen")).forEach { backup ->
            settings.setQuickNoMotion(true)
            settings.restore(backup)
            assertFalse(settings.quickNoMotion.first())
        }
    }
}

package io.github.omii623.garaslog.ui.settings

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.security.ExternalActivityGuard
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A biometria-felvétel indítása és a zárkivétel kezelése. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BiometricEnrollmentTest {
    private class CountingGuard : ExternalActivityGuard {
        var begins = 0
        var ends = 0

        override fun beginExternalActivity() {
            begins++
        }

        override fun endExternalActivity() {
            ends++
        }
    }

    /** Az első [failures] indítás „nincs ilyen képernyő” hibát ad; a sikeres indításokat megjegyzi. */
    private class StartingContext(private val failures: Int) :
        ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        var attempts = 0
        val started = mutableListOf<String?>()

        override fun startActivity(intent: Intent) {
            attempts++
            if (attempts <= failures) throw ActivityNotFoundException()
            started += intent.action
        }
    }

    @Test fun `sikeres indításnál a zárkivétel megmarad`() {
        val guard = CountingGuard()
        val context = StartingContext(failures = 0)
        openBiometricEnrollment(context, guard)
        assertEquals(1, guard.begins)
        assertEquals(0, guard.ends)
        assertEquals(1, context.started.size)
    }

    @Test fun `ha csak a beállítások főoldala indul, a zárkivétel megmarad`() {
        val guard = CountingGuard()
        val context = StartingContext(failures = 1)
        openBiometricEnrollment(context, guard)
        assertEquals(listOf<String?>(Settings.ACTION_SETTINGS), context.started)
        assertEquals(0, guard.ends)
    }

    @Test fun `ha semmi sem indul, a zárkivétel megszűnik`() {
        val guard = CountingGuard()
        val context = StartingContext(failures = 2)
        openBiometricEnrollment(context, guard)
        assertEquals(2, context.attempts)
        assertEquals(1, guard.begins)
        assertEquals(1, guard.ends)
    }
}

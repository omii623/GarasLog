package io.github.omii623.garaslog.ui.settings

import android.app.Application
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A Beállítások BIZTONSÁG szakasza: kikapcsolt zárnál egy sor, bekapcsoltnál öt (TERV 3.). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h2000dp", application = Application::class)
class SecuritySectionTest {

    @get:Rule
    val compose = createComposeRule()

    private val lockOptionTags = listOf(
        TestTags.SETTINGS_CHANGE_PIN,
        TestTags.SETTINGS_BIOMETRIC,
        TestTags.SETTINGS_AUTO_LOCK,
        TestTags.SETTINGS_SCRAMBLED,
    )

    private fun setScreen(security: SecuritySettingsUi, actions: SettingsActions = SettingsActions()) {
        compose.setContent {
            CashAppTheme { SettingsScreen(SettingsUiState(isLoading = false, baseCurrency = "HUF", security = security), actions) }
        }
    }

    @Test fun `kikapcsolt zárnál csak az Alkalmazászár sor látszik`() {
        val requests = mutableListOf<Boolean>()
        setScreen(SecuritySettingsUi(lockEnabled = false), SettingsActions(onAppLock = { requests += it }))
        compose.onNodeWithText("BIZTONSÁG").assertExists()
        compose.onNodeWithTag(TestTags.SETTINGS_APP_LOCK).performScrollTo().performClick()
        lockOptionTags.forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        assertEquals(listOf(true), requests)
    }

    @Test fun `bekapcsolt zárnál mind az öt sor látszik`() {
        val requests = mutableListOf<Boolean>()
        var changePin = 0
        setScreen(
            SecuritySettingsUi(lockEnabled = true, biometricStatus = BiometricStatus.AVAILABLE),
            SettingsActions(onAppLock = { requests += it }, onChangePin = { changePin++ }),
        )
        lockOptionTags.forEach { compose.onNodeWithTag(it).assertExists() }
        compose.onNodeWithTag(TestTags.SETTINGS_CHANGE_PIN).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.SETTINGS_APP_LOCK).performScrollTo().performClick()
        assertEquals(1, changePin)
        assertEquals(listOf(false), requests)
    }

    @Test fun `biometria nélkül a kapcsoló letiltva, magyarázattal`() {
        var biometric = 0
        setScreen(
            SecuritySettingsUi(lockEnabled = true, biometricEnabled = true, biometricStatus = BiometricStatus.NONE_ENROLLED),
            SettingsActions(onBiometric = { biometric++ }),
        )
        compose.onNodeWithText("Nincs beállítva ujjlenyomat vagy arc a telefonon").assertExists()
        compose.onNodeWithTag(TestTags.SETTINGS_BIOMETRIC).performScrollTo().assertIsNotEnabled().performClick()
        assertEquals(0, biometric)
    }

    @Test fun `felvett biometria nélkül a rendszer beállításaihoz visz`() {
        var enroll = 0
        setScreen(
            SecuritySettingsUi(lockEnabled = true, biometricStatus = BiometricStatus.NONE_ENROLLED),
            SettingsActions(onBiometricEnroll = { enroll++ }),
        )
        compose.onNodeWithTag(TestTags.SETTINGS_BIOMETRIC_ENROLL).performScrollTo().performClick()
        assertEquals(1, enroll)
    }

    @Test fun `más letiltott állapotokban nincs beállítás-link, csak a magyarázat`() {
        setScreen(SecuritySettingsUi(lockEnabled = true, biometricStatus = BiometricStatus.NO_HARDWARE))
        compose.onNodeWithText("A telefonon nincs ujjlenyomat- vagy arcérzékelő").assertExists()
        compose.onNodeWithTag(TestTags.SETTINGS_BIOMETRIC_ENROLL).assertDoesNotExist()
    }
}

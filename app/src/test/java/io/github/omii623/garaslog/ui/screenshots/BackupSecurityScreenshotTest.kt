package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.domain.model.ThemeMode
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.backup.BackupActions
import io.github.omii623.garaslog.ui.backup.BackupScreen
import io.github.omii623.garaslog.ui.backup.BackupUiState
import io.github.omii623.garaslog.ui.backup.ExportPasswordDialog
import io.github.omii623.garaslog.ui.backup.ExportPasswordForm
import io.github.omii623.garaslog.ui.backup.ImportPasswordDialog
import io.github.omii623.garaslog.ui.backup.ImportPasswordUi
import io.github.omii623.garaslog.ui.backup.PasswordDialogFrame
import io.github.omii623.garaslog.ui.lock.ReauthAction
import io.github.omii623.garaslog.ui.lock.ReauthActions
import io.github.omii623.garaslog.ui.lock.ReauthScreen
import io.github.omii623.garaslog.ui.lock.ReauthUiState
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Random

/**
 * Megerősítés érzékeny műveletek előtt (mockup 11), a mentés titkosítása jelszóval és jelszó nélkül (12, 13), valamint a
 * titkosított mentés megnyitása hibás jelszóval (14), világos és sötét témában; a mintát lásd: [ScreenshotTest]. A
 * párbeszédablakokat ablak nélkül, a képernyő fölé rajzolja ([PasswordDialogFrame]): Robolectricben egy dialógusablakban
 * lévő szövegmező mellett a Compose sosem lesz „tétlen”. A jelszó kezdőértékként kerül a mezőbe.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class BackupSecurityScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f))

    private fun file(name: String, theme: ThemeMode) = "src/test/screenshots/$name${if (theme == ThemeMode.DARK) "_sotet" else ""}.png"

    private fun reauth(theme: ThemeMode) {
        val state = ReauthUiState(pending = ReauthAction.BACKUP_JSON, biometricAvailable = true)
        compose.setContent { CashAppTheme(theme) { Surface { ReauthScreen(state, ReauthActions(), random = Random(SEED)) } } }
        compose.onRoot().captureRoboImage(filePath = file("megerosites", theme), roborazziOptions = options)
    }

    /** A mentés képernyő, fölötte elsötétítve a [dialog] (ablak nélkül, lásd [PasswordDialogFrame]). */
    private fun backup(theme: ThemeMode, dialog: @Composable () -> Unit) {
        compose.setContent {
            CashAppTheme(theme) {
                Box(Modifier.fillMaxSize()) {
                    Surface { BackupScreen(BackupUiState(), BackupActions()) }
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = SCRIM_ALPHA)), contentAlignment = Alignment.Center) {
                        dialog()
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Az `AlertDialog` kinézete (Material 3: 28 dp sarkok, 24 dp belső margó) ablak nélkül. */
    private val inlineFrame: PasswordDialogFrame = { _, title, text, confirmButton, dismissButton ->
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(24.dp)) {
                ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                Spacer(Modifier.height(16.dp))
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dismissButton()
                    confirmButton()
                }
            }
        }
    }

    private fun capture(name: String, theme: ThemeMode) {
        compose.onRoot().captureRoboImage(filePath = file(name, theme), roborazziOptions = options)
    }

    private fun exportWithPassword(theme: ThemeMode) {
        val form = ExportPasswordForm(password = PASSWORD, repeat = PASSWORD)
        backup(theme) { ExportPasswordDialog(form, onFormChange = {}, onConfirm = {}, onDismiss = {}, frame = inlineFrame) }
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_CONFIRM).assertIsEnabled()
        capture("export_jelszo", theme)
    }

    private fun exportWithoutPassword(theme: ThemeMode) {
        backup(theme) {
            // A mezők állapotát élesben a ViewModel tartja; itt egy helyi állapot helyettesíti.
            var form by remember { mutableStateOf(ExportPasswordForm()) }
            ExportPasswordDialog(form, onFormChange = { form = it }, onConfirm = {}, onDismiss = {}, frame = inlineFrame)
        }
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_CONFIRM).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.BACKUP_NO_PASSWORD).performClick()
        compose.onNodeWithTag(TestTags.BACKUP_NO_PASSWORD_WARNING).assertExists()
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_CONFIRM).assertIsEnabled()
        capture("export_jelszo_nelkul", theme)
    }

    private fun importWrongPassword(theme: ThemeMode) {
        val state = ImportPasswordUi("garaslog-mentes-2026-12-21.json", wrongPassword = true, password = "rossz12")
        backup(theme) {
            ImportPasswordDialog(state, onPasswordChange = {}, onToggleVisible = {}, onSubmit = {}, onDismiss = {}, frame = inlineFrame)
        }
        compose.onNodeWithTag(TestTags.BACKUP_IMPORT_ERROR, useUnmergedTree = true).assertExists()
        capture("import_jelszo_hiba", theme)
    }

    @Test fun megerosites() = reauth(ThemeMode.LIGHT)

    @Test fun megerosites_sotet() = reauth(ThemeMode.DARK)

    @Test fun export_jelszo() = exportWithPassword(ThemeMode.LIGHT)

    @Test fun export_jelszo_sotet() = exportWithPassword(ThemeMode.DARK)

    @Test fun export_jelszo_nelkul() = exportWithoutPassword(ThemeMode.LIGHT)

    @Test fun export_jelszo_nelkul_sotet() = exportWithoutPassword(ThemeMode.DARK)

    @Test fun import_jelszo_hiba() = importWrongPassword(ThemeMode.LIGHT)

    @Test fun import_jelszo_hiba_sotet() = importWrongPassword(ThemeMode.DARK)

    private companion object {
        const val SEED = 2026L
        const val SCRIM_ALPHA = 0.32f
        const val PASSWORD = "nyari-szunet-2026"
    }
}

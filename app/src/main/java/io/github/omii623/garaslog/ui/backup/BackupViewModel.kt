package io.github.omii623.garaslog.ui.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.backup.Backup
import io.github.omii623.garaslog.data.backup.BackupFile
import io.github.omii623.garaslog.data.backup.BackupFormatException
import io.github.omii623.garaslog.data.backup.BackupManager
import io.github.omii623.garaslog.data.backup.BackupOperations
import io.github.omii623.garaslog.data.security.ExternalActivityGuard
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupMessage { JSON_EXPORTED, CSV_EXPORTED, RESTORED, EXPORT_FAILED }

/**
 * A titkosított mentés jelszókérő ablaka (mockup 14). A beírt jelszó a ViewModelben él (forgatás után is megmarad), de
 * nem kerül mentett állapotba, és a [toString] nem írja ki.
 *
 * @param fileName a kiválasztott fájl neve (ha ismert)
 * @param wrongPassword az előző próbálkozás nem sikerült („Hibás jelszó, vagy a fájl sérült.”)
 * @param checking a jelszó ellenőrzése (kulcsszármaztatás) folyamatban
 * @param password a mezőbe írt jelszó
 * @param visible a jelszó látható (szem ikon)
 */
data class ImportPasswordUi(
    val fileName: String?,
    val wrongPassword: Boolean = false,
    val checking: Boolean = false,
    val password: String = "",
    val visible: Boolean = false,
) {
    override fun toString() = "ImportPasswordUi(fileName=$fileName, wrongPassword=$wrongPassword, checking=$checking, visible=$visible)"
}

/**
 * A JSON-mentés jelszó-ablakának mezői (mockup 12, 13). A ViewModelben él (forgatás után is megmarad), az ablak
 * bezárásakor törlődik; nem kerül mentett állapotba, és a [toString] nem írja ki a jelszót.
 *
 * @param noPassword „Jelszó nélkül” bejelölve (a mezők letiltva)
 */
data class ExportPasswordForm(
    val password: String = "",
    val repeat: String = "",
    val visible: Boolean = false,
    val noPassword: Boolean = false,
) {
    /** A második mező már nem üres, és eltér az elsőtől. */
    val mismatch: Boolean get() = repeat.isNotEmpty() && password != repeat

    /** A „Mentés…” aktív: jelszó nélkül, vagy a két jelszó egyezik és elég hosszú. */
    val valid: Boolean get() = noPassword || (password.length >= MIN_BACKUP_PASSWORD_LENGTH && password == repeat)

    override fun toString() = "ExportPasswordForm(visible=$visible, noPassword=$noPassword)"
}

data class BackupUiState(
    val isWorking: Boolean = false,
    /** Beolvasott, jóváhagyásra váró mentés összesítője. */
    val pendingRestore: BackupManager.Summary? = null,
    val message: BackupMessage? = null,
    /** Visszaállítási hiba oka; null = nincs hiba. [BackupError.Unknown]: nem formátumhiba (pl. I/O). */
    val error: BackupError? = null,
    /** A JSON-mentés jelszó-párbeszédablaka (mockup 12, 13) és a mezői; null = nem látszik. */
    val exportForm: ExportPasswordForm? = null,
    /** A titkosított mentés jelszókérő ablaka; null = nem látszik. */
    val importPassword: ImportPasswordUi? = null,
    /** Visszaállítás után: a mentésben be volt kapcsolva az alkalmazászár, most nincs PIN → felajánljuk (K5). */
    val offerPinSetup: Boolean = false,
) {
    /** A JSON-mentés jelszó-párbeszédablaka látszik. */
    val exportDialog: Boolean get() = exportForm != null
}

sealed interface BackupError {
    data class Format(val reason: BackupFormatException.Reason) : BackupError
    data object Unknown : BackupError
}

/**
 * A mentés képernyő. A sorrend exportnál (TERV 3.): megerősítés (a `ReauthGate`, bekapcsolt zárnál) → jelszó-ablak
 * ([setExportDialogVisible], [chooseExportPassword]) → fájlválasztó → titkosítás és írás ([onJsonFileChosen]).
 * Importnál: megerősítés → fájlválasztó → (titkosított fájlnál jelszó) → „Visszaállítás?” → csere.
 *
 * A jelszó csak a fájlválasztó idejére él itt, `CharArray`-ként (nem kerül a mentett állapotba, és nem naplózzuk); az
 * írás után, megszakításkor, illetve a ViewModel végén nullázódik. A fájlválasztók idejére a [externalActivity] kivételt
 * ad a zárolás alól, hogy a visszatérés ne zároljon vissza.
 */
class BackupViewModel(
    private val backupManager: BackupOperations,
    /** A fájlválasztók indítása előtt a képernyő hívja a `beginExternalActivity`-t; a végét az eredmény kezelője intézi. */
    val externalActivity: ExternalActivityGuard = ExternalActivityGuard.None,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    private var pendingBackup: Backup? = null
    private var pendingEncrypted: BackupFile.Encrypted? = null

    /** A futó jelszó-ellenőrzés; a jelszóablak bezárása megszakítja, és az eredményét figyelmen kívül hagyjuk. */
    private var importAttempt: Job? = null

    /** A jelszavas ablakok mezői (gépelés, szem ikon); az ablakok nyitását és zárását a ViewModel intézi. */
    val passwordInputs = PasswordInputs(_uiState)

    /** A fájlválasztóra váró JSON-mentés: titkosítva (a jelszóval) vagy simán. Null: nincs (pl. a folyamat újraindult). */
    private var pendingExport: PendingExport? = null

    init {
        // A ViewModel végén a fájlválasztóra váró jelszó is nullázódik.
        addCloseable { clearPendingExport() }
    }

    private sealed interface PendingExport {
        class Encrypted(val password: CharArray) : PendingExport
        data object Plain : PendingExport
    }

    // ---------------------------------------------------------------- JSON mentés

    /**
     * A megerősítés után: a jelszó-párbeszédablak (alapból titkosított, a választást nem jegyezzük meg – K11); false:
     * „Mégse”.
     */
    fun setExportDialogVisible(visible: Boolean) {
        if (visible && _uiState.value.isWorking) return
        _uiState.update { it.copy(exportForm = if (visible) ExportPasswordForm() else null) }
    }

    /** „Mentés…”: a jelszó (vagy null = jelszó nélkül) a fájlválasztó idejére; utána a fájlválasztó indul. */
    fun chooseExportPassword(password: CharArray?) {
        clearPendingExport()
        pendingExport = password?.let { PendingExport.Encrypted(it) } ?: PendingExport.Plain
        _uiState.update { it.copy(exportForm = null) }
    }

    /** A JSON-mentés fájlválasztójának eredménye; null = megszakítva. */
    fun onJsonFileChosen(uri: Uri?) {
        externalActivity.endExternalActivity()
        val export = pendingExport
        pendingExport = null
        when {
            uri == null -> (export as? PendingExport.Encrypted)?.password?.fill(ZERO_CHAR)
            // A jelszó elveszett (a folyamat a fájlválasztó alatt újraindult): sima fájlt nem írunk helyette.
            export == null -> _uiState.update { it.copy(message = BackupMessage.EXPORT_FAILED) }
            else -> {
                val password = (export as? PendingExport.Encrypted)?.password
                // Az exportJson a végén nullázza a jelszót; ha el sem indul, itt nullázódik.
                if (!run(BackupMessage.JSON_EXPORTED) { backupManager.exportJson(uri, password) }) password?.fill(ZERO_CHAR)
            }
        }
    }

    // ---------------------------------------------------------------- CSV

    fun onCsvFileChosen(uri: Uri?) {
        externalActivity.endExternalActivity()
        if (uri != null) run(BackupMessage.CSV_EXPORTED) { backupManager.exportCsv(uri) }
    }

    // ---------------------------------------------------------------- visszaállítás

    /** 1. lépés: a fájl beolvasása; sima mentésnél ellenőrzés és megerősítés, titkosítottnál jelszókérés. */
    fun onRestoreFileChosen(uri: Uri?) {
        externalActivity.endExternalActivity()
        if (uri == null || _uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true, error = null) }
        viewModelScope.launch {
            runCatching { backupManager.open(uri) }
                .onSuccess { file ->
                    when (file) {
                        is BackupFile.Plain -> showRestoreConfirmation(file.backup)
                        is BackupFile.Encrypted -> {
                            pendingEncrypted = file
                            _uiState.update { s -> s.copy(isWorking = false, importPassword = ImportPasswordUi(file.displayName)) }
                        }
                    }
                }
                .onFailure(::showError)
        }
    }

    /** A titkosított mentés jelszava („Megnyitás”); hibás jelszónál az ablak marad, újrapróbálható. */
    fun submitImportPassword(password: CharArray) {
        val file = pendingEncrypted
        val prompt = _uiState.value.importPassword
        if (file == null || prompt == null || prompt.checking) {
            password.fill(ZERO_CHAR)
            return
        }
        _uiState.update { it.copy(importPassword = prompt.copy(checking = true)) }
        importAttempt = viewModelScope.launch {
            val result = runCatching { backupManager.decrypt(file, password) }
            // Az ablakot közben bezárták (cancelRestore): az eredmény már senkit nem érdekel.
            if (!isActive) return@launch
            result
                .onSuccess { backup ->
                    pendingEncrypted = null
                    _uiState.update { s -> s.copy(importPassword = null) }
                    showRestoreConfirmation(backup)
                }
                .onFailure { e ->
                    if ((e as? BackupFormatException)?.reason == BackupFormatException.Reason.WRONG_PASSWORD) {
                        _uiState.update { s -> s.copy(importPassword = s.importPassword?.copy(wrongPassword = true, checking = false)) }
                    } else {
                        pendingEncrypted = null
                        _uiState.update { s -> s.copy(importPassword = null) }
                        showError(e)
                    }
                }
        }
    }

    /** 2. lépés: megerősítés után a jelenlegi adatok cseréje. */
    fun confirmRestore() {
        val backup = pendingBackup ?: return
        pendingBackup = null
        _uiState.update { it.copy(pendingRestore = null, isWorking = true) }
        viewModelScope.launch {
            // A képernyő elhagyása sem szakíthatja félbe: az adatbázis már az új, a beállítások még a régiek lennének.
            runCatching { withContext(NonCancellable) { backupManager.restore(backup) } }
                .onSuccess { offer ->
                    _uiState.update { s -> s.copy(isWorking = false, message = BackupMessage.RESTORED, offerPinSetup = offer) }
                }
                .onFailure(::showError)
        }
    }

    /** A visszaállítás elvetése (a jelszókérő vagy a „Visszaállítás?” ablakban): semmi nem változik. */
    fun cancelRestore() {
        importAttempt?.cancel()
        importAttempt = null
        pendingEncrypted = null
        pendingBackup = null
        _uiState.update { it.copy(importPassword = null, pendingRestore = null) }
    }

    /** A PIN-ajánlat ablaka bezárult (elfogadva vagy „Később”). */
    fun pinSetupOfferHandled() = _uiState.update { it.copy(offerPinSetup = false) }

    fun messageShown() = _uiState.update { it.copy(message = null) }

    fun errorShown() = _uiState.update { it.copy(error = null) }

    private fun showRestoreConfirmation(backup: Backup) {
        pendingBackup = backup
        _uiState.update { it.copy(isWorking = false, pendingRestore = backupManager.summarize(backup)) }
    }

    private fun showError(e: Throwable) = _uiState.update { it.copy(isWorking = false, error = errorText(e)) }

    /** Egy export indítása; false, ha épp fut egy másik művelet (ilyenkor nem indul). */
    private fun run(success: BackupMessage, block: suspend () -> Unit): Boolean {
        if (_uiState.value.isWorking) return false
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            // A képernyő elhagyása sem szakíthatja félbe: üres vagy csonka fájl maradna, hibaüzenet nélkül.
            val ok = runCatching { withContext(NonCancellable) { block() } }.isSuccess
            _uiState.update { it.copy(isWorking = false, message = if (ok) success else BackupMessage.EXPORT_FAILED) }
        }
        return true
    }

    private fun clearPendingExport() {
        (pendingExport as? PendingExport.Encrypted)?.password?.fill(ZERO_CHAR)
        pendingExport = null
    }

    /** A hibát a felhasználó nyelvén a UI írja ki. */
    private fun errorText(e: Throwable): BackupError =
        (e as? BackupFormatException)?.let { BackupError.Format(it.reason) } ?: BackupError.Unknown

    private companion object {
        const val ZERO_CHAR = '\u0000'
    }
}

/**
 * A jelszavas ablakok mezőinek változásai (a [BackupViewModel] része). A mezők a ViewModel állapotában élnek, így
 * forgatás után is megmaradnak; bezárt ablakra érkező késői változás nem nyitja újra az ablakot.
 */
class PasswordInputs internal constructor(private val state: MutableStateFlow<BackupUiState>) {
    /** A JSON-mentés jelszó-ablakának mezői (gépelés, szem ikon, „Jelszó nélkül”). */
    fun updateExportForm(form: ExportPasswordForm) {
        state.update { s -> if (s.exportForm == null) s else s.copy(exportForm = form) }
    }

    /** A jelszókérő ablak mezője. */
    fun setImportPassword(password: String) {
        state.update { s -> s.copy(importPassword = s.importPassword?.copy(password = password)) }
    }

    /** A jelszókérő ablak szem ikonja. */
    fun toggleImportPasswordVisible() {
        state.update { s -> s.copy(importPassword = s.importPassword?.let { it.copy(visible = !it.visible) }) }
    }
}

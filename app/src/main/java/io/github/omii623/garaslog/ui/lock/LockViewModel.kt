package io.github.omii623.garaslog.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.security.AppLockManager
import io.github.omii623.garaslog.data.security.BiometricAuthenticator
import io.github.omii623.garaslog.data.security.BiometricAvailability
import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.DeviceCredentialAuthenticator
import io.github.omii623.garaslog.data.security.LockState
import io.github.omii623.garaslog.data.security.PinVerifyResult
import io.github.omii623.garaslog.data.security.SecurityRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A zárolóképernyő logikája: a beírt jegyek gyűjtése, ellenőrzés a PIN hosszának elérésekor, a hibák és a várakozás
 * visszaszámlálása, a biometrikus feloldás (TERV 2.4) és az elfelejtett PIN útja (TERV 2.3). A beírt jegyek csak itt,
 * egy `CharArray`-ben vannak (a felület csak a darabszámot látja), és ellenőrzés után nullázódnak.
 *
 * @param resetAllData „Összes adat törlése” (a `DataResetter`): a zárat is kikapcsolja (képernyőzár nélküli telefonon
 *   ez az elfelejtett PIN egyetlen útja)
 */
class LockViewModel(
    private val security: SecurityRepository,
    private val lockManager: AppLockManager,
    private val biometrics: BiometricAuthenticator,
    private val biometricAvailability: BiometricAvailability,
    private val deviceCredential: DeviceCredentialAuthenticator,
    private val resetAllData: suspend () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(LockUiState(loading = true))
    val state: StateFlow<LockUiState> = _state.asStateFlow()

    private val buffer = CharArray(MAX_PIN_LENGTH)
    private var count = 0
    private var ticker: Job? = null
    private var biometricJob: Job? = null
    private var verifyJob: Job? = null

    /**
     * A zárolóképernyő megjelenésekor (a `LaunchedEffect` forgatáskor is hívja): tiszta lap, a PIN hossza, a kevert mód
     * és a várakozás beolvasása; a billentyűzet csak ezek után engedélyezett. Ha a biometria be van kapcsolva és
     * elérhető, a prompt magától feljön.
     *
     * Ha épp fut egy PIN-ellenőrzés (forgatás a beküldés után), az nem szakad meg: a billentyűzet a végéig tiltva marad,
     * és az eredménye (hiba, várakozás, figyelmeztetés) megmarad, nem írja felül a tiszta lap.
     */
    fun onShown() {
        clearBuffer()
        val runningVerify = verifyJob?.takeIf { it.isActive }
        _state.update { it.copy(enteredCount = 0, loading = true) }
        viewModelScope.launch {
            runningVerify?.join()
            val pinLength = security.pinLength.first() ?: LockUiState.DEFAULT_PIN_LENGTH
            val scrambled = security.scrambledKeypad.first()
            val biometric = security.biometricEnabled.first() &&
                biometricAvailability.status() == BiometricStatus.AVAILABLE
            val lockout = security.currentLockout()
            _state.update { current ->
                (if (runningVerify != null) current else LockUiState()).copy(
                    pinLength = pinLength,
                    enteredCount = 0,
                    scrambled = scrambled,
                    biometricAvailable = biometric,
                    deviceSecure = deviceCredential.isDeviceSecure(),
                    lockoutRemainingMillis = lockout?.remainingMillis,
                    verifying = false,
                    loading = false,
                )
            }
            // A közben befejeződött ellenőrzés már feloldott (vagy a figyelmeztetésre vár): nincs mit kérni.
            if (lockManager.state.value != LockState.Locked || _state.value.biometricInvalidatedNotice) return@launch
            startLockoutTicker()
            onBiometric()
        }
    }

    /**
     * Biometrikus feloldás (a megjelenéskor magától, és a billentyűzet ujjlenyomat-gombjával). Várakozás alatt is
     * használható: a rendszer saját zárolással védi a biometrikus próbálkozásokat (TERV 2.2).
     */
    fun onBiometric() {
        if (!_state.value.biometricAvailable || biometricJob?.isActive == true) return
        biometricJob = viewModelScope.launch {
            when (biometrics.authenticate()) {
                BiometricResult.Success -> unlockWithBiometric()
                BiometricResult.KeyInvalidated -> {
                    // Új ujjlenyomat vagy lekerült képernyőzár: a biometria kikapcsol, a PIN-es feloldás után figyelmeztetünk.
                    security.onBiometricKeyInvalidated()
                    _state.update { it.copy(biometricAvailable = false) }
                }
                // Megszakítva / „PIN-kód használata” / hiba (a rendszer ablaka kiírta): marad a PIN.
                BiometricResult.Canceled, is BiometricResult.Failed -> Unit
            }
        }
    }

    private suspend fun unlockWithBiometric() {
        security.resetFailedAttempts()
        ticker?.cancel()
        clearBuffer()
        _state.update { it.copy(enteredCount = 0, error = null, lockoutRemainingMillis = null) }
        lockManager.unlock()
    }

    /** A „Biometrikus feloldás kikapcsolva” figyelmeztetés nyugtázása: utána old fel. */
    fun onNoticeAcknowledged() {
        if (!_state.value.biometricInvalidatedNotice) return
        viewModelScope.launch {
            security.clearBiometricInvalidatedNotice()
            _state.update { it.copy(biometricInvalidatedNotice = false) }
            lockManager.unlock()
        }
    }

    /** „Elfelejtetted a PIN-kódot?”: a párbeszédablak a képernyőzár szerint (újraolvassa, közben beállíthatták). */
    fun onForgot() {
        _state.update { it.copy(forgotStep = ForgotPinStep.DIALOG, deviceSecure = deviceCredential.isDeviceSecure()) }
    }

    fun onForgotDismiss() {
        _state.update { it.copy(forgotStep = ForgotPinStep.NONE) }
    }

    /** Képernyőzár nélkül: „Adatok törlése…”, majd a meglévő kétlépéses megerősítés. */
    fun onResetDataNext() {
        _state.update {
            it.copy(
                forgotStep = when (it.forgotStep) {
                    ForgotPinStep.DIALOG -> ForgotPinStep.RESET_CONFIRM
                    ForgotPinStep.RESET_CONFIRM, ForgotPinStep.RESET_TYPE_WORD -> ForgotPinStep.RESET_TYPE_WORD
                    ForgotPinStep.NONE -> ForgotPinStep.NONE
                },
            )
        }
    }

    /**
     * Elfelejtett PIN, képernyőzárral (TERV 2.3, K1): a telefon képernyőzárának megadása után a régi PIN törlődik (a
     * zár kikapcsol, az adatok megmaradnak), és a navigáció a PIN beállítására ugrik. Ha a felhasználó ott új PIN nélkül
     * kilép, a zár kikapcsolva marad.
     */
    fun onResetWithDeviceCredential() {
        _state.update { it.copy(forgotStep = ForgotPinStep.NONE) }
        viewModelScope.launch {
            if (!deviceCredential.confirmDeviceCredential()) return@launch
            ticker?.cancel()
            clearBuffer()
            lockManager.requestPinSetup()
            security.clearPin()
            lockManager.unlock()
        }
    }

    /** Elfelejtett PIN, képernyőzár nélkül: minden adat törlése (a zárral együtt), utána a mentés visszaállítható. */
    fun onResetAllData() {
        if (_state.value.forgotStep != ForgotPinStep.RESET_TYPE_WORD || _state.value.resetting) return
        _state.update { it.copy(forgotStep = ForgotPinStep.NONE, resetting = true) }
        viewModelScope.launch {
            ticker?.cancel()
            clearBuffer()
            resetAllData()
            _state.update { it.copy(resetting = false) }
            // A törlés a zárat is kikapcsolja; az AppLockManager ettől magától felold.
            lockManager.unlock()
        }
    }

    fun onDigit(digit: Int) {
        val current = _state.value
        if (!current.keypadEnabled || count >= current.pinLength || digit !in 0..PinKeyOrder.MAX_DIGIT) return
        buffer[count++] = '0' + digit
        _state.update { it.copy(enteredCount = count, error = null) }
        if (count == current.pinLength) verify()
    }

    fun onDelete() {
        if (!_state.value.keypadEnabled || count == 0) return
        buffer[--count] = ZERO_CHAR
        _state.update { it.copy(enteredCount = count, error = null) }
    }

    private fun verify() {
        val pin = buffer.copyOf(count) // a repository a másolatot nullázza
        clearBuffer()
        _state.update { it.copy(verifying = true) }
        verifyJob = viewModelScope.launch {
            val result = security.verifyPin(pin)
            clearBuffer() // a pöttyök nullázódnak: ne maradjon mögöttük beírt jegy
            _state.update { it.afterVerify(result) }
            when (result) {
                PinVerifyResult.Success -> unlockWithPin()
                is PinVerifyResult.LockedOut -> startLockoutTicker()
                else -> Unit
            }
        }
    }

    /** PIN-es feloldás; ha közben a biometrikus kulcs érvénytelenné vált, előbb egyszer figyelmeztet. */
    private suspend fun unlockWithPin() {
        if (security.biometricInvalidatedNotice.first()) {
            _state.update { it.copy(biometricInvalidatedNotice = true) }
        } else {
            lockManager.unlock()
        }
    }

    private fun LockUiState.afterVerify(result: PinVerifyResult): LockUiState {
        val base = copy(enteredCount = 0, verifying = false)
        return when (result) {
            PinVerifyResult.Success -> base.copy(error = null)
            is PinVerifyResult.Wrong -> base.copy(
                error = LockError.WrongPin(result.remainingAttempts.takeIf { result.showRemaining }),
                errorKey = errorKey + 1,
            )
            is PinVerifyResult.LockedOut -> base.copy(
                error = null,
                errorKey = errorKey + 1,
                lockoutRemainingMillis = result.remainingMillis,
            )
            // A PIN nem ellenőrizhető (elveszett a Keystore-kulcs): az elfelejtett PIN útja jön fel.
            PinVerifyResult.Unavailable -> base.copy(
                error = LockError.Unavailable,
                forgotStep = ForgotPinStep.DIALOG,
                deviceSecure = deviceCredential.isDeviceSecure(),
            )
        }
    }

    /** Várakozás alatt másodpercenként frissíti a visszaszámlálást, a végén újra engedi a billentyűzetet. */
    private fun startLockoutTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            security.countDownLockout { remaining -> _state.update { it.copy(lockoutRemainingMillis = remaining) } }
        }
    }

    private fun clearBuffer() {
        buffer.fill(ZERO_CHAR)
        count = 0
    }

    override fun onCleared() {
        clearBuffer()
    }

    private companion object {
        const val MAX_PIN_LENGTH = 8
        const val ZERO_CHAR = '\u0000'
    }
}

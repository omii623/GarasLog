package io.github.omii623.garaslog.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.security.BiometricAuthenticator
import io.github.omii623.garaslog.data.security.BiometricAvailability
import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.PinStrength
import io.github.omii623.garaslog.data.security.PinVerifyResult
import io.github.omii623.garaslog.data.security.SecurityRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Mit csinál a PIN-beállítás képernyő (TERV 3. „PIN beállítása”: `pin-setup?mode=create|change|disable`). */
enum class PinSetupMode(val steps: List<PinSetupStep>) {
    /** A zár bekapcsolása: új PIN, majd megerősítés. */
    CREATE(listOf(PinSetupStep.NEW, PinSetupStep.CONFIRM)),

    /** PIN módosítása: jelenlegi PIN, új PIN, megerősítés (mockup 09). */
    CHANGE(listOf(PinSetupStep.CURRENT, PinSetupStep.NEW, PinSetupStep.CONFIRM)),

    /** A zár kikapcsolása: jelenlegi PIN, majd egy megerősítő párbeszédablak. */
    DISABLE(listOf(PinSetupStep.CURRENT)),
}

enum class PinSetupStep { CURRENT, NEW, CONFIRM }

/** A pöttyök alatti hibaüzenet. */
sealed interface PinSetupError {
    /** A megerősítés nem egyezett az új PIN-nel (mockup 03): vissza az 1. lépésre. */
    data object Mismatch : PinSetupError

    /** Hibás jelenlegi PIN; [remainingAttempts] csak akkor, ha ki kell írni (TERV 2.2). */
    data class WrongPin(val remainingAttempts: Int?) : PinSetupError

    /** A jelenlegi PIN nem ellenőrizhető (elveszett a Keystore-kulcs). */
    data object Unavailable : PinSetupError
}

/**
 * A PIN-beállítás állapota. A beírt jegyek nincsenek benne, csak a darabszámuk.
 *
 * @param currentPinLength a tárolt PIN hossza (a jelenlegi PIN lépéséhez)
 * @param newPinLength az 1. lépésben megadott új PIN hossza (a megerősítés pöttyeihez)
 * @param mismatchShown a megerősítés épp nem egyezett: piros pöttyök, letiltott billentyűzet, majd vissza az új PIN-hez
 * @param weakPin az új PIN könnyen kitalálható (figyelmeztetés, nem tiltás, K3)
 * @param confirmDisable a jelenlegi PIN helyes, a kikapcsolás megerősítő ablaka látszik
 * @param biometricAvailable a zár kikapcsolásakor a jelenlegi PIN helyett biometria is használható (TERV 3.)
 * @param loading a tárolt PIN hossza és a várakozás még töltődik: addig a billentyűzet le van tiltva
 * @param finished kész (vagy megszakítva): vissza a Beállításokba
 */
data class PinSetupUiState(
    val mode: PinSetupMode = PinSetupMode.CREATE,
    val step: PinSetupStep = mode.steps.first(),
    val enteredCount: Int = 0,
    val currentPinLength: Int = LockUiState.DEFAULT_PIN_LENGTH,
    val newPinLength: Int = 0,
    val error: PinSetupError? = null,
    val errorKey: Int = 0,
    val mismatchShown: Boolean = false,
    val weakPin: Boolean = false,
    val lockoutRemainingMillis: Long? = null,
    val busy: Boolean = false,
    val scrambled: Boolean = false,
    val confirmDisable: Boolean = false,
    val finished: Boolean = false,
    val biometricAvailable: Boolean = false,
    val loading: Boolean = false,
) {
    /** Hányadik lépés (1-től) és hány van összesen („1. LÉPÉS / 3”). */
    val stepNumber: Int get() = mode.steps.indexOf(step) + 1
    val stepCount: Int get() = mode.steps.size

    /** Hány pötty látszik: a jelenlegi és a megerősítendő PIN hossza ismert, az új PIN-é a beírással nő (min. 4). */
    val dotCount: Int
        get() = when (step) {
            PinSetupStep.CURRENT -> currentPinLength
            PinSetupStep.NEW -> enteredCount.coerceAtLeast(PinHasher.MIN_LENGTH)
            PinSetupStep.CONFIRM -> newPinLength
        }

    /** Legfeljebb ennyi jegy írható be ebben a lépésben. */
    val maxLength: Int
        get() = when (step) {
            PinSetupStep.CURRENT -> currentPinLength
            PinSetupStep.NEW -> PinHasher.MAX_LENGTH
            PinSetupStep.CONFIRM -> newPinLength
        }

    val keypadEnabled: Boolean
        get() = !loading && !busy && !mismatchShown && !confirmDisable && lockoutRemainingMillis == null &&
            error != PinSetupError.Unavailable

    /** A „Tovább” gomb: az új PIN-nél 4 jegytől, a többi lépésben a teljes hossznál (ott magától is továbblép). */
    val canContinue: Boolean
        get() = keypadEnabled &&
            if (step == PinSetupStep.NEW) enteredCount >= PinHasher.MIN_LENGTH else enteredCount == maxLength

    /** A biometria gomb: csak a jelenlegi PIN lépésében (kikapcsoláskor), ha épp nem fut más. */
    val biometricUsable: Boolean
        get() = biometricAvailable && step == PinSetupStep.CURRENT && !confirmDisable && !busy && !loading

    /** Piros pöttyök: nem egyező megerősítés vagy hibás jelenlegi PIN. */
    val dotsError: Boolean get() = mismatchShown || error is PinSetupError.WrongPin
}

/**
 * A PIN beállítása, módosítása és a zár kikapcsolása (TERV 3., 4. szakasz 3. pont). A beírt jegyek egy `CharArray`-ben
 * vannak, és minden lépésváltáskor nullázódnak; az új PIN a megerősítésig szintén `CharArray`-ben, utána a
 * [SecurityRepository.setPin] nullázza. A jelenlegi PIN ellenőrzése a zárolóképernyővel közös számlálót növeli, és
 * várakozás alatt a billentyűzet le van tiltva. A zár kikapcsolásakor (DISABLE) a jelenlegi PIN helyett biometria is
 * elég; a PIN módosításához (CHANGE) csak a PIN.
 */
class PinSetupViewModel(
    mode: PinSetupMode,
    private val security: SecurityRepository,
    private val biometrics: BiometricAuthenticator,
    private val biometricAvailability: BiometricAvailability,
) : ViewModel() {
    private val _state = MutableStateFlow(PinSetupUiState(mode = mode, loading = true))
    val state: StateFlow<PinSetupUiState> = _state.asStateFlow()

    private val buffer = CharArray(PinHasher.MAX_LENGTH)
    private var count = 0
    private var newPin: CharArray? = null
    private var ticker: Job? = null

    init {
        viewModelScope.launch {
            val pinLength = security.pinLength.first()
            val scrambled = security.scrambledKeypad.first()
            val biometric = mode == PinSetupMode.DISABLE && security.biometricEnabled.first() &&
                biometricAvailability.status() == BiometricStatus.AVAILABLE
            val lockout = if (PinSetupStep.CURRENT in mode.steps) security.currentLockout() else null
            _state.update {
                it.copy(
                    currentPinLength = pinLength ?: LockUiState.DEFAULT_PIN_LENGTH,
                    scrambled = scrambled,
                    biometricAvailable = biometric,
                    lockoutRemainingMillis = lockout?.remainingMillis,
                    loading = false,
                )
            }
            when {
                // Módosítani / kikapcsolni csak bekapcsolt zárat lehet (pl. egy másik képernyőn közben kikapcsolták).
                mode != PinSetupMode.CREATE && pinLength == null -> _state.update { it.copy(finished = true) }
                PinSetupStep.CURRENT in mode.steps -> startLockoutTicker()
            }
        }
    }

    fun onDigit(digit: Int) {
        val current = _state.value
        if (!current.keypadEnabled || count >= current.maxLength || digit !in 0..PinKeyOrder.MAX_DIGIT) return
        buffer[count++] = '0' + digit
        updateEntered()
        val full = count == current.maxLength
        when {
            full && current.step == PinSetupStep.CURRENT -> verifyCurrent()
            full && current.step == PinSetupStep.CONFIRM -> checkConfirmation()
        }
    }

    fun onDelete() {
        if (!_state.value.keypadEnabled || count == 0) return
        buffer[--count] = ZERO_CHAR
        updateEntered()
    }

    /** A „Tovább” gomb. */
    fun onContinue() {
        val current = _state.value
        if (!current.canContinue) return
        when (current.step) {
            PinSetupStep.NEW -> acceptNewPin()
            PinSetupStep.CURRENT -> verifyCurrent()
            PinSetupStep.CONFIRM -> checkConfirmation()
        }
    }

    /** A zár kikapcsolásakor a jelenlegi PIN helyett: biometria (várakozás alatt is). Siker után a megerősítő ablak jön. */
    fun onBiometric() {
        if (!_state.value.biometricUsable) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = biometrics.authenticate()
            _state.update { it.copy(busy = false) }
            when (result) {
                BiometricResult.Success -> {
                    security.resetFailedAttempts()
                    ticker?.cancel()
                    clearBuffer()
                    _state.update { it.copy(enteredCount = 0, error = null, lockoutRemainingMillis = null, confirmDisable = true) }
                }
                BiometricResult.KeyInvalidated -> {
                    security.onBiometricKeyInvalidated()
                    _state.update { it.copy(biometricAvailable = false) }
                }
                BiometricResult.Canceled, is BiometricResult.Failed -> Unit
            }
        }
    }

    /** A kikapcsolás megerősítése: a PIN, a biometria és a számláló törlődik (`clearPin`). */
    fun confirmDisable() {
        if (!_state.value.confirmDisable) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            security.clearPin()
            _state.update { it.copy(busy = false, confirmDisable = false, finished = true) }
        }
    }

    /** A kikapcsolás elvetése: a zár marad, vissza a Beállításokba. */
    fun dismissDisable() {
        _state.update { it.copy(confirmDisable = false, finished = true) }
    }

    private fun updateEntered() {
        _state.update {
            it.copy(
                enteredCount = count,
                error = null,
                weakPin = it.step == PinSetupStep.NEW && count >= PinHasher.MIN_LENGTH && PinStrength.isWeak(buffer, count),
            )
        }
    }

    private fun acceptNewPin() {
        newPin?.fill(ZERO_CHAR)
        newPin = buffer.copyOf(count)
        val length = count
        clearBuffer()
        _state.update {
            it.copy(step = PinSetupStep.CONFIRM, newPinLength = length, enteredCount = 0, weakPin = false, error = null)
        }
    }

    private fun checkConfirmation() {
        val expected = newPin ?: return
        val entered = count
        val matches = entered == expected.size && (0 until entered).all { buffer[it] == expected[it] }
        clearBuffer()
        newPin = null
        if (matches) {
            _state.update { it.copy(busy = true) }
            viewModelScope.launch {
                security.setPin(expected) // nullázza a tömböt
                _state.update { it.copy(busy = false, enteredCount = 0, finished = true) }
            }
        } else {
            expected.fill(ZERO_CHAR)
            _state.update {
                it.copy(enteredCount = entered, mismatchShown = true, error = PinSetupError.Mismatch, errorKey = it.errorKey + 1)
            }
            viewModelScope.launch {
                // A piros pöttyök egy pillanatig látszanak, aztán elölről (a hibaüzenet az első jegyig marad).
                delay(MISMATCH_DISPLAY_MILLIS)
                _state.update { it.copy(step = PinSetupStep.NEW, enteredCount = 0, newPinLength = 0, mismatchShown = false) }
            }
        }
    }

    private fun verifyCurrent() {
        val pin = buffer.copyOf(count) // a repository a másolatot nullázza
        clearBuffer()
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = security.verifyPin(pin)
            _state.update { it.afterVerify(result) }
            if (result is PinVerifyResult.LockedOut) startLockoutTicker()
        }
    }

    private fun PinSetupUiState.afterVerify(result: PinVerifyResult): PinSetupUiState {
        val base = copy(enteredCount = 0, busy = false)
        return when (result) {
            PinVerifyResult.Success -> when (mode) {
                PinSetupMode.DISABLE -> base.copy(error = null, confirmDisable = true)
                else -> base.copy(error = null, step = PinSetupStep.NEW)
            }
            is PinVerifyResult.Wrong -> base.copy(
                error = PinSetupError.WrongPin(result.remainingAttempts.takeIf { result.showRemaining }),
                errorKey = errorKey + 1,
            )
            is PinVerifyResult.LockedOut -> base.copy(
                error = null,
                errorKey = errorKey + 1,
                lockoutRemainingMillis = result.remainingMillis,
            )
            PinVerifyResult.Unavailable -> base.copy(error = PinSetupError.Unavailable)
        }
    }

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
        newPin?.fill(ZERO_CHAR)
        newPin = null
    }

    internal companion object {
        /** Ennyi ideig látszanak a piros pöttyök a nem egyező megerősítés után. */
        const val MISMATCH_DISPLAY_MILLIS = 1_500L
        private const val ZERO_CHAR = '\u0000'
    }
}

package io.github.omii623.garaslog.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.security.BiometricAuthenticator
import io.github.omii623.garaslog.data.security.BiometricAvailability
import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.PinHasher
import io.github.omii623.garaslog.data.security.PinVerifyResult
import io.github.omii623.garaslog.data.security.SecurityRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Az érzékeny műveletek, amelyek előtt bekapcsolt zárnál megerősítés kell (TERV 2.11, K8). */
enum class ReauthAction { BACKUP_JSON, EXPORT_CSV, RESTORE, RESET_DATA }

/**
 * A „Megerősítés” oldal állapota (mockup 11). A beírt jegyek nincsenek benne, csak a darabszámuk.
 *
 * @param pending a megerősítésre váró művelet; amíg nem null, a megerősítés oldala látszik
 * @param approved a sikeresen megerősített művelet: a hívó egyszer lefuttatja, majd [ReauthViewModel.approvalHandled]
 */
data class ReauthUiState(
    val pending: ReauthAction? = null,
    val approved: ReauthAction? = null,
    val pinLength: Int = LockUiState.DEFAULT_PIN_LENGTH,
    val enteredCount: Int = 0,
    val error: LockError? = null,
    val errorKey: Int = 0,
    val lockoutRemainingMillis: Long? = null,
    val busy: Boolean = false,
    val scrambled: Boolean = false,
    val biometricAvailable: Boolean = false,
) {
    val keypadEnabled: Boolean get() = !busy && lockoutRemainingMillis == null && error != LockError.Unavailable

    /** A biometria a várakozás alatt is használható (a rendszer saját zárolással védi, TERV 2.2). */
    val biometricUsable: Boolean get() = biometricAvailable && !busy
}

/**
 * Megerősítés érzékeny műveletek előtt (TERV 2.11): bekapcsolt zárnál PIN vagy biometria, akkor is, ha az app fel van
 * oldva. A hibás próbálkozások a zárolóképernyővel közös számlálóba mennek, a várakozás itt is érvényes. Türelmi idő
 * nincs: minden [request] külön megerősítést kér. Kikapcsolt zárnál nincs mit kérni, a művelet azonnal jóváhagyott (K10).
 *
 * A művelet nem itt fut: a hívó képernyő az [ReauthUiState.approved]-ra figyel (lásd `ReauthGate`), így megszakításkor
 * ([cancel]) a művelet biztosan nem indul el.
 */
class ReauthViewModel(
    private val security: SecurityRepository,
    private val biometrics: BiometricAuthenticator,
    private val biometricAvailability: BiometricAvailability,
) : ViewModel() {
    private val _state = MutableStateFlow(ReauthUiState())
    val state: StateFlow<ReauthUiState> = _state.asStateFlow()

    private val buffer = CharArray(PinHasher.MAX_LENGTH)
    private var count = 0
    private var ticker: Job? = null
    private var biometricJob: Job? = null

    /**
     * A folyamatban lévő kérés azonosítója ([NO_REQUEST], ha nincs). A [request] szinkron foglalja le (a betöltés
     * előtt), a [cancel] és a jóváhagyás szabadítja fel. Minden aszinkron eredmény (betöltés, PIN-ellenőrzés,
     * biometria) csak akkor érvényes, ha a saját kérése még mindig ez: egy megszakított kérés elkésett eredménye így
     * nem hagyhat jóvá egy későbbit.
     */
    private var activeRequest = NO_REQUEST
    private var lastRequestId = NO_REQUEST

    /** Megerősítés kérése az [action] előtt. Ha épp fut egy másik (vagy még töltődik), ez nem csinál semmit. */
    fun request(action: ReauthAction) {
        if (activeRequest != NO_REQUEST || _state.value.approved != null) return
        val id = ++lastRequestId
        activeRequest = id
        viewModelScope.launch {
            var opened = false
            try {
                if (!security.lockEnabled.first()) {
                    if (activeRequest == id) {
                        activeRequest = NO_REQUEST
                        _state.update { it.copy(approved = action) }
                    }
                    return@launch
                }
                val biometric = security.biometricEnabled.first() &&
                    biometricAvailability.status() == BiometricStatus.AVAILABLE
                val pinLength = security.pinLength.first() ?: LockUiState.DEFAULT_PIN_LENGTH
                val scrambled = security.scrambledKeypad.first()
                if (activeRequest != id) return@launch // betöltés közben megszakították
                clearBuffer()
                _state.value = ReauthUiState(
                    pending = action,
                    pinLength = pinLength,
                    scrambled = scrambled,
                    biometricAvailable = biometric,
                )
                opened = true
                startLockoutTicker()
                // Mint a zárolóképernyőn: bekapcsolt biometriánál a rendszer ablaka magától feljön.
                if (biometric) onBiometric()
            } finally {
                // Hiba vagy megszakítás a betöltés közben: a foglalás ne ragadjon be.
                if (!opened && activeRequest == id) activeRequest = NO_REQUEST
            }
        }
    }

    fun onDigit(digit: Int) {
        val current = _state.value
        val accepts = current.pending != null && current.keypadEnabled && count < current.pinLength
        if (!accepts || digit !in 0..PinKeyOrder.MAX_DIGIT) return
        buffer[count++] = '0' + digit
        _state.update { it.copy(enteredCount = count, error = null) }
        if (count == current.pinLength) verify()
    }

    fun onDelete() {
        if (!_state.value.keypadEnabled || count == 0) return
        buffer[--count] = ZERO_CHAR
        _state.update { it.copy(enteredCount = count) }
    }

    /** Biometrikus megerősítés (a várakozás alatt is); siker után a közös számláló nullázódik. */
    fun onBiometric() {
        if (_state.value.pending == null || !_state.value.biometricUsable || biometricJob?.isActive == true) return
        val id = activeRequest
        biometricJob = viewModelScope.launch {
            when (biometrics.authenticate()) {
                BiometricResult.Success -> {
                    security.resetFailedAttempts()
                    approve(id)
                }
                BiometricResult.KeyInvalidated -> {
                    // Új ujjlenyomat vagy lekerült képernyőzár: a biometria kikapcsol, itt marad a PIN.
                    security.onBiometricKeyInvalidated()
                    _state.update { it.copy(biometricAvailable = false) }
                }
                BiometricResult.Canceled, is BiometricResult.Failed -> Unit
            }
        }
    }

    /** A felső sáv nyila / a Vissza gomb: a művelet elmarad. */
    fun cancel() {
        activeRequest = NO_REQUEST
        reset()
        _state.value = ReauthUiState()
    }

    /** A hívó lefuttatta (elindította) a jóváhagyott műveletet. */
    fun approvalHandled() = _state.update { it.copy(approved = null) }

    private fun verify() {
        val pin = buffer.copyOf(count) // a repository a másolatot nullázza
        clearBuffer()
        _state.update { it.copy(busy = true) }
        val id = activeRequest
        viewModelScope.launch {
            // Az ellenőrzés nem szakad meg (a hibás próbálkozás így biztosan számít), de az eredménye eldobódik, ha a
            // kérését közben megszakították.
            val result = security.verifyPin(pin)
            if (activeRequest != id) return@launch
            when (result) {
                PinVerifyResult.Success -> approve(id)
                is PinVerifyResult.Wrong -> _state.update {
                    it.copy(
                        busy = false,
                        enteredCount = 0,
                        error = LockError.WrongPin(result.remainingAttempts.takeIf { result.showRemaining }),
                        errorKey = it.errorKey + 1,
                    )
                }
                is PinVerifyResult.LockedOut -> {
                    _state.update {
                        it.copy(busy = false, enteredCount = 0, error = null, errorKey = it.errorKey + 1, lockoutRemainingMillis = result.remainingMillis)
                    }
                    startLockoutTicker()
                }
                PinVerifyResult.Unavailable -> _state.update { it.copy(busy = false, enteredCount = 0, error = LockError.Unavailable) }
            }
        }
    }

    private fun approve(id: Long) {
        if (activeRequest != id) return
        val action = _state.value.pending ?: return
        activeRequest = NO_REQUEST
        reset()
        _state.value = ReauthUiState(approved = action)
    }

    private fun reset() {
        ticker?.cancel()
        ticker = null
        biometricJob?.cancel()
        biometricJob = null
        clearBuffer()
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

    override fun onCleared() = clearBuffer()

    private companion object {
        const val ZERO_CHAR = '\u0000'
        const val NO_REQUEST = 0L
    }
}

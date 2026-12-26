package io.github.omii623.garaslog.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.DataResetter
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.security.AutoLockTimeout
import io.github.omii623.garaslog.data.security.BiometricAuthenticator
import io.github.omii623.garaslog.data.security.BiometricAvailability
import io.github.omii623.garaslog.data.security.BiometricResult
import io.github.omii623.garaslog.data.security.BiometricStatus
import io.github.omii623.garaslog.data.security.SecurityRepository
import io.github.omii623.garaslog.data.settings.AppLanguage
import io.github.omii623.garaslog.data.settings.LanguageManager
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val isLoading: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val baseCurrency: String = "",
    val currencies: List<Currency> = emptyList(),
    val hideAmounts: Boolean = false,
    val recurringNotifications: Boolean = true,
    val isResetting: Boolean = false,
    /** Egyszeri jelzés (snackbar): a törlés lefutott vagy elbukott, ill. a biometria bekapcsolása hibára futott. */
    val message: SettingsMessage? = null,
    /** Az „Összes adat törlése” kétlépéses megerősítésének aktuális lépése. */
    val resetStep: ResetStep = ResetStep.NONE,
    val security: SecuritySettingsUi = SecuritySettingsUi(),
)

/** A beállítások egyszeri visszajelzései (snackbar). */
enum class SettingsMessage { RESET_DONE, RESET_FAILED, BIOMETRIC_FAILED }

/** Az „Összes adat törlése” két lépésben kér megerősítést: [CONFIRM] („Biztosan?”), majd [TYPE_WORD] (a szó beírása). */
enum class ResetStep { NONE, CONFIRM, TYPE_WORD }

/**
 * A BIZTONSÁG szakasz (TERV 3. „Beállítások”). A 2–5. sor csak bekapcsolt zárnál látszik.
 *
 * @param biometricStatus a telefon biometriája; ha nem [BiometricStatus.AVAILABLE], a kapcsoló letiltva, magyarázattal
 */
data class SecuritySettingsUi(
    val lockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val biometricStatus: BiometricStatus = BiometricStatus.UNAVAILABLE,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.DEFAULT,
    val scrambledKeypad: Boolean = false,
) {
    val biometricAvailable: Boolean get() = biometricStatus == BiometricStatus.AVAILABLE
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    currencyRepository: CurrencyRepository,
    private val dataResetter: DataResetter,
    private val security: SecurityRepository,
    private val biometricAvailability: BiometricAvailability,
    private val biometrics: BiometricAuthenticator,
) : ViewModel() {

    /** A nyelvet az Android tárolja, nem Flow – ezért helyben tartjuk az aktuálisat. */
    private val language = MutableStateFlow(LanguageManager.current())
    private val reset = MutableStateFlow(ResetState())

    /** A törlés fut-e, és a még meg nem jelenített egyszeri visszajelzés (a biometriáé is). */
    private data class ResetState(val running: Boolean = false, val message: SettingsMessage? = null)

    /** Az „Összes adat törlése” kétlépéses megerősítése; a ViewModelben él, így forgatás után sem vész el. */
    val resetConfirmation = ResetConfirmation(isRunning = { reset.value.running })

    /** A biometria állapota nem Flow: a képernyő minden visszatéréskor frissíti ([refreshBiometricStatus]). */
    private val biometricStatus = MutableStateFlow(biometricAvailability.status())

    /** Fut a bekapcsoláskori próba-prompt (egyszerre csak egy). */
    private var biometricEnrolling = false

    private val securitySettings = combine(
        security.lockEnabled,
        security.biometricEnabled,
        biometricStatus,
        security.autoLockTimeout,
        security.scrambledKeypad,
    ) { lock, biometric, status, timeout, scrambled ->
        SecuritySettingsUi(lock, biometric, status, timeout, scrambled)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.themeMode,
        settingsRepository.baseCurrency,
        settingsRepository.hideAmountsDefault,
        currencyRepository.observeCurrencies(),
        combine(
            language,
            reset,
            settingsRepository.recurringNotifications,
            securitySettings,
            resetConfirmation.step,
        ) { l, r, n, sec, step -> Extras(l, r, n, sec, step) },
    ) { theme, base, hide, currencies, (lang, resetState, notify, securityUi, step) ->
        SettingsUiState(
            isLoading = false,
            language = lang,
            themeMode = theme,
            baseCurrency = base,
            currencies = currencies.values.toList(),
            hideAmounts = hide,
            recurringNotifications = notify,
            isResetting = resetState.running,
            message = resetState.message,
            resetStep = step,
            security = securityUi,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    /** Nyelvváltás: az Activity újraindul, a szövegek az új nyelven jelennek meg. */
    fun setLanguage(lang: AppLanguage) {
        language.value = lang
        LanguageManager.set(lang)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setBaseCurrency(code: String) {
        viewModelScope.launch { settingsRepository.setBaseCurrency(code) }
    }

    fun setHideAmounts(hide: Boolean) {
        viewModelScope.launch { settingsRepository.setHideAmounts(hide) }
    }

    fun setRecurringNotifications(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRecurringNotifications(enabled) }
    }

    /**
     * A biometria állapotának újraolvasása (a Beállítások minden előtérbe kerülésekor: a felhasználó közben
     * felvehetett ujjlenyomatot a rendszer beállításaiban).
     */
    fun refreshBiometricStatus() {
        biometricStatus.value = biometricAvailability.status()
    }

    /**
     * Feloldás biometriával (TERV 2.4). Bekapcsolni csak elérhető biometriánál lehet, és csak egy sikeres próba-prompt
     * után kapcsol be (ez hozza létre a Keystore-kulcsot is). Kikapcsoláskor a kulcs törlődik.
     */
    fun setBiometricEnabled(enabled: Boolean) {
        if (!enabled) {
            viewModelScope.launch { security.setBiometricEnabled(false) }
        } else if (biometricStatus.value == BiometricStatus.AVAILABLE && !biometricEnrolling) {
            biometricEnrolling = true
            viewModelScope.launch {
                try {
                    if (biometrics.enroll() == BiometricResult.Success) security.setBiometricEnabled(true)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keystore- vagy tárolóhiba: ne omoljon össze az app, a kapcsoló kikapcsolva marad.
                    reset.update { it.copy(message = SettingsMessage.BIOMETRIC_FAILED) }
                } finally {
                    biometricEnrolling = false
                }
            }
        }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        viewModelScope.launch { security.setAutoLockTimeout(timeout) }
    }

    fun setScrambledKeypad(enabled: Boolean) {
        viewModelScope.launch { security.setScrambledKeypad(enabled) }
    }

    fun resetAllData() {
        if (reset.value.running) return
        reset.value = ResetState(running = true)
        resetConfirmation.cancel()
        viewModelScope.launch {
            val message = try {
                dataResetter.resetAll()
                SettingsMessage.RESET_DONE
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Adatbázis-, beállítás- vagy Keystore-hiba: ne omoljon össze az app, és a törlés újrapróbálható legyen.
                SettingsMessage.RESET_FAILED
            }
            reset.value = ResetState(message = message)
        }
    }

    fun messageShown() = reset.update { it.copy(message = null) }

    private data class Extras(
        val language: AppLanguage,
        val reset: ResetState,
        val recurringNotifications: Boolean,
        val security: SecuritySettingsUi,
        val resetStep: ResetStep,
    )
}

/**
 * Az „Összes adat törlése” kétlépéses megerősítése (a [SettingsViewModel] része): bekapcsolt zárnál a PIN/biometrikus
 * megerősítés (`ReauthGate`) után indul, különben azonnal.
 *
 * @param isRunning fut-e már a törlés (ilyenkor nem indul új megerősítés)
 */
class ResetConfirmation internal constructor(private val isRunning: () -> Boolean) {
    private val _step = MutableStateFlow(ResetStep.NONE)
    val step: StateFlow<ResetStep> = _step.asStateFlow()

    /** A megerősítés indítása: „Biztosan?” ablak. */
    fun start() {
        if (!isRunning()) _step.value = ResetStep.CONFIRM
    }

    /** „Tovább” az első ablakban: a szó beírása következik. */
    fun next() {
        _step.update { if (it == ResetStep.CONFIRM) ResetStep.TYPE_WORD else it }
    }

    /** Elvetés (bármelyik lépésben), illetve a törlés indulásakor. */
    fun cancel() {
        _step.value = ResetStep.NONE
    }
}

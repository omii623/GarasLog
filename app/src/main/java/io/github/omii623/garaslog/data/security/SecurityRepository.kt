package io.github.omii623.garaslog.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Külön DataStore a zár adatainak (`datastore/security.preferences_pb`). Szándékosan kimarad az Auto Backupból és az
 * eszközök közötti átvitelből (a backup-szabályok include-listája nem sorolja fel), és a JSON-mentésbe sem kerül:
 * a Keystore-kulcs nem költözik át, így egy átvitt hash ott használhatatlan lenne (TERV 2.1, 2.8).
 */
private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "security")

private const val ONE_MINUTE_MILLIS = 60_000L
private const val FIVE_MINUTES_MILLIS = 300_000L

/** Háttérből visszatéréskor mennyi idő után zároljon az app (TERV 2.5). */
enum class AutoLockTimeout(val millis: Long) {
    IMMEDIATE(0),
    ONE_MINUTE(ONE_MINUTE_MILLIS),
    FIVE_MINUTES(FIVE_MINUTES_MILLIS),
    ;

    companion object {
        val DEFAULT = ONE_MINUTE
    }
}

/** A PIN-ellenőrzés eredménye. */
sealed interface PinVerifyResult {
    data object Success : PinVerifyResult

    /**
     * Hibás PIN.
     * @param failedAttempts az eddigi hibás próbálkozások száma (ezzel együtt)
     * @param remainingAttempts hány próbálkozás van még a várakozásig
     * @param showRemaining ki kell-e írni a „Még N próbálkozás” szöveget (3 hiba után)
     */
    data class Wrong(val failedAttempts: Int, val remainingAttempts: Int, val showRemaining: Boolean) : PinVerifyResult

    /** Várakozás tart (a PIN-t nem is ellenőrizte), vagy ez a hiba indította el. */
    data class LockedOut(val untilWallMillis: Long, val remainingMillis: Long) : PinVerifyResult

    /** A PIN nem ellenőrizhető: nincs beállítva, vagy a Keystore-kulcs elveszett → elfelejtett PIN útja (TERV 2.3). */
    data object Unavailable : PinVerifyResult
}

/**
 * A zár adatai és a PIN ellenőrzése (TERV 2.1, 2.2).
 *
 * A hibás próbálkozások számlálója **az ellenőrzés előtt** nő és tartósan tárolódik, a limitet elérő próbálkozásnál
 * a várakozással együtt (aki a hibás próbálkozás pillanatában kilövi az appot, az sem kerüli meg a limitet), siker
 * után nullázódik. A PIN-t kapó függvények a
 * kapott `CharArray`-t használat után kinullázzák.
 */
@Suppress("TooManyFunctions") // a zár minden beállítása egy helyen, közös tárolóval és zárolással
class SecurityRepository(
    private val store: DataStore<Preferences>,
    private val pepper: PepperProvider,
    private val clock: SecurityClock,
    private val hasher: PinHasher = PinHasher(pepper),
    private val policy: LockoutPolicy = LockoutPolicy(),
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val biometricKey: BiometricKeyStore = BiometricKeyStore.None,
) {
    /** Az ellenőrzések (számláló olvasás–írás) sorba rendezése. */
    private val mutex = Mutex()

    /** Be van-e kapcsolva a zár (van-e beállított PIN). */
    val lockEnabled: Flow<Boolean> = store.data.map { it[KEY_PIN_HASH] != null }

    /**
     * A zár be- és kikapcsolásakor megváltozó azonosító (a PIN módosításakor nem). Ami az egyik állapotban kapott engedélyt, az
     * a másikban ne maradjon érvényben (a widgetek összegei).
     */
    val lockStateId: Flow<String> = store.data.map { it[KEY_LOCK_STATE] ?: NO_LOCK_YET }

    /** A beállított PIN jegyeinek száma (a pöttyökhöz); null, ha nincs PIN. */
    val pinLength: Flow<Int?> = store.data.map { prefs -> prefs[KEY_PIN_LENGTH].takeIf { prefs[KEY_PIN_HASH] != null } }

    /** Az eddigi hibás próbálkozások száma. */
    val failedAttempts: Flow<Int> = store.data.map { it[KEY_FAILED] ?: 0 }

    val biometricEnabled: Flow<Boolean> = store.data.map { it[KEY_BIOMETRIC] ?: false }

    /**
     * A biometrikus kulcs érvénytelenné vált (új ujjlenyomat, vagy lekerült a telefon képernyőzára), ezért a biometria
     * kikapcsolt: a következő PIN-es feloldás után egyszer figyelmeztetni kell (TERV 2.4).
     */
    val biometricInvalidatedNotice: Flow<Boolean> = store.data.map { it[KEY_BIOMETRIC_INVALIDATED] ?: false }

    val autoLockTimeout: Flow<AutoLockTimeout> = store.data.map { prefs ->
        prefs[KEY_AUTO_LOCK]?.let { name -> AutoLockTimeout.entries.firstOrNull { it.name == name } } ?: AutoLockTimeout.DEFAULT
    }

    /** A gyors rögzítés zárolt app mellett is megnyílhat-e; `null`: a felhasználó még nem döntött (addig PIN kell). */
    val quickEntryWithoutPin: Flow<Boolean?> = store.data.map { it[KEY_QUICK_WITHOUT_PIN] }

    val scrambledKeypad: Flow<Boolean> = store.data.map { it[KEY_SCRAMBLED] ?: false }

    /**
     * Új PIN beállítása (bekapcsolás vagy módosítás): új só, a számláló és a várakozás nullázódik. A pepper-kulcs csak
     * akkor készül, ha még nincs; módosításkor a meglévő marad, így a kulcs sosem cserélődik az új ellenőrző kiírása
     * előtt (leállás vagy írási hiba után a régi PIN továbbra is működik). Az írás a hash után megszakíthatatlan, hogy
     * a coroutine megszakítása ne hagyjon félkész állapotot. A [pin] tömb a végén nullázódik.
     * @throws IllegalArgumentException ha a PIN nem 4–8 számjegy
     */
    suspend fun setPin(pin: CharArray): Unit = mutex.withLock {
        try {
            require(PinHasher.isValidPin(pin)) { "A PIN 4–8 számjegy" }
            val hash = withContext(cryptoDispatcher) {
                if (!pepper.hasKey()) pepper.createKey()
                hasher.hash(pin)
            }
            withContext(NonCancellable) {
                store.edit { prefs ->
                    if (prefs[KEY_PIN_HASH] == null) prefs.renewLockState()
                    prefs[KEY_PIN_HASH] = hash.hash
                    prefs[KEY_SALT] = hash.salt
                    prefs[KEY_ITERATIONS] = hash.iterations
                    prefs[KEY_PIN_LENGTH] = hash.length
                    prefs.resetAttempts()
                }
            }
        } finally {
            pin.fill(ZERO_CHAR)
        }
    }

    /**
     * PIN ellenőrzése a zárolási szabállyal együtt. Várakozás alatt nem ellenőriz. A [pin] tömb a végén nullázódik.
     */
    suspend fun verifyPin(pin: CharArray): PinVerifyResult = mutex.withLock {
        try {
            verifyLocked(pin)
        } finally {
            pin.fill(ZERO_CHAR)
        }
    }

    private suspend fun verifyLocked(pin: CharArray): PinVerifyResult {
        val prefs = store.data.first()
        val stored = prefs.storedPin()
        return if (stored == null || !withContext(cryptoDispatcher) { pepper.hasKey() }) {
            PinVerifyResult.Unavailable
        } else {
            lockoutStatus(prefs) ?: checkPin(pin, stored, failed = (prefs[KEY_FAILED] ?: 0) + 1)
        }
    }

    /** Az ellenőrzés maga; [failed] a hibás próbálkozások száma, ha ez is hibás. */
    private suspend fun checkPin(pin: CharArray, stored: PinHash, failed: Int): PinVerifyResult {
        // A számláló az ellenőrzés ELŐTT nő és kiíródik; ha ez a hiba várakozást indítana, a várakozás is ugyanebben az
        // írásban rögzül (siker esetén törlődik), így az ellenőrzés közbeni leállás sem hagy várakozás nélküli limitet.
        val lockout = policy.startLockout(failed, clock.now())
        store.edit { prefs ->
            prefs[KEY_FAILED] = failed
            lockout?.let { prefs.putLockout(it) }
        }
        val ok = try {
            withContext(cryptoDispatcher) { hasher.verify(pin, stored) }
        } catch (_: PepperUnavailableException) {
            null
        }
        return when {
            ok == null -> PinVerifyResult.Unavailable
            ok -> {
                store.edit { it.resetAttempts() }
                PinVerifyResult.Success
            }
            lockout != null -> PinVerifyResult.LockedOut(lockout.untilWallMillis, lockout.durationMillis)
            else -> PinVerifyResult.Wrong(failed, policy.remainingAttempts(failed), policy.shouldShowRemaining(failed))
        }
    }

    /**
     * Tart-e most várakozás (a zárolóképernyő megjelenésekor és a visszaszámláláshoz). Újraindítás után a várakozás
     * elölről indul, ezt itt el is tárolja; a lejárt várakozást törli (a számláló marad).
     */
    suspend fun currentLockout(): PinVerifyResult.LockedOut? = mutex.withLock { lockoutStatus(store.data.first()) }

    private suspend fun lockoutStatus(prefs: Preferences): PinVerifyResult.LockedOut? {
        val record = prefs.lockout() ?: return null
        return when (val evaluation = policy.evaluate(record, clock.now())) {
            LockoutEvaluation.Expired -> {
                store.edit { it.removeLockout() }
                null
            }
            is LockoutEvaluation.Active -> {
                evaluation.rebased?.let { rebased -> store.edit { it.putLockout(rebased) } }
                PinVerifyResult.LockedOut(evaluation.untilWallMillis, evaluation.remainingMillis)
            }
        }
    }

    /** Sikeres biometrikus feloldás után: a számláló és a várakozás nullázódik (TERV 2.2). */
    suspend fun resetFailedAttempts(): Unit = mutex.withLock {
        store.edit { it.resetAttempts() }
    }

    /**
     * A zár kikapcsolása (vagy az elfelejtett PIN visszaállítása): a PIN, a számláló és a biometria törlődik, a
     * pepper- és a biometrikus kulcs is. A többi beállítás marad.
     */
    suspend fun clearPin(): Unit = mutex.withLock {
        store.edit { prefs ->
            prefs.renewLockState()
            prefs.remove(KEY_PIN_HASH)
            prefs.remove(KEY_SALT)
            prefs.remove(KEY_ITERATIONS)
            prefs.remove(KEY_PIN_LENGTH)
            prefs.remove(KEY_BIOMETRIC)
            prefs.remove(KEY_BIOMETRIC_INVALIDATED)
            // Új PIN után újra megkérdezzük: a kivétel ne maradjon észrevétlenül érvényben.
            prefs.remove(KEY_QUICK_WITHOUT_PIN)
            prefs.resetAttempts()
        }
        withContext(cryptoDispatcher) {
            pepper.deleteKey()
            biometricKey.deleteKey()
        }
    }

    /**
     * A biometrikus feloldás be- vagy kikapcsolása. Bekapcsolni csak a sikeres próba-prompt után szabad (a kulcsot az
     * a prompt hozza létre); kikapcsoláskor a biometrikus kulcs is törlődik.
     */
    suspend fun setBiometricEnabled(enabled: Boolean) {
        store.edit {
            it[KEY_BIOMETRIC] = enabled
            it.remove(KEY_BIOMETRIC_INVALIDATED)
        }
        if (!enabled) withContext(cryptoDispatcher) { biometricKey.deleteKey() }
    }

    /** A biometrikus kulcs érvénytelenné vált: a biometria kikapcsol, a kulcs törlődik, és megjegyezzük a figyelmeztetést. */
    suspend fun onBiometricKeyInvalidated() {
        store.edit {
            it[KEY_BIOMETRIC] = false
            it[KEY_BIOMETRIC_INVALIDATED] = true
        }
        withContext(cryptoDispatcher) { biometricKey.deleteKey() }
    }

    /** A figyelmeztetés megjelent (a felhasználó nyugtázta). */
    suspend fun clearBiometricInvalidatedNotice() {
        store.edit { it.remove(KEY_BIOMETRIC_INVALIDATED) }
    }

    suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        store.edit { it[KEY_AUTO_LOCK] = timeout.name }
    }

    suspend fun setQuickEntryWithoutPin(allowed: Boolean) {
        store.edit { it[KEY_QUICK_WITHOUT_PIN] = allowed }
    }

    suspend fun setScrambledKeypad(enabled: Boolean) {
        store.edit { it[KEY_SCRAMBLED] = enabled }
    }

    /**
     * Minden törlése (az „Összes adat törlése” része, TERV 2.3): a `security` DataStore és a Keystore-kulcsok.
     * A zár ezzel kikapcsol.
     */
    suspend fun clearAll(): Unit = mutex.withLock {
        store.edit {
            it.clear()
            it.renewLockState()
        }
        withContext(cryptoDispatcher) {
            runCatching { pepper.deleteKey() }
            runCatching { biometricKey.deleteKey() }
        }
    }

    private fun MutablePreferences.renewLockState() {
        this[KEY_LOCK_STATE] = UUID.randomUUID().toString()
    }

    private fun Preferences.storedPin(): PinHash? {
        val hash = this[KEY_PIN_HASH]
        val salt = this[KEY_SALT]
        return if (hash != null && salt != null) {
            PinHash(hash, salt, this[KEY_ITERATIONS] ?: PinHasher.DEFAULT_ITERATIONS, this[KEY_PIN_LENGTH] ?: 0)
        } else {
            null
        }
    }

    private fun Preferences.lockout(): LockoutRecord? {
        val duration = this[KEY_LOCKOUT_DURATION] ?: return null
        return LockoutRecord(
            durationMillis = duration,
            startElapsedMillis = this[KEY_LOCKOUT_START_ELAPSED] ?: 0,
            bootCount = this[KEY_LOCKOUT_BOOT_COUNT],
            untilWallMillis = this[KEY_LOCKOUT_UNTIL_WALL] ?: 0,
        )
    }

    private fun MutablePreferences.putLockout(record: LockoutRecord) {
        this[KEY_LOCKOUT_DURATION] = record.durationMillis
        this[KEY_LOCKOUT_START_ELAPSED] = record.startElapsedMillis
        this[KEY_LOCKOUT_UNTIL_WALL] = record.untilWallMillis
        if (record.bootCount != null) this[KEY_LOCKOUT_BOOT_COUNT] = record.bootCount else remove(KEY_LOCKOUT_BOOT_COUNT)
    }

    private fun MutablePreferences.removeLockout() {
        remove(KEY_LOCKOUT_DURATION)
        remove(KEY_LOCKOUT_START_ELAPSED)
        remove(KEY_LOCKOUT_UNTIL_WALL)
        remove(KEY_LOCKOUT_BOOT_COUNT)
    }

    private fun MutablePreferences.resetAttempts() {
        remove(KEY_FAILED)
        removeLockout()
    }

    companion object {
        /** A valós példány: a `security` DataStore, Keystore-pepper, a rendszer órái és a biometrikus kulcs. */
        fun create(context: Context, biometricKey: BiometricKeyStore): SecurityRepository {
            val app = context.applicationContext
            return SecurityRepository(
                store = app.securityDataStore,
                pepper = KeystorePepperProvider(),
                clock = AndroidSecurityClock(app.contentResolver),
                biometricKey = biometricKey,
            )
        }

        private const val ZERO_CHAR = '\u0000'

        private const val NO_LOCK_YET = "0"

        private val KEY_LOCK_STATE = stringPreferencesKey("lock_state_id")
        private val KEY_PIN_HASH = byteArrayPreferencesKey("pin_hash")
        private val KEY_SALT = byteArrayPreferencesKey("pin_salt")
        private val KEY_ITERATIONS = intPreferencesKey("pin_iterations")
        private val KEY_PIN_LENGTH = intPreferencesKey("pin_length")
        private val KEY_FAILED = intPreferencesKey("failed_attempts")
        private val KEY_LOCKOUT_DURATION = longPreferencesKey("lockout_duration")
        private val KEY_LOCKOUT_START_ELAPSED = longPreferencesKey("lockout_start_elapsed")
        private val KEY_LOCKOUT_BOOT_COUNT = intPreferencesKey("lockout_boot_count")
        private val KEY_LOCKOUT_UNTIL_WALL = longPreferencesKey("lockout_until_wall")
        private val KEY_BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        private val KEY_BIOMETRIC_INVALIDATED = booleanPreferencesKey("biometric_invalidated_notice")
        private val KEY_AUTO_LOCK = stringPreferencesKey("auto_lock_timeout")
        private val KEY_QUICK_WITHOUT_PIN = booleanPreferencesKey("quick_entry_without_pin")
        private val KEY_SCRAMBLED = booleanPreferencesKey("scrambled_keypad")
    }
}

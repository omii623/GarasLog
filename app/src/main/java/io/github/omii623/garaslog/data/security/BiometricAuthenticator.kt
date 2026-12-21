package io.github.omii623.garaslog.data.security

/** Egy biometrikus (vagy képernyőzáras) megerősítés eredménye. */
sealed interface BiometricResult {
    /** Sikeres hitelesítés (biometriánál a Keystore-kulcs is használható volt). */
    data object Success : BiometricResult

    /** A felhasználó megszakította, vagy a „PIN-kód használata” gombot választotta: nincs teendő. */
    data object Canceled : BiometricResult

    /**
     * A biometrikus kulcs érvénytelenné vált (új ujjlenyomatot/arcot vettek fel, vagy lekerült a telefon képernyőzára),
     * vagy nincs meg: a biometriát ki kell kapcsolni, és újra be kell kapcsolni (TERV 2.4).
     */
    data object KeyInvalidated : BiometricResult

    /** Egyéb hiba (pl. túl sok sikertelen próbálkozás, hardverhiba); a rendszer ablaka már kiírta az okát. */
    data class Failed(val message: String?) : BiometricResult
}

/**
 * Biometrikus megerősítés (TERV 2.4): `BiometricPrompt`, `BIOMETRIC_STRONG`, Keystore-kulcshoz kötött `CryptoObject`.
 * Interfész, hogy a ViewModelek hamis megvalósítással tesztelhetők legyenek (a valós prompt és a Keystore JVM-en nem fut).
 */
interface BiometricAuthenticator {
    /** Feloldás (zárolóképernyő, a zár kikapcsolása): a meglévő kulccsal. */
    suspend fun authenticate(): BiometricResult

    /**
     * A biometria bekapcsolása: új kulcs, majd egy próba-prompt. Csak [BiometricResult.Success] után szabad bekapcsolni;
     * más eredménynél a kulcs törlődik.
     */
    suspend fun enroll(): BiometricResult
}

/** A telefon képernyőzára (minta, PIN, jelszó) az elfelejtett PIN visszaállításához (TERV 2.3, K1). */
interface DeviceCredentialAuthenticator {
    /** Van-e a telefonon képernyőzár (`KeyguardManager.isDeviceSecure`). */
    fun isDeviceSecure(): Boolean

    /** A képernyőzár bekérése; igaz, ha a felhasználó helyesen megadta. */
    suspend fun confirmDeviceCredential(): Boolean
}

/** A biometrikus Keystore-kulcs törlése (a zár kikapcsolásakor és az „Összes adat törlése” részeként). */
fun interface BiometricKeyStore {
    fun deleteKey()

    companion object {
        /** Kulcs nélküli változat (tesztek). */
        val None = BiometricKeyStore { }
    }
}

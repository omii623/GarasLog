package io.github.omii623.garaslog.data.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * A biometrikus feloldás kulcsa (TERV 2.4): AES-256 az Android Keystore-ban, amely csak erős biometrikus hitelesítés
 * után használható (`setUserAuthenticationRequired(true)`), és érvénytelenné válik, ha új ujjlenyomatot vagy arcot
 * vesznek fel, vagy lekerül a telefon képernyőzára (`setInvalidatedByBiometricEnrollment(true)`). A feloldás egy ezzel
 * a kulccsal inicializált `Cipher`-t ad a `BiometricPrompt`-nak (`CryptoObject`), és a siker után használja is.
 *
 * A Keystore JVM-en nem fut: ezt az osztályt csak műszeres/kézi teszt fedi le. A konstruktor nem nyúl a Keystore-hoz.
 */
class KeystoreBiometricKey(private val alias: String = DEFAULT_ALIAS) : BiometricKeyStore {

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    /** Új kulcs (a régi, ha volt, törlődik): a biometria bekapcsolásakor. */
    fun createKey() {
        deleteKey()
        val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Minden használathoz friss, erős biometrikus hitelesítés kell (a képernyőzár nem elég).
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(builder.build())
            generateKey()
        }
    }

    /**
     * A prompthoz való `Cipher` (titkosítás, a Keystore választ IV-t). Null, ha a kulcs nincs meg, vagy érvénytelenné
     * vált ([KeyPermanentlyInvalidatedException]): ilyenkor a kulcsot is törli.
     */
    fun encryptCipher(): Cipher? {
        val key = keyStore().getKey(alias, null) as? SecretKey ?: return null
        return try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            deleteKey()
            null
        }
    }

    override fun deleteKey() {
        runCatching {
            val store = keyStore()
            if (store.containsAlias(alias)) store.deleteEntry(alias)
        }
    }

    companion object {
        const val DEFAULT_ALIAS = "garaslog_biometric"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
    }
}

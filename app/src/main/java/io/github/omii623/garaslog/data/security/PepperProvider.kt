package io.github.omii623.garaslog.data.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** A pepper-kulcs nincs meg (pl. Keystore-hiba): a tárolt PIN nem ellenőrizhető, az elfelejtett PIN útja marad. */
class PepperUnavailableException(message: String) : IllegalStateException(message)

/**
 * A PIN-hash második lépése (TERV 2.1): a PBKDF2 eredménye egy titkos kulccsal készült HMAC-en megy át.
 * A kulcs nem hagyja el a tárolóját, így a kiszivárgott hash magában nem törhető fel.
 */
interface PepperProvider {
    /** Van-e kulcs (ha nincs, a [mac] hibát dob). */
    fun hasKey(): Boolean

    /** Új kulcs (a régi, ha volt, elvész): az első PIN beállításakor, ha még nincs kulcs (módosításkor a meglévő marad). */
    fun createKey()

    /** HMAC-SHA256 a kulccsal. @throws PepperUnavailableException ha nincs kulcs */
    fun mac(data: ByteArray): ByteArray

    /** A kulcs törlése (a PIN kikapcsolásakor és az „Összes adat törlése” részeként). */
    fun deleteKey()
}

/**
 * Pepper az Android Keystore-ban: HmacSHA256 kulcs, nem exportálható, és ahol lehet, StrongBox védi.
 *
 * A kulcs **nem kér felhasználói hitelesítést** (`setUserAuthenticationRequired(false)`): ha kérne, a telefon
 * képernyőzárának kikapcsolása vagy új ujjlenyomat felvétele törölné, és a PIN ellenőrizhetetlenné válna.
 * A Keystore JVM-en (unit teszt, Robolectric) nem fut: ott hamis [PepperProvider] kell; ezt az osztályt műszeres
 * teszt fedheti le. A konstruktor nem nyúl a Keystore-hoz, csak az első hívás.
 */
class KeystorePepperProvider(private val alias: String = DEFAULT_ALIAS) : PepperProvider {

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun key(): SecretKey? = keyStore().getKey(alias, null) as? SecretKey

    override fun hasKey(): Boolean = runCatching { key() != null }.getOrDefault(false)

    override fun createKey() {
        deleteKey()
        val strongBoxKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) generateStrongBox() else null
        strongBoxKey ?: generate(spec().build())
    }

    override fun mac(data: ByteArray): ByteArray {
        val key = key() ?: throw PepperUnavailableException("A pepper-kulcs nincs a Keystore-ban")
        return Mac.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256).run {
            init(key)
            doFinal(data)
        }
    }

    override fun deleteKey() {
        val store = keyStore()
        if (store.containsAlias(alias)) store.deleteEntry(alias)
    }

    private fun spec() = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
        .setUserAuthenticationRequired(false)

    /** StrongBox-kulcs, ha a telefonban van ilyen chip; különben null (a hívó TEE-kulcsot készít). */
    @RequiresApi(Build.VERSION_CODES.P)
    private fun generateStrongBox(): SecretKey? = try {
        generate(spec().setIsStrongBoxBacked(true).build())
    } catch (_: StrongBoxUnavailableException) {
        null
    }

    private fun generate(spec: KeyGenParameterSpec): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE).run {
            init(spec)
            generateKey()
        }

    companion object {
        const val DEFAULT_ALIAS = "garaslog_pin_pepper"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}

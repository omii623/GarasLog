package io.github.omii623.garaslog.data.backup

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Jelszavas mentés (TERV 2.12): csak platformszolgáltatás (JCA), külön függőség nélkül, Android-függetlenül tesztelhető.
 *
 * - kulcs: `PBKDF2WithHmacSHA256`, 16 bájtos véletlen só, [iterations] (alapból 600 000, OWASP), 256 bit;
 * - titkosítás: `AES/GCM/NoPadding`, 12 bájtos véletlen IV, 128 bites hitelesítő tag;
 * - a tartalom titkosítás előtt `Deflater`-rel tömörítve.
 *
 * Borítékformátum (továbbra is JSON):
 * `{"app":"GarasLog","format":2,"enc":{"kdf":"PBKDF2WithHmacSHA256","iter":600000,"salt":"…","cipher":"AES-256-GCM",
 * "iv":"…","zip":"deflate"},"data":"…base64…"}`. A fejléc (app, format, enc) kanonikus alakja az AES-GCM hitelesített
 * adata (AAD), így észrevétlenül nem módosítható. Az iterációszám a fájlból olvasódik, így később emelhető.
 *
 * A jelszót `CharArray`-ként kapja, és használat után (hiba esetén is) kinullázza. A kulcsszármaztatás lassú (régi
 * telefonon 1–3 s): a hívó háttérszálon futtassa.
 */
class BackupCrypto(
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {
    /** A [plain] tartalom titkosítása a [password] jelszóval; az eredmény a boríték JSON-szövege. */
    fun encrypt(plain: ByteArray, password: CharArray): String {
        try {
            val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
            val iv = ByteArray(IV_BYTES).also(random::nextBytes)
            val header = Header(iterations, salt, iv)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header.aad())
            val data = cipher.doFinal(deflate(plain))
            return JSONObject()
                .put("app", APP)
                .put("format", FORMAT)
                .put("enc", header.toJson())
                .put("data", base64(data))
                .toString()
        } finally {
            password.fill(ZERO_CHAR)
        }
    }

    /**
     * A boríték visszafejtése. @throws BackupFormatException `WRONG_PASSWORD`, ha a GCM-ellenőrzés elbukik (hibás jelszó,
     * vagy módosított fejléc/tartalom – a kettő nem különböztethető meg); `UNKNOWN_FORMAT` ismeretlen algoritmusnál;
     * `CORRUPT` hibás felépítésnél.
     */
    fun decrypt(envelope: String, password: CharArray): ByteArray {
        try {
            val root = runCatching { JSONObject(envelope) }.getOrElse { throw BackupFormatException(BackupFormatException.Reason.NOT_JSON) }
            ensure(root.optString("app") == APP, BackupFormatException.Reason.NOT_CASHAPP)
            ensure(root.optInt("format", -1) == FORMAT, BackupFormatException.Reason.UNKNOWN_FORMAT)
            val header = Header.parse(root.optJSONObject("enc") ?: throw BackupFormatException(BackupFormatException.Reason.CORRUPT, "enc"))
            val data = decodeBase64(root.optString("data"), "data")
            ensure(password.isNotEmpty(), BackupFormatException.Reason.WRONG_PASSWORD)
            return inflate(open(header, data, password))
        } finally {
            password.fill(ZERO_CHAR)
        }
    }

    /** AES-GCM visszafejtés; a hibás tag (hibás jelszó vagy módosított fájl) külön okot kap. */
    private fun open(header: Header, data: ByteArray, password: CharArray): ByteArray = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, header.salt, header.iterations), GCMParameterSpec(TAG_BITS, header.iv))
        cipher.updateAAD(header.aad())
        cipher.doFinal(data)
    } catch (e: AEADBadTagException) {
        throw BackupFormatException(BackupFormatException.Reason.WRONG_PASSWORD, cause = e)
    } catch (e: GeneralSecurityException) {
        throw BackupFormatException(BackupFormatException.Reason.CORRUPT, "cipher", e)
    }

    /** A fejléc mezői; az [aad] a kanonikus (kulcssorrendtől független) alakjuk. */
    private class Header(val iterations: Int, val salt: ByteArray, val iv: ByteArray) {
        fun toJson(): JSONObject = JSONObject()
            .put("kdf", KDF)
            .put("iter", iterations)
            .put("salt", base64(salt))
            .put("cipher", CIPHER)
            .put("iv", base64(iv))
            .put("zip", ZIP)

        fun aad(): ByteArray =
            listOf(APP, FORMAT.toString(), KDF, iterations.toString(), base64(salt), CIPHER, base64(iv), ZIP)
                .joinToString("\n")
                .toByteArray(Charsets.UTF_8)

        companion object {
            fun parse(enc: JSONObject): Header {
                val known = enc.optString("kdf") == KDF && enc.optString("cipher") == CIPHER && enc.optString("zip") == ZIP
                ensure(known, BackupFormatException.Reason.UNKNOWN_FORMAT, "enc")
                val iterations = enc.optInt("iter", -1)
                ensure(iterations in 1..MAX_ITERATIONS, BackupFormatException.Reason.CORRUPT, "iter")
                val salt = decodeBase64(enc.optString("salt"), "salt")
                val iv = decodeBase64(enc.optString("iv"), "iv")
                ensure(salt.size == SALT_BYTES && iv.size == IV_BYTES, BackupFormatException.Reason.CORRUPT, "salt/iv")
                return Header(iterations, salt, iv)
            }
        }
    }

    companion object {
        /** OWASP-ajánlás (PBKDF2-HMAC-SHA256). */
        const val DEFAULT_ITERATIONS = 600_000

        /** Ennél több iterációt egy (kézzel szerkesztett) fájl sem kérhet: különben a visszafejtés percekig tartana. */
        const val MAX_ITERATIONS = 10_000_000

        /** A titkosított boríték formátumszáma (a sima mentés: [BackupCodec.FORMAT]). */
        const val FORMAT = 2

        private const val APP = "GarasLog"
        private const val KDF = "PBKDF2WithHmacSHA256"
        private const val CIPHER = "AES-256-GCM"
        private const val ZIP = "deflate"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val ZERO_CHAR = '\u0000'

        /** Titkosított boríték-e (a `format` és az `enc` mező alapján); ha nem JSON, false. */
        fun isEncrypted(json: String): Boolean {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return false
            return root.optInt("format", -1) == FORMAT && root.has("enc")
        }

        private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
            val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
            try {
                val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
                return SecretKeySpec(bytes, "AES").also { bytes.fill(0) }
            } finally {
                spec.clearPassword()
            }
        }

        private fun deflate(bytes: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            val deflater = Deflater(Deflater.BEST_COMPRESSION)
            try {
                DeflaterOutputStream(out, deflater).use { it.write(bytes) }
            } finally {
                deflater.end()
            }
            return out.toByteArray()
        }

        private fun inflate(bytes: ByteArray): ByteArray = try {
            InflaterInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        } catch (e: IOException) {
            throw BackupFormatException(BackupFormatException.Reason.CORRUPT, "zip", e)
        }

        private fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        private fun decodeBase64(text: String, field: String): ByteArray =
            runCatching { Base64.getDecoder().decode(text) }.getOrNull()?.takeIf { it.isNotEmpty() }
                ?: throw BackupFormatException(BackupFormatException.Reason.CORRUPT, field)

        private fun ensure(condition: Boolean, reason: BackupFormatException.Reason, detail: String? = null) {
            if (!condition) throw BackupFormatException(reason, detail)
        }
    }
}

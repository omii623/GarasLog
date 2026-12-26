package io.github.omii623.garaslog.data.backup

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** A jelszavas mentés titkosítása (TERV 2.12, 5. szakasz); a gyorsaság kedvéért kis iterációszámmal. */
class BackupCryptoTest {
    private val crypto = BackupCrypto(iterations = TEST_ITERATIONS)
    private val plain = """{"app":"GarasLog","format":1,"note":"ékezet „idézet”"}""".repeat(50).toByteArray(Charsets.UTF_8)

    private fun pw(text: String = PASSWORD) = text.toCharArray()

    private fun reason(block: () -> Unit) = assertThrows(BackupFormatException::class.java) { block() }.reason

    @Test fun `oda-vissza ugyanaz, tömörítve`() {
        val envelope = crypto.encrypt(plain, pw())
        assertArrayEquals(plain, crypto.decrypt(envelope, pw()))
        val root = JSONObject(envelope)
        assertEquals("GarasLog", root.getString("app"))
        assertEquals(2, root.getInt("format"))
        val enc = root.getJSONObject("enc")
        assertEquals("PBKDF2WithHmacSHA256", enc.getString("kdf"))
        assertEquals("AES-256-GCM", enc.getString("cipher"))
        assertEquals("deflate", enc.getString("zip"))
        assertEquals(16, Base64.getDecoder().decode(enc.getString("salt")).size)
        assertEquals(12, Base64.getDecoder().decode(enc.getString("iv")).size)
        // Az ismétlődő tartalom tömörítve jóval kisebb (a tag + base64 ellenére).
        assertTrue(Base64.getDecoder().decode(root.getString("data")).size < plain.size / 4)
        assertTrue(BackupCrypto.isEncrypted(envelope))
    }

    @Test fun `minden mentés új sót és IV-t kap`() {
        val a = JSONObject(crypto.encrypt(plain, pw())).getJSONObject("enc")
        val b = JSONObject(crypto.encrypt(plain, pw())).getJSONObject("enc")
        assertNotEquals(a.getString("salt"), b.getString("salt"))
        assertNotEquals(a.getString("iv"), b.getString("iv"))
    }

    @Test fun `hibás jelszó`() {
        val envelope = crypto.encrypt(plain, pw())
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, reason { crypto.decrypt(envelope, pw("rossz-jelszo-1")) })
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, reason { crypto.decrypt(envelope, CharArray(0)) })
    }

    @Test fun `módosított fejléc - hiba`() {
        val envelope = crypto.encrypt(plain, pw())
        // Az iterációszám a fejlécben (AAD): más értékkel más a kulcs is, és a hitelesítés is elbukik.
        val root = JSONObject(envelope).apply { getJSONObject("enc").put("iter", TEST_ITERATIONS + 1) }
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, reason { crypto.decrypt(root.toString(), pw()) })
        // Más só, ugyanolyan hosszú.
        val salt = JSONObject(envelope).apply { getJSONObject("enc").put("salt", Base64.getEncoder().encodeToString(ByteArray(16))) }
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, reason { crypto.decrypt(salt.toString(), pw()) })
    }

    @Test fun `módosított data - hiba`() {
        val root = JSONObject(crypto.encrypt(plain, pw()))
        val data = Base64.getDecoder().decode(root.getString("data"))
        data[data.size / 2] = (data[data.size / 2].toInt() xor 1).toByte()
        root.put("data", Base64.getEncoder().encodeToString(data))
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, reason { crypto.decrypt(root.toString(), pw()) })
    }

    @Test fun `a fájlban tárolt iterációszám érvényesül`() {
        val envelope = BackupCrypto(iterations = 1_234).encrypt(plain, pw())
        assertEquals(1_234, JSONObject(envelope).getJSONObject("enc").getInt("iter"))
        // A visszafejtő más alapértékkel jött létre, mégis a fájlbeli számmal származtat kulcsot.
        assertArrayEquals(plain, BackupCrypto(iterations = 99).decrypt(envelope, pw()))
    }

    @Test fun `a jelszó-tömb használat után nullázva`() {
        val forEncrypt = pw()
        val envelope = crypto.encrypt(plain, forEncrypt)
        assertTrue(forEncrypt.all { it == '\u0000' })
        val forDecrypt = pw()
        crypto.decrypt(envelope, forDecrypt)
        assertTrue(forDecrypt.all { it == '\u0000' })
        val wrong = pw("rossz-jelszo-1")
        reason { crypto.decrypt(envelope, wrong) }
        assertTrue(wrong.all { it == '\u0000' })
    }

    @Test fun `hibás felépítés`() {
        val envelope = JSONObject(crypto.encrypt(plain, pw()))
        assertEquals(BackupFormatException.Reason.NOT_JSON, reason { crypto.decrypt("hello", pw()) })
        assertEquals(
            BackupFormatException.Reason.NOT_CASHAPP,
            reason { crypto.decrypt(JSONObject(envelope.toString()).put("app", "Masik").toString(), pw()) },
        )
        assertEquals(
            BackupFormatException.Reason.UNKNOWN_FORMAT,
            reason { crypto.decrypt(JSONObject(envelope.toString()).apply { getJSONObject("enc").put("cipher", "ROT13") }.toString(), pw()) },
        )
        assertEquals(
            BackupFormatException.Reason.CORRUPT,
            reason { crypto.decrypt(JSONObject(envelope.toString()).apply { getJSONObject("enc").put("iter", 0) }.toString(), pw()) },
        )
        assertEquals(BackupFormatException.Reason.CORRUPT, reason { crypto.decrypt(JSONObject(envelope.toString()).put("data", "!!").toString(), pw()) })
        assertEquals(BackupFormatException.Reason.CORRUPT, reason { crypto.decrypt(JSONObject(envelope.toString()).apply { remove("enc") }.toString(), pw()) })
    }

    @Test fun `sima mentés nem titkosított`() {
        assertFalse(BackupCrypto.isEncrypted("""{"app":"GarasLog","format":1,"tables":{}}"""))
        assertFalse(BackupCrypto.isEncrypted("nem json"))
    }

    @Test fun `a codec a borítékra jelszót kér, nem ismeretlen formátumot jelez`() {
        val envelope = crypto.encrypt(plain, pw())
        val e = assertThrows(BackupFormatException::class.java) { BackupCodec.decode(envelope, maxDbVersion = 5) }
        assertEquals(BackupFormatException.Reason.WRONG_PASSWORD, e.reason)
        val future = """{"app":"GarasLog","format":3,"dbVersion":1,"tables":{}}"""
        assertEquals(
            BackupFormatException.Reason.UNKNOWN_FORMAT,
            assertThrows(BackupFormatException::class.java) { BackupCodec.decode(future, 5) }.reason,
        )
    }

    private companion object {
        const val TEST_ITERATIONS = 1_000
        const val PASSWORD = "teszt-jelszo-123"
    }
}

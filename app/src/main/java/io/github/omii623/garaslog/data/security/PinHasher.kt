package io.github.omii623.garaslog.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Egy tárolt PIN: a hash, a só, az iterációszám (később emelhető) és a jegyek száma (a pöttyökhöz). */
class PinHash(val hash: ByteArray, val salt: ByteArray, val iterations: Int, val length: Int)

/**
 * PIN-hash (TERV 2.1): `PBKDF2WithHmacSHA256` 16 bájtos véletlen sóval, majd a [PepperProvider] HMAC-je.
 *
 * A PIN `CharArray`-ként jön; ez az osztály nem módosítja, a nullázás a hívó dolga (a [SecurityRepository]
 * használat után nullázza). A PBKDF2 belső másolata (`PBEKeySpec`) itt törlődik.
 */
class PinHasher(
    private val pepper: PepperProvider,
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {
    /** Új hash új sóval (a PIN beállításakor). @throws IllegalArgumentException ha a PIN nem 4–8 számjegy */
    fun hash(pin: CharArray): PinHash = hash(pin, newSalt(), iterations)

    /** Hash a megadott sóval és iterációszámmal. @throws IllegalArgumentException ha a PIN nem 4–8 számjegy */
    fun hash(pin: CharArray, salt: ByteArray, iterations: Int): PinHash {
        require(isValidPin(pin)) { "A PIN 4–8 számjegy" }
        val spec = PBEKeySpec(pin, salt, iterations, KEY_BITS)
        val derived = try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val hash = try {
            pepper.mac(derived)
        } finally {
            derived.fill(0)
        }
        return PinHash(hash, salt.copyOf(), iterations, pin.size)
    }

    /**
     * Egyezik-e a PIN a tárolttal (a tárolt sóval és iterációszámmal), állandó idejű összehasonlítással.
     * Érvénytelen formájú PIN-re false. @throws PepperUnavailableException ha a pepper-kulcs elveszett
     */
    fun verify(pin: CharArray, stored: PinHash): Boolean {
        if (!isValidPin(pin) || pin.size != stored.length) return false
        val candidate = hash(pin, stored.salt, stored.iterations).hash
        return try {
            MessageDigest.isEqual(candidate, stored.hash)
        } finally {
            candidate.fill(0)
        }
    }

    private fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    companion object {
        const val MIN_LENGTH = 4
        const val MAX_LENGTH = 8
        const val SALT_BYTES = 16

        /**
         * Alap iterációszám: középkategóriás telefonon nagyjából 200–300 ms. A PIN-nel együtt tárolódik, így később
         * emelhető (a régi PIN-ek a saját számukkal ellenőrizhetők, és a következő beállításkor kapják az újat).
         */
        const val DEFAULT_ITERATIONS = 210_000

        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val KEY_BITS = 256

        /** Érvényes-e a PIN: 4–8 karakter, csak 0–9 számjegy. */
        fun isValidPin(pin: CharArray): Boolean = pin.size in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }
    }
}

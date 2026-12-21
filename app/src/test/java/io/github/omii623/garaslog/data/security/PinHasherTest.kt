package io.github.omii623.garaslog.data.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PinHasherTest {
    private val pepper = FakePepperProvider()

    /** Kis iterációszám a gyorsaságért; az alapértéket egy külön teszt nézi. */
    private val hasher = PinHasher(pepper, iterations = 1_000)
    private val salt = ByteArray(PinHasher.SALT_BYTES) { it.toByte() }

    @Before fun setUp() = pepper.createKey()

    private fun pin(s: String) = s.toCharArray()

    @Test fun `ugyanazzal a sóval determinisztikus`() {
        val a = hasher.hash(pin("1234"), salt, 1_000)
        val b = hasher.hash(pin("1234"), salt, 1_000)
        assertArrayEquals(a.hash, b.hash)
        assertEquals(32, a.hash.size)
        assertEquals(4, a.length)
    }

    @Test fun `más só más eredményt ad`() {
        val a = hasher.hash(pin("1234"), salt, 1_000)
        val b = hasher.hash(pin("1234"), salt.copyOf().also { it[0] = 99 }, 1_000)
        assertFalse(a.hash.contentEquals(b.hash))
    }

    @Test fun `új hash minden alkalommal új véletlen sót kap`() {
        val a = hasher.hash(pin("1234"))
        val b = hasher.hash(pin("1234"))
        assertEquals(PinHasher.SALT_BYTES, a.salt.size)
        assertFalse(a.salt.contentEquals(b.salt))
        assertFalse(a.hash.contentEquals(b.hash))
    }

    @Test fun `más pepper-kulcs más eredményt ad`() {
        val a = hasher.hash(pin("1234"), salt, 1_000)
        pepper.createKey()
        val b = hasher.hash(pin("1234"), salt, 1_000)
        assertFalse(a.hash.contentEquals(b.hash))
    }

    @Test fun `jó és rossz PIN ellenőrzése`() {
        val stored = hasher.hash(pin("482913"))
        assertTrue(hasher.verify(pin("482913"), stored))
        assertFalse(hasher.verify(pin("482914"), stored))
        assertFalse(hasher.verify(pin("4829"), stored))
        assertFalse(hasher.verify(pin("abcdef"), stored))
    }

    @Test fun `a tárolt iterációszámmal ellenőriz, nem a mostani alapértékkel`() {
        val stored = PinHasher(pepper, iterations = 2_000).hash(pin("1234"))
        assertEquals(2_000, stored.iterations)
        // Az alapérték azóta megváltozott (itt: 1000), a régi PIN mégis ellenőrizhető.
        assertTrue(hasher.verify(pin("1234"), stored))
        val other = hasher.hash(pin("1234"), stored.salt, 1_000)
        assertFalse(other.hash.contentEquals(stored.hash))
    }

    @Test fun `alapértelmezett iterációszám`() {
        val stored = PinHasher(pepper).hash(pin("1234"))
        assertEquals(PinHasher.DEFAULT_ITERATIONS, stored.iterations)
        assertTrue(PinHasher.DEFAULT_ITERATIONS >= 100_000)
    }

    @Test fun `validáció 4–8 számjegy`() {
        assertTrue(PinHasher.isValidPin(pin("0000")))
        assertTrue(PinHasher.isValidPin(pin("12345678")))
        assertFalse(PinHasher.isValidPin(pin("123")))
        assertFalse(PinHasher.isValidPin(pin("123456789")))
        assertFalse(PinHasher.isValidPin(pin("12a4")))
        assertFalse(PinHasher.isValidPin(pin("12 4")))
        assertFalse(PinHasher.isValidPin(pin("١٢٣٤"))) // nem ASCII számjegyek
        assertThrows(IllegalArgumentException::class.java) { hasher.hash(pin("123")) }
    }

    @Test fun `a hívó PIN-tömbjét nem módosítja`() {
        val p = pin("1234")
        hasher.hash(p)
        assertArrayEquals(pin("1234"), p)
    }

    @Test fun `elveszett pepper-kulcs esetén hibát dob`() {
        val stored = hasher.hash(pin("1234"))
        pepper.deleteKey()
        assertThrows(PepperUnavailableException::class.java) { hasher.verify(pin("1234"), stored) }
    }
}

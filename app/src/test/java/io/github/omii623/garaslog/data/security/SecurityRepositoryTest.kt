package io.github.omii623.garaslog.data.security

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** A [SecurityRepository] memóriabeli DataStore-ral, hamis pepperrel és órával. */
class SecurityRepositoryTest {
    private val store = InMemoryPreferencesStore()
    private val pepper = FakePepperProvider()
    private val clock = FakeClock()
    private val biometricKey = FakeBiometricKeyStore()

    private fun newRepository() = SecurityRepository(
        store = store,
        pepper = pepper,
        clock = clock,
        hasher = PinHasher(pepper, iterations = 1_000),
        biometricKey = biometricKey,
    )

    private lateinit var repo: SecurityRepository

    @Before fun setUp() {
        repo = newRepository()
    }

    private fun pin(s: String) = s.toCharArray()

    private suspend fun wrong(times: Int) = List(times) { repo.verifyPin(pin("0000")) }

    @Test fun `alapértékek`() = runBlocking {
        assertFalse(repo.lockEnabled.first())
        assertNull(repo.pinLength.first())
        assertEquals(0, repo.failedAttempts.first())
        assertFalse(repo.biometricEnabled.first())
        assertEquals(AutoLockTimeout.ONE_MINUTE, repo.autoLockTimeout.first())
        assertFalse(repo.scrambledKeypad.first())
        assertEquals(PinVerifyResult.Unavailable, repo.verifyPin(pin("1234")))
    }

    @Test fun `PIN beállítása és ellenőrzése, a tömb nullázódik`() = runBlocking {
        val p = pin("482913")
        repo.setPin(p)
        assertArrayEquals(CharArray(6), p)
        assertTrue(repo.lockEnabled.first())
        assertEquals(6, repo.pinLength.first())
        val attempt = pin("482913")
        assertEquals(PinVerifyResult.Success, repo.verifyPin(attempt))
        assertArrayEquals(CharArray(6), attempt)
    }

    @Test fun `érvénytelen PIN nem állítható be`() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.setPin(pin("12")) } }
        assertFalse(repo.lockEnabled.first())
    }

    @Test fun `hibás PIN-ek a 3 hibától kiírják a hátralévőt, az 5 zárol`() = runBlocking {
        repo.setPin(pin("1234"))
        val results = wrong(5)
        assertEquals(PinVerifyResult.Wrong(1, 4, false), results[0])
        assertEquals(PinVerifyResult.Wrong(3, 2, true), results[2])
        assertEquals(PinVerifyResult.Wrong(4, 1, true), results[3])
        val locked = results[4] as PinVerifyResult.LockedOut
        assertEquals(30_000L, locked.remainingMillis)
        assertEquals(clock.wall + 30_000L, locked.untilWallMillis)
    }

    @Test fun `várakozás alatt a jó PIN sem enged be, és a számláló sem nő`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(5)
        clock.advance(10_000)
        val locked = repo.verifyPin(pin("1234")) as PinVerifyResult.LockedOut
        assertEquals(20_000L, locked.remainingMillis)
        assertEquals(5, repo.failedAttempts.first())
        clock.advance(20_000)
        assertNull(repo.currentLockout())
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("1234")))
        assertEquals(0, repo.failedAttempts.first())
    }

    @Test fun `a várakozás után minden hiba duplázza`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(5)
        clock.advance(30_000)
        assertEquals(60_000L, (repo.verifyPin(pin("0000")) as PinVerifyResult.LockedOut).remainingMillis)
        clock.advance(60_000)
        assertEquals(120_000L, (repo.verifyPin(pin("0000")) as PinVerifyResult.LockedOut).remainingMillis)
    }

    @Test fun `a számláló és a várakozás túléli az app újraindítását`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(5)
        repo = newRepository()
        assertEquals(5, repo.failedAttempts.first())
        assertEquals(30_000L, repo.currentLockout()!!.remainingMillis)
    }

    @Test fun `telefon-újraindítás után a várakozás elölről indul, és ez tárolódik`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(5)
        clock.advance(25_000)
        clock.reboot()
        assertEquals(30_000L, repo.currentLockout()!!.remainingMillis)
        clock.advance(10_000)
        assertEquals(20_000L, repo.currentLockout()!!.remainingMillis)
        clock.advance(20_000)
        assertNull(repo.currentLockout())
    }

    @Test fun `lejárt várakozás után a telefon újraindítása már nem zárol újra`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(5)
        clock.advance(30_000)
        assertNull(repo.currentLockout())
        clock.reboot()
        assertNull(repo.currentLockout())
    }

    @Test fun `a számláló az ellenőrzés előtt nő (leállás az ellenőrzés közben)`() = runBlocking {
        repo.setPin(pin("1234"))
        pepper.failNextMac = true
        assertThrows(IllegalStateException::class.java) { runBlocking { repo.verifyPin(pin("1234")) } }
        assertEquals(1, repo.failedAttempts.first())
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("1234")))
        assertEquals(0, repo.failedAttempts.first())
    }

    @Test fun `a sikeres feloldás és a biometria is nullázza a számlálót`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(3)
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("1234")))
        assertEquals(PinVerifyResult.Wrong(1, 4, false), repo.verifyPin(pin("0000")))
        wrong(4)
        assertTrue(repo.currentLockout() != null)
        repo.resetFailedAttempts()
        assertEquals(0, repo.failedAttempts.first())
        assertNull(repo.currentLockout())
    }

    @Test fun `PIN módosítása után csak az új jó, és a számláló nullázódik`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(2)
        repo.setPin(pin("98765"))
        assertEquals(0, repo.failedAttempts.first())
        assertEquals(5, repo.pinLength.first())
        assertEquals(PinVerifyResult.Wrong(1, 4, false), repo.verifyPin(pin("1234")))
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("98765")))
    }

    @Test fun `a zár azonosítója be- és kikapcsoláskor változik, módosításkor nem`() = runBlocking {
        val before = repo.lockStateId.first()
        repo.setPin(pin("1234"))
        val locked = repo.lockStateId.first()
        repo.setPin(pin("98765"))
        assertEquals(locked, repo.lockStateId.first())
        repo.clearPin()
        val unlocked = repo.lockStateId.first()
        repo.setPin(pin("1234"))
        assertEquals(4, setOf(before, locked, unlocked, repo.lockStateId.first()).size)
    }

    @Test fun `PIN módosításakor nem készül új pepper-kulcs`() = runBlocking {
        repo.setPin(pin("1234"))
        assertEquals(1, pepper.generation)
        repo.setPin(pin("98765"))
        assertEquals(1, pepper.generation)
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("98765")))
    }

    @Test fun `ha a PIN módosításának írása elbukik, a régi PIN még működik`() = runBlocking {
        repo.setPin(pin("1234"))
        store.failNextEdit = true
        assertThrows(IOException::class.java) { runBlocking { repo.setPin(pin("98765")) } }
        assertEquals(4, repo.pinLength.first())
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("1234")))
    }

    @Test fun `elveszett kulcs után az új PIN beállítása új kulcsot készít`() = runBlocking {
        repo.setPin(pin("1234"))
        pepper.deleteKey()
        repo.setPin(pin("5678"))
        assertEquals(2, pepper.generation)
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("5678")))
    }

    @Test fun `a limitet elérő ellenőrzés közbeni leállás után is tart a várakozás`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(4)
        pepper.failNextMac = true
        assertThrows(IllegalStateException::class.java) { runBlocking { repo.verifyPin(pin("0000")) } }
        repo = newRepository()
        assertEquals(5, repo.failedAttempts.first())
        assertEquals(30_000L, repo.currentLockout()!!.remainingMillis)
        assertTrue(repo.verifyPin(pin("1234")) is PinVerifyResult.LockedOut)
        clock.advance(30_000)
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("1234")))
        assertNull(repo.currentLockout())
    }

    @Test fun `a limitet elérő jó PIN nem hagy várakozást`() = runBlocking {
        repo.setPin(pin("1234"))
        wrong(4)
        assertEquals(PinVerifyResult.Success, repo.verifyPin(pin("1234")))
        assertNull(repo.currentLockout())
        assertEquals(0, repo.failedAttempts.first())
    }

    @Test fun `elveszett pepper-kulcs esetén a PIN nem ellenőrizhető`() = runBlocking {
        repo.setPin(pin("1234"))
        pepper.deleteKey()
        assertEquals(PinVerifyResult.Unavailable, repo.verifyPin(pin("1234")))
        assertEquals(0, repo.failedAttempts.first())
    }

    @Test fun `beállítások mentése`() = runBlocking {
        repo.setBiometricEnabled(true)
        repo.setAutoLockTimeout(AutoLockTimeout.FIVE_MINUTES)
        repo.setScrambledKeypad(true)
        assertTrue(repo.biometricEnabled.first())
        assertEquals(AutoLockTimeout.FIVE_MINUTES, repo.autoLockTimeout.first())
        assertTrue(repo.scrambledKeypad.first())
    }

    @Test fun `a zár kikapcsolása törli a PIN-t, a biometriát és a kulcsot, a többi beállítás marad`() = runBlocking {
        repo.setPin(pin("1234"))
        repo.setBiometricEnabled(true)
        repo.setAutoLockTimeout(AutoLockTimeout.IMMEDIATE)
        wrong(2)
        repo.clearPin()
        assertFalse(repo.lockEnabled.first())
        assertNull(repo.pinLength.first())
        assertFalse(repo.biometricEnabled.first())
        assertEquals(0, repo.failedAttempts.first())
        assertFalse(pepper.hasKey())
        assertEquals(AutoLockTimeout.IMMEDIATE, repo.autoLockTimeout.first())
    }

    @Test fun `gyors rögzítés PIN nélkül - alapból nincs eldöntve`() = runBlocking {
        assertNull(repo.quickEntryWithoutPin.first())
    }

    @Test fun `gyors rögzítés PIN nélkül - a választás megmarad, de a zár kikapcsolásakor elvész`() = runBlocking {
        repo.setPin(pin("4821"))
        repo.setQuickEntryWithoutPin(true)
        assertEquals(true, repo.quickEntryWithoutPin.first())
        repo.clearPin()
        assertNull(repo.quickEntryWithoutPin.first())
    }

    @Test fun `minden törlése a DataStore-t és a kulcsot is törli`() = runBlocking {
        repo.setPin(pin("1234"))
        repo.setScrambledKeypad(true)
        repo.setAutoLockTimeout(AutoLockTimeout.FIVE_MINUTES)
        wrong(5)
        repo.clearAll()
        assertFalse(repo.lockEnabled.first())
        assertFalse(repo.scrambledKeypad.first())
        assertEquals(AutoLockTimeout.ONE_MINUTE, repo.autoLockTimeout.first())
        assertEquals(0, repo.failedAttempts.first())
        assertNull(repo.currentLockout())
        assertFalse(pepper.hasKey())
    }

    @Test fun `a zár kikapcsolása és a teljes törlés a biometrikus kulcsot is törli`() = runBlocking {
        repo.setPin(pin("4821"))
        repo.setBiometricEnabled(true)
        assertEquals(0, biometricKey.deletions)
        repo.clearPin()
        assertEquals(1, biometricKey.deletions)
        assertFalse(repo.biometricEnabled.first())
        repo.clearAll()
        assertEquals(2, biometricKey.deletions)
    }

    @Test fun `a biometria kikapcsolása törli a kulcsot`() = runBlocking {
        repo.setBiometricEnabled(true)
        repo.setBiometricEnabled(false)
        assertEquals(1, biometricKey.deletions)
        assertFalse(repo.biometricEnabled.first())
    }

    @Test fun `érvénytelen biometrikus kulcs - biometria ki, figyelmeztetés egyszer`() = runBlocking {
        repo.setPin(pin("4821"))
        repo.setBiometricEnabled(true)
        repo.onBiometricKeyInvalidated()
        assertFalse(repo.biometricEnabled.first())
        assertTrue(repo.biometricInvalidatedNotice.first())
        assertEquals(1, biometricKey.deletions)
        repo.clearBiometricInvalidatedNotice()
        assertFalse(repo.biometricInvalidatedNotice.first())
        // Újra bekapcsolva sincs régi figyelmeztetés.
        repo.onBiometricKeyInvalidated()
        repo.setBiometricEnabled(true)
        assertFalse(repo.biometricInvalidatedNotice.first())
    }
}

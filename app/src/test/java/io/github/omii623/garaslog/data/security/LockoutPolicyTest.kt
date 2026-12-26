package io.github.omii623.garaslog.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutPolicyTest {
    private val policy = LockoutPolicy()
    private val sec = 1_000L
    private val min = 60_000L

    @Test fun `a 4 hiba még nem zárol, az 5 30 másodperc, a 6 1 perc`() {
        assertEquals(0L, policy.lockoutDurationFor(0))
        assertEquals(0L, policy.lockoutDurationFor(4))
        assertEquals(30 * sec, policy.lockoutDurationFor(5))
        assertEquals(1 * min, policy.lockoutDurationFor(6))
    }

    @Test fun `duplázás és 15 perces plafon`() {
        assertEquals(2 * min, policy.lockoutDurationFor(7))
        assertEquals(4 * min, policy.lockoutDurationFor(8))
        assertEquals(8 * min, policy.lockoutDurationFor(9))
        assertEquals(15 * min, policy.lockoutDurationFor(10))
        assertEquals(15 * min, policy.lockoutDurationFor(11))
        assertEquals(15 * min, policy.lockoutDurationFor(1_000)) // nincs túlcsordulás
    }

    @Test fun `hány próbálkozás van még, és mikor kell kiírni`() {
        assertEquals(5, policy.remainingAttempts(0))
        assertEquals(2, policy.remainingAttempts(3))
        assertEquals(0, policy.remainingAttempts(5))
        assertEquals(0, policy.remainingAttempts(9))
        assertFalse(policy.shouldShowRemaining(2))
        assertTrue(policy.shouldShowRemaining(3))
        assertTrue(policy.shouldShowRemaining(4))
        assertFalse(policy.shouldShowRemaining(5))
    }

    @Test fun `4 hiba után nincs várakozás, 5 után van`() {
        val clock = FakeClock()
        assertNull(policy.startLockout(4, clock.now()))
        val record = policy.startLockout(5, clock.now())!!
        assertEquals(30 * sec, record.durationMillis)
        assertEquals(clock.wall + 30 * sec, record.untilWallMillis)
        assertEquals(7, record.bootCount)
    }

    @Test fun `ugyanazon a rendszerindításon belül lejár`() {
        val clock = FakeClock()
        val record = policy.startLockout(5, clock.now())!!
        clock.advance(10 * sec)
        val active = policy.evaluate(record, clock.now()) as LockoutEvaluation.Active
        assertEquals(20 * sec, active.remainingMillis)
        assertEquals(clock.wall + 20 * sec, active.untilWallMillis)
        assertNull(active.rebased)
        clock.advance(20 * sec)
        assertEquals(LockoutEvaluation.Expired, policy.evaluate(record, clock.now()))
    }

    @Test fun `a falióra visszaállítása nem rövidíti és előreállítása sem rövidíti a várakozást`() {
        val clock = FakeClock()
        val record = policy.startLockout(5, clock.now())!!
        clock.wall -= 60 * min
        clock.elapsed += 5 * sec
        assertEquals(25 * sec, (policy.evaluate(record, clock.now()) as LockoutEvaluation.Active).remainingMillis)
        clock.wall += 24 * 60 * min
        assertEquals(25 * sec, (policy.evaluate(record, clock.now()) as LockoutEvaluation.Active).remainingMillis)
    }

    @Test fun `újraindítás után a várakozás teljes hosszában újraindul`() {
        val clock = FakeClock()
        val record = policy.startLockout(6, clock.now())!!
        clock.advance(50 * sec)
        clock.reboot()
        val active = policy.evaluate(record, clock.now()) as LockoutEvaluation.Active
        assertEquals(1 * min, active.remainingMillis)
        val rebased = active.rebased!!
        assertEquals(8, rebased.bootCount)
        assertEquals(clock.elapsed, rebased.startElapsedMillis)
        // A tárolt (újraindított) várakozás innen rendesen lejár.
        clock.advance(1 * min)
        assertEquals(LockoutEvaluation.Expired, policy.evaluate(rebased, clock.now()))
    }

    @Test fun `rendszerindítás-számláló nélkül az elapsedRealtime visszaesése jelzi az újraindítást`() {
        val clock = FakeClock(boot = null)
        val record = policy.startLockout(5, clock.now())!!
        clock.advance(5 * sec)
        assertNull((policy.evaluate(record, clock.now()) as LockoutEvaluation.Active).rebased)
        clock.reboot()
        val active = policy.evaluate(record, clock.now()) as LockoutEvaluation.Active
        assertEquals(30 * sec, active.remainingMillis)
        assertNotNull(active.rebased)
    }
}

package io.github.omii623.garaslog.ui.quick

import io.github.omii623.garaslog.data.security.LockState
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickAccessTest {
    @Test fun `amíg nem tudjuk, van-e zár, semmi nem látszik`() {
        listOf(true, false, null).forEach { assertEquals(QuickAccess.LOADING, quickAccess(LockState.Checking, true, it)) }
    }

    @Test fun `zár nélkül azonnal nyílik, kérdés nélkül`() =
        assertEquals(QuickAccess.OPEN, quickAccess(LockState.Unlocked, lockEnabled = false, withoutPin = null))

    @Test fun `zárolva csak kifejezett engedéllyel nyílik`() {
        assertEquals(QuickAccess.OPEN, quickAccess(LockState.Locked, true, withoutPin = true))
        assertEquals(QuickAccess.LOCKED, quickAccess(LockState.Locked, true, withoutPin = false))
    }

    @Test fun `zárolva a kérdés előtt is PIN kell`() {
        assertEquals(QuickAccess.LOCKED, quickAccess(LockState.Locked, true, withoutPin = null))
        assertEquals(QuickAccess.ASK_PIN, quickAccess(LockState.Unlocked, true, withoutPin = null))
    }

    @Test fun `feloldva és eldöntve már nem kérdez`() {
        listOf(true, false).forEach { assertEquals(QuickAccess.OPEN, quickAccess(LockState.Unlocked, true, it)) }
    }

    @Test fun `az adatot kiengedő ablak zárolva mindig PIN-t kér`() {
        assertEquals(QuickAccess.LOCKED, unlockedAccess(LockState.Locked))
        assertEquals(QuickAccess.LOADING, unlockedAccess(LockState.Checking))
        assertEquals(QuickAccess.OPEN, unlockedAccess(LockState.Unlocked))
    }
}

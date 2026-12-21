package io.github.omii623.garaslog.data.security

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Az [AppLockManager] hamis órával és kézzel léptetett életciklussal (TERV 5. szakasz). */
@OptIn(ExperimentalCoroutinesApi::class)
class AppLockManagerTest {
    private val enabled = MutableStateFlow(true)
    private val timeout = MutableStateFlow(AutoLockTimeout.ONE_MINUTE)
    private var now = 1_000_000L
    private var lockCallbacks = 0

    private fun TestScope.newManager(): AppLockManager = AppLockManager(
        lockEnabled = enabled,
        autoLockTimeout = timeout,
        scope = backgroundScope,
        onLock = { lockCallbacks++ },
        elapsedRealtime = { now },
    ).also { it.start() }

    /** Feloldott, előtérben lévő app. */
    private fun TestScope.unlockedManager(): AppLockManager = newManager().also { it.unlock() }

    /** Háttérbe kerül, eltelik [millis], majd visszatér. */
    private fun AppLockManager.awayFor(millis: Long) {
        onAppBackground()
        now += millis
        onAppForeground()
    }

    private fun runLockTest(block: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher(), testBody = block)

    @Test fun `hidegindítás bekapcsolt zárral zárolt, és az összegek elrejtése visszaáll`() = runLockTest {
        val manager = newManager()
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(1, lockCallbacks)
    }

    @Test fun `hidegindítás kikapcsolt zárral feloldott`() = runLockTest {
        enabled.value = false
        assertEquals(LockState.Unlocked, newManager().state.value)
        assertEquals(0, lockCallbacks)
    }

    @Test fun `az első érték előtt Checking`() = runLockTest {
        val manager = AppLockManager(enabled, timeout, backgroundScope, elapsedRealtime = { now })
        assertEquals(LockState.Checking, manager.state.value)
    }

    @Test fun `1 perc - rövid távollét nem zárol, hosszabb igen`() = runLockTest {
        val manager = unlockedManager()
        manager.awayFor(59_999)
        assertEquals(LockState.Unlocked, manager.state.value)
        manager.awayFor(60_000)
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(2, lockCallbacks) // hidegindítás + visszatérés
    }

    @Test fun `azonnal - minden visszatérés zárol`() = runLockTest {
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = unlockedManager()
        manager.awayFor(0)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `5 perc`() = runLockTest {
        timeout.value = AutoLockTimeout.FIVE_MINUTES
        val manager = unlockedManager()
        manager.awayFor(4 * 60_000L)
        assertEquals(LockState.Unlocked, manager.state.value)
        manager.awayFor(5 * 60_000L)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `forgatás (onStop nélküli előtérbe kerülés) nem zárol`() = runLockTest {
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = unlockedManager()
        now += 10 * 60_000L
        manager.onAppForeground()
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `rendszerablak kivétel - a visszatérés nem zárol, utána újra a szabály`() = runLockTest {
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = unlockedManager()
        manager.beginExternalActivity()
        manager.awayFor(30_000)
        assertEquals(LockState.Unlocked, manager.state.value)
        // A kivétel egyszeri.
        manager.awayFor(0)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `túl hosszú rendszerablak után zárol`() = runLockTest {
        val manager = unlockedManager()
        manager.beginExternalActivity()
        manager.awayFor(AppLockManager.MAX_EXTERNAL_ACTIVITY_MILLIS + 1)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `lezárt kivétel nem számít`() = runLockTest {
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = unlockedManager()
        manager.beginExternalActivity()
        manager.endExternalActivity()
        manager.awayFor(1_000)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `zárolva háttérbe kerülve zárolt marad, az összegek elrejtése nem fut újra`() = runLockTest {
        val manager = newManager()
        manager.awayFor(10 * 60_000L)
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(1, lockCallbacks)
    }

    @Test fun `zárolva háttérbe, a háttérben feloldva - az időkorlát után a visszatérés zárol`() = runLockTest {
        val manager = newManager()
        manager.onAppBackground()
        // A zárolóképernyőn indított PIN-ellenőrzés a háttérben fejeződik be.
        manager.unlock()
        now += 60_000
        manager.onAppForeground()
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(2, lockCallbacks)
    }

    @Test fun `zárolva háttérbe, a háttérben feloldva - rövid távollét után nyitva marad`() = runLockTest {
        val manager = newManager()
        manager.onAppBackground()
        manager.unlock()
        now += 59_999
        manager.onAppForeground()
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `a háttérben érkező rendszerablak-eredmény után is megmarad a kivétel a visszatérésig`() = runLockTest {
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = unlockedManager()
        manager.beginExternalActivity()
        manager.onAppBackground()
        now += 5_000
        manager.endExternalActivity() // az eredmény az onStart előtt érkezik
        manager.onAppForeground()
        assertEquals(LockState.Unlocked, manager.state.value)
        // A kivételt a visszatérés felhasználta.
        manager.awayFor(0)
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test fun `a folyamatazonosító példányonként más`() = runLockTest {
        assertNotEquals(newManager().processToken, newManager().processToken)
    }

    @Test fun `bekapcsoláskor a futó munkamenet nem zárol, kikapcsoláskor felold`() = runLockTest {
        enabled.value = false
        val manager = newManager()
        enabled.value = true
        assertEquals(LockState.Unlocked, manager.state.value)
        manager.lock()
        assertEquals(LockState.Locked, manager.state.value)
        enabled.value = false // pl. „Összes adat törlése” az elfelejtett PIN miatt
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `kikapcsolt zárnál nincs zárolás`() = runLockTest {
        enabled.value = false
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = newManager()
        manager.awayFor(60_000)
        manager.lock()
        assertEquals(LockState.Unlocked, manager.state.value)
    }

    @Test fun `életciklusra kötve - onStop és onStart`() = runLockTest {
        timeout.value = AutoLockTimeout.IMMEDIATE
        val manager = unlockedManager()
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this)
            override val lifecycle: Lifecycle get() = registry
        }
        manager.attach(owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.RESUMED
        assertEquals(LockState.Unlocked, manager.state.value)
        owner.registry.currentState = Lifecycle.State.CREATED // onStop
        owner.registry.currentState = Lifecycle.State.RESUMED // onStart
        assertEquals(LockState.Locked, manager.state.value)
    }
}

package io.github.omii623.garaslog.data.security

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import java.util.UUID

/** Az alkalmazászár állapota (TERV 2.5). */
sealed interface LockState {
    /** Hidegindítás: még nem olvastuk be, be van-e kapcsolva a zár. Ilyenkor semmi nem látszik. */
    data object Checking : LockState

    /** Az app használható (nincs zár, vagy feloldották). */
    data object Unlocked : LockState

    /**
     * Zárolva: a zárolóképernyő látszik, a mögötte lévő tartalom nem kompozícionálódik. A várakozást (túl sok hibás
     * próbálkozás) a zárolóképernyő a [SecurityRepository.currentLockout]-ból olvassa, mert az idővel változik.
     */
    data object Locked : LockState
}

/**
 * Alkalmazásszintű zárkezelő (TERV 2.5): eldönti, mikor kell a zárolóképernyő. Az `AppContainer` hozza létre, így a
 * folyamat haláláig él; egy új folyamat (hidegindítás, process death utáni visszatérés) mindig zárolva indul, ha a zár
 * be van kapcsolva.
 *
 * A háttérbe kerülés idejét a folyamat életciklusának `onStop`-ja jegyzi fel ([elapsedRealtime], nem a falióra), az
 * `onStart` pedig az [autoLockTimeout] szerint zárol. Forgatás és nyelvváltás csak az Activityt hozza újra létre, a
 * folyamat életciklusát nem, ezért nem zárol.
 *
 * @param lockEnabled be van-e kapcsolva a zár ([SecurityRepository.lockEnabled])
 * @param autoLockTimeout háttérből visszatéréskor mennyi idő után zároljon ([SecurityRepository.autoLockTimeout])
 * @param onLock minden zároláskor lefut (K4: az összegek elrejtése visszaáll az alapértékre)
 * @param elapsedRealtime a rendszerindítás óta eltelt idő (tesztben hamis óra)
 */
class AppLockManager(
    private val lockEnabled: Flow<Boolean>,
    private val autoLockTimeout: Flow<AutoLockTimeout>,
    private val scope: CoroutineScope,
    private val onLock: () -> Unit = {},
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) : ExternalActivityGuard {
    private val _state = MutableStateFlow<LockState>(LockState.Checking)
    val state: StateFlow<LockState> = _state.asStateFlow()

    private val _pinSetupRequests = MutableStateFlow(0)

    /**
     * Az elfelejtett PIN visszaállítása után (TERV 2.3) nő: a navigáció ilyenkor a PIN beállítására (create mód) ugrik.
     * A zárolóképernyő a navigáción kívül van, ezért jelzi ezen át.
     */
    val pinSetupRequests: StateFlow<Int> = _pinSetupRequests.asStateFlow()

    /**
     * Folyamatonként egyedi azonosító a [pinSetupRequests] mellé: a számláló minden folyamatban 0-ról indul, ezért a
     * navigáció mentett „már kezelt” értéke csak ugyanabban a folyamatban vethető össze vele (process death után nem).
     */
    val processToken: String = UUID.randomUUID().toString()

    @Volatile private var enabled = false

    @Volatile private var timeout = AutoLockTimeout.DEFAULT

    /**
     * Mikor került háttérbe az app (`elapsedRealtime`); null, ha előtérben van. Zárolt állapotban is feljegyezzük: a
     * zárolóképernyőn indult PIN-ellenőrzés a háttérben is feloldhat, és a visszatéréskor akkor is az időkorlát dönt.
     */
    private var backgroundedAt: Long? = null

    /** Mikor nyílt meg egy rendszerablak (fájlválasztó, biometrikus prompt), amely után nem kell zárolni. */
    private var externalActivitySince: Long? = null

    /** Az `onStart`/`onStop` a folyamat életciklusából (`ProcessLifecycleOwner`). */
    val lifecycleObserver: DefaultLifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) = onAppForeground()

        override fun onStop(owner: LifecycleOwner) = onAppBackground()
    }

    /**
     * A beállítások figyelésének indítása (az `AppContainer.start()` hívja). Az első [lockEnabled] érték dönt a
     * hidegindításról: bekapcsolt zárnál [LockState.Locked], különben [LockState.Unlocked].
     */
    fun start() {
        scope.launch { autoLockTimeout.collect { timeout = it } }
        scope.launch {
            lockEnabled.collect { isEnabled ->
                enabled = isEnabled
                val previous = _state.getAndUpdate { current ->
                    when {
                        // A zár kikapcsolt (pl. „Összes adat törlése” az elfelejtett PIN miatt) → nincs mit feloldani.
                        !isEnabled -> LockState.Unlocked
                        // Hidegindítás bekapcsolt zárral.
                        current == LockState.Checking -> LockState.Locked
                        // Most kapcsolták be (a Beállításokban): a futó munkamenet nem zárol azonnal.
                        else -> current
                    }
                }
                if (isEnabled && previous == LockState.Checking) onLock()
            }
        }
    }

    /** A folyamat életciklusára kötés (az `Application.onCreate` hívja a `ProcessLifecycleOwner`-rel). */
    fun attach(lifecycle: Lifecycle) {
        lifecycle.addObserver(lifecycleObserver)
    }

    /** Az app háttérbe került (`onStop`, a képernyő kikapcsolása is). */
    fun onAppBackground() {
        backgroundedAt = elapsedRealtime()
    }

    /** Az app előtérbe került (`onStart`): ha a beállított időnél tovább volt háttérben, zárol. */
    fun onAppForeground() {
        val since = backgroundedAt
        val external = externalActivitySince
        backgroundedAt = null
        externalActivitySince = null
        if (since == null || !enabled || _state.value != LockState.Unlocked) return
        val now = elapsedRealtime()
        val exempt = external != null && now - external <= MAX_EXTERNAL_ACTIVITY_MILLIS
        if (!exempt && now - since >= timeout.millis) lock()
    }

    /**
     * Rövid kivétel: egy rendszerablak (fájlválasztó, biometrikus prompt, engedélykérés) indul, amely miatt az app
     * háttérbe kerülhet; az utána következő visszatérés nem zárol (legfeljebb [MAX_EXTERNAL_ACTIVITY_MILLIS]-ig).
     * Az ablak eredményének megérkezésekor hívd az [endExternalActivity]-t.
     */
    override fun beginExternalActivity() {
        externalActivitySince = elapsedRealtime()
    }

    /**
     * A rendszerablak bezárult: a kivétel megszűnik (ha a visszatérés már megtörtént, ez nem csinál semmit). Ha az
     * eredmény még a háttérben (az `onStart` előtt) érkezik, a kivétel megmarad, amíg a visszatérés fel nem használja
     * (legfeljebb [MAX_EXTERNAL_ACTIVITY_MILLIS]-ig érvényes).
     */
    override fun endExternalActivity() {
        if (backgroundedAt == null) externalActivitySince = null
    }

    /** Zárolás most (bekapcsolt zárnál). */
    fun lock() {
        if (!enabled) return
        if (_state.getAndUpdate { LockState.Locked } != LockState.Locked) onLock()
    }

    /** Új PIN beállításának kérése a navigációtól (az elfelejtett PIN képernyőzáras visszaállítása után). */
    fun requestPinSetup() {
        _pinSetupRequests.value++
    }

    /** Sikeres feloldás után (a zárolóképernyő hívja). */
    fun unlock() {
        _state.value = LockState.Unlocked
    }

    companion object {
        /** Ennél hosszabb rendszerablak után a visszatérés már a szokásos szabály szerint zárol. */
        const val MAX_EXTERNAL_ACTIVITY_MILLIS = 10 * 60_000L
    }
}

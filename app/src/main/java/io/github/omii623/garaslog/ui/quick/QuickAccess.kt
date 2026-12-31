package io.github.omii623.garaslog.ui.quick

import io.github.omii623.garaslog.data.security.LockState

/** Mit mutathat most a gyors rögzítés ablaka. */
enum class QuickAccess { LOADING, LOCKED, ASK_PIN, OPEN }

/**
 * A zár és a „Rögzítés PIN nélkül” beállítás együtt dönt.
 *
 * A kérdés ([QuickAccess.ASK_PIN]) csak feloldott állapotban jelenhet meg: zárolva előbb a PIN kell, különben a
 * telefont kézben tartó idegen kapcsolhatná ki a PIN-kérést.
 *
 * @param withoutPin a felhasználó választása; `null`: még nem kérdeztük meg
 */
fun quickAccess(lock: LockState, lockEnabled: Boolean, withoutPin: Boolean?): QuickAccess = when (lock) {
    LockState.Checking -> QuickAccess.LOADING
    LockState.Locked -> if (withoutPin == true) QuickAccess.OPEN else QuickAccess.LOCKED
    LockState.Unlocked -> if (lockEnabled && withoutPin == null) QuickAccess.ASK_PIN else QuickAccess.OPEN
}

/** Csak feloldott appnál nyílik, a „Rögzítés PIN nélkül” beállítástól függetlenül: adatot mutat, vagy adat kitételét engedi. */
fun unlockedAccess(lock: LockState): QuickAccess = when (lock) {
    LockState.Checking -> QuickAccess.LOADING
    LockState.Locked -> QuickAccess.LOCKED
    LockState.Unlocked -> QuickAccess.OPEN
}

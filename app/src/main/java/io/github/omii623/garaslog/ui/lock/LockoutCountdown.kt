package io.github.omii623.garaslog.ui.lock

import io.github.omii623.garaslog.data.security.SecurityRepository
import kotlinx.coroutines.delay

private const val MILLIS_PER_SECOND = 1_000L

/**
 * A várakozás (túl sok hibás PIN) visszaszámlálása: másodpercenként jelenti a hátralévő időt az [onTick]-nek, a végén
 * (vagy ha nincs várakozás) `null`-t, és kilép. A zárolóképernyő és a PIN-beállítás közös számlálót használ (TERV 2.2).
 */
internal suspend fun SecurityRepository.countDownLockout(onTick: (remainingMillis: Long?) -> Unit) {
    while (true) {
        val lockout = currentLockout()
        onTick(lockout?.remainingMillis)
        if (lockout == null) break
        // A kijelzett érték felfelé kerekített másodperc: a következő váltásig várunk.
        delay((lockout.remainingMillis - 1) % MILLIS_PER_SECOND + 1)
    }
}

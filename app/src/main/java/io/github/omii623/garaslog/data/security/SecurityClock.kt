package io.github.omii623.garaslog.data.security

import android.content.ContentResolver
import android.os.SystemClock
import android.provider.Settings

/** Egy időpillanat három órával mérve: a zárolási várakozás ezekből számol (lásd [LockoutPolicy]). */
data class ClockReading(
    /** Falióra (`System.currentTimeMillis`): állítható, ezért csak kijelzésre és tájékoztatásra. */
    val wallMillis: Long,
    /** A rendszerindítás óta eltelt idő (`SystemClock.elapsedRealtime`): nem állítható, újraindításkor nullázódik. */
    val elapsedMillis: Long,
    /** A rendszerindítások száma (`Settings.Global.BOOT_COUNT`); null, ha a telefon nem adja meg. */
    val bootCount: Int?,
)

/** Az óra, amelyet a zárolás használ; tesztben hamis változat kerül a helyére. */
fun interface SecurityClock {
    fun now(): ClockReading
}

/** A valós óra: falióra + `elapsedRealtime` + rendszerindítás-számláló. */
class AndroidSecurityClock(private val contentResolver: ContentResolver) : SecurityClock {
    override fun now(): ClockReading = ClockReading(
        wallMillis = System.currentTimeMillis(),
        elapsedMillis = SystemClock.elapsedRealtime(),
        bootCount = runCatching { Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT) }.getOrNull(),
    )
}

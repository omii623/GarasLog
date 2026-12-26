package io.github.omii623.garaslog.data.security

/**
 * Egy folyamatban lévő várakozás (zárolás) tárolt adatai.
 *
 * A vége kétféleképpen van rögzítve (TERV 2.2): faliórában ([untilWallMillis], csak kijelzésre), és
 * `elapsedRealtime` + rendszerindítás-számláló párosként ([startElapsedMillis] + [durationMillis], [bootCount]).
 * Ugyanazon a rendszerindításon belül az utóbbi dönt, így az óra visszaállítása nem rövidíti a várakozást.
 */
data class LockoutRecord(
    val durationMillis: Long,
    val startElapsedMillis: Long,
    val bootCount: Int?,
    val untilWallMillis: Long,
)

/** Egy tárolt várakozás kiértékelése az adott pillanatban. */
sealed interface LockoutEvaluation {
    /** A várakozás lejárt (vagy nem is volt): lehet próbálkozni. */
    data object Expired : LockoutEvaluation

    /**
     * Még tart a várakozás.
     * @param remainingMillis hátralévő idő
     * @param untilWallMillis a vége faliórában (a visszaszámláláshoz)
     * @param rebased ha nem null, a várakozás újraindítás miatt elölről indult: ezt kell eltárolni a régi helyett
     */
    data class Active(val remainingMillis: Long, val untilWallMillis: Long, val rebased: LockoutRecord? = null) : LockoutEvaluation
}

/**
 * A hibás PIN-próbálkozások szabálya (TERV 2.2), tiszta Kotlin: az órát a hívó adja át.
 *
 * - [maxAttempts] (5) hibás próbálkozás után [firstLockoutMillis] (30 s) várakozás;
 * - minden további hiba duplázza a várakozást, legfeljebb [maxLockoutMillis] (15 perc);
 * - [warnAfterFailures] (3) hiba után a felület kiírja, hány próbálkozás van még.
 *
 * A számláló tárolása és nullázása a [SecurityRepository] dolga (az ellenőrzés előtt nő, siker után nullázódik).
 */
class LockoutPolicy(
    val maxAttempts: Int = MAX_ATTEMPTS,
    val firstLockoutMillis: Long = FIRST_LOCKOUT_MILLIS,
    val maxLockoutMillis: Long = MAX_LOCKOUT_MILLIS,
    val warnAfterFailures: Int = WARN_AFTER_FAILURES,
) {
    /** Ennyi hibás próbálkozás után mennyi a várakozás (0: nincs várakozás). */
    fun lockoutDurationFor(failedAttempts: Int): Long {
        if (failedAttempts < maxAttempts) return 0
        val doublings = (failedAttempts - maxAttempts).coerceAtMost(MAX_DOUBLINGS)
        return (firstLockoutMillis shl doublings).coerceAtMost(maxLockoutMillis)
    }

    /** Hány próbálkozás van még a következő várakozásig (a várakozások között: 0, mert minden hiba zárol). */
    fun remainingAttempts(failedAttempts: Int): Int = (maxAttempts - failedAttempts).coerceAtLeast(0)

    /** Ki kell-e írni a „Még N próbálkozás” szöveget. */
    fun shouldShowRemaining(failedAttempts: Int): Boolean = failedAttempts in warnAfterFailures until maxAttempts

    /** Új várakozás indul-e ennyi hiba után; ha igen, a tárolandó adatai. */
    fun startLockout(failedAttempts: Int, now: ClockReading): LockoutRecord? {
        val duration = lockoutDurationFor(failedAttempts)
        if (duration <= 0) return null
        return LockoutRecord(
            durationMillis = duration,
            startElapsedMillis = now.elapsedMillis,
            bootCount = now.bootCount,
            untilWallMillis = now.wallMillis + duration,
        )
    }

    /**
     * Tart-e még a várakozás.
     *
     * Ugyanazon a rendszerindításon belül az `elapsedRealtime` dönt (a falióra állítása nem számít). Újraindítás után az
     * `elapsedRealtime` nullázódik, ezért a várakozás teljes hosszában újraindul ([LockoutEvaluation.Active.rebased]).
     * Ha a telefon nem adja meg a rendszerindítás-számlálót, az újraindítást az jelzi, hogy az `elapsedRealtime`
     * kisebb a várakozás kezdeténél.
     */
    fun evaluate(record: LockoutRecord, now: ClockReading): LockoutEvaluation {
        val sameBoot = if (record.bootCount != null && now.bootCount != null) {
            record.bootCount == now.bootCount
        } else {
            now.elapsedMillis >= record.startElapsedMillis
        }
        if (!sameBoot) {
            val rebased = LockoutRecord(
                durationMillis = record.durationMillis,
                startElapsedMillis = now.elapsedMillis,
                bootCount = now.bootCount,
                untilWallMillis = now.wallMillis + record.durationMillis,
            )
            return LockoutEvaluation.Active(record.durationMillis, rebased.untilWallMillis, rebased)
        }
        val remaining = record.startElapsedMillis + record.durationMillis - now.elapsedMillis
        return if (remaining > 0) LockoutEvaluation.Active(remaining, now.wallMillis + remaining) else LockoutEvaluation.Expired
    }

    companion object {
        const val MAX_ATTEMPTS = 5
        const val WARN_AFTER_FAILURES = 3
        const val FIRST_LOCKOUT_MILLIS = 30_000L
        const val MAX_LOCKOUT_MILLIS = 15 * 60_000L

        /** A duplázások felső korlátja a túlcsordulás ellen (a plafon ennél jóval hamarabb elér). */
        private const val MAX_DOUBLINGS = 20
    }
}

package io.github.omii623.garaslog.data.security

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Hamis pepper a JVM-tesztekhez (a Keystore ott nem fut): HmacSHA256 egy memóriában tartott tesztkulccsal.
 * Minden [createKey] új kulcsot ad (mint a valódi; a [generation] számolja), a [failNextMac] pedig a következő
 * [mac]-et hibára futtatja.
 */
class FakePepperProvider : PepperProvider {
    private var key: ByteArray? = null

    /** Eddig hány kulcs készült. */
    var generation = 0
        private set
    var failNextMac = false

    override fun hasKey(): Boolean = key != null

    override fun createKey() {
        generation++
        key = ByteArray(32) { (it + generation).toByte() }
    }

    override fun mac(data: ByteArray): ByteArray {
        if (failNextMac) {
            failNextMac = false
            error("szimulált leállás az ellenőrzés közben")
        }
        val k = key ?: throw PepperUnavailableException("nincs kulcs")
        return Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(k, "HmacSHA256"))
            doFinal(data)
        }
    }

    override fun deleteKey() {
        key = null
    }
}

/** Kézzel léptethető óra a zárolási tesztekhez. */
class FakeClock(var wall: Long = 1_800_000_000_000, var elapsed: Long = 10_000, var boot: Int? = 7) : SecurityClock {
    override fun now() = ClockReading(wall, elapsed, boot)

    /** Telik az idő: a falióra és az elapsedRealtime is. */
    fun advance(millis: Long) {
        wall += millis
        elapsed += millis
    }

    /** Újraindítás: az elapsedRealtime nulláról indul, a számláló nő. */
    fun reboot(afterMillis: Long = 1_000) {
        wall += afterMillis
        elapsed = afterMillis
        boot = boot?.plus(1)
    }
}

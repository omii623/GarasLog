package io.github.omii623.garaslog.data.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG

/** Használható-e a biometrikus feloldás a telefonon (TERV 2.4: `BiometricManager.canAuthenticate(BIOMETRIC_STRONG)`). */
enum class BiometricStatus {
    /** Van erős biometria, és fel is van véve (ujjlenyomat vagy arc). */
    AVAILABLE,

    /** A telefonon nincs (erős) biometrikus érzékelő. */
    NO_HARDWARE,

    /** Van érzékelő, de nincs felvett ujjlenyomat vagy arc (a rendszer beállításaiban pótolható). */
    NONE_ENROLLED,

    /** Átmenetileg nem használható (pl. hardverhiba, biztonsági frissítés szükséges). */
    UNAVAILABLE,
}

/**
 * A biometria elérhetőségének lekérdezése (a Beállítások kapcsolójához és a zárolóképernyő gombjához). Interfész, hogy a
 * tesztek és a képernyőképek tetszőleges állapotot adhassanak; a valós megvalósítás az [AndroidBiometricAvailability].
 */
fun interface BiometricAvailability {
    /** A pillanatnyi állapot; a Beállítások minden visszatéréskor újra lekérdezi (a felhasználó közben felvehetett ujjlenyomatot). */
    fun status(): BiometricStatus

    companion object {
        /** Biometria nélküli változat (tesztek): a kapcsoló letiltva látszik. */
        val NotConnected = BiometricAvailability { BiometricStatus.UNAVAILABLE }
    }
}

/** A valós állapot a `BiometricManager`-ből, csak erős (Class 3) biometriát fogadunk el (K2). */
class AndroidBiometricAvailability(context: Context) : BiometricAvailability {
    private val manager by lazy { BiometricManager.from(context.applicationContext) }

    override fun status(): BiometricStatus = when (manager.canAuthenticate(BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
        BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED,
        -> BiometricStatus.NO_HARDWARE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
        else -> BiometricStatus.UNAVAILABLE
    }
}

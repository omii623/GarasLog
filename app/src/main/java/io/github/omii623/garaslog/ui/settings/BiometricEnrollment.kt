package io.github.omii623.garaslog.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import io.github.omii623.garaslog.CashApplication

/**
 * A rendszer beállításai ujjlenyomat vagy arc felvételéhez (TERV 2.4, 2.9): API 30+ `ACTION_BIOMETRIC_ENROLL` (erős
 * biometriára), régebben a biztonsági beállítások. A visszatérés ne zároljon vissza: az alkalmazászár rövid kivételt kap.
 */
internal fun openBiometricEnrollment(context: Context) {
    (context.applicationContext as? CashApplication)?.container?.appLockManager?.beginExternalActivity()
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BIOMETRIC_STRONG)
    } else {
        Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Egyes gyártói rendszereken nincs ilyen képernyő: a beállítások főoldala.
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
}

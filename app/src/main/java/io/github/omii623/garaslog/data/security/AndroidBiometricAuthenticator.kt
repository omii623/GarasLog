package io.github.omii623.garaslog.data.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import io.github.omii623.garaslog.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import javax.crypto.Cipher
import kotlin.coroutines.resume

/**
 * A valós biometrikus és képernyőzáras megerősítés (TERV 2.3, 2.4).
 *
 * - Biometria: `BiometricPrompt` `BIOMETRIC_STRONG`-gal és a [KeystoreBiometricKey] kulcsával inicializált
 *   `CryptoObject`-tel; a siker után a kulcsot használja is (egy próba-titkosítás), így a hitelesítés a Keystore-hoz kötött.
 * - Képernyőzár (elfelejtett PIN): API 30+ `BiometricPrompt` `DEVICE_CREDENTIAL`-lal, API 26–29 a `KeyguardManager`
 *   intentje az Activity `ActivityResultRegistry`-jén át (forgatás után az új Activityn is megérkezik az eredmény).
 *
 * A prompthoz Activity kell: a `MainActivity` az [attach]/[detach] párral adja meg (gyenge referencia). A rendszerablak
 * idejére az [AppLockManager] rövid kivételt kap, hogy a visszatérés ne zároljon vissza.
 * A valós prompt és a Keystore JVM-en nem fut: ezt kézi/műszeres teszt fedi le, a ViewModelek hamis megvalósítást kapnak.
 */
class AndroidBiometricAuthenticator(
    context: Context,
    private val key: KeystoreBiometricKey,
    private val lockManager: AppLockManager,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : BiometricAuthenticator, DeviceCredentialAuthenticator {
    private val appContext = context.applicationContext
    private var activityRef: WeakReference<FragmentActivity>? = null

    /** Amelyik Activityn a prompt megjelenne. */
    internal val host: FragmentActivity? get() = activityRef?.get()

    /** A régi (API 26–29) képernyőzár-ablak eredményére váró hívás. */
    private var pendingCredential: ((Boolean) -> Unit)? = null
    private var credentialLauncher: ActivityResultLauncher<Intent>? = null

    /** Az előtérben lévő Activity (`onCreate` és `onResume`): ezen jelenik meg a prompt. Ismételten is hívható. */
    fun attach(activity: FragmentActivity) {
        if (host === activity) return
        activityRef = WeakReference(activity)
        // Forgatás a képernyőzár-ablak alatt: az eredmény az új Activity registryjébe érkezik.
        if (pendingCredential != null) registerCredentialResult(activity)
    }

    /** Az Activity megszűnik (`onDestroy`). */
    fun detach(activity: FragmentActivity) {
        if (host === activity) {
            activityRef = null
            credentialLauncher = null
        }
    }

    override suspend fun authenticate(): BiometricResult {
        val cipher = withContext(cryptoDispatcher) { runCatching { key.encryptCipher() } }
        return cipher.fold(
            onSuccess = { initialized ->
                if (initialized == null) BiometricResult.KeyInvalidated else showPrompt(PromptKind.UNLOCK, initialized)
            },
            onFailure = { BiometricResult.Failed(it.message) },
        )
    }

    override suspend fun enroll(): BiometricResult {
        val cipher = withContext(cryptoDispatcher) {
            runCatching {
                key.createKey()
                key.encryptCipher()
            }.getOrNull()
        }
        val result = if (cipher == null) BiometricResult.Failed(null) else showPrompt(PromptKind.ENROLL, cipher)
        if (result != BiometricResult.Success) withContext(cryptoDispatcher) { key.deleteKey() }
        return result
    }

    override fun isDeviceSecure(): Boolean =
        appContext.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    override suspend fun confirmDeviceCredential(): Boolean = when {
        !isDeviceSecure() -> false
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> showPrompt(PromptKind.DEVICE_CREDENTIAL, cipher = null) == BiometricResult.Success
        else -> confirmWithKeyguardIntent()
    }

    private enum class PromptKind { UNLOCK, ENROLL, DEVICE_CREDENTIAL }

    private fun promptInfo(activity: FragmentActivity, kind: PromptKind): BiometricPrompt.PromptInfo {
        val builder = BiometricPrompt.PromptInfo.Builder()
        when (kind) {
            PromptKind.UNLOCK -> builder
                .setTitle(activity.getString(R.string.biometric_prompt_title))
                .setSubtitle(activity.getString(R.string.biometric_prompt_subtitle))
                .setNegativeButtonText(activity.getString(R.string.biometric_prompt_use_pin))
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
            PromptKind.ENROLL -> builder
                .setTitle(activity.getString(R.string.set_biometric))
                .setSubtitle(activity.getString(R.string.biometric_enable_subtitle))
                .setNegativeButtonText(activity.getString(R.string.cancel))
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
            PromptKind.DEVICE_CREDENTIAL -> builder
                .setTitle(activity.getString(R.string.device_credential_title))
                .setSubtitle(activity.getString(R.string.device_credential_subtitle))
                .setAllowedAuthenticators(DEVICE_CREDENTIAL)
        }
        return builder.build()
    }

    /** A rendszer ablaka; [cipher] esetén `CryptoObject`-tel, és a siker csak akkor siker, ha a kulcs használható volt. */
    private suspend fun showPrompt(kind: PromptKind, cipher: Cipher?): BiometricResult = withContext(Dispatchers.Main) {
        val activity = host
        if (activity == null || activity.isFinishing) {
            BiometricResult.Failed(null)
        } else {
            lockManager.beginExternalActivity()
            try {
                suspendCancellableCoroutine<BiometricResult> { cont ->
                    val prompt = BiometricPrompt(
                        activity,
                        ContextCompat.getMainExecutor(activity),
                        PromptCallback(expectsCrypto = cipher != null) { if (cont.isActive) cont.resume(it) },
                    )
                    cont.invokeOnCancellation { ContextCompat.getMainExecutor(activity).execute { prompt.cancelAuthentication() } }
                    val info = promptInfo(activity, kind)
                    if (cipher != null) prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher)) else prompt.authenticate(info)
                }
            } finally {
                lockManager.endExternalActivity()
            }
        }
    }

    private class PromptCallback(
        private val expectsCrypto: Boolean,
        private val onResult: (BiometricResult) -> Unit,
    ) : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            // A kulcs csak hitelesítés után használható: a próba-titkosítás bizonyítja, hogy a siker a Keystore-hoz kötött.
            val cryptoOk = !expectsCrypto || runCatching { result.cryptoObject?.cipher?.doFinal(PROBE) != null }.getOrDefault(false)
            onResult(if (cryptoOk) BiometricResult.Success else BiometricResult.Failed(null))
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            onResult(
                when (errorCode) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED,
                    -> BiometricResult.Canceled
                    else -> BiometricResult.Failed(errString.toString())
                },
            )
        }
    }

    /** API 26–29: a `KeyguardManager` képernyőzár-ablaka. */
    private suspend fun confirmWithKeyguardIntent(): Boolean = withContext(Dispatchers.Main) {
        val activity = host ?: return@withContext false

        @Suppress("DEPRECATION") // API 29-től a BiometricPrompt DEVICE_CREDENTIAL-ja váltja; 30 alatt ez kell.
        val intent = activity.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(
            activity.getString(R.string.device_credential_title),
            activity.getString(R.string.device_credential_subtitle),
        )
        if (intent == null) {
            false
        } else {
            lockManager.beginExternalActivity()
            try {
                suspendCancellableCoroutine { cont ->
                    pendingCredential = { ok -> if (cont.isActive) cont.resume(ok) }
                    cont.invokeOnCancellation { pendingCredential = null }
                    registerCredentialResult(activity)
                    credentialLauncher?.launch(intent)
                }
            } finally {
                lockManager.endExternalActivity()
            }
        }
    }

    private fun registerCredentialResult(activity: FragmentActivity) {
        val launcher = activity.activityResultRegistry.register(CREDENTIAL_RESULT_KEY, ActivityResultContracts.StartActivityForResult()) {
            deliverCredential(it.resultCode == Activity.RESULT_OK)
        }
        // Ha az eredmény már megvolt (forgatás után), a register azonnal kézbesítette.
        if (pendingCredential == null) launcher.unregister() else credentialLauncher = launcher
    }

    private fun deliverCredential(ok: Boolean) {
        credentialLauncher?.unregister()
        credentialLauncher = null
        val callback = pendingCredential
        pendingCredential = null
        callback?.invoke(ok)
    }

    private companion object {
        const val CREDENTIAL_RESULT_KEY = "garaslog_device_credential"
        val PROBE = byteArrayOf(1, 2, 3, 4)
    }
}

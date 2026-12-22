package io.github.omii623.garaslog.data.security

/**
 * Hamis biometria és képernyőzár a JVM-tesztekhez (a valós `BiometricPrompt` és a Keystore ott nem fut). A válaszok
 * előre beállíthatók, a hívások száma ellenőrizhető.
 */
class FakeBiometricAuthenticator(
    var authenticateResult: BiometricResult = BiometricResult.Success,
    var enrollResult: BiometricResult = BiometricResult.Success,
    /** Ha nem null, az [enroll] ezt dobja (pl. Keystore-hiba). */
    var enrollError: Exception? = null,
    var deviceSecure: Boolean = true,
    var deviceCredentialResult: Boolean = true,
) : BiometricAuthenticator, DeviceCredentialAuthenticator {
    var authenticateCalls = 0
        private set
    var enrollCalls = 0
        private set
    var deviceCredentialCalls = 0
        private set

    override suspend fun authenticate(): BiometricResult {
        authenticateCalls++
        return authenticateResult
    }

    override suspend fun enroll(): BiometricResult {
        enrollCalls++
        enrollError?.let { throw it }
        return enrollResult
    }

    override fun isDeviceSecure(): Boolean = deviceSecure

    override suspend fun confirmDeviceCredential(): Boolean {
        deviceCredentialCalls++
        return deviceCredentialResult
    }
}

/** Számolja a biometrikus kulcs törléseit. */
class FakeBiometricKeyStore : BiometricKeyStore {
    var deletions = 0
        private set

    override fun deleteKey() {
        deletions++
    }
}

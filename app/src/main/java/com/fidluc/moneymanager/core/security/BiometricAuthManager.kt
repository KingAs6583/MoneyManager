package com.fidluc.moneymanager.core.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Biometric authentication status classification.
 */
enum class BiometricStatus {
    AVAILABLE,
    NONE_ENROLLED,
    NO_HARDWARE,
    UNSUPPORTED
}

/**
 * Manager wrapping AndroidX BiometricPrompt with strong biometrics and device credential fallback.
 * Strictly offline with zero external network or telemetry dependencies.
 */
class BiometricAuthManager(private val context: Context) {

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "money_manager_biometric_auth_key"
        const val LEGACY_CREDENTIAL_FRAGMENT_TAG = "mm_legacy_device_credential_frag"
        const val TRANSFORMATION =
            "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_GCM}/${KeyProperties.ENCRYPTION_PADDING_NONE}"
        val VERIFICATION_PAYLOAD = "money_manager_unlock_check".toByteArray(StandardCharsets.UTF_8)
    }

    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

    private fun isLegacyDeviceSecure(): Boolean {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguardManager?.isDeviceSecure == true
    }

    /**
     * Returns true on API 24-29 when a device PIN/pattern/password can be used to recover from
     * strong-biometric lockout (where [BiometricPrompt] forbids combining `CryptoObject` with
     * `setDeviceCredentialAllowed(true)`).
     */
    fun canFallbackToLegacyDeviceCredential(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R && isLegacyDeviceSecure()

    fun authenticateWithLegacyDeviceCredential(
        activity: FragmentActivity,
        title: String = "Unlock Money Manager",
        subtitle: String = "Enter your device PIN, pattern, or password",
        onSuccess: () -> Unit,
        onError: (errorCode: Int, errString: CharSequence) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        if (!canFallbackToLegacyDeviceCredential()) {
            onError(
                BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                "Device credential confirmation is unavailable"
            )
            return
        }
        launchLegacyDeviceCredentialConfirm(
            activity = activity,
            title = title,
            subtitle = subtitle,
            onSuccess = onSuccess,
            onError = onError,
            onCancel = onCancel
        )
    }

    /**
     * Determine whether the device possesses biometric sensors or device lock credentials.
     */
    fun checkBiometricAvailability(): BiometricStatus {
        val biometricManager = BiometricManager.from(context)
        val status = when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
            else -> BiometricStatus.UNSUPPORTED
        }
        if (status != BiometricStatus.AVAILABLE &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            isLegacyDeviceSecure()
        ) {
            return BiometricStatus.AVAILABLE
        }
        return status
    }

    /**
     * Show system BiometricPrompt dialog bound to an Android Keystore CryptoObject so
     * authentication is cryptographically verified rather than relying on a UI-only callback.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock Money Manager",
        subtitle: String = "Verify your identity to view your finances",
        onSuccess: () -> Unit,
        onError: (errorCode: Int, errString: CharSequence) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        val executor = ContextCompat.getMainExecutor(activity)

        // Legacy API 24-29 fallback: dedicated KeyguardManager device-credential confirmation
        // (PIN/pattern/password only) so Class 2 biometrics cannot unlock the app.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            BiometricManager.from(context)
                .canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS &&
            isLegacyDeviceSecure()
        ) {
            launchLegacyDeviceCredentialConfirm(
                activity = activity,
                title = title,
                subtitle = subtitle,
                onSuccess = onSuccess,
                onError = onError,
                onCancel = onCancel
            )
            return
        }

        val cryptoObject = try {
            BiometricPrompt.CryptoObject(createInitializedCipher())
        } catch (e: Exception) {
            if (e !is GeneralSecurityException &&
                e !is java.security.ProviderException &&
                e !is IllegalStateException
            ) {
                throw e
            }
            onError(
                BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                e.localizedMessage ?: "Unable to initialize biometric keystore cipher"
            )
            return
        }

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                val authenticatedCipher = result.cryptoObject?.cipher
                if (authenticatedCipher == null) {
                    onError(
                        BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                        "Missing cryptographic proof of authentication"
                    )
                    return
                }
                try {
                    authenticatedCipher.doFinal(VERIFICATION_PAYLOAD)
                    onSuccess()
                } catch (e: GeneralSecurityException) {
                    onError(
                        BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                        e.localizedMessage ?: "Biometric cryptographic verification failed"
                    )
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                ) {
                    onCancel()
                } else {
                    onError(errorCode, errString)
                }
            }
        }

        val promptBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            promptBuilder.setNegativeButtonText("Cancel")
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        prompt.authenticate(promptBuilder.build(), cryptoObject)
    }

    fun reattachPendingLegacyCredential(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onCancel: () -> Unit = {}
    ): Boolean {
        val existing = activity.supportFragmentManager
            .findFragmentByTag(LEGACY_CREDENTIAL_FRAGMENT_TAG) as? LegacyCredentialFragment
            ?: return false
        existing.onAuthenticated = onSuccess
        existing.onCanceled = onCancel
        return true
    }

    private fun launchLegacyDeviceCredentialConfirm(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, errString: CharSequence) -> Unit,
        onCancel: () -> Unit
    ) {
        val fm = activity.supportFragmentManager
        val existing =
            fm.findFragmentByTag(LEGACY_CREDENTIAL_FRAGMENT_TAG) as? LegacyCredentialFragment
        if (existing != null) {
            existing.onAuthenticated = onSuccess
            existing.onCanceled = onCancel
            existing.onError = onError
            return
        }

        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

        @Suppress("DEPRECATION")
        val credentialIntent: Intent? =
            keyguardManager?.createConfirmDeviceCredentialIntent(title, subtitle)
        if (credentialIntent == null) {
            onError(
                BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                "Device credential confirmation is unavailable"
            )
            return
        }

        val fragment = LegacyCredentialFragment().apply {
            pendingIntent = credentialIntent
            onAuthenticated = onSuccess
            onCanceled = onCancel
            this.onError = onError
        }
        fm.beginTransaction()
            .add(fragment, LEGACY_CREDENTIAL_FRAGMENT_TAG)
            .commitNowAllowingStateLoss()
    }

    internal class LegacyCredentialFragment : Fragment() {
        var pendingIntent: Intent? = null
        var onAuthenticated: (() -> Unit)? = null
        var onCanceled: (() -> Unit)? = null
        var onError: ((errorCode: Int, errString: CharSequence) -> Unit)? = null
        private var launched = false

        private val launcher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                val successCb = onAuthenticated
                val cancelCb = onCanceled
                clearCallbacks()
                removeFragmentSafely()
                if (result.resultCode == Activity.RESULT_OK) {
                    successCb?.invoke()
                } else {
                    cancelCb?.invoke()
                }
            }

        private fun clearCallbacks() {
            onAuthenticated = null
            onCanceled = null
            onError = null
            pendingIntent = null
        }

        private fun removeFragmentSafely() {
            if (isAdded) {
                parentFragmentManager.beginTransaction()
                    .remove(this)
                    .commitAllowingStateLoss()
            }
        }

        override fun onSaveInstanceState(outState: Bundle) {
            super.onSaveInstanceState(outState)
            outState.putBoolean(KEY_LAUNCHED, launched)
        }

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            if (savedInstanceState != null) {
                launched = savedInstanceState.getBoolean(KEY_LAUNCHED, false)
            }
            val intent = pendingIntent
            if (!launched && intent != null) {
                launched = true
                try {
                    launcher.launch(intent)
                } catch (_: ActivityNotFoundException) {
                    val errorCb = onError
                    clearCallbacks()
                    removeFragmentSafely()
                    errorCb?.invoke(
                        BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                        "Device credential prompt is unavailable. Open device Security Settings to check your screen lock or re-enroll biometrics."
                    )
                } catch (_: SecurityException) {
                    val errorCb = onError
                    clearCallbacks()
                    removeFragmentSafely()
                    errorCb?.invoke(
                        BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                        "Device credential prompt was denied by the system. Open device Security Settings to check your screen lock or re-enroll biometrics."
                    )
                }
            } else if (!launched && savedInstanceState != null && isAdded) {
                // Only clean up if the credential prompt was never launched before recreation.
                removeFragmentSafely()
            }
        }

        private companion object {
            const val KEY_LAUNCHED = "mm_legacy_credential_launched"
        }
    }

    private fun createInitializedCipher(): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        return try {
            val secretKey = getOrCreateBiometricKey()
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            cipher
        } catch (_: KeyPermanentlyInvalidatedException) {
            deleteBiometricKey()
            cipher.init(Cipher.ENCRYPT_MODE, generateBiometricKey())
            cipher
        } catch (_: java.security.UnrecoverableKeyException) {
            deleteBiometricKey()
            cipher.init(Cipher.ENCRYPT_MODE, generateBiometricKey())
            cipher
        } catch (_: java.security.InvalidKeyException) {
            deleteBiometricKey()
            cipher.init(Cipher.ENCRYPT_MODE, generateBiometricKey())
            cipher
        }
    }

    private fun getOrCreateBiometricKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        return existingKey ?: generateBiometricKey()
    }

    private fun deleteBiometricKey() {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun generateBiometricKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val specBuilder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            specBuilder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
            )
        } else {
            // Required for API 24-29 (Android 7-10)
            @Suppress("DEPRECATION")
            specBuilder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGenerator.init(specBuilder.build())
        return keyGenerator.generateKey()
    }
}

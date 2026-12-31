package com.chandyou.downloadman.core.security

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Framework BiometricPrompt helper (minSdk 33) separating fingerprint-first and device credential prompts.
 */
object BiometricLockHelper {
    private const val BIOMETRIC_ONLY_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG

    private const val DEVICE_CREDENTIAL_AUTHENTICATORS =
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private const val COMBINED_AUTHENTICATORS =
        BIOMETRIC_ONLY_AUTHENTICATORS or DEVICE_CREDENTIAL_AUTHENTICATORS

    fun canAuthenticateBiometric(context: Context): Boolean {
        val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
        return mgr.canAuthenticate(BIOMETRIC_ONLY_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun canAuthenticateDeviceCredential(context: Context): Boolean {
        val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
        return mgr.canAuthenticate(DEVICE_CREDENTIAL_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun canAuthenticate(context: Context): Boolean {
        val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
        return mgr.canAuthenticate(COMBINED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticateBiometricFirst(
        context: Context,
        title: String,
        subtitle: String = "",
        usePinLabel: String,
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit
    ) {
        if (!canAuthenticateBiometric(context)) {
            onFallbackToPin()
            return
        }
        val executor = ContextCompat.getMainExecutor(context)
        val builder = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_ONLY_AUTHENTICATORS)
            .setNegativeButton(usePinLabel, executor) { _, _ ->
                onFallbackToPin()
            }
        if (subtitle.isNotBlank()) {
            builder.setSubtitle(subtitle)
        }
        val prompt = builder.build()
        val signal = CancellationSignal()
        prompt.authenticate(
            signal,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onFallbackToPin()
                }
            }
        )
    }

    fun authenticateDevicePin(
        context: Context,
        title: String,
        subtitle: String = "",
        onSuccess: () -> Unit,
        onError: (String?) -> Unit = {}
    ) {
        if (!canAuthenticateDeviceCredential(context)) {
            onError(null)
            return
        }
        val executor = ContextCompat.getMainExecutor(context)
        val builder = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(DEVICE_CREDENTIAL_AUTHENTICATORS)
        if (subtitle.isNotBlank()) {
            builder.setSubtitle(subtitle)
        }
        val prompt = builder.build()
        val signal = CancellationSignal()
        prompt.authenticate(
            signal,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onError(errString?.toString())
                }
            }
        )
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String = "",
        onSuccess: () -> Unit,
        onError: (String?) -> Unit = {}
    ) {
        if (!canAuthenticate(context)) {
            onError(null)
            return
        }
        val builder = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(COMBINED_AUTHENTICATORS)
        if (subtitle.isNotBlank()) {
            builder.setSubtitle(subtitle)
        }
        val prompt = builder.build()
        val signal = CancellationSignal()
        prompt.authenticate(
            signal,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onError(errString?.toString())
                }
            }
        )
    }
}

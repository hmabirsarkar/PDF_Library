package com.example.presentation.security

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricAvailability {
    BIOMETRIC_STRONG,
    DEVICE_CREDENTIAL,
    UNAVAILABLE
}

/**
 * Triggers Android BiometricPrompt authentication on a [FragmentActivity]
 * using BIOMETRIC_STRONG when enrolled, falling back to BIOMETRIC_STRONG or DEVICE_CREDENTIAL.
 */
object BiometricHelper {

    fun getAvailability(context: Context): BiometricAvailability {
        val manager = BiometricManager.from(context)
        if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
        ) {
            return BiometricAvailability.BIOMETRIC_STRONG
        }
        if (manager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            ) == BiometricManager.BIOMETRIC_SUCCESS
        ) {
            return BiometricAvailability.DEVICE_CREDENTIAL
        }
        return BiometricAvailability.UNAVAILABLE
    }

    fun canAuthenticate(context: Context): Boolean {
        return getAvailability(context) != BiometricAvailability.UNAVAILABLE
    }

    fun promptUnlock(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onErrorOrCancelled: () -> Unit = {}
    ) {
        val availability = getAvailability(activity)
        if (availability == BiometricAvailability.UNAVAILABLE) {
            onErrorOrCancelled()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onErrorOrCancelled()
                }
            }
        )

        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (availability == BiometricAvailability.BIOMETRIC_STRONG) {
            builder
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .setNegativeButtonText(negativeButtonText)
        } else {
            // Android forbids negativeButtonText when DEVICE_CREDENTIAL is included
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        }

        prompt.authenticate(builder.build())
    }
}

/**
 * Applies FLAG_SECURE while the host Composable is active, blocking screenshots and screen recording
 * on sensitive screens (Reader, Secure Folder, and App Lock).
 */
@Composable
fun SecureScreenEffect(enabled: Boolean = true) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val window = (view.context as? Activity)?.window
        if (enabled && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (enabled && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

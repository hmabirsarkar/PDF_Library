package com.example.domain.usecase

import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AutoLockTimeout
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Pure domain use case managing PIN validation, 5-attempt lockout rules,
 * independent biometric/PIN switches, auto-lock timing, and Secure Folder vault reset.
 */
class ManageLockUseCase @Inject constructor(
    private val securityRepository: SecurityRepository,
    private val settingsRepository: SettingsRepository,
    private val pdfRepository: PdfRepository
) {

    sealed interface PinValidation {
        data object Valid : PinValidation
        data object InvalidLength : PinValidation
        data object Mismatch : PinValidation
    }

    sealed interface PinVerifyOutcome {
        data object Success : PinVerifyOutcome
        data class WrongAttempt(val lockoutUntilMillis: Long) : PinVerifyOutcome
        data class LockedOut(val remainingSeconds: Int, val lockoutUntilMillis: Long) : PinVerifyOutcome
        data class Error(val message: String) : PinVerifyOutcome
    }

    fun validateNewPin(pin: String, confirmPin: String): PinValidation {
        if (pin.length !in 4..6 || !pin.all(Char::isDigit)) {
            return PinValidation.InvalidLength
        }
        if (pin != confirmPin) {
            return PinValidation.Mismatch
        }
        return PinValidation.Valid
    }

    fun isDisablingLastUnlockMethod(
        settings: AppSettings,
        turningOffBiometric: Boolean = false,
        turningOffPin: Boolean = false
    ): Boolean {
        val biometricAfter = if (turningOffBiometric) false else settings.biometricEnabled
        val pinAfter = if (turningOffPin) false else settings.pinEnabled
        return !biometricAfter && !pinAfter && (settings.biometricEnabled || settings.pinEnabled)
    }

    fun shouldLockAfterBackground(
        settings: AppSettings,
        backgroundedAtMillis: Long?,
        resumedAtMillis: Long
    ): Boolean {
        if (!settings.appLockEnabled) return false
        if (!settings.biometricEnabled && !settings.pinEnabled) return false
        if (backgroundedAtMillis == null) return false
        val elapsed = (resumedAtMillis - backgroundedAtMillis).coerceAtLeast(0L)
        return elapsed >= settings.autoLockTimeout.millis
    }

    suspend fun enablePin(pin: String, confirmPin: String): AppResult<Unit> {
        return when (validateNewPin(pin, confirmPin)) {
            PinValidation.InvalidLength ->
                AppResult.Error(AppFailure.Encryption("PIN must be 4 to 6 digits"))
            PinValidation.Mismatch ->
                AppResult.Error(AppFailure.Encryption("PINs do not match"))
            PinValidation.Valid -> {
                val saveRes = securityRepository.savePin(pin)
                if (saveRes is AppResult.Success) {
                    settingsRepository.setPinEnabled(true)
                }
                saveRes
            }
        }
    }

    suspend fun disablePinWithVerification(currentPin: String): AppResult<Boolean> {
        val verifyRes = securityRepository.verifyPin(currentPin)
        return when (verifyRes) {
            is AppResult.Error -> verifyRes
            is AppResult.Success -> {
                if (!verifyRes.data) {
                    AppResult.Success(false)
                } else {
                    securityRepository.clearPin()
                    settingsRepository.setPinEnabled(false)
                    val settings = settingsRepository.observeSettings().first()
                    if (!settings.biometricEnabled) {
                        settingsRepository.setAppLockEnabled(false)
                    }
                    AppResult.Success(true)
                }
            }
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean): AppResult<Unit> {
        settingsRepository.setBiometricEnabled(enabled)
        if (!enabled) {
            val settings = settingsRepository.observeSettings().first()
            if (!settings.pinEnabled) {
                settingsRepository.setAppLockEnabled(false)
            }
        }
        return AppResult.Success(Unit)
    }

    suspend fun setAppLockEnabled(enabled: Boolean): AppResult<Unit> {
        settingsRepository.setAppLockEnabled(enabled)
        return AppResult.Success(Unit)
    }

    suspend fun setAutoLockTimeout(timeout: AutoLockTimeout): AppResult<Unit> {
        settingsRepository.setAutoLockTimeout(timeout)
        return AppResult.Success(Unit)
    }

    suspend fun verifyPinAttempt(pin: String, nowMillis: Long = System.currentTimeMillis()): PinVerifyOutcome {
        val lockoutUntil = securityRepository.observeLockoutUntilMillis().first()
        if (lockoutUntil > nowMillis) {
            val remaining = (((lockoutUntil - nowMillis) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return PinVerifyOutcome.LockedOut(remaining, lockoutUntil)
        }
        if (pin.length !in 4..6 || !pin.all(Char::isDigit)) {
            return PinVerifyOutcome.Error("PIN must be 4 to 6 digits")
        }
        return when (val verifyRes = securityRepository.verifyPin(pin)) {
            is AppResult.Error -> PinVerifyOutcome.Error(verifyRes.failure.message)
            is AppResult.Success -> {
                if (verifyRes.data) {
                    securityRepository.resetLockout()
                    PinVerifyOutcome.Success
                } else {
                    when (val failRes = securityRepository.registerFailedAttempt(nowMillis)) {
                        is AppResult.Success -> {
                            val newLockout = failRes.data
                            if (newLockout > nowMillis) {
                                val remaining = (((newLockout - nowMillis) + 999L) / 1000L).toInt().coerceAtLeast(1)
                                PinVerifyOutcome.LockedOut(remaining, newLockout)
                            } else {
                                PinVerifyOutcome.WrongAttempt(0L)
                            }
                        }
                        is AppResult.Error -> PinVerifyOutcome.Error(failRes.failure.message)
                    }
                }
            }
        }
    }

    fun validateGoogleOwnerForReset(expectedOwnerEmail: String?, signedInEmail: String): Boolean {
        val cleanSignedIn = signedInEmail.trim()
        if (cleanSignedIn.isEmpty()) return false
        val expected = expectedOwnerEmail?.trim()
        if (expected.isNullOrEmpty()) return true
        return cleanSignedIn.equals(expected, ignoreCase = true)
    }

    suspend fun resetVaultAndClearPin(
        confirmationWord: String,
        googleOwnerVerified: Boolean = true
    ): AppResult<Unit> {
        if (!googleOwnerVerified) {
            return AppResult.Error(AppFailure.Auth("Google account verification required"))
        }
        if (confirmationWord.trim() != RESET_CONFIRMATION_WORD) {
            return AppResult.Error(AppFailure.Encryption("Confirmation word must be RESET"))
        }
        val clearVaultRes = pdfRepository.clearSecureFolder()
        if (clearVaultRes is AppResult.Error) {
            return clearVaultRes
        }
        securityRepository.clearPin()
        settingsRepository.setPinEnabled(false)
        settingsRepository.setAppLockEnabled(false)
        return AppResult.Success(Unit)
    }

    companion object {
        const val RESET_CONFIRMATION_WORD = "RESET"
    }
}

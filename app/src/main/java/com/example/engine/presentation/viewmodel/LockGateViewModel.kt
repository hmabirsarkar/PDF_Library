package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ManageLockUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LockGatePurpose {
    APP_LOCK,
    SECURE_FOLDER
}

enum class LockErrorType {
    NONE,
    PIN_LENGTH,
    PIN_INCORRECT,
    PIN_MISMATCH,
    LOCKED_OUT,
    RESET_WORD_MISMATCH,
    CUSTOM
}

data class LockGateUiState(
    val enteredPin: String = "",
    val biometricEnabled: Boolean = false,
    val pinEnabled: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val errorType: LockErrorType = LockErrorType.NONE,
    val customErrorText: String? = null,
    val remainingLockoutSeconds: Int = 0
) {
    val isLockedOut: Boolean
        get() = remainingLockoutSeconds > 0
}

sealed interface LockGateEvent {
    data object Unlocked : LockGateEvent
    data object VaultResetAndUnlocked : LockGateEvent
}

/**
 * ViewModel for [LockGateScreen], supporting Biometric-only, PIN-only, or combined unlock,
 * persistent 5-attempt 30-second lockout countdown, and Forgot PIN recovery / vault wipe.
 */
@HiltViewModel
class LockGateViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val manageLockUseCase: ManageLockUseCase
) : ViewModel() {

    private val _enteredPin = MutableStateFlow("")
    private val _errorType = MutableStateFlow(LockErrorType.NONE)
    private val _customErrorText = MutableStateFlow<String?>(null)
    private val _remainingSeconds = MutableStateFlow(0)

    private val _events = MutableSharedFlow<LockGateEvent>()
    val events: SharedFlow<LockGateEvent> = _events.asSharedFlow()

    val uiState: StateFlow<LockGateUiState> = combine(
        _enteredPin,
        settingsRepository.observeSettings(),
        securityRepository.hasPinConfigured(),
        _errorType,
        _customErrorText,
        _remainingSeconds
    ) { values ->
        val pin = values[0] as String
        val settings = values[1] as com.example.domain.model.AppSettings
        val hasPin = values[2] as Boolean
        val errorType = values[3] as LockErrorType
        val customError = values[4] as String?
        val lockoutSeconds = values[5] as Int

        LockGateUiState(
            enteredPin = pin,
            biometricEnabled = settings.biometricEnabled,
            pinEnabled = settings.pinEnabled && hasPin,
            hasPinConfigured = hasPin,
            errorType = if (lockoutSeconds > 0) LockErrorType.LOCKED_OUT else errorType,
            customErrorText = customError,
            remainingLockoutSeconds = lockoutSeconds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LockGateUiState()
    )

    init {
        viewModelScope.launch {
            securityRepository.observeLockoutUntilMillis().collect { lockoutUntil ->
                while (true) {
                    val now = System.currentTimeMillis()
                    if (lockoutUntil <= now) {
                        _remainingSeconds.value = 0
                        if (_errorType.value == LockErrorType.LOCKED_OUT) {
                            _errorType.value = LockErrorType.NONE
                        }
                        break
                    }
                    val secs = (((lockoutUntil - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
                    _remainingSeconds.value = secs
                    delay(1_000L)
                }
            }
        }
    }

    fun onDigitPressed(digit: String) {
        if (_remainingSeconds.value > 0) return
        if (_enteredPin.value.length >= 6) return
        _errorType.value = LockErrorType.NONE
        _customErrorText.value = null
        _enteredPin.value += digit
    }

    fun onBackspace() {
        if (_remainingSeconds.value > 0) return
        if (_enteredPin.value.isNotEmpty()) {
            _enteredPin.value = _enteredPin.value.dropLast(1)
        }
    }

    fun verifyPin() {
        if (_remainingSeconds.value > 0) return
        val pin = _enteredPin.value
        if (pin.length !in 4..6) {
            _errorType.value = LockErrorType.PIN_LENGTH
            return
        }
        viewModelScope.launch {
            when (val outcome = manageLockUseCase.verifyPinAttempt(pin)) {
                is ManageLockUseCase.PinVerifyOutcome.Success -> {
                    _enteredPin.value = ""
                    _errorType.value = LockErrorType.NONE
                    _events.emit(LockGateEvent.Unlocked)
                }
                is ManageLockUseCase.PinVerifyOutcome.WrongAttempt -> {
                    _enteredPin.value = ""
                    _errorType.value = LockErrorType.PIN_INCORRECT
                }
                is ManageLockUseCase.PinVerifyOutcome.LockedOut -> {
                    _enteredPin.value = ""
                    _remainingSeconds.value = outcome.remainingSeconds
                    _errorType.value = LockErrorType.LOCKED_OUT
                }
                is ManageLockUseCase.PinVerifyOutcome.Error -> {
                    _enteredPin.value = ""
                    _errorType.value = LockErrorType.CUSTOM
                    _customErrorText.value = outcome.message
                }
            }
        }
    }

    fun onBiometricSuccess() {
        viewModelScope.launch {
            securityRepository.resetLockout()
            _enteredPin.value = ""
            _errorType.value = LockErrorType.NONE
            _events.emit(LockGateEvent.Unlocked)
        }
    }

    fun resetPinAfterBiometric(newPin: String, confirmPin: String) {
        viewModelScope.launch {
            when (manageLockUseCase.validateNewPin(newPin, confirmPin)) {
                ManageLockUseCase.PinValidation.InvalidLength -> {
                    _errorType.value = LockErrorType.PIN_LENGTH
                }
                ManageLockUseCase.PinValidation.Mismatch -> {
                    _errorType.value = LockErrorType.PIN_MISMATCH
                }
                ManageLockUseCase.PinValidation.Valid -> {
                    when (val res = manageLockUseCase.enablePin(newPin, confirmPin)) {
                        is AppResult.Success -> {
                            _enteredPin.value = ""
                            _errorType.value = LockErrorType.NONE
                            _events.emit(LockGateEvent.Unlocked)
                        }
                        is AppResult.Error -> {
                            _errorType.value = LockErrorType.CUSTOM
                            _customErrorText.value = res.failure.message
                        }
                    }
                }
            }
        }
    }

    fun resetVaultWithConfirmation(word: String) {
        viewModelScope.launch {
            when (manageLockUseCase.resetVaultAndClearPin(word)) {
                is AppResult.Success -> {
                    _enteredPin.value = ""
                    _errorType.value = LockErrorType.NONE
                    _events.emit(LockGateEvent.VaultResetAndUnlocked)
                }
                is AppResult.Error -> {
                    _errorType.value = LockErrorType.RESET_WORD_MISMATCH
                }
            }
        }
    }

    fun clearError() {
        if (_remainingSeconds.value <= 0) {
            _errorType.value = LockErrorType.NONE
            _customErrorText.value = null
        }
    }
}

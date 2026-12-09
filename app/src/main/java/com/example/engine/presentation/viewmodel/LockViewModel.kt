package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.repository.SecurityRepository
import dagger.hilt.android.lifecycle.HiltViewModel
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

data class LockUiState(
    val enteredPin: String = "",
    val hasPinConfigured: Boolean = false,
    val errorText: String? = null
)

sealed interface LockEvent {
    data object Unlocked : LockEvent
}

/**
 * ViewModel for the App Lock screen supporting BiometricPrompt and salted PIN fallback.
 */
@HiltViewModel
class LockViewModel @Inject constructor(
    private val securityRepository: SecurityRepository
) : ViewModel() {

    private val _enteredPin = MutableStateFlow("")
    private val _errorText = MutableStateFlow<String?>(null)
    private val _events = MutableSharedFlow<LockEvent>()
    val events: SharedFlow<LockEvent> = _events.asSharedFlow()

    val uiState: StateFlow<LockUiState> = combine(
        _enteredPin,
        securityRepository.hasPinConfigured(),
        _errorText
    ) { pin, hasPin, err ->
        LockUiState(
            enteredPin = pin,
            hasPinConfigured = hasPin,
            errorText = err
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LockUiState()
    )

    fun onDigitPressed(digit: String) {
        if (_enteredPin.value.length >= 6) return
        _errorText.value = null
        _enteredPin.value += digit
    }

    fun onBackspace() {
        if (_enteredPin.value.isNotEmpty()) {
            _enteredPin.value = _enteredPin.value.dropLast(1)
        }
    }

    fun verifyPin() {
        val pin = _enteredPin.value
        if (pin.length < 4) {
            _errorText.value = "Enter at least 4 digits"
            return
        }
        viewModelScope.launch {
            when (val res = securityRepository.verifyPin(pin)) {
                is AppResult.Success -> {
                    if (res.data) {
                        _enteredPin.value = ""
                        _events.emit(LockEvent.Unlocked)
                    } else {
                        _enteredPin.value = ""
                        _errorText.value = "Incorrect PIN"
                    }
                }
                is AppResult.Error -> {
                    _errorText.value = res.failure.message
                }
            }
        }
    }
}

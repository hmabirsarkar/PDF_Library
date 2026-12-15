package com.example.presentation.viewmodel

import android.app.Activity
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.presentation.auth.GoogleDriveAuthHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val isSigningIn: Boolean = false,
    val isSignedIn: Boolean = false,
    val userEmail: String? = null,
    val userDisplayName: String? = null,
    val userPhotoUrl: String? = null
)

sealed interface OnboardingEvent {
    data object NavigateToHome : OnboardingEvent
    data class RequestDriveConsent(val intentSenderRequest: IntentSenderRequest) : OnboardingEvent
    data class ShowMessage(val message: String) : OnboardingEvent
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val googleDriveAuthHelper: GoogleDriveAuthHelper
) : ViewModel() {

    private val _isSigningIn = MutableStateFlow(false)
    private val _events = MutableSharedFlow<OnboardingEvent>()
    val events: SharedFlow<OnboardingEvent> = _events.asSharedFlow()

    val uiState: StateFlow<OnboardingUiState> = combine(
        settingsRepository.observeSettings(),
        authRepository.observeAccount(),
        _isSigningIn.asStateFlow()
    ) { settings, account, isSigningIn ->
        OnboardingUiState(
            language = settings.language,
            isSigningIn = isSigningIn,
            isSignedIn = account.isSignedIn && account.hasDriveAccess,
            userEmail = account.email,
            userDisplayName = account.displayName,
            userPhotoUrl = account.photoUrl
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState()
    )

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
        }
    }

    fun startGoogleSignIn(activity: Activity) {
        viewModelScope.launch {
            _isSigningIn.value = true
            when (val signInRes = googleDriveAuthHelper.signInWithGoogle(activity)) {
                is AppResult.Success -> {
                    val profile = signInRes.data
                    authRepository.saveSession(profile.email, profile.displayName, profile.photoUrl, null)
                    when (val authRes = googleDriveAuthHelper.requestDriveAuthorization(activity)) {
                        is AppResult.Success -> when (val outcome = authRes.data) {
                            is GoogleDriveAuthHelper.DriveAuthOutcome.Authorized -> {
                                authRepository.updateAccessToken(outcome.accessToken)
                                val settings = settingsRepository.observeSettings().first()
                                syncRepository.scheduleSyncWork(settings.wifiOnlySync)
                                _events.emit(OnboardingEvent.ShowMessage("Connected to Google Drive (${profile.email})"))
                            }
                            is GoogleDriveAuthHelper.DriveAuthOutcome.NeedsConsent -> {
                                _events.emit(OnboardingEvent.RequestDriveConsent(outcome.intentSenderRequest))
                            }
                        }
                        is AppResult.Error -> {
                            _events.emit(OnboardingEvent.ShowMessage(authRes.failure.message))
                        }
                    }
                }
                is AppResult.Error -> {
                    _events.emit(OnboardingEvent.ShowMessage(signInRes.failure.message))
                }
            }
            _isSigningIn.value = false
        }
    }

    fun onDriveConsentResult(activity: Activity, data: Intent?) {
        viewModelScope.launch {
            when (val tokenRes = googleDriveAuthHelper.extractTokenFromConsentResult(activity, data)) {
                is AppResult.Success -> {
                    authRepository.updateAccessToken(tokenRes.data)
                    val settings = settingsRepository.observeSettings().first()
                    syncRepository.scheduleSyncWork(settings.wifiOnlySync)
                    _events.emit(OnboardingEvent.ShowMessage("Google Drive authorized"))
                }
                is AppResult.Error -> {
                    _events.emit(OnboardingEvent.ShowMessage(tokenRes.failure.message))
                }
            }
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(true)
            _events.emit(OnboardingEvent.NavigateToHome)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(true)
            _events.emit(OnboardingEvent.NavigateToHome)
        }
    }
}

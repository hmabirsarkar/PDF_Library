package com.example.presentation.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Base64
import androidx.activity.result.IntentSenderRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.R
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Google Sign-In via Jetpack Credential Manager and Google Drive OAuth authorization
 * via Play Services AuthorizationClient (strictly scoped to drive.file).
 */
@Singleton
class GoogleDriveAuthHelper @Inject constructor(
    @ApplicationContext private val appContext: Context
) {
    data class GoogleUserProfile(
        val email: String,
        val displayName: String?,
        val photoUrl: String?
    )

    sealed class DriveAuthOutcome {
        data class Authorized(val accessToken: String) : DriveAuthOutcome()
        data class NeedsConsent(val intentSenderRequest: IntentSenderRequest) : DriveAuthOutcome()
    }

    suspend fun signInWithGoogle(activity: Activity): AppResult<GoogleUserProfile> {
        val credentialManager = CredentialManager.create(activity)
        val webClientId = appContext.getString(R.string.default_web_client_id)
        val nonce = generateNonce()
        val wrapped = ContextWrapper(activity)

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(nonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val response = credentialManager.getCredential(wrapped, request)
            extractProfile(response.credential)
        } catch (primaryError: Exception) {
            try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setNonce(nonce)
                    .build()
                val fallbackReq = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val response = credentialManager.getCredential(wrapped, fallbackReq)
                extractProfile(response.credential)
            } catch (e: Exception) {
                AppResult.Error(AppFailure.Auth("Google Sign-In failed or cancelled", e))
            }
        }
    }

    suspend fun requestDriveAuthorization(activity: Activity): AppResult<DriveAuthOutcome> {
        return try {
            val authRequest = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(activity).authorize(authRequest).await()
            val token = result.accessToken
            if (result.hasResolution() && result.pendingIntent != null) {
                val senderReq = IntentSenderRequest.Builder(result.pendingIntent!!.intentSender).build()
                AppResult.Success(DriveAuthOutcome.NeedsConsent(senderReq))
            } else if (!token.isNullOrBlank()) {
                AppResult.Success(DriveAuthOutcome.Authorized(token))
            } else {
                AppResult.Error(AppFailure.Auth("No Drive access token returned"))
            }
        } catch (e: Exception) {
            AppResult.Error(AppFailure.Auth("Unable to request Google Drive authorization", e))
        }
    }

    fun extractTokenFromConsentResult(activity: Activity, data: Intent?): AppResult<String> {
        return try {
            val authResult: AuthorizationResult =
                Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) {
                AppResult.Success(token)
            } else {
                AppResult.Error(AppFailure.Auth("Drive permission consent returned no token"))
            }
        } catch (e: Exception) {
            AppResult.Error(AppFailure.Auth("Drive permission consent was declined", e))
        }
    }

    suspend fun clearCredentialSession() {
        runCatching {
            val manager = CredentialManager.create(appContext)
            manager.clearCredentialState(ClearCredentialStateRequest())
        }
    }

    private fun extractProfile(credential: androidx.credentials.Credential): AppResult<GoogleUserProfile> {
        return if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            AppResult.Success(
                GoogleUserProfile(
                    email = googleCred.id,
                    displayName = googleCred.displayName,
                    photoUrl = googleCred.profilePictureUri?.toString()
                )
            )
        } else {
            AppResult.Error(AppFailure.Auth("Unexpected credential type received"))
        }
    }

    private fun generateNonce(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}

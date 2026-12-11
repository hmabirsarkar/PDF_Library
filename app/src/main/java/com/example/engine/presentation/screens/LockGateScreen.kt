package com.example.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.domain.usecase.ManageLockUseCase
import com.example.presentation.components.AppHeader
import com.example.presentation.security.BiometricHelper
import com.example.presentation.security.SecureScreenEffect
import com.example.presentation.viewmodel.LockErrorType
import com.example.presentation.viewmodel.LockGatePurpose
import com.example.presentation.viewmodel.LockGateUiState

/**
 * Shared lock gate screen for both App Lock and Secure Folder.
 * - Supports Biometric-only, PIN-only, or combined unlock.
 * - Locks out for 30 seconds after 5 wrong PIN attempts.
 * - Includes Forgot PIN flow (biometric PIN reset if enabled, or RESET-word vault wipe).
 * - Protected by FLAG_SECURE.
 */
@Composable
fun LockGateScreen(
    purpose: LockGatePurpose,
    uiState: LockGateUiState,
    onDigitPressed: (String) -> Unit,
    onBackspace: () -> Unit,
    onVerifyPin: () -> Unit,
    onBiometricSuccess: () -> Unit,
    onResetPinAfterBiometric: (String, String) -> Unit,
    onPrepareGoogleResetVerification: () -> Unit,
    onVerifyGoogleForReset: (android.app.Activity) -> Unit,
    onResetVaultWithWord: (String) -> Unit,
    onClearError: () -> Unit,
    showVaultResetTrigger: Boolean = false,
    onConsumeVaultResetTrigger: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    SecureScreenEffect(enabled = true)

    val activity = LocalContext.current as? FragmentActivity
    val biometricAvailable = remember(activity) {
        activity != null && BiometricHelper.canAuthenticate(activity)
    }
    val canShowBiometric = uiState.biometricEnabled && biometricAvailable

    val titleRes = if (purpose == LockGatePurpose.SECURE_FOLDER) {
        R.string.lock_gate_secure_title
    } else {
        R.string.lock_title
    }
    val subtitleRes = if (purpose == LockGatePurpose.SECURE_FOLDER) {
        R.string.lock_gate_secure_subtitle
    } else {
        R.string.lock_subtitle
    }

    val promptTitle = stringResource(R.string.lock_biometric_prompt_title)
    val promptSubtitle = stringResource(R.string.lock_biometric_prompt_subtitle)
    val promptNeg = stringResource(R.string.lock_biometric_negative)

    var showBiometricForgotDialog by remember { mutableStateOf(false) }
    var showGoogleForgotDialog by remember { mutableStateOf(false) }
    var showSetNewPinAfterBiometric by remember { mutableStateOf(false) }
    var showVaultResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showVaultResetTrigger) {
        if (showVaultResetTrigger) {
            showGoogleForgotDialog = false
            showVaultResetDialog = true
            onConsumeVaultResetTrigger()
        }
    }

    LaunchedEffect(activity, canShowBiometric) {
        if (activity != null && canShowBiometric) {
            BiometricHelper.promptUnlock(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                negativeButtonText = promptNeg,
                onSuccess = onBiometricSuccess
            )
        }
    }

    Scaffold(
        topBar = {
            if (purpose == LockGatePurpose.SECURE_FOLDER) {
                AppHeader(
                    title = stringResource(R.string.secure_folder_title),
                    showBack = true,
                    onBackClick = { onBack?.invoke() }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                val errorMessage = when (uiState.errorType) {
                    LockErrorType.NONE -> null
                    LockErrorType.PIN_LENGTH -> stringResource(R.string.pin_length_error)
                    LockErrorType.PIN_INCORRECT -> stringResource(R.string.pin_incorrect_error)
                    LockErrorType.PIN_MISMATCH -> stringResource(R.string.pin_mismatch_error)
                    LockErrorType.LOCKED_OUT -> stringResource(
                        R.string.lock_gate_locked_out,
                        uiState.remainingLockoutSeconds
                    )
                    LockErrorType.RESET_WORD_MISMATCH -> stringResource(R.string.lock_reset_word_hint)
                    LockErrorType.CUSTOM -> uiState.customErrorText
                }

                if (uiState.pinEnabled) {
                    // PIN Dots
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val dotCount = maxOf(4, uiState.enteredPin.length)
                        for (i in 0 until dotCount) {
                            val filled = i < uiState.enteredPin.length
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("lock_error_message")
                        )
                    }

                    val inputEnabled = !uiState.isLockedOut
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    rows.forEach { rowDigits ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            rowDigits.forEach { digit ->
                                Surface(
                                    onClick = { if (inputEnabled) onDigitPressed(digit) },
                                    enabled = inputEnabled,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .testTag("lock_digit_$digit")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = digit, style = MaterialTheme.typography.titleLarge)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canShowBiometric) {
                            TextButton(
                                onClick = {
                                    if (activity != null) {
                                        BiometricHelper.promptUnlock(
                                            activity = activity,
                                            title = promptTitle,
                                            subtitle = promptSubtitle,
                                            negativeButtonText = promptNeg,
                                            onSuccess = onBiometricSuccess
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag("lock_biometric_icon_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fingerprint,
                                    contentDescription = stringResource(R.string.lock_use_biometric)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(64.dp))
                        }

                        Surface(
                            onClick = { if (inputEnabled) onDigitPressed("0") },
                            enabled = inputEnabled,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(64.dp)
                                .testTag("lock_digit_0")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = "0", style = MaterialTheme.typography.titleLarge)
                            }
                        }

                        TextButton(
                            onClick = onBackspace,
                            enabled = inputEnabled,
                            modifier = Modifier
                                .size(64.dp)
                                .testTag("lock_backspace_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = null
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (canShowBiometric) {
                            FilledTonalButton(
                                onClick = {
                                    if (activity != null) {
                                        BiometricHelper.promptUnlock(
                                            activity = activity,
                                            title = promptTitle,
                                            subtitle = promptSubtitle,
                                            negativeButtonText = promptNeg,
                                            onSuccess = onBiometricSuccess
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lock_biometric_btn")
                            ) {
                                Icon(
                                    Icons.Filled.Fingerprint,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.lock_use_biometric))
                            }
                        }

                        Button(
                            onClick = onVerifyPin,
                            enabled = inputEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lock_unlock_btn")
                        ) {
                            Text(stringResource(R.string.lock_unlock))
                        }
                    }

                    TextButton(
                        onClick = {
                            onClearError()
                            if (canShowBiometric) {
                                showBiometricForgotDialog = true
                            } else {
                                onPrepareGoogleResetVerification()
                                showGoogleForgotDialog = true
                            }
                        },
                        modifier = Modifier.testTag("lock_forgot_pin_btn")
                    ) {
                        Text(stringResource(R.string.lock_forgot_pin))
                    }
                } else if (canShowBiometric) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (activity != null) {
                                BiometricHelper.promptUnlock(
                                    activity = activity,
                                    title = promptTitle,
                                    subtitle = promptSubtitle,
                                    negativeButtonText = promptNeg,
                                    onSuccess = onBiometricSuccess
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_biometric_only_btn")
                    ) {
                        Icon(
                            Icons.Filled.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.lock_use_biometric))
                    }
                }
            }
        }
    }

    if (showBiometricForgotDialog) {
        AlertDialog(
            onDismissRequest = { showBiometricForgotDialog = false },
            title = { Text(stringResource(R.string.lock_forgot_pin), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.lock_forgot_pin_biometric_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        showBiometricForgotDialog = false
                        if (activity != null && canShowBiometric) {
                            BiometricHelper.promptUnlock(
                                activity = activity,
                                title = promptTitle,
                                subtitle = promptSubtitle,
                                negativeButtonText = promptNeg,
                                onSuccess = { showSetNewPinAfterBiometric = true }
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.lock_forgot_pin_reset_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBiometricForgotDialog = false }
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showGoogleForgotDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isGoogleVerifying) showGoogleForgotDialog = false
            },
            title = {
                Text(
                    text = stringResource(R.string.lock_forgot_pin_google_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (!uiState.driveOwnerEmail.isNullOrBlank()) {
                            stringResource(R.string.lock_forgot_pin_google_msg, uiState.driveOwnerEmail)
                        } else {
                            stringResource(R.string.lock_forgot_pin_google_msg_any)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!uiState.googleVerifyError.isNullOrBlank()) {
                        Text(
                            text = uiState.googleVerifyError,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("lock_google_verify_error")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (activity != null) {
                            onVerifyGoogleForReset(activity)
                        }
                    },
                    enabled = !uiState.isGoogleVerifying && activity != null,
                    modifier = Modifier.testTag("lock_google_verify_btn")
                ) {
                    if (uiState.isGoogleVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.lock_forgot_pin_google_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGoogleForgotDialog = false },
                    enabled = !uiState.isGoogleVerifying
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showSetNewPinAfterBiometric) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var localError by remember { mutableStateOf<String?>(null) }
        val lengthError = stringResource(R.string.pin_length_error)
        val mismatchError = stringResource(R.string.pin_mismatch_error)

        AlertDialog(
            onDismissRequest = { showSetNewPinAfterBiometric = false },
            title = { Text(stringResource(R.string.pin_setup_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                        label = { Text(stringResource(R.string.pin_enter_new)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text(stringResource(R.string.pin_confirm_new)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!localError.isNullOrBlank()) {
                        Text(
                            text = localError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            newPin.length !in 4..6 -> localError = lengthError
                            newPin != confirmPin -> localError = mismatchError
                            else -> {
                                showSetNewPinAfterBiometric = false
                                onResetPinAfterBiometric(newPin, confirmPin)
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.reader_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetNewPinAfterBiometric = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showVaultResetDialog) {
        var confirmationWord by remember { mutableStateOf("") }
        val isWordMatch = confirmationWord.trim() == ManageLockUseCase.RESET_CONFIRMATION_WORD

        AlertDialog(
            onDismissRequest = { showVaultResetDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.lock_reset_vault_title),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.lock_reset_vault_message),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = confirmationWord,
                        onValueChange = { confirmationWord = it },
                        label = { Text(stringResource(R.string.lock_reset_word_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_reset_word_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVaultResetDialog = false
                        onResetVaultWithWord(confirmationWord)
                    },
                    enabled = isWordMatch,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("lock_reset_confirm_btn")
                ) {
                    Text(stringResource(R.string.lock_reset_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVaultResetDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

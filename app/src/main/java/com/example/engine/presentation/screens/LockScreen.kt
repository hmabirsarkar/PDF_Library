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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.presentation.security.BiometricHelper
import com.example.presentation.security.SecureScreenEffect
import com.example.presentation.viewmodel.LockUiState

/**
 * App Lock overlay screen with BiometricPrompt and salted PIN keypad fallback, protected by FLAG_SECURE.
 */
@Composable
fun LockScreen(
    uiState: LockUiState,
    onDigitPressed: (String) -> Unit,
    onBackspace: () -> Unit,
    onVerifyPin: () -> Unit,
    onBiometricSuccess: () -> Unit
) {
    SecureScreenEffect(enabled = true)

    val activity = LocalContext.current as? FragmentActivity
    val promptTitle = stringResource(R.string.lock_biometric_prompt_title)
    val promptSubtitle = stringResource(R.string.lock_biometric_prompt_subtitle)
    val promptNeg = stringResource(R.string.lock_biometric_negative)

    LaunchedEffect(activity) {
        if (activity != null && BiometricHelper.canAuthenticate(activity)) {
            BiometricHelper.promptUnlock(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                negativeButtonText = promptNeg,
                onSuccess = onBiometricSuccess,
                onUsePinFallback = {}
            )
        }
    }

    Scaffold { innerPadding ->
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
                    text = stringResource(R.string.lock_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = stringResource(R.string.lock_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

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

                uiState.errorText?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // Numeric keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { rowDigits ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        rowDigits.forEach { digit ->
                            Surface(
                                onClick = { onDigitPressed(digit) },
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
                    TextButton(
                        onClick = {
                            if (activity != null && BiometricHelper.canAuthenticate(activity)) {
                                BiometricHelper.promptUnlock(
                                    activity = activity,
                                    title = promptTitle,
                                    subtitle = promptSubtitle,
                                    negativeButtonText = promptNeg,
                                    onSuccess = onBiometricSuccess,
                                    onUsePinFallback = {}
                                )
                            }
                        },
                        modifier = Modifier.size(64.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = stringResource(R.string.lock_use_biometric)
                        )
                    }

                    Surface(
                        onClick = { onDigitPressed("0") },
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
                        modifier = Modifier.size(64.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = null
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (activity != null && BiometricHelper.canAuthenticate(activity)) {
                        FilledTonalButton(
                            onClick = {
                                BiometricHelper.promptUnlock(
                                    activity = activity,
                                    title = promptTitle,
                                    subtitle = promptSubtitle,
                                    negativeButtonText = promptNeg,
                                    onSuccess = onBiometricSuccess,
                                    onUsePinFallback = {}
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.lock_use_biometric))
                        }
                    }

                    Button(
                        onClick = onVerifyPin,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lock_unlock_btn")
                    ) {
                        Text(stringResource(R.string.lock_unlock))
                    }
                }
            }
        }
    }
}

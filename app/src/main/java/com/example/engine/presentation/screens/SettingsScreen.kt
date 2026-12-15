package com.example.presentation.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.ThemeMode
import com.example.domain.usecase.CacheUnit
import com.example.presentation.components.AppHeader
import com.example.presentation.components.CloudSignOutDialog
import com.example.presentation.components.ErrorState
import com.example.presentation.components.SectionCard
import com.example.presentation.components.formatFileSize
import com.example.presentation.security.BiometricHelper
import com.example.presentation.security.PermissionDeniedDialog
import com.example.presentation.security.PermissionHelper
import com.example.presentation.viewmodel.SettingsUiState
import java.util.Locale

private enum class LastMethodTarget {
    BIOMETRIC,
    PIN
}

private const val MB_BYTES = 1024L * 1024L
private const val GB_BYTES = 1024L * 1024L * 1024L

/**
 * Rebuilt Settings screen where every section is a uniform [SectionCard] in this exact order:
 * 1. Appearance (System / Light / Dark chips)
 * 2. Language (English / বাংলা chips)
 * 3. Notifications (Sync notifications switch)
 * 4. App Lock (Biometric unlock switch, PIN switch, Change PIN when on, Auto-lock time, explanation)
 * 5. Storage & Sync (Phone storage breakdown only: total and 4 lines; offline cache: progress bar,
 *    custom limit with MB/GB dropdown & Save, validation messages, Clear offline cache button; Wi-Fi only switch)
 * 6. About PDF Library (version from BuildConfig)
 * 7. Privacy Policy, Terms of Service, Help & FAQ, Check for Updates (each row in its own SectionCard with identical style)
 * 8. Sign out (only when signed in, with confirmation dialog from Step 6)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSubmitCustomCacheLimit: (input: String, unit: CacheUnit, onDismissDialog: () -> Unit) -> Unit,
    onClearCustomCacheError: () -> Unit,
    onConfirmLowerCacheLimit: () -> Unit,
    onDismissLowerCacheLimit: () -> Unit,
    onClearCache: () -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetAppLockEnabled: (Boolean) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onIsDisablingLastMethod: (turningOffBiometric: Boolean, turningOffPin: Boolean) -> Boolean,
    onEnablePin: (pin: String, confirmPin: String, alsoEnableAppLock: Boolean, onResult: (Boolean, String?) -> Unit) -> Unit,
    onDisablePinWithVerification: (currentPin: String, onResult: (Boolean) -> Unit) -> Unit,
    onVerifyCurrentPin: (currentPin: String, onResult: (Boolean) -> Unit) -> Unit,
    onRefreshStorage: () -> Unit,
    onSignOut: () -> Unit = {},
    onCheckForUpdates: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val canBiometric = remember(context) { BiometricHelper.canAuthenticate(context) }

    var showSetPinDialog by remember { mutableStateOf(false) }
    var showVerifyCurrentToDisablePin by remember { mutableStateOf(false) }
    var showVerifyCurrentToChangePin by remember { mutableStateOf(false) }
    var lastMethodWarningTarget by remember { mutableStateOf<LastMethodTarget?>(null) }

    var showClearCacheConfirmDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    var showNotificationPermissionDeniedDialog by remember { mutableStateOf(false) }
    var showBiometricUnavailableDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onSetNotifications(true)
        } else {
            showNotificationPermissionDeniedDialog = true
        }
    }

    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshStorage()
    }

    val transparentListColors = ListItemDefaults.colors(containerColor = Color.Transparent)

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        topBar = {
            AppHeader(
                title = stringResource(R.string.settings_title),
                showBack = false
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Appearance
            item {
                SectionCard(modifier = Modifier.testTag("settings_appearance_card")) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.settings_appearance),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.settings_theme_system), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_theme_system")
                        )
                        FilterChip(
                            selected = uiState.settings.themeMode == ThemeMode.LIGHT,
                            onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.settings_theme_light), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_theme_light")
                        )
                        FilterChip(
                            selected = uiState.settings.themeMode == ThemeMode.DARK,
                            onClick = { onSetThemeMode(ThemeMode.DARK) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.settings_theme_dark), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_theme_dark")
                        )
                    }
                }
            }

            // 2. Language
            item {
                SectionCard(modifier = Modifier.testTag("settings_language_card")) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.settings.language == AppLanguage.ENGLISH,
                            onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.settings_lang_en), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_lang_en")
                        )
                        FilterChip(
                            selected = uiState.settings.language == AppLanguage.BENGALI,
                            onClick = { onSetLanguage(AppLanguage.BENGALI) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.settings_lang_bn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_lang_bn")
                        )
                    }
                }
            }

            // 3. Notifications
            item {
                SectionCard(modifier = Modifier.testTag("settings_notifications_card")) {
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_notifications),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_notifications_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = uiState.settings.notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            if (PermissionHelper.hasNotificationPermission(context)) {
                                                onSetNotifications(true)
                                            } else {
                                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        } else {
                                            onSetNotifications(true)
                                        }
                                    } else {
                                        onSetNotifications(false)
                                    }
                                },
                                modifier = Modifier.testTag("settings_notifications_switch")
                            )
                        }
                    )
                }
            }

            // 4. App Lock (Biometric unlock switch, PIN switch, Change PIN when on, Auto-lock time, explanation)
            item {
                val isPinActive = uiState.settings.pinEnabled && uiState.hasPinConfigured

                SectionCard(modifier = Modifier.testTag("settings_app_lock_card")) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.settings_app_lock_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_app_lock_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Biometric Unlock switch (independent)
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = { Text(stringResource(R.string.settings_biometric_unlock)) },
                        supportingContent = {
                            Text(
                                text = if (canBiometric) {
                                    stringResource(R.string.settings_biometric_unlock_desc)
                                } else {
                                    stringResource(R.string.settings_biometric_unavailable)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = uiState.settings.biometricEnabled && canBiometric,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        if (canBiometric) {
                                            onSetBiometricEnabled(true)
                                        } else {
                                            showBiometricUnavailableDialog = true
                                        }
                                    } else if (onIsDisablingLastMethod(true, false)) {
                                        lastMethodWarningTarget = LastMethodTarget.BIOMETRIC
                                    } else {
                                        onSetBiometricEnabled(false)
                                    }
                                },
                                modifier = Modifier.testTag("settings_biometric_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // PIN switch (independent)
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = { Text(stringResource(R.string.settings_pin_unlock)) },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_pin_unlock_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Pin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = isPinActive,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        showSetPinDialog = true
                                    } else if (onIsDisablingLastMethod(false, true)) {
                                        lastMethodWarningTarget = LastMethodTarget.PIN
                                    } else {
                                        showVerifyCurrentToDisablePin = true
                                    }
                                },
                                modifier = Modifier.testTag("settings_pin_switch")
                            )
                        }
                    )

                    // Change PIN (only when PIN is on)
                    if (isPinActive) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ListItem(
                            colors = transparentListColors,
                            headlineContent = { Text(stringResource(R.string.settings_change_pin)) },
                            trailingContent = {
                                Icon(
                                    Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier
                                .clickable { showVerifyCurrentToChangePin = true }
                                .testTag("settings_change_pin_row")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Auto-lock time: Immediately / 1 minute / 5 minutes
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_auto_lock_label),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = uiState.settings.autoLockTimeout == AutoLockTimeout.IMMEDIATELY,
                                onClick = { onSetAutoLockTimeout(AutoLockTimeout.IMMEDIATELY) },
                                label = {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Text(
                                            stringResource(R.string.settings_auto_lock_immediately),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_autolock_immediately")
                            )
                            FilterChip(
                                selected = uiState.settings.autoLockTimeout == AutoLockTimeout.ONE_MINUTE,
                                onClick = { onSetAutoLockTimeout(AutoLockTimeout.ONE_MINUTE) },
                                label = {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Text(
                                            stringResource(R.string.settings_auto_lock_1_min),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_autolock_1m")
                            )
                            FilterChip(
                                selected = uiState.settings.autoLockTimeout == AutoLockTimeout.FIVE_MINUTES,
                                onClick = { onSetAutoLockTimeout(AutoLockTimeout.FIVE_MINUTES) },
                                label = {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Text(
                                            stringResource(R.string.settings_auto_lock_5_min),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_autolock_5m")
                            )
                        }
                    }
                }
            }

            // 5. Storage & Sync
            item {
                val cacheLimitBytes = uiState.settings.cacheLimitBytes.coerceAtLeast(50L * MB_BYTES)
                val cacheLimitLabel = formatCacheLimitLabel(cacheLimitBytes)
                val breakdown = uiState.storageBreakdown

                SectionCard(modifier = Modifier.testTag("settings_storage_sync_card")) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.settings_storage_sync),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Phone storage breakdown (from StorageBreakdownUseCase only): total and four lines
                    when {
                        uiState.isLoadingStorage && breakdown == null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }

                        breakdown is StorageBreakdownResult.Error -> {
                            ErrorState(
                                message = "${stringResource(R.string.settings_storage_error_title)}: ${breakdown.message}",
                                onRetryClick = onRefreshStorage
                            )
                        }

                        breakdown is StorageBreakdownResult.Success -> {
                            val usedCacheBytes = breakdown.offlineCacheBytes
                            val cacheProgress = (usedCacheBytes.toFloat() / cacheLimitBytes.toFloat()).coerceIn(0f, 1f)

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_storage_total_device),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = breakdown.totalFormatted,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.testTag("settings_storage_total_value")
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(10.dp))

                                    StorageStatRow(
                                        icon = Icons.Filled.PictureAsPdf,
                                        label = stringResource(R.string.settings_storage_imported),
                                        value = breakdown.importedFormatted
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StorageStatRow(
                                        icon = Icons.Filled.Cached,
                                        label = stringResource(R.string.settings_storage_cache),
                                        value = breakdown.offlineCacheFormatted
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StorageStatRow(
                                        icon = Icons.Filled.Lock,
                                        label = stringResource(R.string.settings_storage_secure),
                                        value = breakdown.secureFolderFormatted
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StorageStatRow(
                                        icon = Icons.Filled.Image,
                                        label = stringResource(R.string.settings_storage_thumbnails),
                                        value = breakdown.thumbnailsFormatted
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Offline cache progress bar "X of Y used"
                            Text(
                                text = stringResource(R.string.settings_cache_limit_formatted, cacheLimitLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("settings_cache_limit_text")
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            LinearProgressIndicator(
                                progress = { cacheProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = stringResource(
                                    R.string.settings_cache_used_of,
                                    formatFileSize(usedCacheBytes),
                                    cacheLimitLabel
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("settings_cache_used_text")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Custom limit field with MB/GB dropdown and Save
                    val currentMb = cacheLimitBytes / MB_BYTES
                    val defaultUnit = if (currentMb >= 1024L && currentMb % 1024L == 0L) CacheUnit.GB else CacheUnit.MB
                    val defaultNumberText = if (defaultUnit == CacheUnit.GB) {
                        (currentMb / 1024L).toString()
                    } else {
                        currentMb.toString()
                    }
                    var cacheInputText by remember(cacheLimitBytes) { mutableStateOf(defaultNumberText) }
                    var cacheSelectedUnit by remember(cacheLimitBytes) { mutableStateOf(defaultUnit) }
                    var unitDropdownExpanded by remember { mutableStateOf(false) }

                    Text(
                        text = stringResource(R.string.settings_cache_custom_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = cacheInputText,
                            onValueChange = {
                                cacheInputText = it
                                onClearCustomCacheError()
                            },
                            label = { Text(stringResource(R.string.settings_cache_custom_hint)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            isError = uiState.customCacheValidationError != null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_custom_cache_input")
                        )

                        ExposedDropdownMenuBox(
                            expanded = unitDropdownExpanded,
                            onExpandedChange = { unitDropdownExpanded = it },
                            modifier = Modifier.width(100.dp)
                        ) {
                            OutlinedTextField(
                                value = if (cacheSelectedUnit == CacheUnit.MB) {
                                    stringResource(R.string.settings_cache_unit_mb)
                                } else {
                                    stringResource(R.string.settings_cache_unit_gb)
                                },
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.settings_cache_unit_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded) },
                                singleLine = true,
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("settings_custom_cache_unit_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = unitDropdownExpanded,
                                onDismissRequest = { unitDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings_cache_unit_mb)) },
                                    onClick = {
                                        cacheSelectedUnit = CacheUnit.MB
                                        unitDropdownExpanded = false
                                        onClearCustomCacheError()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings_cache_unit_gb)) },
                                    onClick = {
                                        cacheSelectedUnit = CacheUnit.GB
                                        unitDropdownExpanded = false
                                        onClearCustomCacheError()
                                    }
                                )
                            }
                        }

                        Button(
                            onClick = { onSubmitCustomCacheLimit(cacheInputText, cacheSelectedUnit) {} },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("settings_custom_cache_save_btn")
                        ) {
                            Text(stringResource(R.string.settings_cache_save))
                        }
                    }

                    uiState.customCacheValidationError?.let { errorMsg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorMsg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("settings_custom_cache_error")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Clear offline cache button
                    val successBreakdown = breakdown as? StorageBreakdownResult.Success
                    val evictableBytes = successBreakdown?.evictableBytes ?: 0L
                    val totalCacheAndThumbBytes = if (successBreakdown != null) {
                        successBreakdown.offlineCacheBytes + successBreakdown.thumbnailsBytes
                    } else {
                        0L
                    }

                    OutlinedButton(
                        onClick = { showClearCacheConfirmDialog = true },
                        enabled = evictableBytes > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_cache_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                evictableBytes > 0L -> stringResource(
                                    R.string.settings_clear_offline_cache_amount,
                                    formatFileSize(evictableBytes)
                                )
                                totalCacheAndThumbBytes > 0L -> stringResource(R.string.settings_cache_protected_only)
                                else -> stringResource(R.string.settings_cache_empty)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Wi-Fi only sync switch
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = { Text(stringResource(R.string.settings_wifi_only)) },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_wifi_only_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = uiState.settings.wifiOnlySync,
                                onCheckedChange = onSetWifiOnly,
                                modifier = Modifier.testTag("settings_wifi_only_switch")
                            )
                        }
                    )
                }
            }

            // 6. About PDF Library (version from BuildConfig)
            item {
                SectionCard(modifier = Modifier.testTag("settings_about_card")) {
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_about),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_about_subtitle, BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        modifier = Modifier
                            .clickable { showAboutDialog = true }
                            .testTag("settings_about_row")
                    )
                }
            }

            // 7. Privacy Policy, Terms of Service, Help & FAQ, Check for Updates (each row in its own SectionCard)
            item {
                SectionCard(modifier = Modifier.testTag("settings_privacy_card")) {
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_privacy_policy),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        modifier = Modifier
                            .clickable { showPrivacyDialog = true }
                            .testTag("settings_privacy_row")
                    )
                }
            }

            item {
                SectionCard(modifier = Modifier.testTag("settings_terms_card")) {
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_terms_of_service),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        modifier = Modifier
                            .clickable { showTermsDialog = true }
                            .testTag("settings_terms_row")
                    )
                }
            }

            item {
                SectionCard(modifier = Modifier.testTag("settings_help_card")) {
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_help),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        modifier = Modifier
                            .clickable { showHelpDialog = true }
                            .testTag("settings_help_row")
                    )
                }
            }

            item {
                SectionCard(modifier = Modifier.testTag("settings_updates_card")) {
                    ListItem(
                        colors = transparentListColors,
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_check_update),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_current_version_label, BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        modifier = Modifier
                            .clickable { onCheckForUpdates?.invoke() }
                            .testTag("settings_check_update_row")
                    )
                }
            }

            // 8. Sign out (only when signed in, with confirmation dialog from Step 6)
            if (uiState.isSignedIn) {
                item {
                    SectionCard(modifier = Modifier.testTag("settings_sign_out_card")) {
                        ListItem(
                            colors = transparentListColors,
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.cloud_sign_out),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = stringResource(R.string.settings_sign_out_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            leadingContent = {
                                Icon(
                                    Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            trailingContent = {
                                Icon(
                                    Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            modifier = Modifier
                                .clickable { showSignOutDialog = true }
                                .testTag("settings_sign_out_row")
                        )
                    }
                }
            }
        }
    }

    // Confirmation dialog when lowering cache limit below current cache usage
    uiState.pendingLowerCacheLimitBytes?.let { newLimitBytes ->
        val usedBytes = (uiState.storageBreakdown as? StorageBreakdownResult.Success)?.offlineCacheBytes ?: 0L
        AlertDialog(
            onDismissRequest = onDismissLowerCacheLimit,
            title = { Text(stringResource(R.string.cache_confirm_lower_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = stringResource(
                        R.string.cache_confirm_lower_message,
                        formatCacheLimitLabel(newLimitBytes),
                        formatFileSize(usedBytes)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmLowerCacheLimit,
                    modifier = Modifier.testTag("settings_lower_cache_confirm_btn")
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissLowerCacheLimit) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Confirmation dialog for Clear Offline Cache (keeps Keep Offline & Drive files untouched)
    if (showClearCacheConfirmDialog) {
        val evictableBytes = (uiState.storageBreakdown as? StorageBreakdownResult.Success)?.evictableBytes ?: 0L
        AlertDialog(
            onDismissRequest = { showClearCacheConfirmDialog = false },
            title = { Text(stringResource(R.string.cache_clear_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = stringResource(
                        R.string.cache_clear_dialog_message,
                        formatFileSize(evictableBytes)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCacheConfirmDialog = false
                        onClearCache()
                    },
                    modifier = Modifier.testTag("settings_clear_cache_confirm_btn")
                ) {
                    Text(stringResource(R.string.settings_clear_offline_cache))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirmDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Sign out confirmation dialog from Step 6
    if (showSignOutDialog) {
        CloudSignOutDialog(
            onConfirm = {
                showSignOutDialog = false
                onSignOut()
            },
            onDismiss = { showSignOutDialog = false }
        )
    }

    // Last unlock method confirmation warning
    lastMethodWarningTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { lastMethodWarningTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.lock_last_method_warning_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = stringResource(R.string.lock_last_method_warning_message))
            },
            confirmButton = {
                Button(
                    onClick = {
                        lastMethodWarningTarget = null
                        if (target == LastMethodTarget.BIOMETRIC) {
                            onSetBiometricEnabled(false)
                        } else {
                            showVerifyCurrentToDisablePin = true
                        }
                    },
                    modifier = Modifier.testTag("lock_last_method_confirm_btn")
                ) {
                    Text(stringResource(R.string.lock_last_method_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { lastMethodWarningTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Set PIN (double-entry 4–6 digits)
    if (showSetPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        val lengthError = stringResource(R.string.pin_length_error)
        val mismatchError = stringResource(R.string.pin_mismatch_error)

        AlertDialog(
            onDismissRequest = {
                showSetPinDialog = false
            },
            title = { Text(stringResource(R.string.pin_setup_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                newPin = it
                                errorMessage = null
                            }
                        },
                        label = { Text(stringResource(R.string.pin_enter_new)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_setup_new_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                confirmPin = it
                                errorMessage = null
                            }
                        },
                        label = { Text(stringResource(R.string.pin_confirm_new)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_setup_confirm_input")
                    )
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            newPin.length !in 4..6 -> errorMessage = lengthError
                            newPin != confirmPin -> errorMessage = mismatchError
                            else -> {
                                onEnablePin(newPin, confirmPin, false) { ok, err ->
                                    if (ok) {
                                        showSetPinDialog = false
                                    } else {
                                        errorMessage = err
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("pin_setup_save_btn")
                ) {
                    Text(stringResource(R.string.reader_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Verify Current PIN to Disable PIN
    if (showVerifyCurrentToDisablePin) {
        var currentPin by remember { mutableStateOf("") }
        var wrongPin by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showVerifyCurrentToDisablePin = false },
            title = { Text(stringResource(R.string.pin_enter_current_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.pin_enter_current_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                currentPin = it
                                wrongPin = false
                            }
                        },
                        label = { Text(stringResource(R.string.settings_pin_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_verify_current_input")
                    )
                    if (wrongPin) {
                        Text(
                            text = stringResource(R.string.pin_incorrect_error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDisablePinWithVerification(currentPin) { ok ->
                            if (ok) {
                                showVerifyCurrentToDisablePin = false
                            } else {
                                wrongPin = true
                            }
                        }
                    },
                    modifier = Modifier.testTag("pin_verify_confirm_btn")
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyCurrentToDisablePin = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Verify Current PIN before changing PIN
    if (showVerifyCurrentToChangePin) {
        var currentPin by remember { mutableStateOf("") }
        var wrongPin by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showVerifyCurrentToChangePin = false },
            title = { Text(stringResource(R.string.pin_enter_current_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                currentPin = it
                                wrongPin = false
                            }
                        },
                        label = { Text(stringResource(R.string.settings_pin_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (wrongPin) {
                        Text(
                            text = stringResource(R.string.pin_incorrect_error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onVerifyCurrentPin(currentPin) { ok ->
                            if (ok) {
                                showVerifyCurrentToChangePin = false
                                showSetPinDialog = true
                            } else {
                                wrongPin = true
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyCurrentToChangePin = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Modal Dialogs for About, Privacy Policy, Terms of Service, and Help & FAQ
    if (showAboutDialog) {
        AboutDeveloperDialog(
            language = uiState.settings.language,
            onDismiss = { showAboutDialog = false }
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(
            language = uiState.settings.language,
            onDismiss = { showPrivacyDialog = false }
        )
    }

    if (showTermsDialog) {
        TermsOfServiceDialog(
            language = uiState.settings.language,
            onDismiss = { showTermsDialog = false }
        )
    }

    if (showHelpDialog) {
        HelpFaqDialog(
            language = uiState.settings.language,
            onDismiss = { showHelpDialog = false }
        )
    }

    if (showNotificationPermissionDeniedDialog) {
        PermissionDeniedDialog(
            title = stringResource(R.string.permission_notifications_title),
            message = stringResource(R.string.permission_notifications_desc),
            onConfirm = {
                showNotificationPermissionDeniedDialog = false
                PermissionHelper.openAppSettings(context)
            },
            onDismiss = { showNotificationPermissionDeniedDialog = false }
        )
    }

    if (showBiometricUnavailableDialog) {
        PermissionDeniedDialog(
            title = stringResource(R.string.permission_biometric_title),
            message = stringResource(R.string.permission_biometric_desc),
            confirmLabel = stringResource(R.string.permission_open_settings),
            onConfirm = {
                showBiometricUnavailableDialog = false
                PermissionHelper.openSecuritySettings(context)
            },
            onDismiss = { showBiometricUnavailableDialog = false }
        )
    }
}

@Composable
private fun StorageStatRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier
        )
    }
}

private fun formatCacheLimitLabel(bytes: Long): String {
    return if (bytes >= GB_BYTES) {
        val gb = bytes.toDouble() / GB_BYTES.toDouble()
        if (bytes % GB_BYTES == 0L) {
            "${bytes / GB_BYTES} GB"
        } else {
            String.format(Locale.US, "%.1f GB", gb)
        }
    } else {
        "${bytes / MB_BYTES} MB"
    }
}

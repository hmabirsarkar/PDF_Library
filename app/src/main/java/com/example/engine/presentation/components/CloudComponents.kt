package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncDisabled
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import com.example.domain.model.AppLanguage
import com.example.domain.model.AuthAccount
import com.example.domain.model.CloudSyncStatus
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncQueueFilter
import com.example.domain.model.SyncQueueItem
import com.example.ui.theme.SyncFailedRed
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ==========================================
// A. Account Card
// ==========================================
@Composable
fun CloudAccountCard(
    account: AuthAccount,
    language: AppLanguage,
    onOpenAccountDetails: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDisconnectDrive: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier.testTag("cloud_account_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAccountDetails() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Profile Avatar with Coil & Fallback Initial
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (!account.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(account.photoUrl)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .crossfade(true)
                                .build(),
                            contentDescription = account.displayName ?: account.email,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                        )
                    } else {
                        val initial = (account.displayName?.firstOrNull() ?: account.email?.firstOrNull() ?: 'U')
                            .uppercaseChar()
                        Text(
                            text = initial.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.displayName?.ifBlank { null } ?: account.email.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!account.displayName.isNullOrBlank() && !account.email.isNullOrBlank()) {
                        Text(
                            text = account.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Connected since line
                    account.connectedSince?.let { connectedTs ->
                        Text(
                            text = formatConnectedSince(connectedTs, language),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Account type line (Personal Gmail or Google Workspace)
                    account.accountType?.takeIf { it.isNotBlank() }?.let { typeStr ->
                        Text(
                            text = typeStr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.cloud_account_details_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Action row: Switch Account and Disconnect Drive
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSwitchAccount,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_switch_account_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cloud_switch_account),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                OutlinedButton(
                    onClick = onDisconnectDrive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_disconnect_drive_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cloud_disconnect_drive),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

// ==========================================
// B. Prominent Sync Status Card
// ==========================================
@Composable
fun CloudSyncStatusCard(
    status: CloudSyncStatus,
    pendingCount: Int,
    language: AppLanguage,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier.testTag("cloud_sync_status_card"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusLeadingIcon(status)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    StatusTitleText(status, pendingCount, language)
                    StatusSubtitleText(status, pendingCount, language)
                }
            }

            // Syncing Linear Progress Bar
            if (status is CloudSyncStatus.Syncing && status.totalCount > 0) {
                val progressRatio = (status.completedCount.toFloat() / status.totalCount.toFloat())
                    .coerceIn(0f, 1f)
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { progressRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(
                                R.string.cloud_syncing_progress,
                                status.completedCount,
                                status.totalCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        status.currentFileName?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Primary Action Button adapted to state
            StatusActionButton(
                status = status,
                pendingCount = pendingCount,
                onClick = onPrimaryAction
            )
        }
    }
}

@Composable
private fun StatusLeadingIcon(status: CloudSyncStatus) {
    Surface(
        shape = CircleShape,
        color = when (status) {
            is CloudSyncStatus.Syncing -> MaterialTheme.colorScheme.primaryContainer
            is CloudSyncStatus.UpToDate -> MaterialTheme.colorScheme.secondaryContainer
            is CloudSyncStatus.Waiting -> MaterialTheme.colorScheme.tertiaryContainer
            is CloudSyncStatus.Failed -> MaterialTheme.colorScheme.errorContainer
            is CloudSyncStatus.TokenExpired -> MaterialTheme.colorScheme.errorContainer
            is CloudSyncStatus.NotConnected -> MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (status) {
                is CloudSyncStatus.Syncing -> CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                is CloudSyncStatus.UpToDate -> Icon(
                    imageVector = Icons.Filled.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                is CloudSyncStatus.Waiting -> Icon(
                    imageVector = Icons.Filled.CloudQueue,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(24.dp)
                )
                is CloudSyncStatus.Failed -> Icon(
                    imageVector = Icons.Filled.SyncProblem,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                is CloudSyncStatus.TokenExpired -> Icon(
                    imageVector = Icons.Filled.SyncDisabled,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                is CloudSyncStatus.NotConnected -> Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusTitleText(
    status: CloudSyncStatus,
    pendingCount: Int,
    language: AppLanguage
) {
    val title = when (status) {
        is CloudSyncStatus.Syncing -> stringResource(R.string.cloud_status_syncing)
        is CloudSyncStatus.UpToDate -> stringResource(R.string.cloud_status_up_to_date)
        is CloudSyncStatus.Waiting -> stringResource(R.string.cloud_status_waiting)
        is CloudSyncStatus.Failed -> stringResource(R.string.cloud_status_failed, status.failedCount)
        is CloudSyncStatus.NotConnected -> stringResource(R.string.cloud_status_not_connected)
        is CloudSyncStatus.TokenExpired -> stringResource(R.string.cloud_status_token_expired)
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = when (status) {
            is CloudSyncStatus.Failed, is CloudSyncStatus.TokenExpired -> MaterialTheme.colorScheme.error
            is CloudSyncStatus.Syncing -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        }
    )
}

@Composable
private fun StatusSubtitleText(
    status: CloudSyncStatus,
    pendingCount: Int,
    language: AppLanguage
) {
    val subtitle = when (status) {
        is CloudSyncStatus.UpToDate -> {
            val relativeTime = formatRelativeSyncTime(status.lastSyncedAt, language)
            if (pendingCount > 0) {
                stringResource(R.string.cloud_pending_files_count, pendingCount)
            } else {
                relativeTime
            }
        }
        is CloudSyncStatus.Waiting -> {
            if (status.isOffline) {
                stringResource(R.string.cloud_waiting_offline)
            } else if (status.isWifiOnlyRestricted) {
                stringResource(R.string.cloud_waiting_wifi_only)
            } else {
                stringResource(R.string.cloud_pending_files_count, pendingCount)
            }
        }
        is CloudSyncStatus.Failed -> stringResource(R.string.cloud_failed_desc, status.failedCount)
        is CloudSyncStatus.TokenExpired -> stringResource(R.string.cloud_token_expired_desc)
        is CloudSyncStatus.NotConnected -> stringResource(R.string.cloud_connect_desc)
        is CloudSyncStatus.Syncing -> stringResource(R.string.cloud_syncing_desc)
    }
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun StatusActionButton(
    status: CloudSyncStatus,
    pendingCount: Int,
    onClick: () -> Unit
) {
    when (status) {
        is CloudSyncStatus.Syncing -> {
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cloud_cancel_sync_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.cloud_cancel_sync))
            }
        }
        is CloudSyncStatus.UpToDate -> {
            val isEnabled = pendingCount > 0
            Button(
                onClick = onClick,
                enabled = isEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cloud_sync_now_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isEnabled) {
                        stringResource(R.string.cloud_start_sync)
                    } else {
                        stringResource(R.string.cloud_up_to_date_btn)
                    }
                )
            }
        }
        is CloudSyncStatus.Waiting -> {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cloud_sync_now_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_start_sync))
            }
        }
        is CloudSyncStatus.Failed -> {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cloud_retry_failed_btn"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_retry_failed_action))
            }
        }
        is CloudSyncStatus.NotConnected -> {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cloud_connect_drive_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_connect_drive))
            }
        }
        is CloudSyncStatus.TokenExpired -> {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cloud_sign_in_again_btn"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_sign_in_again))
            }
        }
    }
}

// ==========================================
// C. Offline and Error Banner
// ==========================================
@Composable
fun CloudOfflineErrorBanner(
    isOffline: Boolean,
    isTokenExpired: Boolean,
    isDriveQuotaFull: Boolean,
    onSignInAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isOffline && !isTokenExpired && !isDriveQuotaFull) return

    val (bg, iconColor, textRes) = when {
        isTokenExpired -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
            MaterialTheme.colorScheme.error,
            R.string.cloud_banner_token_expired
        )
        isDriveQuotaFull -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f),
            MaterialTheme.colorScheme.tertiary,
            R.string.cloud_banner_quota_full
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            R.string.cloud_banner_offline
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cloud_offline_error_banner"),
        shape = RoundedCornerShape(16.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    isTokenExpired -> Icons.Filled.ErrorOutline
                    isDriveQuotaFull -> Icons.Filled.Warning
                    else -> Icons.Filled.WifiOff
                },
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(textRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isTokenExpired) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onSignInAgain,
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_sign_in_again),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// D. Sync Settings Card
// ==========================================
@Composable
fun CloudSyncSettingsCard(
    autoSyncEnabled: Boolean,
    wifiOnlySync: Boolean,
    isSignedIn: Boolean = true,
    onSetAutoSync: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(modifier = modifier.testTag("cloud_sync_settings_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.cloud_sync_settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (!isSignedIn) {
                Text(
                    text = stringResource(R.string.cloud_sync_settings_disabled_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.cloud_auto_sync),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.cloud_auto_sync_caption),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoSyncEnabled,
                    onCheckedChange = onSetAutoSync,
                    enabled = isSignedIn,
                    modifier = Modifier.testTag("cloud_auto_sync_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.cloud_wifi_only),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.cloud_wifi_only_caption),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = wifiOnlySync,
                    onCheckedChange = onSetWifiOnly,
                    enabled = isSignedIn,
                    modifier = Modifier.testTag("cloud_wifi_only_switch")
                )
            }
        }
    }
}

// ==========================================
// E. Google Drive Storage Card
// ==========================================
@Composable
fun CloudGoogleDriveStorageCard(
    isSignedIn: Boolean,
    usedBytes: Long,
    limitBytes: Long?,
    folderFileCount: Int,
    folderSizeBytes: Long,
    modifier: Modifier = Modifier
) {
    SectionCard(modifier = modifier.testTag("cloud_drive_storage_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cloud_drive_storage_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (isSignedIn && usedBytes > 0L) {
                    val limitStr = limitBytes?.let { formatFileSize(it) } ?: "∞"
                    Text(
                        text = "${formatFileSize(usedBytes)} / $limitStr",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!isSignedIn) {
                Text(
                    text = stringResource(R.string.cloud_not_connected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (limitBytes != null && limitBytes > 0L) {
                    val ratio = (usedBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                Text(
                    text = stringResource(R.string.cloud_drive_quota_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // PDF Library folder metrics line
                Text(
                    text = stringResource(
                        R.string.cloud_drive_folder_metrics,
                        folderFileCount,
                        formatFileSize(folderSizeBytes)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

// ==========================================
// F. App Local Storage Card
// ==========================================
@Composable
fun CloudAppStorageCard(
    totalLocalBytes: Long,
    cacheLimitBytes: Long,
    onOpenStorageDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier
            .testTag("cloud_app_storage_card")
            .clickable { onOpenStorageDetails() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cloud_app_storage_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatFileSize(totalLocalBytes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val ratio = (totalLocalBytes.toFloat() / cacheLimitBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cloud_app_storage_tap_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ==========================================
// G. Sync Queue Section
// ==========================================
@Composable
fun CloudSyncQueueSection(
    items: List<SyncQueueItem>,
    selectedFilter: SyncQueueFilter,
    isSignedIn: Boolean = true,
    onSelectFilter: (SyncQueueFilter) -> Unit,
    onRetryItem: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onItemClick: (SyncQueueItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val failedCount = items.count { it.status == com.example.domain.model.QueueStatus.FAILED }
    val displayedItems = items.take(50)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${stringResource(R.string.cloud_queue_title)} (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (failedCount > 0) {
                TextButton(
                    onClick = onRetryAllFailed,
                    modifier = Modifier.testTag("cloud_retry_all_failed_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.cloud_retry_all))
                }
            }
        }

        // Filter chips: All, Pending, Failed, Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SyncQueueFilter.entries.forEach { filter ->
                val label = when (filter) {
                    SyncQueueFilter.ALL -> stringResource(R.string.cloud_queue_filter_all)
                    SyncQueueFilter.PENDING -> stringResource(R.string.cloud_queue_filter_pending)
                    SyncQueueFilter.FAILED -> stringResource(R.string.cloud_queue_filter_failed)
                    SyncQueueFilter.DONE -> stringResource(R.string.cloud_queue_filter_done)
                }
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        if (displayedItems.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (selectedFilter) {
                            SyncQueueFilter.ALL -> stringResource(R.string.cloud_queue_empty_all)
                            SyncQueueFilter.PENDING -> stringResource(R.string.cloud_queue_empty_pending)
                            SyncQueueFilter.FAILED -> stringResource(R.string.cloud_queue_empty_failed)
                            SyncQueueFilter.DONE -> stringResource(R.string.cloud_queue_empty_done)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            displayedItems.forEach { item ->
                SyncQueueRow(
                    item = item,
                    onRetry = { onRetryItem(item.id) },
                    onClick = { onItemClick(item) }
                )
            }

            if (items.size > 50) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_queue_more_items, items.size - 50),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncQueueRow(
    item: SyncQueueItem,
    onRetry: () -> Unit,
    onClick: () -> Unit
) {
    SectionCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        containerColor = if (item.status == com.example.domain.model.QueueStatus.FAILED) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (item.status) {
                    com.example.domain.model.QueueStatus.FAILED -> Icons.Filled.ErrorOutline
                    com.example.domain.model.QueueStatus.COMPLETED -> Icons.Filled.CloudDone
                    else -> Icons.Filled.Sync
                },
                contentDescription = null,
                tint = if (item.status == com.example.domain.model.QueueStatus.FAILED) {
                    SyncFailedRed
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileTitle ?: item.fileId,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.operation.name} • ${item.status.name}" +
                        if (item.retryCount > 0) " (Retry #${item.retryCount})" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (item.status == com.example.domain.model.QueueStatus.FAILED) {
                    val reason = item.lastError ?: stringResource(R.string.cloud_error_generic)
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (item.status == com.example.domain.model.QueueStatus.FAILED) {
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = onRetry) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cloud_retry),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

// ==========================================
// H. Activity Log Preview Card
// ==========================================
@Composable
fun CloudActivityLogPreviewCard(
    recentLogs: List<ActivityLogEntry>,
    language: AppLanguage,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(modifier = modifier.testTag("cloud_activity_preview_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cloud_activity_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = onViewAll,
                    modifier = Modifier.testTag("cloud_activity_view_all_btn")
                ) {
                    Text(stringResource(R.string.cloud_activity_view_all))
                }
            }

            if (recentLogs.isEmpty()) {
                Text(
                    text = stringResource(R.string.cloud_activity_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                recentLogs.take(3).forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatActivityMessage(entry),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatRelativeLogTime(entry.createdAt, language),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// I. Sign Out Section
// ==========================================
@Composable
fun CloudSignOutSection(
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(modifier = modifier.testTag("cloud_sign_out_card")) {
        OutlinedButton(
            onClick = onSignOutClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("cloud_sign_out_btn"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            )
        ) {
            Text(
                text = stringResource(R.string.cloud_sign_out),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ==========================================
// Dialogs: Sign Out, Disconnect, Allow Mobile
// ==========================================
@Composable
fun CloudSignOutDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cloud_dialog_sign_out_title)) },
        text = { Text(stringResource(R.string.cloud_dialog_sign_out_message)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.cloud_sign_out))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun CloudDisconnectDriveDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cloud_dialog_disconnect_title)) },
        text = { Text(stringResource(R.string.cloud_dialog_disconnect_message)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.cloud_disconnect_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun CloudAllowMobileDataDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cloud_dialog_mobile_data_title)) },
        text = { Text(stringResource(R.string.cloud_dialog_mobile_data_message)) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.cloud_allow_mobile_data_once))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

// ==========================================
// Helpers for Formatted Dates & Logs
// ==========================================
fun formatConnectedSince(timestamp: Long, language: AppLanguage): String {
    val locale = if (language == AppLanguage.BENGALI) Locale("bn") else Locale.ENGLISH
    val fmt = SimpleDateFormat("dd MMM yyyy", locale)
    val dateStr = fmt.format(Date(timestamp))
    return if (language == AppLanguage.BENGALI) {
        "সংযুক্ত: $dateStr"
    } else {
        "Connected since $dateStr"
    }
}

fun formatRelativeSyncTime(timestamp: Long?, language: AppLanguage): String {
    if (timestamp == null || timestamp <= 0L) {
        return if (language == AppLanguage.BENGALI) "এখনও সিঙ্ক করা হয়নি" else "Never synced"
    }
    val now = Calendar.getInstance()
    val syncCal = Calendar.getInstance().apply { timeInMillis = timestamp }

    val locale = if (language == AppLanguage.BENGALI) Locale("bn") else Locale.ENGLISH
    val timeFmt = SimpleDateFormat("hh:mm a", locale)
    val dateFmt = SimpleDateFormat("dd MMM, hh:mm a", locale)

    val isToday = now.get(Calendar.YEAR) == syncCal.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == syncCal.get(Calendar.DAY_OF_YEAR)

    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = yesterday.get(Calendar.YEAR) == syncCal.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == syncCal.get(Calendar.DAY_OF_YEAR)

    return when {
        isToday -> {
            val t = timeFmt.format(Date(timestamp))
            if (language == AppLanguage.BENGALI) "সর্বশেষ সিঙ্ক: আজ $t" else "Last synced today at $t"
        }
        isYesterday -> {
            val t = timeFmt.format(Date(timestamp))
            if (language == AppLanguage.BENGALI) "সর্বশেষ সিঙ্ক: গতকাল $t" else "Last synced yesterday at $t"
        }
        else -> {
            val d = dateFmt.format(Date(timestamp))
            if (language == AppLanguage.BENGALI) "সর্বশেষ সিঙ্ক: $d" else "Last synced $d"
        }
    }
}

fun formatRelativeLogTime(timestamp: Long, language: AppLanguage): String {
    val now = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val locale = if (language == AppLanguage.BENGALI) Locale("bn") else Locale.ENGLISH
    val timeFmt = SimpleDateFormat("hh:mm a", locale)
    val dateFmt = SimpleDateFormat("dd MMM", locale)

    val isToday = now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = yesterday.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)

    return when {
        isToday -> timeFmt.format(Date(timestamp))
        isYesterday -> if (language == AppLanguage.BENGALI) "গতকাল" else "Yesterday"
        else -> dateFmt.format(Date(timestamp))
    }
}

@Composable
fun formatActivityMessage(entry: ActivityLogEntry): String {
    val title = entry.fileTitle
    return when (entry.type) {
        ActivityLogType.SYNC_STARTED -> stringResource(R.string.activity_log_sync_started)
        ActivityLogType.SYNC_FINISHED -> stringResource(R.string.activity_log_sync_finished)
        ActivityLogType.UPLOAD_SUCCESS -> if (!title.isNullOrBlank()) {
            stringResource(R.string.activity_log_upload_success, title)
        } else {
            stringResource(R.string.activity_log_upload_success_generic)
        }
        ActivityLogType.UPLOAD_FAILED -> if (!title.isNullOrBlank()) {
            stringResource(R.string.activity_log_upload_failed, title)
        } else {
            stringResource(R.string.activity_log_upload_failed_generic)
        }
        ActivityLogType.DELETION_FROM_DRIVE -> if (!title.isNullOrBlank()) {
            stringResource(R.string.activity_log_deletion_from_drive, title)
        } else {
            stringResource(R.string.activity_log_deletion_from_drive_generic)
        }
        ActivityLogType.SIGN_IN -> stringResource(R.string.activity_log_sign_in)
        ActivityLogType.SIGN_OUT -> stringResource(R.string.activity_log_sign_out)
        ActivityLogType.DISCONNECT -> stringResource(R.string.activity_log_disconnect)
        ActivityLogType.TOKEN_EXPIRED -> stringResource(R.string.activity_log_token_expired)
        ActivityLogType.CACHE_CLEARED -> stringResource(R.string.activity_log_cache_cleared)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncQueueItemDetailsBottomSheet(
    item: SyncQueueItem,
    onDismiss: () -> Unit,
    onRetry: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.cloud_queue_item_details_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = item.fileTitle ?: item.fileId,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.cloud_queue_item_operation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.operation.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.cloud_queue_item_status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.status.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.status == com.example.domain.model.QueueStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            if (item.retryCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.cloud_queue_item_retry_count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${item.retryCount}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (item.status == com.example.domain.model.QueueStatus.FAILED && !item.lastError.isNullOrBlank()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cloud_queue_item_failure_reason),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = item.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.cloud_retry))
                }
            }
        }
    }
}

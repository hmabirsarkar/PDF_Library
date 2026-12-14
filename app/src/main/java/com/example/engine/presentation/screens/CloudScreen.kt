package com.example.presentation.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.SyncQueueFilter
import com.example.domain.model.SyncQueueItem
import com.example.presentation.components.AppHeader
import com.example.presentation.components.CloudAccountCard
import com.example.presentation.components.CloudActivityLogPreviewCard
import com.example.presentation.components.CloudAllowMobileDataDialog
import com.example.presentation.components.CloudAppStorageCard
import com.example.presentation.components.CloudDisconnectDriveDialog
import com.example.presentation.components.CloudGoogleDriveStorageCard
import com.example.presentation.components.CloudOfflineErrorBanner
import com.example.presentation.components.CloudSignOutDialog
import com.example.presentation.components.CloudSignOutSection
import com.example.presentation.components.CloudSyncQueueSection
import com.example.presentation.components.CloudSyncSettingsCard
import com.example.presentation.components.CloudSyncStatusCard
import com.example.presentation.components.PdfFileDetailsBottomSheet
import com.example.presentation.components.SectionCard
import com.example.presentation.components.SyncQueueItemDetailsBottomSheet
import com.example.presentation.viewmodel.CloudUiState

/**
 * Rebuilt Google Drive Cloud screen conforming to M3 SectionCard layout:
 * - Offline / Error Banners
 * - Account Card with Coil Avatar & Account Details trigger
 * - Prominent Sync Status Card with dynamic status badges & actions
 * - Sync Settings (15-min background sync & Wi-Fi only)
 * - Dual Storage Cards (Google Drive vs App Local Breakdown)
 * - 4-tab Sync Queue with retry reasons & pagination
 * - 30-day Activity Log preview & View All action
 * - Safe Sign Out & Disconnect Drive confirmations
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudScreen(
    uiState: CloudUiState,
    onConnectDrive: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onSignOut: () -> Unit,
    onSetAutoSync: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onPrimaryStatusAction: () -> Unit,
    onSelectQueueFilter: (SyncQueueFilter) -> Unit,
    onRetryItem: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onQueueItemClick: (SyncQueueItem) -> Unit,
    onOpenAccountDetails: () -> Unit,
    onOpenActivityLog: () -> Unit,
    onOpenStorageDetails: () -> Unit,
    onRefreshAll: () -> Unit,
    onRequestSignOut: () -> Unit,
    onDismissSignOut: () -> Unit,
    onRequestDisconnectDrive: () -> Unit,
    onDismissDisconnectDrive: () -> Unit,
    onAllowMobileDataOnce: () -> Unit,
    onDismissAllowMobileData: () -> Unit,
    onDismissFileDetails: () -> Unit,
    onDismissQueueItemDetails: () -> Unit = {},
    onBackToHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBackToHome != null) {
        BackHandler {
            onBackToHome()
        }
    }

    Scaffold(
        modifier = modifier.testTag("cloud_screen"),
        topBar = {
            AppHeader(
                title = stringResource(R.string.cloud_title),
                showBack = false
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefreshAll,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // A. Account Card or Not Connected Banner Card
                item {
                    if (uiState.account.isSignedIn) {
                        CloudAccountCard(
                            account = uiState.account,
                            language = uiState.settings.language,
                            onOpenAccountDetails = onOpenAccountDetails,
                            onSwitchAccount = onSwitchAccount,
                            onDisconnectDrive = onRequestDisconnectDrive
                        )
                    } else {
                        SectionCard(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.testTag("cloud_connect_promo_card")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.cloud_connect_drive_banner_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = stringResource(R.string.cloud_connect_drive_banner_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = onConnectDrive,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("cloud_connect_drive_main_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(R.string.cloud_connect_drive))
                                }
                            }
                        }
                    }
                }

                // Offline / Error Banner (shown above Sync status only when offline, token expired, or quota full)
                item {
                    CloudOfflineErrorBanner(
                        isOffline = uiState.isOffline,
                        isTokenExpired = uiState.isTokenExpired,
                        isDriveQuotaFull = uiState.isDriveQuotaFull,
                        onSignInAgain = onConnectDrive
                    )
                }

                // B. Prominent Sync Status Card
                item {
                    CloudSyncStatusCard(
                        status = uiState.syncStatus,
                        pendingCount = uiState.pendingCount,
                        language = uiState.settings.language,
                        onPrimaryAction = {
                            if (uiState.account.isSignedIn) {
                                onPrimaryStatusAction()
                            } else {
                                onConnectDrive()
                            }
                        }
                    )
                }

                // D. Sync Settings Card
                item {
                    CloudSyncSettingsCard(
                        autoSyncEnabled = uiState.settings.autoSyncEnabled,
                        wifiOnlySync = uiState.settings.wifiOnlySync,
                        isSignedIn = uiState.account.isSignedIn,
                        onSetAutoSync = onSetAutoSync,
                        onSetWifiOnly = onSetWifiOnly
                    )
                }

                // E. Google Drive Storage Card
                item {
                    val quota = uiState.driveQuota
                    val (used, limit) = when (quota) {
                        is DriveQuotaResult.Loaded -> quota.usedBytes to quota.limitBytes
                        else -> 0L to null
                    }
                    CloudGoogleDriveStorageCard(
                        isSignedIn = uiState.account.isSignedIn && uiState.account.hasDriveAccess,
                        usedBytes = used,
                        limitBytes = limit,
                        folderFileCount = uiState.driveFolderFileCount,
                        folderSizeBytes = uiState.driveFolderSizeBytes
                    )
                }

                // F. App Local Storage Card
                item {
                    CloudAppStorageCard(
                        totalLocalBytes = uiState.appStorageTotalLocalBytes,
                        cacheLimitBytes = uiState.settings.cacheLimitBytes,
                        onOpenStorageDetails = onOpenStorageDetails
                    )
                }

                // G. Sync Queue Section
                item {
                    CloudSyncQueueSection(
                        items = uiState.filteredQueueItems,
                        selectedFilter = uiState.selectedQueueFilter,
                        isSignedIn = uiState.account.isSignedIn,
                        onSelectFilter = onSelectQueueFilter,
                        onRetryItem = onRetryItem,
                        onRetryAllFailed = onRetryAllFailed,
                        onItemClick = onQueueItemClick
                    )
                }

                // H. Activity Log Preview
                item {
                    CloudActivityLogPreviewCard(
                        recentLogs = uiState.recentActivityLogs,
                        language = uiState.settings.language,
                        onViewAll = onOpenActivityLog
                    )
                }

                // I. Sign Out Section (only if signed in)
                if (uiState.account.isSignedIn) {
                    item {
                        CloudSignOutSection(onSignOutClick = onRequestSignOut)
                    }
                }
            }
        }
    }

    // Dialogs
    if (uiState.showSignOutDialog) {
        CloudSignOutDialog(
            onConfirm = onSignOut,
            onDismiss = onDismissSignOut
        )
    }

    if (uiState.showDisconnectDriveDialog) {
        CloudDisconnectDriveDialog(
            onConfirm = onDisconnectDrive,
            onDismiss = onDismissDisconnectDrive
        )
    }

    if (uiState.showAllowMobileDataDialog) {
        CloudAllowMobileDataDialog(
            onConfirm = onAllowMobileDataOnce,
            onDismiss = onDismissAllowMobileData
        )
    }

    // File Details Bottom Sheet
    uiState.selectedFileForDetails?.let { file ->
        PdfFileDetailsBottomSheet(
            file = file,
            onDismiss = onDismissFileDetails,
            onRenameClick = { onDismissFileDetails() },
            onToggleFavorite = { onDismissFileDetails() },
            onSetKeepOffline = { _, _ -> onDismissFileDetails() },
            onMoveClick = { onDismissFileDetails() },
            onShareClick = { onDismissFileDetails() },
            onDeleteClick = { onDismissFileDetails() }
        )
    }

    // Sync Queue Item Details Bottom Sheet
    uiState.selectedQueueItem?.let { queueItem ->
        SyncQueueItemDetailsBottomSheet(
            item = queueItem,
            onDismiss = onDismissQueueItemDetails,
            onRetry = {
                onRetryItem(queueItem.id)
                onDismissQueueItemDetails()
            }
        )
    }
}

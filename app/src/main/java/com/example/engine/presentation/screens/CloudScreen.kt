package com.example.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.presentation.components.AppHeader
import com.example.presentation.components.SectionCard
import com.example.presentation.components.formatFileSize
import com.example.presentation.viewmodel.CloudUiState
import com.example.ui.theme.SyncFailedRed

/**
 * Cloud Services screen: Google Drive connection, Auto Sync & Wi-Fi only toggles,
 * Storage metrics (Local vs Drive), manual Sync Now, and Failed retry queue.
 */
@Composable
fun CloudScreen(
    uiState: CloudUiState,
    onConnectDrive: () -> Unit,
    onSignOut: () -> Unit,
    onSetAutoSync: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRetryItem: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onBackToHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBackToHome != null) {
        BackHandler {
            onBackToHome()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            AppHeader(
                title = stringResource(R.string.cloud_title),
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
            item {
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (uiState.account.isSignedIn) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.account.isSignedIn) {
                                        stringResource(
                                            R.string.cloud_connected_as,
                                            uiState.account.email.orEmpty()
                                        )
                                    } else {
                                        stringResource(R.string.cloud_not_connected)
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (uiState.account.isSignedIn && uiState.account.hasDriveAccess) {
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !uiState.isSyncing,
                                    modifier = Modifier.testTag("cloud_sync_now_btn")
                                ) {
                                    if (uiState.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.cloud_start_sync))
                                }
                                OutlinedButton(onClick = onSignOut) {
                                    Text(stringResource(R.string.cloud_disconnect))
                                }
                            } else {
                                Button(
                                    onClick = onConnectDrive,
                                    modifier = Modifier.testTag("cloud_connect_drive_btn")
                                ) {
                                    Text(stringResource(R.string.cloud_connect_drive))
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_auto_sync),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = uiState.settings.autoSyncEnabled,
                            onCheckedChange = onSetAutoSync
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_wifi_only),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = uiState.settings.wifiOnlySync,
                            onCheckedChange = onSetWifiOnly
                        )
                    }
                }
            }

            uiState.storageStats?.let { stats ->
                item {
                    SectionCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.cloud_storage_usage),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stringResource(R.string.cloud_local_storage))
                                Text(
                                    text = formatFileSize(stats.totalLocalBytes),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            val cacheRatio = (stats.localCacheBytes.toFloat() /
                                uiState.settings.cacheLimitBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { cacheRatio },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stringResource(R.string.cloud_drive_storage))
                                Text(
                                    text = formatFileSize(stats.driveUsageBytes),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.failedItems.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_queue_failed),
                            style = MaterialTheme.typography.titleMedium,
                            color = SyncFailedRed
                        )
                        FilledTonalButton(onClick = onRetryAllFailed) {
                            Text(stringResource(R.string.cloud_retry_all))
                        }
                    }
                }

                items(uiState.failedItems, key = { it.id }) { item ->
                    SectionCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = SyncFailedRed
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = uiState.fileTitles[item.fileId] ?: item.operation.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = item.lastError ?: item.operation.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(onClick = { onRetryItem(item.id) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.cloud_retry))
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.cloud_queue_pending),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (uiState.pendingItems.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.cloud_queue_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(uiState.pendingItems, key = { it.id }) { item ->
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.padding(start = 12.dp)) {
                                Text(
                                    text = uiState.fileTitles[item.fileId] ?: item.fileId,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${item.operation.name} • ${item.status.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

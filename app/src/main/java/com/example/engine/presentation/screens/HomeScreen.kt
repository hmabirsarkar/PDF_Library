package com.example.presentation.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.PdfFile
import com.example.presentation.components.AppHeader
import com.example.presentation.components.EmptyState
import com.example.presentation.components.PdfListItemCard
import com.example.presentation.viewmodel.HomeUiState

/**
 * Home dashboard with live filename/text search, Google Drive sync banner,
 * Quick Access actions, and recent PDFs.
 */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onSearchQueryChange: (String) -> Unit,
    onLocalImportClick: () -> Unit,
    onGoogleDriveClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onOpenPdf: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            AppHeader(
                title = stringResource(R.string.nav_home),
                showBack = false
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_field"),
                    placeholder = { Text(stringResource(R.string.home_search_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.home_search_hint)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp)
                )
            }

            if (uiState.searchQuery.isNotBlank()) {
                items(uiState.searchResults, key = { it.id }) { pdf ->
                    PdfListItemCard(
                        file = pdf,
                        onClick = { onOpenPdf(pdf.id) },
                        onToggleFavorite = {},
                        onMoreClick = { onOpenPdf(pdf.id) }
                    )
                }
                if (uiState.searchResults.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.Search,
                            title = stringResource(R.string.home_empty_title),
                            message = stringResource(R.string.home_empty_subtitle)
                        )
                    }
                }
            } else {
                item {
                    SyncStatusBanner(
                        isConnected = uiState.account.isSignedIn && uiState.account.hasDriveAccess,
                        pendingCount = uiState.pendingSyncCount,
                        isSyncing = uiState.isSyncing,
                        onActionClick = {
                            if (uiState.account.isSignedIn && uiState.account.hasDriveAccess) {
                                onSyncNowClick()
                            } else {
                                onGoogleDriveClick()
                            }
                        }
                    )
                }

                item {
                    Text(
                        text = stringResource(R.string.home_quick_access),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickAccessTile(
                            title = stringResource(R.string.home_local_import),
                            icon = Icons.Filled.FolderOpen,
                            onClick = onLocalImportClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_local_import_card")
                        )
                        QuickAccessTile(
                            title = stringResource(R.string.home_google_drive),
                            icon = Icons.Filled.CloudDone,
                            onClick = onGoogleDriveClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_google_drive_card")
                        )
                    }
                }

                if (uiState.favoriteFiles.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.home_favorites),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(uiState.favoriteFiles, key = { it.id }) { fav ->
                                FavoriteChipCard(file = fav, onClick = { onOpenPdf(fav.id) })
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.home_recent_files),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (uiState.recentFiles.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.PictureAsPdf,
                            title = stringResource(R.string.home_empty_title),
                            message = stringResource(R.string.home_empty_subtitle),
                            actionLabel = stringResource(R.string.home_local_import),
                            onActionClick = onLocalImportClick
                        )
                    }
                } else {
                    items(uiState.recentFiles, key = { it.id }) { file ->
                        PdfListItemCard(
                            file = file,
                            onClick = { onOpenPdf(file.id) },
                            onToggleFavorite = {},
                            onMoreClick = { onOpenPdf(file.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStatusBanner(
    isConnected: Boolean,
    pendingCount: Int,
    isSyncing: Boolean,
    onActionClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isConnected) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isConnected) {
                            stringResource(R.string.home_sync_banner_connected, pendingCount)
                        } else {
                            stringResource(R.string.home_sync_banner_disconnected)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = onActionClick,
                    enabled = !isSyncing,
                    modifier = Modifier.testTag("home_sync_banner_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isConnected) {
                            stringResource(R.string.home_sync_now)
                        } else {
                            stringResource(R.string.home_google_drive)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAccessTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(92.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FavoriteChipCard(file: PdfFile, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .width(156.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = file.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.page_number_label, file.lastReadPage + 1),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

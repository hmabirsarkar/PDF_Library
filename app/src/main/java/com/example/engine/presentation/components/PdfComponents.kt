package com.example.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Folder
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.domain.model.SyncState
import com.example.engine.ThumbnailLoadState
import com.example.ui.theme.SyncFailedRed
import com.example.ui.theme.SyncPendingAmber
import com.example.ui.theme.SyncSuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatShortDate(millis: Long): String {
    val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    return sdf.format(Date(millis))
}

@Composable
fun syncStateLabel(file: PdfFile): String = when {
    !file.hasLocalCopy && !file.driveId.isNullOrBlank() -> stringResource(R.string.sync_status_drive_only)
    file.syncState == SyncState.SYNCED && !file.driveId.isNullOrBlank() -> stringResource(R.string.sync_status_synced)
    file.syncState == SyncState.UPLOADING -> stringResource(R.string.sync_state_uploading)
    file.syncState == SyncState.FAILED -> stringResource(R.string.sync_status_failed)
    file.syncState == SyncState.DRIVE_DELETED -> stringResource(R.string.sync_state_drive_deleted)
    else -> stringResource(R.string.sync_status_pending)
}

@Composable
fun SyncStatusIcon(
    file: PdfFile,
    modifier: Modifier = Modifier
) {
    val (icon, tint, desc) = when {
        !file.hasLocalCopy && !file.driveId.isNullOrBlank() -> Triple(
            Icons.Filled.CloudQueue,
            MaterialTheme.colorScheme.primary,
            stringResource(R.string.sync_status_drive_only)
        )
        file.syncState == SyncState.SYNCED && !file.driveId.isNullOrBlank() -> Triple(
            Icons.Filled.CloudDone,
            SyncSuccessGreen,
            stringResource(R.string.sync_status_synced)
        )
        file.syncState == SyncState.FAILED -> Triple(
            Icons.Filled.ErrorOutline,
            SyncFailedRed,
            stringResource(R.string.sync_status_failed)
        )
        else -> Triple(
            Icons.Filled.Sync,
            SyncPendingAmber,
            stringResource(R.string.sync_status_pending)
        )
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = modifier.size(18.dp)
    )
}

@Composable
fun PdfThumbnailBox(
    file: PdfFile,
    loadThumbnail: suspend (PdfFile) -> ThumbnailLoadState,
    modifier: Modifier = Modifier,
    fallbackIconSize: androidx.compose.ui.unit.Dp = 28.dp
) {
    val thumbState by produceState<ThumbnailLoadState>(
        initialValue = ThumbnailLoadState.Loading,
        key1 = file.id,
        key2 = file.updatedAt,
        key3 = file.thumbnailPath
    ) {
        value = loadThumbnail(file)
    }

    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        when (val state = thumbState) {
            is ThumbnailLoadState.Loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                )
            }
            is ThumbnailLoadState.Ready -> {
                Image(
                    bitmap = state.bitmap.asImageBitmap(),
                    contentDescription = file.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            is ThumbnailLoadState.Failed -> {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = file.title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(fallbackIconSize)
                )
                if (file.hasPassword) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(3.dp)
                                .size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfListItemCard(
    file: PdfFile,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit,
    loadThumbnail: suspend (PdfFile) -> ThumbnailLoadState = { ThumbnailLoadState.Failed },
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pdf_list_card_${file.id}")
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.medium
                    )
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(22.dp)
                )
            }

            PdfThumbnailBox(
                file = file,
                loadThumbnail = loadThumbnail,
                fallbackIconSize = 26.dp,
                modifier = Modifier
                    .width(52.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(10.dp))
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SyncStatusIcon(file = file)
                    Text(
                        text = "${formatFileSize(file.sizeBytes)} • ${formatShortDate(file.updatedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!selectionMode) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("fav_btn_${file.id}")
                ) {
                    Icon(
                        imageVector = if (file.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.library_favorite),
                        tint = if (file.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("more_btn_${file.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.reader_tool_more),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfGridItemCard(
    file: PdfFile,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit,
    loadThumbnail: suspend (PdfFile) -> ThumbnailLoadState = { ThumbnailLoadState.Failed },
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pdf_grid_card_${file.id}")
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.medium
                    )
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                PdfThumbnailBox(
                    file = file,
                    loadThumbnail = loadThumbnail,
                    fallbackIconSize = 40.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                ) {
                    SyncStatusIcon(
                        file = file,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                if (selectionMode) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(2.dp)
                                .size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = file.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${formatFileSize(file.sizeBytes)} • ${formatShortDate(file.updatedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!selectionMode) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (file.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.library_favorite),
                            tint = if (file.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.reader_tool_more),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SortOrderDropdownMenu(
    expanded: Boolean,
    currentOrder: SortOrder,
    onDismiss: () -> Unit,
    onSelectOrder: (SortOrder) -> Unit
) {
    val options = listOf(
        SortOrder.NAME_ASC to R.string.sort_name_asc,
        SortOrder.NAME_DESC to R.string.sort_name_desc,
        SortOrder.DATE_DESC to R.string.sort_date_desc,
        SortOrder.DATE_ASC to R.string.sort_date_asc,
        SortOrder.SIZE_DESC to R.string.sort_size_desc,
        SortOrder.SIZE_ASC to R.string.sort_size_asc
    )
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        options.forEach { (order, labelRes) ->
            DropdownMenuItem(
                text = { Text(stringResource(labelRes)) },
                trailingIcon = if (order == currentOrder) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else null,
                onClick = {
                    onSelectOrder(order)
                    onDismiss()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfFileDetailsBottomSheet(
    file: PdfFile,
    onDismiss: () -> Unit,
    onRenameClick: (PdfFile) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetKeepOffline: (String, Boolean) -> Unit,
    onMoveClick: (PdfFile) -> Unit,
    onShareClick: (PdfFile) -> Unit,
    onDeleteClick: (String) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = file.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FileDetailRow(stringResource(R.string.file_details_size), formatFileSize(file.sizeBytes))
                    FileDetailRow(stringResource(R.string.file_details_pages), "${file.pageCount}")
                    FileDetailRow(stringResource(R.string.file_details_created), formatShortDate(file.createdAt))
                    FileDetailRow(stringResource(R.string.file_details_updated), formatShortDate(file.updatedAt))
                    FileDetailRow(stringResource(R.string.file_details_sync), syncStateLabel(file))
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            ListItem(
                headlineContent = { Text(stringResource(R.string.library_rename)) },
                leadingContent = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    onRenameClick(file)
                }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_favorite)) },
                leadingContent = {
                    Icon(
                        if (file.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (file.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingContent = {
                    Switch(
                        checked = file.isFavorite,
                        onCheckedChange = {
                            onToggleFavorite(file.id)
                            onDismiss()
                        }
                    )
                }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_keep_offline)) },
                leadingContent = { Icon(Icons.Filled.OfflinePin, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = file.isOffline,
                        onCheckedChange = { checked ->
                            onSetKeepOffline(file.id, checked)
                            onDismiss()
                        }
                    )
                }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_move)) },
                leadingContent = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    onMoveClick(file)
                }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_share)) },
                leadingContent = { Icon(Icons.Filled.Share, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    onShareClick(file)
                }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_move_to_trash)) },
                leadingContent = {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                modifier = Modifier.clickable {
                    onDismiss()
                    onDeleteClick(file.id)
                }
            )
        }
    }
}

@Composable
private fun FileDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun RenamePdfDialog(
    initialTitle: String,
    existingSiblingTitles: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialTitle) { mutableStateOf(initialTitle) }
    val trimmed = name.trim()
    val normalizedCandidate = if (trimmed.endsWith(".pdf", ignoreCase = true)) {
        trimmed.lowercase()
    } else {
        "${trimmed.lowercase()}.pdf"
    }
    val errorMsg = when {
        trimmed.isEmpty() -> stringResource(R.string.file_rename_empty_error)
        normalizedCandidate != initialTitle.trim().lowercase() &&
            normalizedCandidate in existingSiblingTitles -> stringResource(R.string.file_rename_duplicate_error)
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.file_rename_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.file_rename_hint)) },
                    singleLine = true,
                    isError = errorMsg != null,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmed) },
                enabled = errorMsg == null
            ) {
                Text(stringResource(R.string.reader_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
fun DuplicatePdfDialog(
    existingTitle: String,
    onImportAnyway: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.duplicate_pdf_title)) },
        text = { Text(stringResource(R.string.duplicate_pdf_message, existingTitle)) },
        confirmButton = {
            Button(
                onClick = onImportAnyway,
                modifier = Modifier.testTag("duplicate_import_anyway_btn")
            ) {
                Text(stringResource(R.string.duplicate_import_anyway))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("duplicate_cancel_btn")
            ) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
fun MoveToFolderDialog(
    folders: List<Folder>,
    onSelectFolder: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_move)) },
        text = {
            Column {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.library_root_folder)) },
                    leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onSelectFolder(null)
                        onDismiss()
                    }
                )
                folders.forEach { folder ->
                    ListItem(
                        headlineContent = { Text(folder.name) },
                        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        modifier = Modifier.clickable {
                            onSelectFolder(folder.id)
                            onDismiss()
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        }
    )
}

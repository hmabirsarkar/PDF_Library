package com.example.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.TranslationModelStatus
import com.example.presentation.components.AppHeader
import com.example.presentation.components.SectionCard

/**
 * Tools & Vault hub providing access to Notes & Bookmarks, AES-256 Secure Folder,
 * 30-day Trash, and offline ML Kit translation models (English and Bengali).
 */
@Composable
fun ToolsScreen(
    isBengaliModelReady: Boolean = false,
    isDownloadingModel: Boolean = false,
    englishModelStatus: TranslationModelStatus = TranslationModelStatus.NOT_DOWNLOADED,
    bengaliModelStatus: TranslationModelStatus = if (isBengaliModelReady) {
        TranslationModelStatus.READY
    } else if (isDownloadingModel) {
        TranslationModelStatus.DOWNLOADING
    } else {
        TranslationModelStatus.NOT_DOWNLOADED
    },
    secureFileCount: Int = 0,
    onOpenNotesAndBookmarks: () -> Unit,
    onOpenSecureFolder: () -> Unit,
    onOpenTrash: () -> Unit,
    onDownloadBengaliModel: () -> Unit = {},
    onDownloadModel: (AppLanguage) -> Unit = { lang ->
        if (lang == AppLanguage.BENGALI) onDownloadBengaliModel()
    },
    onDeleteModel: (AppLanguage) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pendingDeleteModel by remember { mutableStateOf<AppLanguage?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            AppHeader(
                title = stringResource(R.string.tools_title),
                showBack = false
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ToolNavigationCard(
                    title = stringResource(R.string.tools_notes_bookmarks),
                    subtitle = stringResource(R.string.tools_notes_bookmarks_desc),
                    icon = Icons.Filled.Bookmarks,
                    onClick = onOpenNotesAndBookmarks,
                    modifier = Modifier.testTag("tools_notes_bookmarks_card")
                )
            }

            item {
                ToolNavigationCard(
                    title = stringResource(R.string.tools_secure_folder),
                    subtitle = stringResource(R.string.secure_folder_file_count, secureFileCount),
                    icon = Icons.Filled.Lock,
                    onClick = onOpenSecureFolder,
                    modifier = Modifier.testTag("tools_secure_folder_card")
                )
            }

            item {
                ToolNavigationCard(
                    title = stringResource(R.string.tools_trash),
                    subtitle = stringResource(R.string.tools_trash_desc),
                    icon = Icons.Filled.DeleteSweep,
                    onClick = onOpenTrash,
                    modifier = Modifier.testTag("tools_trash_card")
                )
            }

            item {
                SectionCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Translate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.tools_translation_models),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.tools_translation_models_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // English Model Row
                        TranslationModelRow(
                            name = stringResource(R.string.tools_model_english),
                            size = stringResource(R.string.tools_model_size_approx),
                            status = englishModelStatus,
                            onDownload = { onDownloadModel(AppLanguage.ENGLISH) },
                            onDelete = { pendingDeleteModel = AppLanguage.ENGLISH }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                        // Bengali Model Row
                        TranslationModelRow(
                            name = stringResource(R.string.tools_model_bengali),
                            size = stringResource(R.string.tools_model_size_approx),
                            status = bengaliModelStatus,
                            onDownload = { onDownloadModel(AppLanguage.BENGALI) },
                            onDelete = { pendingDeleteModel = AppLanguage.BENGALI }
                        )
                    }
                }
            }
        }
    }

    pendingDeleteModel?.let { modelToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteModel = null },
            title = { Text(stringResource(R.string.tools_model_delete_confirm_title)) },
            text = { Text(stringResource(R.string.tools_model_delete_confirm_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteModel(modelToDelete)
                        pendingDeleteModel = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.tools_model_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModel = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun TranslationModelRow(
    name: String,
    size: String,
    status: TranslationModelStatus,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = size,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when (status) {
                    TranslationModelStatus.READY -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.tools_model_status_ready),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    TranslationModelStatus.DOWNLOADING -> {
                        Text(
                            text = stringResource(R.string.tools_model_status_downloading),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    TranslationModelStatus.NOT_DOWNLOADED -> {
                        Text(
                            text = stringResource(R.string.tools_model_status_not_downloaded),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        when (status) {
            TranslationModelStatus.READY -> {
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_model_${name}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tools_model_delete))
                }
            }
            TranslationModelStatus.DOWNLOADING -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp
                )
            }
            TranslationModelStatus.NOT_DOWNLOADED -> {
                FilledTonalButton(
                    onClick = onDownload,
                    modifier = Modifier.testTag("download_model_${name}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tools_model_download))
                }
            }
        }
    }
}

@Composable
private fun ToolNavigationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

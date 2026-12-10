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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.presentation.components.AppHeader
import com.example.presentation.components.SectionCard

/**
 * Tools & Vault hub providing access to Notes & Bookmarks, AES-256 Secure Folder,
 * 30-day Trash, and offline ML Kit Bengali translation model management.
 */
@Composable
fun ToolsScreen(
    isBengaliModelReady: Boolean,
    isDownloadingModel: Boolean,
    secureFileCount: Int = 0,
    onOpenNotesAndBookmarks: () -> Unit,
    onOpenSecureFolder: () -> Unit,
    onOpenTrash: () -> Unit,
    onDownloadBengaliModel: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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

                        if (isBengaliModelReady) {
                            Text(
                                text = stringResource(R.string.tools_model_ready),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            FilledTonalButton(
                                onClick = onDownloadBengaliModel,
                                enabled = !isDownloadingModel
                            ) {
                                if (isDownloadingModel) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.tools_download_bn_model))
                            }
                        }
                    }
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

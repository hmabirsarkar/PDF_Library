package com.example.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.PdfFile
import com.example.presentation.components.AppHeader
import com.example.presentation.components.EmptyState
import com.example.presentation.components.SectionCard
import com.example.presentation.components.formatFileSize
import com.example.presentation.security.SecureScreenEffect
import com.example.presentation.viewmodel.SecureFolderUiState

/**
 * Secure Folder screen protecting AES-256-GCM encrypted PDFs with FLAG_SECURE.
 * Supports viewing (temp decryption), moving out (decrypt & return to library), and deleting.
 */
@Composable
fun SecureFolderScreen(
    uiState: SecureFolderUiState,
    onBack: () -> Unit,
    onImportEncrypted: () -> Unit,
    onOpenEncryptedPdf: (String) -> Unit,
    onMoveOutOfSecureFolder: (String) -> Unit,
    onDeleteEncryptedPdf: (String) -> Unit
) {
    SecureScreenEffect(enabled = true)

    var fileToMoveOut by remember { mutableStateOf<PdfFile?>(null) }

    Scaffold(
        topBar = {
            AppHeader(
                title = stringResource(R.string.secure_folder_title),
                showBack = true,
                onBackClick = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onImportEncrypted,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("secure_folder_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.secure_folder_import)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.noLockMethodWarning) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.lock_no_method_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.EnhancedEncryption,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.secure_folder_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (uiState.encryptedFiles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Filled.Lock,
                        title = stringResource(R.string.secure_folder_title),
                        message = stringResource(R.string.empty_secure_folder_desc),
                        actionLabel = stringResource(R.string.secure_folder_import),
                        onActionClick = onImportEncrypted
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.encryptedFiles, key = { it.id }) { file ->
                        SectionCard(
                            onClick = { onOpenEncryptedPdf(file.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = file.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatFileSize(file.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { fileToMoveOut = file },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("secure_folder_move_out_${file.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DriveFileMove,
                                        contentDescription = stringResource(R.string.secure_folder_move_out),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteEncryptedPdf(file.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("secure_folder_delete_${file.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.common_delete)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fileToMoveOut?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToMoveOut = null },
            title = {
                Text(
                    text = stringResource(R.string.secure_folder_move_out_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.secure_folder_move_out_message, target.title)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        fileToMoveOut = null
                        onMoveOutOfSecureFolder(target.id)
                    },
                    modifier = Modifier.testTag("secure_folder_move_out_confirm_btn")
                ) {
                    Text(stringResource(R.string.secure_folder_move_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToMoveOut = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

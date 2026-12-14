package com.example.presentation.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.domain.model.AppLanguage
import com.example.domain.model.AuthAccount
import com.example.domain.model.DriveQuotaResult
import com.example.presentation.components.AppHeader
import com.example.presentation.components.CloudDisconnectDriveDialog
import com.example.presentation.components.CloudGoogleDriveStorageCard
import com.example.presentation.components.CloudSignOutDialog
import com.example.presentation.components.SectionCard
import com.example.presentation.components.formatConnectedSince
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AccountDetailsScreen(
    account: AuthAccount,
    language: AppLanguage,
    driveQuota: DriveQuotaResult = DriveQuotaResult.NotConnected,
    folderFileCount: Int = 0,
    folderSizeBytes: Long = 0L,
    onBack: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDisconnectDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.testTag("account_details_screen"),
        topBar = {
            AppHeader(
                title = stringResource(R.string.cloud_account_details_title),
                showBack = true,
                onBackClick = onBack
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
            // Profile Header Card
            item {
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Large Profile Photo
                        Box(
                            modifier = Modifier
                                .size(90.dp)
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
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            } else {
                                val initial = (account.displayName?.firstOrNull() ?: account.email?.firstOrNull() ?: 'U')
                                    .uppercaseChar()
                                Text(
                                    text = initial.toString(),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = account.displayName?.ifBlank { null } ?: account.email.orEmpty(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!account.displayName.isNullOrBlank() && !account.email.isNullOrBlank()) {
                            Text(
                                text = account.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Account Metadata Card
            item {
                SectionCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.account_info_section_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        AccountDetailRow(
                            icon = Icons.Filled.Email,
                            label = stringResource(R.string.account_email_label),
                            value = account.email ?: stringResource(R.string.not_available)
                        )

                        account.accountType?.let { typeStr ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            AccountDetailRow(
                                icon = Icons.Filled.Business,
                                label = stringResource(R.string.account_type_label),
                                value = typeStr
                            )
                        }

                        account.connectedSince?.let { since ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            AccountDetailRow(
                                icon = Icons.Filled.CalendarToday,
                                label = stringResource(R.string.account_connected_since_label),
                                value = formatConnectedSince(since, language)
                            )
                        }

                        account.lastSignInAt?.let { lastSignIn ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            AccountDetailRow(
                                icon = Icons.Filled.Login,
                                label = stringResource(R.string.account_last_signin_label),
                                value = formatDateTime(lastSignIn, language)
                            )
                        }
                    }
                }
            }

            // Google Drive Storage Breakdown Card
            item {
                val (used, limit) = when (driveQuota) {
                    is DriveQuotaResult.Loaded -> driveQuota.usedBytes to driveQuota.limitBytes
                    else -> 0L to null
                }
                CloudGoogleDriveStorageCard(
                    isSignedIn = account.isSignedIn && account.hasDriveAccess,
                    usedBytes = used,
                    limitBytes = limit,
                    folderFileCount = folderFileCount,
                    folderSizeBytes = folderSizeBytes
                )
            }

            // Management Actions Card
            item {
                SectionCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.account_actions_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedButton(
                            onClick = onSwitchAccount,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_details_switch_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.cloud_switch_account))
                        }

                        OutlinedButton(
                            onClick = { showDisconnectDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_details_disconnect_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.cloud_disconnect_drive))
                        }

                        Button(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_details_sign_out_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.cloud_sign_out))
                        }
                    }
                }
            }
        }
    }

    if (showDisconnectDialog) {
        CloudDisconnectDriveDialog(
            onConfirm = {
                showDisconnectDialog = false
                onDisconnectDrive()
                onBack()
            },
            onDismiss = { showDisconnectDialog = false }
        )
    }

    if (showSignOutDialog) {
        CloudSignOutDialog(
            onConfirm = {
                showSignOutDialog = false
                onSignOut()
                onBack()
            },
            onDismiss = { showSignOutDialog = false }
        )
    }
}

@Composable
private fun AccountDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatDateTime(timestamp: Long, language: AppLanguage): String {
    val locale = if (language == AppLanguage.BENGALI) Locale("bn") else Locale.ENGLISH
    val fmt = SimpleDateFormat("dd MMM yyyy • hh:mm a", locale)
    return fmt.format(Date(timestamp))
}

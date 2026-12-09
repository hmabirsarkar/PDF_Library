package com.example.presentation.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.AppLanguage

/**
 * Full-featured, stylish dialog showcasing the app vision, architecture, and developer profile.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutDeveloperDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isBn = language == AppLanguage.BENGALI

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top App Bar Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_about),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // DEVELOPER CARD
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Avatar with gradient border
                                Box(
                                    modifier = Modifier
                                        .size(110.dp)
                                        .border(
                                            width = 3.dp,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.colorScheme.tertiary
                                                )
                                            ),
                                            shape = CircleShape
                                        )
                                        .padding(4.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_developer_avatar_1796760392876),
                                        contentDescription = "Developer Avatar",
                                        modifier = Modifier
                                            .size(102.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.about_developer_name),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.about_developer_role),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.about_developer_location),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.about_developer_bio),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(18.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(14.dp))

                                // Contact Actions
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            sendEmail(
                                                context = context,
                                                email = "hmibrahimsarkar712@gmail.com",
                                                subject = "[PDF Library] Feedback & Inquiries"
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isBn) "ইমেইল পাঠান" else "Email")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            openWebUrl(context, "https://github.com/hmabirsarkar")
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("GitHub")
                                    }
                                }
                            }
                        }
                    }

                    // APP METADATA & SPECS CARD
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = stringResource(R.string.about_app_specs),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.about_app_package, "com.hmibrahim.pdflibrary"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.about_app_version),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.about_architecture_tag),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // ARCHITECTURAL PILLARS
                    item {
                        Text(
                            text = stringResource(R.string.about_features_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    item {
                        PillarItem(
                            title = stringResource(R.string.about_feature_drive_title),
                            desc = stringResource(R.string.about_feature_drive_desc)
                        )
                    }
                    item {
                        PillarItem(
                            title = stringResource(R.string.about_feature_offline_title),
                            desc = stringResource(R.string.about_feature_offline_desc)
                        )
                    }
                    item {
                        PillarItem(
                            title = stringResource(R.string.about_feature_anno_title),
                            desc = stringResource(R.string.about_feature_anno_desc)
                        )
                    }
                    item {
                        PillarItem(
                            title = stringResource(R.string.about_feature_security_title),
                            desc = stringResource(R.string.about_feature_security_desc)
                        )
                    }
                    item {
                        PillarItem(
                            title = stringResource(R.string.about_feature_translation_title),
                            desc = stringResource(R.string.about_feature_translation_desc)
                        )
                    }

                    // Tech Stack Chips
                    item {
                        Text(
                            text = if (isBn) "প্রযুক্তিগত ফ্রেমওয়ার্ক" else "Engineered With",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Kotlin 2.4",
                                "Jetpack Compose M3",
                                "Hilt DI",
                                "Room Database",
                                "WorkManager",
                                "DataStore",
                                "PdfiumAndroid",
                                "PdfBox-Android",
                                "Google ML Kit",
                                "Credential Manager",
                                "Android Keystore"
                            ).forEach { tag ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                )
                            }
                        }
                    }
                }

                // Bottom Close Action
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun PillarItem(title: String, desc: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Full-featured, stylish Privacy Policy modal dialog.
 */
@Composable
fun PrivacyPolicyDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.PrivacyTip,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_privacy_policy),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (isBn)
                                        "পিডিএফ লাইব্রেরি আপনার ব্যক্তিগত তথ্যের সর্বোচ্চ সুরক্ষায় প্রতিশ্রুতিবদ্ধ। কোনো ট্র্যাকিং নেই, কোনো বিজ্ঞাপন নেই এবং কোনো তথ্য বিক্রি করা হয় না।"
                                    else
                                        "PDF Library is engineered around privacy-first principles. We do not track, collect, monetize, or transmit your reading habits or documents.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.CloudDone,
                            title = if (isBn) "১. গুগল ড্রাইভ অনুমতি (drive.file স্কোপ)" else "1. Google Drive Scope (drive.file)",
                            content = if (isBn)
                                "অ্যাপটি শুধুমাত্র গুগল ড্রাইভের সবচেয়ে সীমিত 'https://www.googleapis.com/auth/drive.file' স্কোপ ব্যবহার করে। এর ফলে পিডিএফ লাইব্রেরি শুধুমাত্র এই অ্যাপ দিয়ে তৈরি বা ওপেন করা ফাইলগুলোতেই এক্সেস পায়। আপনার গুগল ড্রাইভের ব্যক্তিগত অন্য কোনো ফাইল বা ফোল্ডার দেখার কোনো অনুমতি এই অ্যাপের নেই।"
                            else
                                "The app strictly requests the least-privilege 'https://www.googleapis.com/auth/drive.file' scope. This guarantees that PDF Library can only access files created or explicitly imported by this application. It cannot view, read, or modify any other files in your Google Drive."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.Lock,
                            title = if (isBn) "২. সুরক্ষিত ভল্ট ও হার্ডওয়্যার এনক্রিপশন" else "2. Secure Vault & Hardware Encryption",
                            content = if (isBn)
                                "ব্যক্তিগত ডকুমেন্টস ও সুরক্ষিত ফোল্ডারের ফাইলগুলো Android Keystore-এর মাধ্যমে তৈরি হার্ডওয়্যার AES-256-GCM ক্রিপ্টোগ্রাফিক কি দিয়ে এনক্রিপ্ট থাকে। এই সিক্রেট কি ডিভাইসের সুরক্ষিত চিপ (TEE/StrongBox) থেকে কখনো বের হতে পারে না। এছাড়া সুরক্ষিত স্ক্রিনগুলোতে স্ক্রিনশট ও অ্যাপ-সুইচার প্রিভিউ স্বয়ংক্রিয়ভাবে ব্লক করা থাকে।"
                            else
                                "Documents moved into Personal Documents are encrypted with AES-256-GCM using keys stored in the Android Keystore system. Encryption keys never leave your device's hardware security module. Sensitive screens enforce FLAG_SECURE to prevent screenshots and app-switcher snooping."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.Translate,
                            title = if (isBn) "৩. অন-ডিভাইস অফলাইন অনুবাদ" else "3. 100% On-Device Translation",
                            content = if (isBn)
                                "ইংরেজি ও বাংলা অনুবাদ পরিচালিত হয় Google ML Kit On-Device Translation দিয়ে। মডেল ডাউনলোডের পর ডিভাইসের প্রসেসরের সাহায্যে ১০০% অফলাইনে অনুবাদ সম্পন্ন হয়। আপনি যে বাক্য সিলেক্ট বা অনুবাদ করেন, তা কোনো রিমোট এআই বা সার্ভারে কখনো পাঠানো হয় না।"
                            else
                                "English ↔ Bengali translation runs 100% locally on your device via Google ML Kit. Once language models are downloaded, all translation happens on-device with zero network requests or text transmission to remote servers."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.Person,
                            title = if (isBn) "৪. বায়োমেট্রিক ও পিন নিরাপত্তা" else "4. Biometrics & Fallback PIN",
                            content = if (isBn)
                                "অ্যাপ লকে ব্যবহার করা হয়েছে অফিশিয়াল Android BiometricPrompt। আপনার আঙুলের ছাপ বা ফেসিয়াল ডাটা সম্পূর্ণভাবে অ্যান্ড্রয়েড অপারেটিং সিস্টেমের ভেতর সুরক্ষিত থাকে, অ্যাপ কখনো সরাসরি তা পায় না। আপনার তৈরি করা ফলব্যাক পিনটি সল্টেড PBKDF2-HMAC-SHA256 দিয়ে ওয়ান-ওয়ে হ্যাশ হিসেবে সংরক্ষিত থাকে।"
                            else
                                "App Lock leverages the official Android BiometricPrompt framework. Your fingerprint or face data is processed solely by the Android OS; the app never accesses biometric raw data. Fallback PINs are secured with salted PBKDF2-HMAC-SHA256 one-way hashing."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.OfflinePin,
                            title = if (isBn) "৫. তথ্য মুছে ফেলা ও ৩০ দিনের ট্র্যাশ" else "5. Data Erasure & 30-Day Trash",
                            content = if (isBn)
                                "অ্যাপের ভেতর যেকোনো ফাইল ডিলিট করলে তা সরাসরি মুছে যাওয়ার বদলে ট্র্যাশে জমা হয় এবং ৩০ দিন পর্যন্ত রিস্টোর করার সুযোগ থাকে। ৩০ দিন অতিবাহিত হলে স্বয়ংক্রিয়ভাবে তা লোকাল স্টোরেজ ও গুগল ড্রাইভ থেকে চিরতরে মুছে ফেলা হয়। আপনি যেকোনো সময় 'Delete Forever' চেপে তাৎক্ষণিক স্থায়ীভাবে মুছে ফেলতে পারেন।"
                            else
                                "Deleting a document moves it to the 30-day Trash, protecting against accidental loss. After 30 days, WorkManager automatically purges the local and Drive copies permanently. You also retain the right to use 'Delete Forever' for immediate erasure."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.AlternateEmail,
                            title = if (isBn) "৬. যোগাযোগ ও জিজ্ঞাসা" else "6. Contact & Privacy Inquiries",
                            content = if (isBn)
                                "গোপনীয়তা নীতি সম্পর্কে যেকোনো প্রশ্ন বা পরামর্শের জন্য সরাসরি যোগাযোগ করুন: hmabirsarkar265@gmail.com।"
                            else
                                "For questions, clarifications, or data erasure requests, please contact the developer directly at hmabirsarkar265@gmail.com."
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

@Composable
fun TermsOfServiceDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_terms_of_service),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = if (isBn)
                                        "পিডিএফ লাইব্রেরি অ্যাপটি ব্যবহারের ক্ষেত্রে আপনার ও ডেভেলপারের পারস্পরিক অধিকার ও দায়িত্ব নিশ্চিত করতে এই শর্তাবলী প্রযোজ্য।"
                                    else
                                        "These Terms of Service govern your use of PDF Library and define our mutual responsibilities.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.OfflinePin,
                            title = if (isBn) "১. শর্তাবলীর গ্রহণযোগ্যতা" else "1. Acceptance of Terms",
                            content = if (isBn)
                                "অ্যাপটি ইনস্টল বা ব্যবহার করার মাধ্যমে আপনি এই ব্যবহারের শর্তাবলীতে সম্মতি জানাচ্ছেন। আপনি যদি এতে সম্মত না হন, তবে অনুগ্রহ করে অ্যাপটি ব্যবহার করবেন না।"
                            else
                                "By installing or using PDF Library, you agree to be bound by these Terms of Service. If you do not agree to these terms, please do not use the application."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.Person,
                            title = if (isBn) "২. ডকুমেন্টের সম্পূর্ণ মালিকানা" else "2. Document & Content Ownership",
                            content = if (isBn)
                                "অ্যাপে আপনার পড়া, তৈরি করা বা সিঙ্ক করা সকল পিডিএফ ফাইল ও নোটসের ১০০% একক মালিকানা আপনার। পিডিএফ লাইব্রেরি বা ডেভেলপার আপনার ডকুমেন্টের ওপর কোনো অধিকার দাবি করে না।"
                            else
                                "You retain 100% full ownership, title, and copyright in all PDF documents, annotations, notes, and files you open, import, or sync using the application."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.CloudDone,
                            title = if (isBn) "৩. গুগল ড্রাইভ ক্লাউড সিঙ্ক" else "3. Google Drive Cloud Synchronization",
                            content = if (isBn)
                                "ড্রাইভ ক্লাউড ব্যাকআপ শুধুমাত্র অফিসিয়াল 'drive.file' স্কোপ ব্যবহার করে এবং এর সার্ভিস গুগলের নিজস্ব সেবা শর্তাবলী (Google Terms of Service) অনুযায়ী পরিচালিত হয়।"
                            else
                                "Cloud synchronization requires your Google Account and connects exclusively via official Google APIs with the restricted drive.file scope, governed by Google's Terms of Service."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.Lock,
                            title = if (isBn) "৪. ব্যবহারকারীর নিরাপত্তা ও দায়িত্ব" else "4. User Security & Responsibility",
                            content = if (isBn)
                                "আপনার ডিভাইসের লক, আঙুলের ছাপ বা অ্যাপ লক পিন নিরাপদ রাখা আপনার দায়িত্ব। বেআইনি বা কপিরাইট লঙ্ঘনকারী কোনো কাজে অ্যাপটি ব্যবহার করা যাবে না।"
                            else
                                "You are responsible for safeguarding your device security and PIN. You agree not to use the application to process or transmit unlawful or infringing materials."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.Security,
                            title = if (isBn) "৫. ওয়ারেন্টির সীমাবদ্ধতা" else "5. Disclaimer of Warranties",
                            content = if (isBn)
                                "অ্যাপটি 'AS IS' ভিত্তিতে প্রদান করা হয়েছে। সর্বোচ্চ সুরক্ষা নিশ্চিত করার চেষ্টা করা হলেও কোনো অপ্রত্যাশিত ডিভাইস ত্রুটি বা থার্ড-পার্টি করাপ্টেড ফাইলের ক্ষতির দায় ডেভেলপারের ওপর বর্তাবে না।"
                            else
                                "The application is provided 'AS IS' without warranties of any kind. The developer shall not be liable for any indirect or incidental damages."
                        )
                    }

                    item {
                        PolicySectionCard(
                            icon = Icons.Filled.AlternateEmail,
                            title = if (isBn) "৬. যোগাযোগ ও সহায়তা" else "6. Legal & Support Contact",
                            content = if (isBn)
                                "শর্তাবলী সম্পর্কে যেকোনো আইনি জিজ্ঞাসা বা পরামর্শের জন্য যোগাযোগ করুন: hmabirsarkar265@gmail.com।"
                            else
                                "For any legal inquiries, support, or questions regarding these Terms of Service, contact hmabirsarkar265@gmail.com."
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicySectionCard(
    icon: ImageVector,
    title: String,
    content: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.2
            )
        }
    }
}

/**
 * Full-featured, stylish Help & FAQ modal dialog with animated expandable accordion cards.
 */
@Composable
fun HelpFaqDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val expandedStates = remember { mutableStateMapOf<Int, Boolean>() }

    val faqItems = remember(isBn) {
        if (isBn) {
            listOf(
                FaqItem(
                    q = "পিডিএফ ফাইল কীভাবে অ্যাপে ইম্পোর্ট করব?",
                    a = "'আমার পিডিএফ' বা 'হোম' স্ক্রিনের নিচে থাকা '+' বাটনে ট্যাপ করে আপনার ফোনের ফাইল ম্যানেজার বা ডাউনলোড ফোল্ডার থেকে যেকোনো পিডিএফ সিলেক্ট করতে পারেন। এছাড়া হোয়াটসঅ্যাপ, টেলিগ্রাম বা ড্রাইভ থেকে 'Share' বাটনে ট্যাপ করে সরাসরি 'পিডিএফ লাইব্রেরি'-তে পাঠাতে পারেন।"
                ),
                FaqItem(
                    q = "গুগল ড্রাইভে লগইন করা কি বাধ্যতামূলক?",
                    a = "না, একদমই নয়। পিডিএফ লাইব্রেরি সম্পূর্ণ অফলাইন-ফার্স্ট। আপনি লগইন না করেই যেকোনো পিডিএফ পড়া, হাইলাইট করা, নোট নেওয়া, বুকমার্ক দেওয়া ও অফলাইন অনুবাদ উপভোগ করতে পারবেন। শুধুমাত্র ক্লাউড ব্যাকআপ ও একাধিক ডিভাইসে সিঙ্ক রাখার জন্য গুগল ড্রাইভ লগইন অপশনাল।"
                ),
                FaqItem(
                    q = "ফোন থেকে মূল ফাইল ডিলিট হয়ে গেলে কি অ্যাপ থেকেও মুছে যাবে?",
                    a = "না! যখনই আপনি কোনো পিডিএফ ইম্পোর্ট করেন, অ্যাপটি ফাইলটিকে নিজের সুরক্ষিত লোকাল স্যান্ডবক্সে কপি করে নেয়। তাই ফোনের ডাউনলোড ফোল্ডার থেকে ফাইল মুছে গেলেও পিডিএফ লাইব্রেরিতে আপনার কপি ১০০% অক্ষত থাকবে।"
                ),
                FaqItem(
                    q = "এনোটেশন কীভাবে কাজ করে? মূল পিডিএফ কি নষ্ট হবে?",
                    a = "এনোটেশন (যেমন হাইলাইট, আন্ডারলাইন, স্টিকি নোট, বুকমার্ক) কখনোই মূল পিডিএফ ফাইলকে ওভাররাইট বা পরিবর্তন করে না! এগুলো ডাটাবেজে আলাদাভাবে এবং গুগল ড্রাইভে JSON সাইডকার হিসেবে সিঙ্ক থাকে। যদি আপনি এনোটেশনসহ কাউকে পাঠাতে চান, রিডার মেনু থেকে 'Save Annotated Copy' চাপলেই এনোটেশনযুক্ত নতুন একটি পিডিএফ তৈরি হয়ে যাবে।"
                ),
                FaqItem(
                    q = "৩০ দিনের ট্র্যাশ সিস্টেম কীভাবে কাজ করে?",
                    a = "অ্যাপে যেকোনো ফাইল ডিলিট করলে তা সরাসরি মোছার বদলে ট্র্যাশে জমা থাকে। আপনি চাইলে ৩০ দিনের মধ্যে যেকোনো মুহূর্তে তা 'Restore' করতে পারেন। ৩০ দিন পার হলে ব্যাকগ্রাউন্ড স্বয়ংক্রিয়ভাবে ফোন ও ড্রাইভ থেকে স্থায়ীভাবে ফাইলটি মুছে দেবে।"
                ),
                FaqItem(
                    q = "অফলাইন ক্যাশ সীমা কীভাবে কাজ করে? ফাইল হারিয়ে যাবে কি?",
                    a = "কখনোই কোনো ফাইল হারাবে না। আপনি যে ক্যাশ সীমা (যেমন ৫০০ মেগাবাইট) নির্ধারণ করবেন, লোকাল ক্যাশ তার বেশি হলে অ্যাপটি শুধু সেই ফাইলগুলোর ভিউ ক্যাশ খালি করে যেগুলো ইতোমধ্যে গুগল ড্রাইভে নিরাপদে আপলোড করা আছে। এছাড়া 'Keep Offline' মার্ক করা ফাইল, ফেভারিট এবং আপলোডের অপেক্ষায় থাকা কোনো ফাইল কখনো ক্যাশ ক্লিনাপের মাধ্যমে মোছা হয় না।"
                ),
                FaqItem(
                    q = "অফলাইনে ইংরেজি ও বাংলা অনুবাদ কীভাবে ব্যবহার করব?",
                    a = "টুলস বা সেটিংস স্ক্রিন থেকে একবার 'বাংলা মডেল ডাউনলোড' করে নিন (~৩০ মেগাবাইট)। এরপর যেকোনো পিডিএফ পড়ার সময় যে বাক্যাংশ অনুবাদ করতে চান, সেটির ওপর ট্যাপ করে 'Translate' নির্বাচন করুন—ইন্টারনেট ছাড়াই সাথে সাথে বটম শিটে অনুবাদ দেখতে পাবেন।"
                ),
                FaqItem(
                    q = "সুরক্ষিত ফোল্ডার (Secure Folder) কতটা নিরাপদ?",
                    a = "সুরক্ষিত ফোল্ডারে থাকা প্রতিটি ফাইল অ্যান্ড্রয়েড কিস্টোরে সংরক্ষিত ইউনিক ২৫৬-বিট AES-GCM কী দ্বারা এনক্রিপ্ট করা হয়। ডিভাইস আনলক থাকলেও বাইরের কোনো ফাইল ম্যানেজার বা অ্যাপ এই ফাইল পড়তে পারবে না। এছাড়া স্ক্রিনশট তোলাও সিস্টেম লেভেলে নিষিদ্ধ থাকে।"
                ),
                FaqItem(
                    q = "ওয়াই-ফাই অনলি সিঙ্ক কীভাবে মোবাইল ডেটা বাঁচায়?",
                    a = "সেটিংস থেকে 'Wi-Fi Only Sync' চালু রাখলে বড় বড় পিডিএফ ফাইল আপলোড ও ব্যাকগ্রাউন্ড সিঙ্ক শুধুমাত্র আনমিটারড ওয়াই-ফাই নেটওয়ার্কেই কাজ করবে, ফলে আপনার মোবাইল সিমের ডেটা খরচ হবে না।"
                ),
                FaqItem(
                    q = "অ্যাপ লক পিন ভুলে গেলে বা পরিবর্তন করতে চাইলে কী করব?",
                    a = "সেটিংস স্ক্রিনে 'Set / Change Fallback PIN' অপশনে গিয়ে যেকোনো সময় আপনার ৪ থেকে ৬ সংখ্যার নতুন নিরাপত্তা পিন সেট করতে পারবেন।"
                )
            )
        } else {
            listOf(
                FaqItem(
                    q = "How do I import PDFs into PDF Library?",
                    a = "Tap the floating '+' button on the Home or My PDFs tab to select files via the Storage Access Framework. You can also share any PDF from WhatsApp, Telegram, or Chrome directly to PDF Library via Android's Share menu."
                ),
                FaqItem(
                    q = "Is signing in to Google Drive mandatory?",
                    a = "No, not at all! PDF Library works 100% offline. You can read, highlight, write notes, bookmark pages, and translate without ever logging in. Google Drive is purely optional for cloud backup and cross-device sync."
                ),
                FaqItem(
                    q = "What happens if I delete the original file from my phone?",
                    a = "Your document is completely safe! When you import a PDF, the app copies it into its private sandbox storage. Deleting the original file in your Downloads folder has zero effect on the app's copy."
                ),
                FaqItem(
                    q = "How do annotations work? Is the original PDF modified?",
                    a = "Annotations (highlights, underlines, sticky notes, bookmarks) never touch or corrupt the original PDF. They are saved in Room and synced as a lightweight JSON sidecar to Drive. To share a file with permanent flattened drawings, select 'Save Annotated Copy' in the Reader."
                ),
                FaqItem(
                    q = "How does the 30-Day Trash recovery work?",
                    a = "Deleting a document moves it to Trash, keeping it safe for 30 days. You can restore it anytime. After 30 days, an automated WorkManager job permanently purges it from both your device and Google Drive."
                ),
                FaqItem(
                    q = "How does offline cache eviction work? Will my files be lost?",
                    a = "No files will ever be lost! When storage exceeds your configured limit (e.g., 500 MB), the app only evicts cached view copies of files that already exist on Google Drive. Documents marked 'Keep Offline', Favorites, and files pending upload are NEVER evicted."
                ),
                FaqItem(
                    q = "How do I use offline English ↔ Bengali translation?",
                    a = "Download the Bengali offline model once from Tools or Settings (~30 MB). While reading any PDF, simply tap any text block and choose 'Translate' to see an instant translation in a bottom sheet without internet."
                ),
                FaqItem(
                    q = "How secure is the Secure Folder?",
                    a = "Files in Secure Folder are encrypted with individual 96-bit IVs using hardware-backed AES-256-GCM keys managed by Android Keystore. External file managers cannot read them, and Android FLAG_SECURE blocks screenshots and app-switcher snooping."
                ),
                FaqItem(
                    q = "How does Wi-Fi Only Sync save mobile data?",
                    a = "Enabling 'Wi-Fi Only Sync' instructs WorkManager to execute background uploads and sync tasks strictly when connected to an unmetered Wi-Fi network, preserving cellular mobile data."
                ),
                FaqItem(
                    q = "How do I set or change my App Lock PIN?",
                    a = "Navigate to Settings → 'Set / Change Fallback PIN' to configure or update your 4–6 digit security PIN at any time."
                )
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.HelpOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_help),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(faqItems.indices.toList()) { index ->
                        val item = faqItems[index]
                        val isExpanded = expandedStates[index] ?: false
                        val rotateAngle by animateFloatAsState(targetValue = if (isExpanded) 180f else 0f)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedStates[index] = !isExpanded },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isExpanded)
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                else
                                    MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.q,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.rotate(rotateAngle)
                                    )
                                }
                                AnimatedVisibility(visible = isExpanded) {
                                    Column {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = item.a,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

private data class FaqItem(val q: String, val a: String)

private fun sendEmail(context: Context, email: String, subject: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$email")
            putExtra(Intent.EXTRA_SUBJECT, subject)
        }
        context.startActivity(Intent.createChooser(intent, "Send Email"))
    }
}

private fun openWebUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}

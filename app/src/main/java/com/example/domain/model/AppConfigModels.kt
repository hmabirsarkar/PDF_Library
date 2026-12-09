package com.example.domain.model

/**
 * Theme appearance modes supported in Settings.
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * Supported application UI languages.
 */
enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    BENGALI("bn")
}

/**
 * User-configurable application settings persisted via DataStore.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val cacheLimitBytes: Long = 500L * 1024L * 1024L,
    val wifiOnlySync: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val lastSyncAt: Long? = null
)

/**
 * Snapshot of local app storage, cache usage, and Google Drive usage.
 */
data class StorageStats(
    val localImportedBytes: Long,
    val localCacheBytes: Long,
    val encryptedSecureBytes: Long,
    val driveUsageBytes: Long,
    val driveLimitBytes: Long?
) {
    val totalLocalBytes: Long
        get() = localImportedBytes + localCacheBytes + encryptedSecureBytes
}

/**
 * Signed-in Google account state.
 */
data class AuthAccount(
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    val isSignedIn: Boolean,
    val hasDriveAccess: Boolean
)

/**
 * Result of an on-device English <-> Bengali translation lookup.
 */
data class TranslationResult(
    val sourceText: String,
    val translatedText: String,
    val sourceLanguage: AppLanguage,
    val targetLanguage: AppLanguage
)

/**
 * Text span with normalized PDF coordinates extracted for selection and highlighting.
 */
data class ExtractedTextBlock(
    val text: String,
    val rects: List<NormalizedRect>
)

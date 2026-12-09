package com.example.domain.model

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Long,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkSize: Long,
    val htmlUrl: String
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpdateAvailable(
        val updateInfo: AppUpdateInfo,
        val isDownloading: Boolean = false,
        val downloadProgress: Float = 0f,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val isReadyToInstall: Boolean = false,
        val requiresInstallPermission: Boolean = false,
        val error: String? = null
    ) : UpdateState
    data object UpToDate : UpdateState
}

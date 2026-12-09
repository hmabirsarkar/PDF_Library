package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AppUpdateInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages GitHub Releases API update discovery, APK downloading with real-time progress,
 * and triggering the system package installer via FileProvider.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }

    suspend fun checkForUpdate(): AppResult<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        val repoCandidates = listOf(
            "hmabirsarkar/PDF_Library",
            "hmabirsarkar/-PDF-Library",
            "hmabirsarkar/PDF-Library"
        )

        for (repo in repoCandidates) {
            val url = "https://api.github.com/repos/$repo/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PDF-Library-Android")
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: return@use
                        val json = JSONObject(body)
                        val tagName = json.optString("tag_name", "")
                        val releaseName = json.optString("name", tagName)
                        val releaseBody = json.optString("body", "")
                        val htmlUrl = json.optString("html_url", "https://github.com/$repo/releases")

                        val assetsArray = json.optJSONArray("assets") ?: return@use
                        var apkUrl: String? = null
                        var apkSize: Long = 0L

                        for (i in 0 until assetsArray.length()) {
                            val asset = assetsArray.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url")
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }

                        if (!apkUrl.isNullOrBlank()) {
                            val cleanRemoteTag = tagName.trim().removePrefix("v").removePrefix("V")
                            val isNewer = isNewerVersion(cleanRemoteTag, BuildConfig.VERSION_NAME)
                            if (isNewer) {
                                return@withContext AppResult.Success(
                                    AppUpdateInfo(
                                        versionName = cleanRemoteTag,
                                        versionCode = extractVersionCode(cleanRemoteTag),
                                        releaseTitle = releaseName.ifBlank { "Version $cleanRemoteTag" },
                                        releaseNotes = releaseBody,
                                        apkDownloadUrl = apkUrl,
                                        apkSize = apkSize,
                                        htmlUrl = htmlUrl
                                    )
                                )
                            } else {
                                return@withContext AppResult.Success(null)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Continue to fallback repo
            }
        }

        AppResult.Success(null)
    }

    suspend fun downloadApk(
        updateInfo: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long, progress: Float) -> Unit
    ): AppResult<File> = withContext(Dispatchers.IO) {
        val targetFile = File(updateDir, "PDF-Library-v${updateInfo.versionName}.apk")
        if (targetFile.exists() && targetFile.length() > 0L && (updateInfo.apkSize <= 0L || targetFile.length() == updateInfo.apkSize)) {
            onProgress(targetFile.length(), targetFile.length(), 1f)
            return@withContext AppResult.Success(targetFile)
        }

        val request = Request.Builder()
            .url(updateInfo.apkDownloadUrl)
            .header("User-Agent", "PDF-Library-Android")
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AppResult.Error(AppFailure.Network("Download failed with HTTP ${response.code}"))
                }
                val body = response.body ?: return@withContext AppResult.Error(AppFailure.Network("Empty response body"))
                val totalBytes = if (updateInfo.apkSize > 0L) updateInfo.apkSize else body.contentLength()
                val tempFile = File(updateDir, "download_tmp.apk")

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesRead: Int
                        var downloaded = 0L
                        var lastProgressReport = 0L

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            downloaded += bytesRead

                            val now = System.currentTimeMillis()
                            if (now - lastProgressReport > 100 || downloaded == totalBytes) {
                                lastProgressReport = now
                                val progress = if (totalBytes > 0) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                                onProgress(downloaded, totalBytes, progress)
                            }
                        }
                        output.flush()
                    }
                }

                if (tempFile.exists()) {
                    if (targetFile.exists()) targetFile.delete()
                    tempFile.renameTo(targetFile)
                }
                onProgress(targetFile.length(), targetFile.length(), 1f)
                AppResult.Success(targetFile)
            }
        } catch (e: Exception) {
            AppResult.Error(AppFailure.Storage("Failed to download APK: ${e.message}", e))
        }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun requestInstallPermissionIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun launchPackageInstaller(apkFile: File): AppResult<Unit> {
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppFailure.Storage("Could not launch package installer: ${e.message}", e))
        }
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val cleanRemote = remoteTag.trim().removePrefix("v").removePrefix("V")
        val cleanCurrent = currentVersion.trim().removePrefix("v").removePrefix("V")

        val remoteVersionCore = cleanRemote.substringBefore("-")
        val currentVersionCore = cleanCurrent.substringBefore("-")

        val rParts = remoteVersionCore.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = currentVersionCore.split(".").mapNotNull { it.toIntOrNull() }

        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }

        val rBuild = extractBuildNumber(cleanRemote)
        val cBuild = extractBuildNumber(cleanCurrent)
        if (rBuild != null && cBuild != null && rBuild > cBuild) {
            return true
        }

        return false
    }

    private fun extractVersionCode(versionString: String): Long {
        val build = extractBuildNumber(versionString)
        if (build != null) return build.toLong()
        val parts = versionString.substringBefore("-").split(".").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 10000 + parts[1] * 100 + parts[2]
            2 -> parts[0] * 10000 + parts[1] * 100
            else -> 1L
        }
    }

    private fun extractBuildNumber(version: String): Int? {
        val match = Regex("""-b(\d+)""").find(version) ?: Regex("""b(\d+)""").find(version)
        return match?.groupValues?.get(1)?.toIntOrNull()
    }
}

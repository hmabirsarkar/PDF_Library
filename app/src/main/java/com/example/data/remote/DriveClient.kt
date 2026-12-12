package com.example.data.remote

import com.example.domain.model.AnnotationBundle
import com.example.domain.model.AnnotationType
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.Bookmark
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.SyncState
import com.example.domain.repository.AuthRepository
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-level Google Drive API v3 client supporting resumable uploads, duplicate detection,
 * annotation sidecar JSON sync, and storage quota queries.
 */
@Singleton
class DriveClient @Inject constructor(
    private val driveApi: DriveApiService,
    private val okHttpClient: OkHttpClient,
    private val authRepository: AuthRepository,
    private val moshi: Moshi
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private suspend fun bearer(): AppResult<String> {
        return authRepository.getAccessToken().map { "Bearer $it" }
    }

    suspend fun getOrCreateLibraryFolder(): AppResult<String> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val query = "name = '$LIBRARY_FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false"
            val listResp = driveApi.listFiles(authHeader = auth, query = query, pageSize = 10)
            if (!listResp.isSuccessful) {
                return@withContext AppResult.Error(httpFailure(listResp.code(), listResp.message()))
            }
            val existing = listResp.body()?.files?.firstOrNull()
            if (existing != null) return@withContext AppResult.Success(existing.id)

            val created = driveApi.createMetadata(
                authHeader = auth,
                metadata = CreateDriveFileMetadata(
                    name = LIBRARY_FOLDER_NAME,
                    mimeType = FOLDER_MIME
                )
            )
            val body = created.body()
            if (created.isSuccessful && body != null) {
                AppResult.Success(body.id)
            } else {
                AppResult.Error(httpFailure(created.code(), created.message()))
            }
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Unable to access Google Drive folder", it))
        }
    }

    suspend fun listLibraryPdfs(folderId: String): AppResult<List<DriveFileDto>> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val all = mutableListOf<DriveFileDto>()
            var pageToken: String? = null
            do {
                val query = "'$folderId' in parents and mimeType = '$PDF_MIME' and trashed = false"
                val resp = driveApi.listFiles(authHeader = auth, query = query, pageToken = pageToken)
                if (!resp.isSuccessful) {
                    return@withContext AppResult.Error(httpFailure(resp.code(), resp.message()))
                }
                val body = resp.body()
                all += body?.files.orEmpty()
                pageToken = body?.nextPageToken
            } while (!pageToken.isNullOrBlank())
            AppResult.Success(all)
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Failed listing Google Drive files", it))
        }
    }

    suspend fun findDuplicatePdf(
        folderId: String,
        fileName: String,
        sizeBytes: Long
    ): AppResult<DriveFileDto?> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val escaped = fileName.replace("'", "\\'")
            val query = "'$folderId' in parents and name = '$escaped' and mimeType = '$PDF_MIME' and trashed = false"
            val resp = driveApi.listFiles(authHeader = auth, query = query, pageSize = 20)
            if (!resp.isSuccessful) {
                return@withContext AppResult.Error(httpFailure(resp.code(), resp.message()))
            }
            val match = resp.body()?.files?.firstOrNull { dto ->
                dto.size?.toLongOrNull() == sizeBytes
            }
            AppResult.Success(match)
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Duplicate check failed", it))
        }
    }

    /**
     * Performs a Drive v3 resumable upload in chunks so large PDFs never exhaust memory
     * and can report accurate progress to the foreground notification.
     */
    suspend fun uploadPdfResumable(
        folderId: String,
        localFile: File,
        remoteName: String,
        localId: String,
        onProgress: (percent: Int) -> Unit = {}
    ): AppResult<DriveFileDto> = withContext(Dispatchers.IO) {
        if (!localFile.exists()) {
            return@withContext AppResult.Error(AppFailure.NotFound("Local PDF missing for upload"))
        }
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }

        // Prevent duplicate uploads if same name & size already exist in Drive folder
        when (val dup = findDuplicatePdf(folderId, remoteName, localFile.length())) {
            is AppResult.Success -> if (dup.data != null) {
                onProgress(100)
                return@withContext AppResult.Success(dup.data)
            }
            is AppResult.Error -> Unit
        }

        runCatching {
            val totalBytes = localFile.length().coerceAtLeast(1L)
            val metaAdapter = moshi.adapter(CreateDriveFileMetadata::class.java)
            val metaJson = metaAdapter.toJson(
                CreateDriveFileMetadata(
                    name = remoteName,
                    mimeType = PDF_MIME,
                    parents = listOf(folderId),
                    appProperties = mapOf("localFileId" to localId)
                )
            )
            val initRequest = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,mimeType,size,trashed,modifiedTime,parents,appProperties")
                .header("Authorization", auth)
                .header("X-Upload-Content-Type", PDF_MIME)
                .header("X-Upload-Content-Length", totalBytes.toString())
                .post(metaJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()

            val sessionUri = okHttpClient.newCall(initRequest).execute().use { initResp ->
                if (!initResp.isSuccessful) {
                    return@withContext AppResult.Error(httpFailure(initResp.code, initResp.message))
                }
                initResp.header("Location")
                    ?: return@withContext AppResult.Error(AppFailure.Network("Missing Drive resumable upload Location header"))
            }

            val chunkSize = 1024 * 1024 // 1 MiB (multiple of 256 KiB required by Drive resumable API)
            val buffer = ByteArray(chunkSize)
            var uploaded = 0L
            val fileAdapter = moshi.adapter(DriveFileDto::class.java)

            FileInputStream(localFile).use { input ->
                while (uploaded < totalBytes) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val start = uploaded
                    val end = uploaded + read - 1
                    val chunkBytes = if (read == buffer.size) buffer else buffer.copyOf(read)
                    val putReq = Request.Builder()
                        .url(sessionUri)
                        .header("Content-Range", "bytes $start-$end/$totalBytes")
                        .put(chunkBytes.toRequestBody(PDF_MIME.toMediaType()))
                        .build()

                    okHttpClient.newCall(putReq).execute().use { chunkResp ->
                        uploaded += read
                        onProgress(((uploaded * 100) / totalBytes).toInt().coerceIn(0, 100))
                        if (chunkResp.code == 308) {
                            // Resume incomplete, continue next chunk
                        } else if (chunkResp.isSuccessful) {
                            val bodyStr = chunkResp.body?.string().orEmpty()
                            val uploadedDto = runCatching { fileAdapter.fromJson(bodyStr) }.getOrNull()
                            if (uploadedDto != null) {
                                return@withContext AppResult.Success(uploadedDto)
                            }
                        } else {
                            return@withContext AppResult.Error(httpFailure(chunkResp.code, chunkResp.message))
                        }
                    }
                }
            }
            AppResult.Error(AppFailure.Network("Upload stream ended without confirmation from Google Drive"))
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Resumable upload error", it))
        }
    }

    suspend fun downloadPdf(driveFileId: String, destinationFile: File): AppResult<File> =
        withContext(Dispatchers.IO) {
            val auth = when (val tokenRes = bearer()) {
                is AppResult.Success -> tokenRes.data
                is AppResult.Error -> return@withContext tokenRes
            }
            runCatching {
                val resp = driveApi.downloadFile(authHeader = auth, fileId = driveFileId)
                if (!resp.isSuccessful) {
                    return@withContext AppResult.Error(httpFailure(resp.code(), resp.message()))
                }
                val body = resp.body()
                    ?: return@withContext AppResult.Error(AppFailure.Network("Empty response body from Drive"))
                destinationFile.parentFile?.mkdirs()
                val tmp = File(destinationFile.parentFile, "${destinationFile.name}.part")
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        input.copyTo(output)
                    }
                }
                if (destinationFile.exists()) destinationFile.delete()
                tmp.renameTo(destinationFile)
                AppResult.Success(destinationFile)
            }.getOrElse {
                AppResult.Error(AppFailure.Network("Failed to download PDF from Drive", it))
            }
        }

    suspend fun deleteFilePermanently(driveFileId: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val resp = driveApi.deleteFile(authHeader = auth, fileId = driveFileId)
            if (resp.isSuccessful || resp.code() == 404) {
                AppResult.Success(Unit)
            } else {
                AppResult.Error(httpFailure(resp.code(), resp.message()))
            }
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Failed to delete Drive file", it))
        }
    }

    suspend fun fetchAnnotationSidecar(
        folderId: String,
        targetDriveId: String,
        localFileId: String
    ): AppResult<AnnotationBundle?> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val sidecarName = sidecarFileName(targetDriveId)
            val query = "'$folderId' in parents and name = '$sidecarName' and trashed = false"
            val listResp = driveApi.listFiles(authHeader = auth, query = query, pageSize = 5)
            if (!listResp.isSuccessful) {
                return@withContext AppResult.Error(httpFailure(listResp.code(), listResp.message()))
            }
            val sidecarFile = listResp.body()?.files?.firstOrNull()
                ?: return@withContext AppResult.Success(null)
            val downloadResp = driveApi.downloadFile(authHeader = auth, fileId = sidecarFile.id)
            if (!downloadResp.isSuccessful) {
                return@withContext AppResult.Error(httpFailure(downloadResp.code(), downloadResp.message()))
            }
            val raw = downloadResp.body()?.string().orEmpty()
            if (raw.isBlank()) return@withContext AppResult.Success(null)
            val dto = json.decodeFromString<AnnotationSidecarDto>(raw)
            val bundle = AnnotationBundle(
                fileId = localFileId,
                annotations = dto.annotations.map { a ->
                    PdfAnnotation(
                        id = a.id,
                        fileId = localFileId,
                        page = a.page,
                        type = runCatching { AnnotationType.valueOf(a.type) }.getOrDefault(AnnotationType.HIGHLIGHT),
                        rects = a.rects.map { NormalizedRect(it.left, it.top, it.right, it.bottom) },
                        colorArgb = a.colorArgb,
                        noteText = a.noteText,
                        createdAt = a.createdAt,
                        updatedAt = a.updatedAt,
                        syncState = SyncState.SYNCED
                    )
                },
                bookmarks = dto.bookmarks.map { b ->
                    Bookmark(
                        id = b.id,
                        fileId = localFileId,
                        page = b.page,
                        label = b.label,
                        createdAt = b.createdAt
                    )
                },
                updatedAt = dto.updatedAt
            )
            AppResult.Success(bundle)
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Failed fetching annotation sidecar", it))
        }
    }

    suspend fun uploadAnnotationSidecar(
        folderId: String,
        targetDriveId: String,
        bundle: AnnotationBundle
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val sidecarName = sidecarFileName(targetDriveId)
            val query = "'$folderId' in parents and name = '$sidecarName' and trashed = false"
            val listResp = driveApi.listFiles(authHeader = auth, query = query, pageSize = 5)
            val existingId = listResp.body()?.files?.firstOrNull()?.id

            val dto = AnnotationSidecarDto(
                fileId = bundle.fileId,
                annotations = bundle.annotations.map { a ->
                    SidecarAnnotationDto(
                        id = a.id,
                        page = a.page,
                        type = a.type.name,
                        rects = a.rects.map { SidecarRectDto(it.left, it.top, it.right, it.bottom) },
                        colorArgb = a.colorArgb,
                        noteText = a.noteText,
                        createdAt = a.createdAt,
                        updatedAt = a.updatedAt
                    )
                },
                bookmarks = bundle.bookmarks.map { b ->
                    SidecarBookmarkDto(
                        id = b.id,
                        page = b.page,
                        label = b.label,
                        createdAt = b.createdAt
                    )
                },
                updatedAt = bundle.updatedAt
            )
            val jsonBytes = json.encodeToString(dto).toByteArray(Charsets.UTF_8)

            if (existingId != null) {
                val patchReq = Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=media")
                    .header("Authorization", auth)
                    .patch(jsonBytes.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                okHttpClient.newCall(patchReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext AppResult.Error(httpFailure(resp.code, resp.message))
                    }
                }
            } else {
                val metaAdapter = moshi.adapter(CreateDriveFileMetadata::class.java)
                val metaJson = metaAdapter.toJson(
                    CreateDriveFileMetadata(
                        name = sidecarName,
                        mimeType = "application/json",
                        parents = listOf(folderId),
                        appProperties = mapOf("targetDriveId" to targetDriveId)
                    )
                )
                val boundary = "pdflib_${System.currentTimeMillis()}"
                val multipartBody = buildString {
                    append("--$boundary\r\n")
                    append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                    append(metaJson).append("\r\n")
                    append("--$boundary\r\n")
                    append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                    append(String(jsonBytes, Charsets.UTF_8)).append("\r\n")
                    append("--$boundary--")
                }
                val postReq = Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                    .header("Authorization", auth)
                    .post(multipartBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
                    .build()
                okHttpClient.newCall(postReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext AppResult.Error(httpFailure(resp.code, resp.message))
                    }
                }
            }
            AppResult.Success(Unit)
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Failed uploading annotation sidecar", it))
        }
    }

    suspend fun fetchStorageQuota(): AppResult<Pair<Long, Long?>> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            val resp = driveApi.getAbout(authHeader = auth)
            if (!resp.isSuccessful) {
                return@withContext AppResult.Error(httpFailure(resp.code(), resp.message()))
            }
            val quota = resp.body()?.storageQuota
            val usage = quota?.usageInDrive?.toLongOrNull() ?: quota?.usage?.toLongOrNull() ?: 0L
            val limit = quota?.limit?.toLongOrNull()
            AppResult.Success(usage to limit)
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Failed fetching Drive storage quota", it))
        }
    }

    suspend fun fetchDriveFolderMetrics(folderId: String): AppResult<Pair<Int, Long>> = withContext(Dispatchers.IO) {
        val auth = when (val tokenRes = bearer()) {
            is AppResult.Success -> tokenRes.data
            is AppResult.Error -> return@withContext tokenRes
        }
        runCatching {
            var fileCount = 0
            var totalBytes = 0L
            var pageToken: String? = null
            do {
                val query = "'$folderId' in parents and trashed = false and mimeType != '$FOLDER_MIME'"
                val resp = driveApi.listFiles(authHeader = auth, query = query, pageToken = pageToken, pageSize = 200)
                if (!resp.isSuccessful) {
                    return@withContext AppResult.Error(httpFailure(resp.code(), resp.message()))
                }
                val body = resp.body()
                val files = body?.files.orEmpty()
                fileCount += files.size
                totalBytes += files.sumOf { it.size?.toLongOrNull() ?: 0L }
                pageToken = body?.nextPageToken
            } while (!pageToken.isNullOrBlank())
            AppResult.Success(fileCount to totalBytes)
        }.getOrElse {
            AppResult.Error(AppFailure.Network("Failed fetching Drive folder metrics", it))
        }
    }

    private fun sidecarFileName(driveFileId: String): String = "${driveFileId}_annotations.json"

    private fun httpFailure(code: Int, message: String): AppFailure {
        return when (code) {
            401, 403 -> AppFailure.Auth("Google Drive authorization expired or missing ($code)")
            404 -> AppFailure.NotFound("Drive resource not found ($code)")
            else -> AppFailure.Network("Google Drive request failed ($code: $message)")
        }
    }

    companion object {
        const val LIBRARY_FOLDER_NAME = "PDF Library"
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val PDF_MIME = "application/pdf"
    }
}

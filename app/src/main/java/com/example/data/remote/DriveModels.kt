package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.serialization.Serializable

@JsonClass(generateAdapter = true)
data class DriveFileDto(
    @Json(name = "id") val id: String,
    @Json(name = "name") val name: String,
    @Json(name = "mimeType") val mimeType: String? = null,
    @Json(name = "size") val size: String? = null,
    @Json(name = "trashed") val trashed: Boolean? = false,
    @Json(name = "modifiedTime") val modifiedTime: String? = null,
    @Json(name = "parents") val parents: List<String>? = null,
    @Json(name = "appProperties") val appProperties: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class DriveFileListDto(
    @Json(name = "files") val files: List<DriveFileDto> = emptyList(),
    @Json(name = "nextPageToken") val nextPageToken: String? = null
)

@JsonClass(generateAdapter = true)
data class DriveUserDto(
    @Json(name = "displayName") val displayName: String? = null,
    @Json(name = "emailAddress") val emailAddress: String? = null,
    @Json(name = "photoLink") val photoLink: String? = null
)

@JsonClass(generateAdapter = true)
data class DriveAboutDto(
    @Json(name = "user") val user: DriveUserDto? = null,
    @Json(name = "storageQuota") val storageQuota: DriveStorageQuotaDto? = null
)

@JsonClass(generateAdapter = true)
data class DriveStorageQuotaDto(
    @Json(name = "limit") val limit: String? = null,
    @Json(name = "usage") val usage: String? = null,
    @Json(name = "usageInDrive") val usageInDrive: String? = null
)

@JsonClass(generateAdapter = true)
data class CreateDriveFileMetadata(
    @Json(name = "name") val name: String,
    @Json(name = "mimeType") val mimeType: String,
    @Json(name = "parents") val parents: List<String>? = null,
    @Json(name = "appProperties") val appProperties: Map<String, String>? = null
)

@Serializable
data class SidecarRectDto(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

@Serializable
data class SidecarAnnotationDto(
    val id: String,
    val page: Int,
    val type: String,
    val rects: List<SidecarRectDto>,
    val colorArgb: Long,
    val noteText: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class SidecarBookmarkDto(
    val id: String,
    val page: Int,
    val label: String,
    val createdAt: Long
)

@Serializable
data class AnnotationSidecarDto(
    val fileId: String,
    val annotations: List<SidecarAnnotationDto>,
    val bookmarks: List<SidecarBookmarkDto>,
    val updatedAt: Long
)

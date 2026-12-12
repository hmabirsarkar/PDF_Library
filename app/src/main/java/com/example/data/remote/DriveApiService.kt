package com.example.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * Retrofit definition for Google Drive API v3 endpoints (scoped to drive.file).
 */
interface DriveApiService {

    @GET("drive/v3/files")
    suspend fun listFiles(
        @Header("Authorization") authHeader: String,
        @Query("q") query: String,
        @Query("fields") fields: String = "nextPageToken,files(id,name,mimeType,size,trashed,modifiedTime,parents,appProperties)",
        @Query("pageSize") pageSize: Int = 200,
        @Query("pageToken") pageToken: String? = null
    ): Response<DriveFileListDto>

    @POST("drive/v3/files")
    suspend fun createMetadata(
        @Header("Authorization") authHeader: String,
        @Body metadata: CreateDriveFileMetadata,
        @Query("fields") fields: String = "id,name,mimeType,size,trashed,modifiedTime,parents,appProperties"
    ): Response<DriveFileDto>

    @Streaming
    @GET("drive/v3/files/{fileId}")
    suspend fun downloadFile(
        @Header("Authorization") authHeader: String,
        @Path("fileId") fileId: String,
        @Query("alt") alt: String = "media"
    ): Response<ResponseBody>

    @DELETE("drive/v3/files/{fileId}")
    suspend fun deleteFile(
        @Header("Authorization") authHeader: String,
        @Path("fileId") fileId: String
    ): Response<Unit>

    @GET("drive/v3/about")
    suspend fun getAbout(
        @Header("Authorization") authHeader: String,
        @Query("fields") fields: String = "user,storageQuota"
    ): Response<DriveAboutDto>
}

package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.data.local.dao.ActivityLogDao
import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.BookmarkDao
import com.example.data.local.dao.FolderDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.dao.TranslationCacheDao
import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.AnnotationEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.FolderEntity
import com.example.data.local.entity.PdfFileEntity
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.local.entity.TranslationCacheEntity

/**
 * Room database holding PDF metadata, nested folders, annotations, bookmarks, sync queue,
 * translation cache, and 30-day activity logs.
 */
@Database(
    entities = [
        PdfFileEntity::class,
        FolderEntity::class,
        AnnotationEntity::class,
        BookmarkEntity::class,
        SyncQueueEntity::class,
        TranslationCacheEntity::class,
        ActivityLogEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class PdfLibraryDatabase : RoomDatabase() {
    abstract fun pdfFileDao(): PdfFileDao
    abstract fun folderDao(): FolderDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun translationCacheDao(): TranslationCacheDao
    abstract fun activityLogDao(): ActivityLogDao
}

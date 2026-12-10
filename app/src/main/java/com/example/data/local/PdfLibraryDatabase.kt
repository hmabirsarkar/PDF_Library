package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.BookmarkDao
import com.example.data.local.dao.FolderDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.entity.AnnotationEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.FolderEntity
import com.example.data.local.entity.PdfFileEntity
import com.example.data.local.entity.SyncQueueEntity

/**
 * Room database holding PDF metadata, nested folders, annotations, bookmarks, and sync queue.
 */
@Database(
    entities = [
        PdfFileEntity::class,
        FolderEntity::class,
        AnnotationEntity::class,
        BookmarkEntity::class,
        SyncQueueEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class PdfLibraryDatabase : RoomDatabase() {
    abstract fun pdfFileDao(): PdfFileDao
    abstract fun folderDao(): FolderDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun syncQueueDao(): SyncQueueDao
}

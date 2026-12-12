package com.example.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationsTest {

    private fun openMigratedRoomDb(context: Context, dbFile: File): PdfLibraryDatabase =
        Room.databaseBuilder(
            context,
            PdfLibraryDatabase::class.java,
            dbFile.absolutePath
        )
            .allowMainThreadQueries()
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()

    @Test
    fun `migrate from v5 creates activity_log table and alters sync_queue table`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_mig_v5_${System.nanoTime()}.db").apply {
            parentFile?.mkdirs()
            delete()
        }

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE `pdf_files` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `drive_id` TEXT,
                    `local_path` TEXT,
                    `cache_path` TEXT,
                    `thumbnail_path` TEXT,
                    `size_bytes` INTEGER NOT NULL,
                    `page_count` INTEGER NOT NULL,
                    `folder_id` TEXT,
                    `is_favorite` INTEGER NOT NULL,
                    `is_offline` INTEGER NOT NULL,
                    `is_secure` INTEGER NOT NULL DEFAULT 0,
                    `is_encrypted` INTEGER NOT NULL DEFAULT 0,
                    `has_password` INTEGER NOT NULL DEFAULT 0,
                    `sync_state` TEXT NOT NULL,
                    `last_opened_at` INTEGER,
                    `last_read_page` INTEGER NOT NULL,
                    `content_hash` TEXT,
                    `extracted_text` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_folder_id` ON `pdf_files` (`folder_id`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_is_favorite` ON `pdf_files` (`is_favorite`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_is_secure` ON `pdf_files` (`is_secure`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_last_opened_at` ON `pdf_files` (`last_opened_at`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_drive_id` ON `pdf_files` (`drive_id`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_deleted_at` ON `pdf_files` (`deleted_at`)")
            sqlDb.execSQL("CREATE TABLE `folders` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `parent_id` TEXT, `is_personal_category` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            sqlDb.execSQL("CREATE INDEX `index_folders_parent_id` ON `folders` (`parent_id`)")
            sqlDb.execSQL("CREATE TABLE `annotations` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `type` TEXT NOT NULL, `rects_json` TEXT NOT NULL, `color` INTEGER NOT NULL, `note_text` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE INDEX `index_annotations_file_id_page` ON `annotations` (`file_id`, `page`)")
            sqlDb.execSQL("CREATE TABLE `bookmarks` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `label` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE INDEX `index_bookmarks_file_id_page` ON `bookmarks` (`file_id`, `page`)")
            sqlDb.execSQL("CREATE TABLE `sync_queue` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `operation` TEXT NOT NULL, `status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `next_retry_at` INTEGER NOT NULL, `last_error` TEXT, PRIMARY KEY(`id`))")
            sqlDb.execSQL("CREATE INDEX `index_sync_queue_file_id_operation` ON `sync_queue` (`file_id`, `operation`)")
            sqlDb.execSQL("CREATE INDEX `index_sync_queue_status` ON `sync_queue` (`status`)")
            sqlDb.execSQL(
                """
                CREATE TABLE `translations_cache` (
                    `source_text_hash` TEXT NOT NULL,
                    `source_language` TEXT NOT NULL,
                    `target_language` TEXT NOT NULL,
                    `result` TEXT NOT NULL,
                    PRIMARY KEY(`source_text_hash`, `source_language`, `target_language`)
                )
                """.trimIndent()
            )
            sqlDb.version = 5
        }

        val roomDb = openMigratedRoomDb(context, dbFile)
        try {
            val actDao = roomDb.activityLogDao()
            val now = System.currentTimeMillis()
            actDao.insert(
                com.example.data.local.entity.ActivityLogEntity(
                    id = "act_1",
                    type = "SYNC_FINISHED",
                    messageKey = "sync_complete",
                    fileId = null,
                    createdAt = now
                )
            )
            val logs = actDao.getRecentLogsSnapshot(now - 1000)
            assertEquals(1, logs.size)
            assertEquals("act_1", logs[0].id)

            val syncQueueDao = roomDb.syncQueueDao()
            val item = com.example.data.local.entity.SyncQueueEntity(
                id = "sq_1",
                fileId = "file_1",
                operation = "UPLOAD",
                status = "FAILED",
                retryCount = 2,
                nextRetryAt = now + 1000,
                lastError = "Storage is full",
                reasonCode = "STORAGE_FULL",
                operationLabelKey = "op_upload"
            )
            syncQueueDao.upsert(item)
            val retrieved = syncQueueDao.getById("sq_1")
            assertNotNull(retrieved)
            assertEquals("STORAGE_FULL", retrieved?.reasonCode)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `migrate from v1 legacy schema without defaults preserves data and passes validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_mig_v1_${System.nanoTime()}.db").apply {
            parentFile?.mkdirs()
            delete()
        }

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE `pdf_files` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `drive_id` TEXT,
                    `local_path` TEXT,
                    `cache_path` TEXT,
                    `size_bytes` INTEGER NOT NULL,
                    `page_count` INTEGER NOT NULL,
                    `folder_id` TEXT,
                    `is_favorite` INTEGER NOT NULL,
                    `is_offline` INTEGER NOT NULL,
                    `is_encrypted` INTEGER NOT NULL,
                    `sync_state` TEXT NOT NULL,
                    `last_opened_at` INTEGER,
                    `last_read_page` INTEGER NOT NULL,
                    `extracted_text` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            sqlDb.execSQL(
                """
                CREATE TABLE `folders` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `parent_id` TEXT,
                    `is_personal_category` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            sqlDb.execSQL(
                """
                CREATE TABLE `annotations` (
                    `id` TEXT NOT NULL,
                    `file_id` TEXT NOT NULL,
                    `page` INTEGER NOT NULL,
                    `type` TEXT NOT NULL,
                    `rects_json` TEXT NOT NULL,
                    `color` INTEGER NOT NULL,
                    `note_text` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `sync_state` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            sqlDb.execSQL(
                """
                CREATE TABLE `bookmarks` (
                    `id` TEXT NOT NULL,
                    `file_id` TEXT NOT NULL,
                    `page` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            sqlDb.execSQL(
                """
                CREATE TABLE `sync_queue` (
                    `id` TEXT NOT NULL,
                    `file_id` TEXT NOT NULL,
                    `operation` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `retry_count` INTEGER NOT NULL,
                    `next_retry_at` INTEGER NOT NULL,
                    `last_error` TEXT,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            sqlDb.execSQL("INSERT INTO `folders` VALUES ('folder_personal_documents', 'Personal Documents', NULL, 1, 100)")
            sqlDb.execSQL("INSERT INTO `folders` VALUES ('folder_work', 'Work', NULL, 0, 100)")
            sqlDb.execSQL(
                """
                INSERT INTO `pdf_files` VALUES
                ('pdf_1', 'Regular.pdf', NULL, '/files/r.pdf', NULL, 1024, 5, 'folder_work', 1, 1, 0, 'SYNCED', NULL, 0, NULL, 100, 200, NULL),
                ('pdf_2', 'Personal.pdf', NULL, '/files/p.pdf', NULL, 2048, 3, 'folder_personal_documents', 0, 1, 0, 'PENDING', NULL, 0, NULL, 100, 200, NULL),
                ('pdf_3', 'Encrypted.pdf', NULL, '/files/e.enc', NULL, 4096, 8, NULL, 0, 1, 1, 'PENDING', NULL, 0, NULL, 100, 200, NULL)
                """.trimIndent()
            )
            sqlDb.execSQL("INSERT INTO `annotations` VALUES ('ann_1', 'pdf_1', 2, 'HIGHLIGHT', '[]', 1, 'Note', 100, 100, 'PENDING')")
            sqlDb.execSQL("INSERT INTO `bookmarks` VALUES ('bm_1', 'pdf_1', 3, 100)")
            sqlDb.version = 1
        }

        val roomDb = openMigratedRoomDb(context, dbFile)
        try {
            val allActive = roomDb.pdfFileDao().getAllActiveSnapshot()
            assertEquals(3, allActive.size)

            val regular = roomDb.pdfFileDao().getById("pdf_1")
            assertNotNull(regular)
            assertFalse(regular!!.isSecure)
            assertEquals("folder_work", regular.folderId)

            val personal = roomDb.pdfFileDao().getById("pdf_2")
            assertNotNull(personal)
            assertTrue(personal!!.isSecure)
            assertNull(personal.folderId)

            val encrypted = roomDb.pdfFileDao().getById("pdf_3")
            assertNotNull(encrypted)
            assertTrue(encrypted!!.isSecure)

            assertEquals(1, roomDb.annotationDao().getForFileSnapshot("pdf_1").size)
            val bookmarks = roomDb.bookmarkDao().getForFileSnapshot("pdf_1")
            assertEquals(1, bookmarks.size)
            assertEquals("", bookmarks.first().label)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `migrate from v2 with undefined column defaults and missing indices passes validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_mig_v2_${System.nanoTime()}.db").apply {
            parentFile?.mkdirs()
            delete()
        }

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE `pdf_files` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `drive_id` TEXT,
                    `local_path` TEXT,
                    `cache_path` TEXT,
                    `thumbnail_path` TEXT,
                    `size_bytes` INTEGER NOT NULL,
                    `page_count` INTEGER NOT NULL,
                    `folder_id` TEXT,
                    `is_favorite` INTEGER NOT NULL,
                    `is_offline` INTEGER NOT NULL,
                    `is_secure` INTEGER NOT NULL,
                    `is_encrypted` INTEGER NOT NULL,
                    `has_password` INTEGER NOT NULL,
                    `sync_state` TEXT NOT NULL,
                    `last_opened_at` INTEGER,
                    `last_read_page` INTEGER NOT NULL,
                    `content_hash` TEXT,
                    `extracted_text` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            sqlDb.execSQL("CREATE TABLE `folders` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `parent_id` TEXT, `is_personal_category` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            sqlDb.execSQL("CREATE TABLE `annotations` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `type` TEXT NOT NULL, `rects_json` TEXT NOT NULL, `color` INTEGER NOT NULL, `note_text` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE TABLE `bookmarks` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `label` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE TABLE `sync_queue` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `operation` TEXT NOT NULL, `status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `next_retry_at` INTEGER NOT NULL, `last_error` TEXT, PRIMARY KEY(`id`))")

            sqlDb.execSQL(
                """
                INSERT INTO `pdf_files` VALUES
                ('pdf_v2', 'DocV2.pdf', 'drv_1', '/files/v2.pdf', NULL, '/thumbs/v2.png', 5000, 12, NULL, 1, 1, 0, 0, 0, 'SYNCED', 999, 4, 'hash', NULL, 100, 200, NULL)
                """.trimIndent()
            )
            sqlDb.version = 2
        }

        val roomDb = openMigratedRoomDb(context, dbFile)
        try {
            val loaded = roomDb.pdfFileDao().getById("pdf_v2")
            assertNotNull(loaded)
            assertEquals("DocV2.pdf", loaded!!.title)
            assertEquals("drv_1", loaded.driveId)
            assertEquals(4, loaded.lastReadPage)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `migrate from v3 with undefined defaults and missing indices passes validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_mig_v3_${System.nanoTime()}.db").apply {
            parentFile?.mkdirs()
            delete()
        }

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE `pdf_files` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `drive_id` TEXT,
                    `local_path` TEXT,
                    `cache_path` TEXT,
                    `thumbnail_path` TEXT,
                    `size_bytes` INTEGER NOT NULL,
                    `page_count` INTEGER NOT NULL,
                    `folder_id` TEXT,
                    `is_favorite` INTEGER NOT NULL,
                    `is_offline` INTEGER NOT NULL,
                    `is_secure` INTEGER NOT NULL DEFAULT 0,
                    `is_encrypted` INTEGER NOT NULL,
                    `has_password` INTEGER NOT NULL DEFAULT 0,
                    `sync_state` TEXT NOT NULL,
                    `last_opened_at` INTEGER,
                    `last_read_page` INTEGER NOT NULL,
                    `content_hash` TEXT,
                    `extracted_text` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            sqlDb.execSQL("CREATE TABLE `folders` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `parent_id` TEXT, `is_personal_category` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            sqlDb.execSQL("CREATE TABLE `annotations` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `type` TEXT NOT NULL, `rects_json` TEXT NOT NULL, `color` INTEGER NOT NULL, `note_text` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE TABLE `bookmarks` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `label` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE TABLE `sync_queue` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `operation` TEXT NOT NULL, `status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `next_retry_at` INTEGER NOT NULL, `last_error` TEXT, PRIMARY KEY(`id`))")

            sqlDb.execSQL(
                """
                INSERT INTO `pdf_files` VALUES
                ('pdf_v3', 'DocV3.pdf', NULL, '/files/v3.pdf', NULL, NULL, 2500, 6, NULL, 0, 0, 1, 1, 0, 'PENDING', NULL, 0, NULL, NULL, 100, 200, NULL)
                """.trimIndent()
            )
            sqlDb.version = 3
        }

        val roomDb = openMigratedRoomDb(context, dbFile)
        try {
            val loaded = roomDb.pdfFileDao().getById("pdf_v3")
            assertNotNull(loaded)
            assertTrue(loaded!!.isSecure)
            assertTrue(loaded.isEncrypted)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `migrate from v4 creates translations_cache table and permits insert and query`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_mig_v4_${System.nanoTime()}.db").apply {
            parentFile?.mkdirs()
            delete()
        }

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE `pdf_files` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `drive_id` TEXT,
                    `local_path` TEXT,
                    `cache_path` TEXT,
                    `thumbnail_path` TEXT,
                    `size_bytes` INTEGER NOT NULL,
                    `page_count` INTEGER NOT NULL,
                    `folder_id` TEXT,
                    `is_favorite` INTEGER NOT NULL,
                    `is_offline` INTEGER NOT NULL,
                    `is_secure` INTEGER NOT NULL DEFAULT 0,
                    `is_encrypted` INTEGER NOT NULL DEFAULT 0,
                    `has_password` INTEGER NOT NULL DEFAULT 0,
                    `sync_state` TEXT NOT NULL,
                    `last_opened_at` INTEGER,
                    `last_read_page` INTEGER NOT NULL,
                    `content_hash` TEXT,
                    `extracted_text` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_folder_id` ON `pdf_files` (`folder_id`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_is_favorite` ON `pdf_files` (`is_favorite`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_is_secure` ON `pdf_files` (`is_secure`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_last_opened_at` ON `pdf_files` (`last_opened_at`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_drive_id` ON `pdf_files` (`drive_id`)")
            sqlDb.execSQL("CREATE INDEX `index_pdf_files_deleted_at` ON `pdf_files` (`deleted_at`)")
            sqlDb.execSQL("CREATE TABLE `folders` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `parent_id` TEXT, `is_personal_category` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            sqlDb.execSQL("CREATE INDEX `index_folders_parent_id` ON `folders` (`parent_id`)")
            sqlDb.execSQL("CREATE TABLE `annotations` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `type` TEXT NOT NULL, `rects_json` TEXT NOT NULL, `color` INTEGER NOT NULL, `note_text` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE INDEX `index_annotations_file_id_page` ON `annotations` (`file_id`, `page`)")
            sqlDb.execSQL("CREATE TABLE `bookmarks` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `page` INTEGER NOT NULL, `label` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sqlDb.execSQL("CREATE INDEX `index_bookmarks_file_id_page` ON `bookmarks` (`file_id`, `page`)")
            sqlDb.execSQL("CREATE TABLE `sync_queue` (`id` TEXT NOT NULL, `file_id` TEXT NOT NULL, `operation` TEXT NOT NULL, `status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `next_retry_at` INTEGER NOT NULL, `last_error` TEXT, PRIMARY KEY(`id`))")
            sqlDb.execSQL("CREATE INDEX `index_sync_queue_file_id_operation` ON `sync_queue` (`file_id`, `operation`)")
            sqlDb.execSQL("CREATE INDEX `index_sync_queue_status` ON `sync_queue` (`status`)")
            sqlDb.version = 4
        }

        val roomDb = openMigratedRoomDb(context, dbFile)
        try {
            val dao = roomDb.translationCacheDao()
            val entity = com.example.data.local.entity.TranslationCacheEntity(
                sourceTextHash = "abc123hash",
                sourceLanguage = "ENGLISH",
                targetLanguage = "BENGALI",
                result = "অনুবাদ পরীক্ষা"
            )
            dao.insertTranslation(entity)

            val cached = dao.getCachedResult("abc123hash", "ENGLISH", "BENGALI")
            assertEquals("অনুবাদ পরীক্ষা", cached)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }
}

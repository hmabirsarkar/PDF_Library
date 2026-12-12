package com.example.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Non-destructive Room database migration from version 1 to 2.
 * - Adds thumbnail_path, is_secure, has_password, and content_hash columns if missing.
 * - Migrates existing rows: old Personal Documents and Secure Folder rows receive is_secure = 1.
 * - Rebuilds pdf_files so column defaults and indices match the current Room entity schema.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val pdfCols = getTableColumns(db, "pdf_files")
        if ("thumbnail_path" !in pdfCols) {
            db.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `thumbnail_path` TEXT DEFAULT NULL")
        }
        if ("is_secure" !in pdfCols) {
            db.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `is_secure` INTEGER NOT NULL DEFAULT 0")
        }
        if ("has_password" !in pdfCols) {
            db.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `has_password` INTEGER NOT NULL DEFAULT 0")
        }
        if ("content_hash" !in pdfCols) {
            db.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `content_hash` TEXT DEFAULT NULL")
        }

        val folderCols = getTableColumns(db, "folders")
        val personalFolderPredicate = if ("is_personal_category" in folderCols) {
            "`is_personal_category` = 1 OR "
        } else {
            ""
        }
        val encryptedPredicate = if ("is_encrypted" in pdfCols) {
            "`is_encrypted` = 1 OR "
        } else {
            ""
        }

        // Migrate existing rows: old Personal Documents and Secure Folder rows get is_secure = true
        db.execSQL(
            """
            UPDATE `pdf_files`
            SET `is_secure` = 1
            WHERE $encryptedPredicate`folder_id` IN (
                SELECT `id` FROM `folders`
                WHERE $personalFolderPredicate`name` LIKE '%Personal%'
                   OR `name` LIKE '%ব্যক্তিগত%'
                   OR `name` LIKE '%Secure%'
                   OR `name` LIKE '%সুরক্ষিত%'
            )
            OR `local_path` LIKE '%secure%'
            OR `title` LIKE '%[Secure]%'
            """.trimIndent()
        )

        rebuildPdfFilesTable(db)
    }
}

/**
 * Room database migration from version 2 to 3.
 * Consolidates Personal Documents and Secure Folder into a single Secure Folder (`is_secure = 1`)
 * and removes the legacy Personal Documents category folder from My PDFs.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val pdfCols = getTableColumns(db, "pdf_files")
        val folderCols = getTableColumns(db, "folders")
        val personalFolderWhere = if ("is_personal_category" in folderCols) {
            "`is_personal_category` = 1 OR `id` = 'folder_personal_documents'"
        } else {
            "`id` = 'folder_personal_documents'"
        }
        val encryptedClause = if ("is_encrypted" in pdfCols) "`is_encrypted` = 1 OR " else ""
        val secureClause = if ("is_secure" in pdfCols) "`is_secure` = 1 OR " else ""

        if ("is_secure" in pdfCols) {
            db.execSQL(
                """
                UPDATE `pdf_files`
                SET `is_secure` = 1, `folder_id` = NULL
                WHERE $encryptedClause$secureClause`folder_id` = 'folder_personal_documents'
                   OR `folder_id` IN (
                       SELECT `id` FROM `folders`
                       WHERE $personalFolderWhere
                   )
                """.trimIndent()
            )
        }
        db.execSQL("DELETE FROM `folders` WHERE $personalFolderWhere")
    }
}

/**
 * Room database migration from version 3 to 4.
 * Rebuilds `pdf_files` (and `bookmarks` if needed) so every column's DEFAULT value, nullability,
 * and all indices match Room's generated schema regardless of whether the user upgraded from v1, v2, or v3.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        rebuildPdfFilesTable(db)
        rebuildBookmarksTableIfNeeded(db)
        ensureRemainingIndices(db)
        db.execSQL("UPDATE `pdf_files` SET `is_secure` = 1 WHERE `is_encrypted` = 1")
    }
}

private fun getTableColumns(db: SupportSQLiteDatabase, tableName: String): Set<String> {
    val columns = mutableSetOf<String>()
    db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
        val nameIdx = cursor.getColumnIndex("name")
        while (cursor.moveToNext()) {
            if (nameIdx >= 0) {
                columns.add(cursor.getString(nameIdx))
            }
        }
    }
    return columns
}

private fun isForeignKeysEnabled(db: SupportSQLiteDatabase): Boolean {
    db.query("PRAGMA foreign_keys").use { cursor ->
        return cursor.moveToFirst() && cursor.getInt(0) == 1
    }
}

private fun rebuildPdfFilesTable(db: SupportSQLiteDatabase) {
    val existing = getTableColumns(db, "pdf_files")
    if (existing.isEmpty()) return

    val foreignKeysOn = isForeignKeysEnabled(db)
    if (foreignKeysOn) {
        db.execSQL("DROP TABLE IF EXISTS `_mig_tmp_annotations`")
        db.execSQL("DROP TABLE IF EXISTS `_mig_tmp_bookmarks`")
        db.execSQL("CREATE TEMP TABLE `_mig_tmp_annotations` AS SELECT * FROM `annotations`")
        db.execSQL("CREATE TEMP TABLE `_mig_tmp_bookmarks` AS SELECT * FROM `bookmarks`")
    }

    db.execSQL("DROP TABLE IF EXISTS `pdf_files_new`")
    db.execSQL(
        """
        CREATE TABLE `pdf_files_new` (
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

    fun reqText(col: String, fallback: String): String =
        if (col in existing) "COALESCE(`$col`, $fallback)" else fallback

    fun reqInt(col: String, fallback: String = "0"): String =
        if (col in existing) "COALESCE(`$col`, $fallback)" else fallback

    fun opt(col: String): String =
        if (col in existing) "`$col`" else "NULL"

    val selectExprs = listOf(
        "`id`",
        reqText("title", "''"),
        opt("drive_id"),
        opt("local_path"),
        opt("cache_path"),
        opt("thumbnail_path"),
        reqInt("size_bytes"),
        reqInt("page_count"),
        opt("folder_id"),
        reqInt("is_favorite"),
        reqInt("is_offline"),
        reqInt("is_secure"),
        reqInt("is_encrypted"),
        reqInt("has_password"),
        reqText("sync_state", "'PENDING'"),
        opt("last_opened_at"),
        reqInt("last_read_page"),
        opt("content_hash"),
        opt("extracted_text"),
        reqInt("created_at"),
        reqInt("updated_at"),
        opt("deleted_at")
    ).joinToString(", ")

    db.execSQL(
        """
        INSERT INTO `pdf_files_new` (
            `id`, `title`, `drive_id`, `local_path`, `cache_path`, `thumbnail_path`,
            `size_bytes`, `page_count`, `folder_id`, `is_favorite`, `is_offline`,
            `is_secure`, `is_encrypted`, `has_password`, `sync_state`,
            `last_opened_at`, `last_read_page`, `content_hash`, `extracted_text`,
            `created_at`, `updated_at`, `deleted_at`
        )
        SELECT $selectExprs FROM `pdf_files`
        """.trimIndent()
    )

    db.execSQL("DROP TABLE `pdf_files`")
    db.execSQL("ALTER TABLE `pdf_files_new` RENAME TO `pdf_files`")

    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_drive_id` ON `pdf_files` (`drive_id`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_folder_id` ON `pdf_files` (`folder_id`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_deleted_at` ON `pdf_files` (`deleted_at`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_last_opened_at` ON `pdf_files` (`last_opened_at`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_is_secure` ON `pdf_files` (`is_secure`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_is_favorite` ON `pdf_files` (`is_favorite`)")

    if (foreignKeysOn) {
        db.execSQL("INSERT OR IGNORE INTO `annotations` SELECT * FROM `_mig_tmp_annotations`")
        db.execSQL("INSERT OR IGNORE INTO `bookmarks` SELECT * FROM `_mig_tmp_bookmarks`")
        db.execSQL("DROP TABLE IF EXISTS `_mig_tmp_annotations`")
        db.execSQL("DROP TABLE IF EXISTS `_mig_tmp_bookmarks`")
    }
}

private fun rebuildBookmarksTableIfNeeded(db: SupportSQLiteDatabase) {
    var hasValidLabelDefault = false
    val cols = mutableSetOf<String>()
    db.query("PRAGMA table_info(`bookmarks`)").use { cursor ->
        val nameIdx = cursor.getColumnIndex("name")
        val dfltIdx = cursor.getColumnIndex("dflt_value")
        while (cursor.moveToNext()) {
            val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
            cols.add(name)
            if (name == "label" && dfltIdx >= 0) {
                val dflt = cursor.getString(dfltIdx)
                hasValidLabelDefault = dflt == "''"
            }
        }
    }
    if (cols.isEmpty()) return
    if (hasValidLabelDefault) {
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_file_id_page` ON `bookmarks` (`file_id`, `page`)")
        return
    }

    db.execSQL("DROP TABLE IF EXISTS `bookmarks_new`")
    db.execSQL(
        """
        CREATE TABLE `bookmarks_new` (
            `id` TEXT NOT NULL,
            `file_id` TEXT NOT NULL,
            `page` INTEGER NOT NULL,
            `label` TEXT NOT NULL DEFAULT '',
            `created_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`file_id`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent()
    )
    val labelExpr = if ("label" in cols) "COALESCE(`label`, '')" else "''"
    db.execSQL(
        """
        INSERT INTO `bookmarks_new` (`id`, `file_id`, `page`, `label`, `created_at`)
        SELECT `id`, `file_id`, `page`, $labelExpr, `created_at` FROM `bookmarks`
        """.trimIndent()
    )
    db.execSQL("DROP TABLE `bookmarks`")
    db.execSQL("ALTER TABLE `bookmarks_new` RENAME TO `bookmarks`")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_file_id_page` ON `bookmarks` (`file_id`, `page`)")
}

private fun ensureRemainingIndices(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_folders_parent_id` ON `folders` (`parent_id`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_annotations_file_id_page` ON `annotations` (`file_id`, `page`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_file_id_operation` ON `sync_queue` (`file_id`, `operation`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_status` ON `sync_queue` (`status`)")
}

/**
 * Room database migration from version 4 to 5.
 * Creates the `translations_cache` table for caching ML Kit on-device translations.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `translations_cache` (
                `source_text_hash` TEXT NOT NULL,
                `source_language` TEXT NOT NULL,
                `target_language` TEXT NOT NULL,
                `result` TEXT NOT NULL,
                PRIMARY KEY(`source_text_hash`, `source_language`, `target_language`)
            )
            """.trimIndent()
        )
    }
}

/**
 * Room database migration from version 5 to 6.
 * Creates the `activity_log` table for 30-day activity logs and adds `reason_code`
 * and `operation_label_key` columns to `sync_queue`.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `activity_log` (
                `id` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `message_key` TEXT NOT NULL,
                `file_id` TEXT,
                `created_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_log_created_at` ON `activity_log` (`created_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_log_type` ON `activity_log` (`type`)")

        val syncCols = getTableColumns(db, "sync_queue")
        if ("reason_code" !in syncCols) {
            db.execSQL("ALTER TABLE `sync_queue` ADD COLUMN `reason_code` TEXT DEFAULT NULL")
        }
        if ("operation_label_key" !in syncCols) {
            db.execSQL("ALTER TABLE `sync_queue` ADD COLUMN `operation_label_key` TEXT DEFAULT NULL")
        }
    }
}

package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CommandCategoryEntity::class,
        CommandItemEntity::class,
        AttachmentEntity::class,
        NoteEntity::class,
        VaultEntryEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun commandDao(): CommandDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `attachments` (
                        `id` TEXT NOT NULL,
                        `commandId` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `isImage` INTEGER NOT NULL,
                        `captionFa` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_attachments_commandId` ON `attachments` (`commandId`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `commands` ADD COLUMN `shellType` TEXT NOT NULL DEFAULT 'PowerShell'"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `tag` TEXT NOT NULL DEFAULT '',
                        `linkedCategoryId` TEXT,
                        `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '',
                        `linkedCommandId` TEXT,
                        `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '',
                        `isPinned` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notes_isPinned` ON `notes` (`isPinned`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_entries` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL DEFAULT '',
                        `host` TEXT NOT NULL DEFAULT '',
                        `username` TEXT NOT NULL DEFAULT '',
                        `encryptedPassword` TEXT NOT NULL DEFAULT '',
                        `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_vault_entries_category` ON `vault_entries` (`category`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_vault_entries_updatedAt` ON `vault_entries` (`updatedAt`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "it_commands_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

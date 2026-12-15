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
        VaultEntryEntity::class,
        RemoteProfileEntity::class,
        SshKnownHostEntity::class,
        ContractEntity::class,
        TopologyMapEntity::class,
        ChecklistEntity::class,
        ChecklistStepEntity::class,
        DirectoryContactEntity::class,
        ParameterProfileEntity::class,
        CustomReferenceEntryEntity::class,
        SavedTargetDeviceEntity::class,
        ProjectEntity::class,
        ProjectTaskEntity::class
    ],
    version = 19,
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

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `remote_profiles` (
                        `id` TEXT NOT NULL,
                        `protocol` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `host` TEXT NOT NULL,
                        `port` INTEGER NOT NULL,
                        `username` TEXT NOT NULL DEFAULT '',
                        `domain` TEXT NOT NULL DEFAULT '',
                        `authType` TEXT NOT NULL DEFAULT 'PASSWORD',
                        `saveSecret` INTEGER NOT NULL DEFAULT 0,
                        `encryptedPassword` TEXT NOT NULL DEFAULT '',
                        `encryptedPrivateKey` TEXT NOT NULL DEFAULT '',
                        `encryptedKeyPassphrase` TEXT NOT NULL DEFAULT '',
                        `rdpFullscreen` INTEGER NOT NULL DEFAULT 1,
                        `rdpWidth` INTEGER NOT NULL DEFAULT 1920,
                        `rdpHeight` INTEGER NOT NULL DEFAULT 1080,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `lastConnectedAt` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_remote_profiles_protocol` ON `remote_profiles` (`protocol`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_remote_profiles_updatedAt` ON `remote_profiles` (`updatedAt`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ssh_known_hosts` (
                        `hostPortKey` TEXT NOT NULL,
                        `host` TEXT NOT NULL,
                        `port` INTEGER NOT NULL,
                        `keyType` TEXT NOT NULL,
                        `fingerprintSha256` TEXT NOT NULL,
                        `publicKeyBase64` TEXT NOT NULL,
                        `firstTrustedAt` INTEGER NOT NULL,
                        `lastVerifiedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`hostPortKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ssh_known_hosts_host` ON `ssh_known_hosts` (`host`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `contracts` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `partyOrVendor` TEXT NOT NULL DEFAULT '',
                        `category` TEXT NOT NULL DEFAULT '',
                        `contractCode` TEXT NOT NULL DEFAULT '',
                        `startDateMillis` INTEGER NOT NULL,
                        `endDateMillis` INTEGER NOT NULL,
                        `reminderDaysBefore` INTEGER NOT NULL DEFAULT 30,
                        `autoNotify` INTEGER NOT NULL DEFAULT 1,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_contracts_endDateMillis` ON `contracts` (`endDateMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_contracts_category` ON `contracts` (`category`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `topology_maps` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL DEFAULT '',
                        `filePath` TEXT NOT NULL,
                        `fileType` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_topology_maps_category` ON `topology_maps` (`category`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_topology_maps_updatedAt` ON `topology_maps` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `checklists` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL DEFAULT '',
                        `description` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_checklists_category` ON `checklists` (`category`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_checklists_updatedAt` ON `checklists` (`updatedAt`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `checklist_steps` (
                        `id` TEXT NOT NULL,
                        `checklistId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL DEFAULT 0,
                        `sortOrder` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_checklist_steps_checklistId` ON `checklist_steps` (`checklistId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `directory_contacts` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `roleOrCompany` TEXT NOT NULL DEFAULT '',
                        `phone` TEXT NOT NULL DEFAULT '',
                        `extensionOrEmail` TEXT NOT NULL DEFAULT '',
                        `notes` TEXT NOT NULL DEFAULT '',
                        `tag` TEXT NOT NULL DEFAULT '',
                        `isPinned` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_directory_contacts_tag` ON `directory_contacts` (`tag`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_directory_contacts_updatedAt` ON `directory_contacts` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parameter_profiles` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `commandId` TEXT NOT NULL DEFAULT '',
                        `valuesJson` TEXT NOT NULL DEFAULT '{}',
                        `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_parameter_profiles_commandId` ON `parameter_profiles` (`commandId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_parameter_profiles_updatedAt` ON `parameter_profiles` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `reminderAtMillis` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `isReminderActive` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `repeatInterval` TEXT NOT NULL DEFAULT 'NONE'")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `vault_entries` ADD COLUMN `ipsJson` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `vault_entries` ADD COLUMN `credentialsMetaJson` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `vault_entries` ADD COLUMN `encryptedCredentialsJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `isCompleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `completedAtMillis` INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `checklists` ADD COLUMN `attachmentsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_reference_entries` (
                        `id` TEXT NOT NULL,
                        `kind` TEXT NOT NULL DEFAULT 'پورت',
                        `codeOrPort` TEXT NOT NULL,
                        `protocolOrSource` TEXT NOT NULL DEFAULT '',
                        `titleFa` TEXT NOT NULL,
                        `descriptionFa` TEXT NOT NULL DEFAULT '',
                        `noteFa` TEXT NOT NULL DEFAULT '',
                        `isCustom` INTEGER NOT NULL DEFAULT 1,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_custom_reference_entries_kind` ON `custom_reference_entries` (`kind`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_custom_reference_entries_updatedAt` ON `custom_reference_entries` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `followUpsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_target_devices` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `hostOrIp` TEXT NOT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `linkedVaultEntryId` TEXT DEFAULT NULL,
                        `linkedVaultTitleSnapshot` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_target_devices_linkedVaultEntryId` ON `saved_target_devices` (`linkedVaultEntryId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_target_devices_updatedAt` ON `saved_target_devices` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `vault_entries` ADD COLUMN `attachmentsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `projects` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `category` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_status` ON `projects` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_updatedAt` ON `projects` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_tasks` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT DEFAULT NULL,
                        `title` TEXT NOT NULL,
                        `priority` TEXT NOT NULL DEFAULT 'MEDIUM',
                        `dueDateMillis` INTEGER DEFAULT NULL,
                        `status` TEXT NOT NULL DEFAULT 'TODO',
                        `notes` TEXT NOT NULL DEFAULT '',
                        `subtasksJson` TEXT NOT NULL DEFAULT '[]',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_tasks_projectId` ON `project_tasks` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_tasks_status` ON `project_tasks` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_tasks_dueDateMillis` ON `project_tasks` (`dueDateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_tasks_updatedAt` ON `project_tasks` (`updatedAt`)")
            }
        }

        val MIGRATION_20_19 = object : Migration(20, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `contracts_v19` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `partyOrVendor` TEXT NOT NULL DEFAULT '',
                        `category` TEXT NOT NULL DEFAULT '',
                        `contractCode` TEXT NOT NULL DEFAULT '',
                        `startDateMillis` INTEGER NOT NULL,
                        `endDateMillis` INTEGER NOT NULL,
                        `reminderDaysBefore` INTEGER NOT NULL DEFAULT 30,
                        `autoNotify` INTEGER NOT NULL DEFAULT 1,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `contracts_v19` (
                        `id`, `title`, `partyOrVendor`, `category`, `contractCode`,
                        `startDateMillis`, `endDateMillis`, `reminderDaysBefore`, `autoNotify`,
                        `notes`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`, `title`, `partyOrVendor`, `category`, `contractCode`,
                        `startDateMillis`, `endDateMillis`, `reminderDaysBefore`, `autoNotify`,
                        `notes`, `createdAt`, `updatedAt`
                    FROM `contracts`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `contracts`")
                db.execSQL("ALTER TABLE `contracts_v19` RENAME TO `contracts`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contracts_endDateMillis` ON `contracts` (`endDateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contracts_category` ON `contracts` (`category`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "it_commands_db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_20_19
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

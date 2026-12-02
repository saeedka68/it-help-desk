package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CommandRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.RemoteManifestDto
import com.example.data.remote.UpdateApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesDatabaseTest {

    private fun createDummyRepo(context: Context, db: AppDatabase): CommandRepository {
        val moshi = UpdateApi.createMoshi()
        return CommandRepository(
            dao = db.commandDao(),
            preferences = AppPreferences(context),
            updateApi = object : UpdateApi {
                override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                    return RemoteManifestDto(catalogVersion = "1.0.0")
                }
            },
            moshi = moshi,
            gitHubSyncApi = object : GitHubSyncApi {
                override suspend fun getFileContent(
                    authHeader: String?,
                    accept: String,
                    apiVersion: String,
                    owner: String,
                    repo: String,
                    path: String,
                    branch: String
                ) = error("unused")

                override suspend fun putFileContent(
                    authHeader: String,
                    accept: String,
                    apiVersion: String,
                    owner: String,
                    repo: String,
                    path: String,
                    body: com.example.data.remote.GitHubPutContentRequestDto
                ) = error("unused")
            },
            snapshotStorage = CatalogSnapshotStorage(context, moshi),
            tokenDecryptor = { "" }
        )
    }

    @Test
    fun `migration 3 to 4 preserves existing data and creates valid notes table`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_3_4_test.db"
        context.deleteDatabase(dbName)

        // Step 1: Create genuine v3 SQLite database with pre-existing rows
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE `categories` (
                                `id` TEXT NOT NULL,
                                `titleFa` TEXT NOT NULL,
                                `subtitleFa` TEXT NOT NULL,
                                `iconKey` TEXT NOT NULL,
                                `accentHex` INTEGER NOT NULL,
                                `sortOrder` INTEGER NOT NULL,
                                `isCustom` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE `commands` (
                                `id` TEXT NOT NULL,
                                `categoryId` TEXT NOT NULL,
                                `command` TEXT NOT NULL,
                                `titleFa` TEXT NOT NULL,
                                `descriptionFa` TEXT NOT NULL,
                                `notesFa` TEXT NOT NULL,
                                `shellType` TEXT NOT NULL DEFAULT 'PowerShell',
                                `requiresAdmin` INTEGER NOT NULL,
                                `isFavorite` INTEGER NOT NULL,
                                `isCustom` INTEGER NOT NULL,
                                `lastCopiedAt` INTEGER NOT NULL,
                                `copyCount` INTEGER NOT NULL,
                                `sortOrder` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL(
                            """
                            CREATE TABLE `attachments` (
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
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")

                        db.execSQL(
                            """
                            INSERT INTO `categories` (`id`, `titleFa`, `subtitleFa`, `iconKey`, `accentHex`, `sortOrder`, `isCustom`, `updatedAt`)
                            VALUES ('cat_v3', 'شبکه', 'توضیح', 'network', 4279592384, 1, 1, 1000)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `commands` (`id`, `categoryId`, `command`, `titleFa`, `descriptionFa`, `notesFa`, `shellType`, `requiresAdmin`, `isFavorite`, `isCustom`, `lastCopiedAt`, `copyCount`, `sortOrder`, `updatedAt`)
                            VALUES ('cmd_v3', 'cat_v3', 'ipconfig /all', 'نمایش شبکه', 'توضیح دستور', '', 'CMD', 0, 1, 1, 0, 3, 1, 1000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        // Step 2: Open with Room v5 + MIGRATION_3_4 & MIGRATION_4_5 (triggers schema validation)
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12,
                AppDatabase.MIGRATION_12_13,
                AppDatabase.MIGRATION_13_14,
                AppDatabase.MIGRATION_14_15,
                AppDatabase.MIGRATION_15_16
            )
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migratedDb.commandDao()
            val preservedCategory = dao.getCategoryById("cat_v3")
            val preservedCommand = dao.getCommandById("cmd_v3")
            assertNotNull(preservedCategory)
            assertEquals("شبکه", preservedCategory!!.titleFa)
            assertNotNull(preservedCommand)
            assertEquals("ipconfig /all", preservedCommand!!.command)
            assertEquals("CMD", preservedCommand.shellType)

            val repo = createDummyRepo(context, migratedDb)
            val noteId = repo.saveNote(
                existingId = null,
                title = "تنظیمات گیت‌وی",
                content = "IP: 192.168.1.1",
                tag = "شبکه",
                linkedCategoryId = "cat_v3",
                linkedCategoryTitleSnapshot = "شبکه",
                linkedCommandId = "cmd_v3",
                linkedCommandTitleSnapshot = "نمایش شبکه",
                isPinned = true
            )
            val savedNote = dao.getNoteById(noteId)
            assertNotNull(savedNote)
            assertTrue(savedNote!!.isPinned)
            assertEquals("شبکه", savedNote.tag)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `pinned notes appear first and deleting linked command or category never deletes note`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.commandDao()
            val repo = createDummyRepo(context, db)

            dao.upsertCategories(
                listOf(
                    CommandCategoryEntity(
                        id = "cat_net",
                        titleFa = "تست شبکه",
                        subtitleFa = "",
                        iconKey = "network",
                        accentHex = 0xFF1565C0L,
                        sortOrder = 1,
                        isCustom = true
                    )
                )
            )
            dao.upsertCommands(
                listOf(
                    CommandItemEntity(
                        id = "cmd_ping",
                        categoryId = "cat_net",
                        command = "ping 8.8.8.8",
                        titleFa = "پینگ گوگل",
                        descriptionFa = "تست اتصال",
                        isCustom = true
                    )
                )
            )

            val unpinnedId = repo.saveNote(
                existingId = null,
                title = "یادداشت عادی",
                content = "متن اول",
                tag = "عمومی",
                linkedCategoryId = null,
                linkedCategoryTitleSnapshot = "",
                linkedCommandId = null,
                linkedCommandTitleSnapshot = "",
                isPinned = false
            )
            val linkedPinnedId = repo.saveNote(
                existingId = null,
                title = "یادداشت پینگ",
                content = "بررسی تاخیر DNS",
                tag = "شبکه",
                linkedCategoryId = "cat_net",
                linkedCategoryTitleSnapshot = "تست شبکه",
                linkedCommandId = "cmd_ping",
                linkedCommandTitleSnapshot = "پینگ گوگل",
                isPinned = true
            )

            val orderedBefore = dao.observeAllNotes().first()
            assertEquals(2, orderedBefore.size)
            assertEquals(linkedPinnedId, orderedBefore.first().id)

            // Toggle pin off -> unpinned note updated later or unpinned behaves cleanly
            repo.toggleNotePinned(linkedPinnedId, currentPinned = true)
            assertEquals(false, dao.getNoteById(linkedPinnedId)?.isPinned)

            // Delete linked command and category: note MUST survive with snapshot labels preserved
            repo.deleteCommand("cmd_ping")
            repo.deleteCategory("cat_net")
            assertNull(dao.getCommandById("cmd_ping"))
            assertNull(dao.getCategoryById("cat_net"))

            val survivingNote = dao.getNoteById(linkedPinnedId)
            assertNotNull(survivingNote)
            assertEquals("تست شبکه", survivingNote!!.linkedCategoryTitleSnapshot)
            assertEquals("پینگ گوگل", survivingNote.linkedCommandTitleSnapshot)

            // Explicit note delete removes it
            repo.deleteNote(unpinnedId)
            assertNull(dao.getNoteById(unpinnedId))
            assertEquals(1, dao.getAllNotesOnce().size)
        } finally {
            db.close()
        }
    }
}

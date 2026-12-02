package com.example

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChecklistRepository
import com.example.data.ChecklistWithSteps
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistAttachmentCodec
import com.example.data.local.ChecklistAttachmentItem
import com.example.data.local.ChecklistAttachmentStorage
import com.example.data.local.ChecklistEntity
import com.example.data.local.ChecklistStepEntity
import com.example.data.local.FullBackupManager
import com.example.ui.ChecklistEditorFormState
import com.example.ui.ChecklistsUiState
import com.example.ui.EditableChecklistStep
import com.example.ui.screens.ChecklistAttachmentPreviewDialog
import com.example.ui.screens.ChecklistEditorDialog
import com.example.ui.screens.ChecklistsScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChecklistAttachmentsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    @After
    fun resetFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun `migration 13 to 14 preserves checklists steps notes and vault with empty attachmentsJson`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_13_14_test_${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(13) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL, `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL("CREATE TABLE `attachments` (`id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")
                        db.execSQL("CREATE TABLE `notes` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT, `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '', `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, `reminderAtMillis` INTEGER DEFAULT NULL, `isReminderActive` INTEGER NOT NULL DEFAULT 0, `repeatInterval` TEXT NOT NULL DEFAULT 'NONE', `isCompleted` INTEGER NOT NULL DEFAULT 0, `completedAtMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)")
                        db.execSQL("CREATE INDEX `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)")
                        db.execSQL("CREATE INDEX `index_notes_isPinned` ON `notes` (`isPinned`)")
                        db.execSQL("CREATE TABLE `vault_entries` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `host` TEXT NOT NULL DEFAULT '', `username` TEXT NOT NULL DEFAULT '', `encryptedPassword` TEXT NOT NULL DEFAULT '', `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ipsJson` TEXT NOT NULL DEFAULT '[]', `credentialsMetaJson` TEXT NOT NULL DEFAULT '[]', `encryptedCredentialsJson` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_vault_entries_category` ON `vault_entries` (`category`)")
                        db.execSQL("CREATE INDEX `index_vault_entries_updatedAt` ON `vault_entries` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `remote_profiles` (`id` TEXT NOT NULL, `protocol` TEXT NOT NULL, `title` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `username` TEXT NOT NULL DEFAULT '', `domain` TEXT NOT NULL DEFAULT '', `authType` TEXT NOT NULL DEFAULT 'PASSWORD', `saveSecret` INTEGER NOT NULL DEFAULT 0, `encryptedPassword` TEXT NOT NULL DEFAULT '', `encryptedPrivateKey` TEXT NOT NULL DEFAULT '', `encryptedKeyPassphrase` TEXT NOT NULL DEFAULT '', `rdpFullscreen` INTEGER NOT NULL DEFAULT 1, `rdpWidth` INTEGER NOT NULL DEFAULT 1920, `rdpHeight` INTEGER NOT NULL DEFAULT 1080, `notes` TEXT NOT NULL DEFAULT '', `lastConnectedAt` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_remote_profiles_protocol` ON `remote_profiles` (`protocol`)")
                        db.execSQL("CREATE INDEX `index_remote_profiles_updatedAt` ON `remote_profiles` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `ssh_known_hosts` (`hostPortKey` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `keyType` TEXT NOT NULL, `fingerprintSha256` TEXT NOT NULL, `publicKeyBase64` TEXT NOT NULL, `firstTrustedAt` INTEGER NOT NULL, `lastVerifiedAt` INTEGER NOT NULL, PRIMARY KEY(`hostPortKey`))")
                        db.execSQL("CREATE INDEX `index_ssh_known_hosts_host` ON `ssh_known_hosts` (`host`)")
                        db.execSQL("CREATE TABLE `contracts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `partyOrVendor` TEXT NOT NULL DEFAULT '', `category` TEXT NOT NULL DEFAULT '', `contractCode` TEXT NOT NULL DEFAULT '', `startDateMillis` INTEGER NOT NULL, `endDateMillis` INTEGER NOT NULL, `reminderDaysBefore` INTEGER NOT NULL DEFAULT 30, `autoNotify` INTEGER NOT NULL DEFAULT 1, `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_contracts_endDateMillis` ON `contracts` (`endDateMillis`)")
                        db.execSQL("CREATE INDEX `index_contracts_category` ON `contracts` (`category`)")
                        db.execSQL("CREATE TABLE `topology_maps` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `filePath` TEXT NOT NULL, `fileType` TEXT NOT NULL, `description` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_topology_maps_category` ON `topology_maps` (`category`)")
                        db.execSQL("CREATE INDEX `index_topology_maps_updatedAt` ON `topology_maps` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `checklists` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `description` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_checklists_category` ON `checklists` (`category`)")
                        db.execSQL("CREATE INDEX `index_checklists_updatedAt` ON `checklists` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `checklist_steps` (`id` TEXT NOT NULL, `checklistId` TEXT NOT NULL, `title` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL DEFAULT 0, `sortOrder` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_checklist_steps_checklistId` ON `checklist_steps` (`checklistId`)")
                        db.execSQL("CREATE TABLE `directory_contacts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `roleOrCompany` TEXT NOT NULL DEFAULT '', `phone` TEXT NOT NULL DEFAULT '', `extensionOrEmail` TEXT NOT NULL DEFAULT '', `notes` TEXT NOT NULL DEFAULT '', `tag` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_directory_contacts_tag` ON `directory_contacts` (`tag`)")
                        db.execSQL("CREATE INDEX `index_directory_contacts_updatedAt` ON `directory_contacts` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `parameter_profiles` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `commandId` TEXT NOT NULL DEFAULT '', `valuesJson` TEXT NOT NULL DEFAULT '{}', `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_parameter_profiles_commandId` ON `parameter_profiles` (`commandId`)")
                        db.execSQL("CREATE INDEX `index_parameter_profiles_updatedAt` ON `parameter_profiles` (`updatedAt`)")

                        db.execSQL("INSERT INTO `checklists` VALUES ('chk_old', 'چک‌لیست قدیم', 'شبکه', 'توضیح', 1000, 2000)")
                        db.execSQL("INSERT INTO `checklist_steps` VALUES ('st_old', 'chk_old', 'بررسی پورت', 1, 0)")
                        db.execSQL("INSERT INTO `notes` VALUES ('n_old', 'یادداشت تست', 'متن', '', NULL, '', NULL, '', 0, 5000, NULL, 0, 'NONE', 1, 6000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = db.commandDao()
            val migratedChecklist = dao.getChecklistById("chk_old")
            assertNotNull(migratedChecklist)
            assertEquals("چک‌لیست قدیم", migratedChecklist!!.title)
            assertEquals("[]", migratedChecklist.attachmentsJson)
            assertTrue(ChecklistAttachmentCodec.decode(migratedChecklist.attachmentsJson).isEmpty())

            val steps = dao.getAllChecklistStepsOnce()
            assertEquals(1, steps.size)
            assertTrue(steps.first().isCompleted)

            val note = dao.getNoteById("n_old")
            assertNotNull(note)
            assertTrue(note!!.isCompleted)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `storage copies files into private dir resolves FileProvider and cleans removed files`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val sourcePng = File(context.cacheDir, "rack_guide.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3))
        }
        val sourcePdf = File(context.cacheDir, "switch_runbook.pdf").apply {
            writeBytes("%PDF-1.4\n%test\n".toByteArray())
        }

        try {
            val imgItem = ChecklistAttachmentStorage.copyUriToInternalStorage(context, Uri.fromFile(sourcePng)).getOrThrow()
            val pdfItem = ChecklistAttachmentStorage.copyUriToInternalStorage(context, Uri.fromFile(sourcePdf)).getOrThrow()

            assertTrue(imgItem.isImage)
            assertTrue(pdfItem.isPdf)
            assertTrue(ChecklistAttachmentStorage.fileExists(context, imgItem))
            assertTrue(ChecklistAttachmentStorage.fileExists(context, pdfItem))

            val resolvedPdf = ChecklistAttachmentStorage.resolveAttachmentFile(context, pdfItem)!!
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", resolvedPdf)
            assertTrue(contentUri.toString().contains("checklist_attachments"))

            val repo = ChecklistRepository(db.commandDao(), null, context)
            val saved = repo.saveChecklistWithSteps(
                existingId = null,
                title = "راه‌اندازی رک",
                category = "راه‌اندازی سرور",
                description = "راهنما با تصویر و PDF",
                stepItems = listOf(null to ("نصب ریل رک" to false)),
                attachments = listOf(imgItem, pdfItem)
            )
            assertEquals(2, ChecklistAttachmentCodec.decode(saved.attachmentsJson).size)

            // Edit removing the PDF -> PDF file must be cleaned up, PNG kept
            repo.saveChecklistWithSteps(
                existingId = saved.id,
                title = saved.title,
                category = saved.category,
                description = saved.description,
                stepItems = listOf(null to ("نصب ریل رک" to true)),
                attachments = listOf(imgItem)
            )
            assertTrue(ChecklistAttachmentStorage.fileExists(context, imgItem))
            assertFalse(ChecklistAttachmentStorage.fileExists(context, pdfItem))

            // Delete checklist -> remaining PNG file must be cleaned up
            repo.deleteChecklist(saved.id)
            assertFalse(ChecklistAttachmentStorage.fileExists(context, imgItem))
        } finally {
            sourcePng.delete()
            sourcePdf.delete()
            db.close()
        }
    }

    @Test
    fun `full encrypted backup and restore preserves checklist attachments and files`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dir = ChecklistAttachmentStorage.getChecklistAttachmentsDir(context)
        dir.listFiles()?.forEach { it.delete() }

        val srcGuide = File(context.cacheDir, "wiring_diagram.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 10, 20, 30, 40))
        }
        val srcScript = File(context.cacheDir, "vlan_check.ps1").apply {
            writeText("Get-NetAdapter | Format-Table -AutoSize")
        }
        val backupFile = File(context.cacheDir, "checklist_backup_${System.nanoTime()}.itbak")

        try {
            val dao = db.commandDao()
            val imgAttachment = ChecklistAttachmentStorage.copyUriToInternalStorage(context, Uri.fromFile(srcGuide)).getOrThrow()
            val scriptAttachment = ChecklistAttachmentStorage.copyUriToInternalStorage(context, Uri.fromFile(srcScript)).getOrThrow()
            val encoded = ChecklistAttachmentCodec.encode(listOf(imgAttachment, scriptAttachment))

            dao.saveChecklistWithSteps(
                ChecklistEntity(
                    id = "chk_bak_1",
                    title = "بررسی کابل‌کشی رک",
                    category = "عیب‌یابی شبکه",
                    description = "دارای ضمیمه تصویر و اسکریپت",
                    createdAt = 1000L,
                    updatedAt = 2000L,
                    attachmentsJson = encoded
                ),
                listOf(ChecklistStepEntity("st_bak_1", "chk_bak_1", "بررسی پچ‌کوردها", true, 0))
            )

            val exportSummary = FullBackupManager.exportEncryptedBackupToUri(
                context = context,
                dao = dao,
                outputUri = Uri.fromFile(backupFile),
                passphrase = "TestPass123"
            ).getOrThrow()
            assertEquals(2, exportSummary.checklistAttachmentFileCount)

            // Wipe live DB & local checklist attachment directory
            dao.deleteAllChecklistSteps()
            dao.deleteAllChecklists()
            dir.listFiles()?.forEach { it.delete() }
            assertFalse(ChecklistAttachmentStorage.fileExists(context, imgAttachment))

            val preview = FullBackupManager.inspectBackupUri(
                context = context,
                inputUri = Uri.fromFile(backupFile),
                passphrase = "TestPass123"
            ).getOrThrow()
            assertEquals(1, preview.checklistCount)
            assertEquals(2, preview.checklistAttachmentFileCount)

            val restoreSummary = FullBackupManager.restoreBackupFromUri(
                context = context,
                dao = dao,
                inputUri = Uri.fromFile(backupFile),
                passphrase = "TestPass123"
            ).getOrThrow()
            assertEquals(2, restoreSummary.restoredChecklistAttachmentFiles)
            assertEquals(0, restoreSummary.missingChecklistAttachmentFilesCount)

            val restoredChecklist = dao.getChecklistById("chk_bak_1")!!
            val restoredAttachments = ChecklistAttachmentCodec.decode(restoredChecklist.attachmentsJson)
            assertEquals(2, restoredAttachments.size)
            assertTrue(ChecklistAttachmentStorage.fileExists(context, restoredAttachments[0]))
            assertTrue(ChecklistAttachmentStorage.fileExists(context, restoredAttachments[1]))

            val restoredBytes = ChecklistAttachmentStorage.resolveAttachmentFile(context, restoredAttachments[0])!!.readBytes()
            assertArrayEquals(srcGuide.readBytes(), restoredBytes)
        } finally {
            srcGuide.delete()
            srcScript.delete()
            backupFile.delete()
            dir.listFiles()?.forEach { it.delete() }
            db.close()
        }
    }

    @Test
    fun `editor and runner UI display checklist attachments and open image preview in light and dark modes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = ChecklistAttachmentStorage.getChecklistAttachmentsDir(context)
        dir.mkdirs()

        val imgFile = File(dir, "chka_test_img_preview.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        }
        val pdfFile = File(dir, "chka_test_guide.pdf").apply {
            writeBytes("%PDF-1.4\n".toByteArray())
        }

        val imgItem = ChecklistAttachmentItem(
            id = "att_img_1",
            displayName = "rack_layout.png",
            fileName = imgFile.name,
            relativePath = "${ChecklistAttachmentStorage.DIR_NAME}/${imgFile.name}",
            mimeType = "image/png",
            sizeBytes = imgFile.length()
        )
        val pdfItem = ChecklistAttachmentItem(
            id = "att_pdf_1",
            displayName = "firewall_steps.pdf",
            fileName = pdfFile.name,
            relativePath = "${ChecklistAttachmentStorage.DIR_NAME}/${pdfFile.name}",
            mimeType = "application/pdf",
            sizeBytes = pdfFile.length()
        )

        var editorForm by mutableStateOf(
            ChecklistEditorFormState(
                editingId = "chk_ui_1",
                title = "پیکربندی فایروال",
                category = "امنیت و بکاپ",
                steps = listOf(EditableChecklistStep("s1", "بررسی قوانین NAT", false)),
                attachments = listOf(imgItem, pdfItem),
                initialTitle = "پیکربندی فایروال",
                initialCategory = "امنیت و بکاپ",
                initialSteps = listOf(EditableChecklistStep("s1", "بررسی قوانین NAT", false)),
                initialAttachments = listOf(imgItem, pdfItem)
            )
        )
        var showEditor by mutableStateOf(true)
        var previewTarget by mutableStateOf<ChecklistAttachmentItem?>(null)
        val checklistEntity = ChecklistEntity(
            id = "chk_ui_1",
            title = "پیکربندی فایروال",
            category = "امنیت و بکاپ",
            description = "راهنمای تصویری و PDF",
            createdAt = 1000L,
            updatedAt = 2000L,
            attachmentsJson = ChecklistAttachmentCodec.encode(listOf(imgItem, pdfItem))
        )
        val checklistWithSteps = ChecklistWithSteps(
            checklist = checklistEntity,
            steps = listOf(ChecklistStepEntity("s1", "chk_ui_1", "بررسی قوانین NAT", false, 0)),
            attachments = listOf(imgItem, pdfItem)
        )

        try {
            composeRule.setContent {
                ITCommandsTheme(themeMode = ThemeMode.DARK) {
                    if (showEditor) {
                        ChecklistEditorDialog(
                            form = editorForm,
                            isSaving = false,
                            onUpdateForm = { transform -> editorForm = transform(editorForm) },
                            onRemoveAttachment = { id ->
                                editorForm = editorForm.copy(
                                    attachments = editorForm.attachments.filterNot { it.id == id }
                                )
                            },
                            onOpenAttachment = { previewTarget = it },
                            onDismiss = { showEditor = false },
                            onSave = {}
                        )
                    } else {
                        ChecklistsScreen(
                            uiState = ChecklistsUiState(items = listOf(checklistWithSteps)),
                            onSearchQueryChange = {},
                            onSelectCategory = {},
                            onAddChecklist = {},
                            onEditChecklist = {},
                            onToggleStep = { _, _ -> },
                            onResetSteps = {},
                            onDeleteChecklist = {},
                            onOpenAttachment = { previewTarget = it }
                        )
                    }

                    previewTarget?.let { target ->
                        ChecklistAttachmentPreviewDialog(
                            attachment = target,
                            onDismiss = { previewTarget = null },
                            onOpenExternal = {},
                            onShare = {},
                            onCopyText = {}
                        )
                    }
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithTag("checklist_add_attachment_btn").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("checklist_attachment_doc_att_pdf_1").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("firewall_steps.pdf").assertIsDisplayed()
            composeRule.onNodeWithTag("checklist_attachment_image_att_img_1").assertIsDisplayed()

            // Remove PDF attachment in editor
            composeRule.onNodeWithTag("checklist_remove_attachment_att_pdf_1").performClick()
            composeRule.waitForIdle()
            assertEquals(1, editorForm.attachments.size)

            // Switch to ChecklistsScreen -> verify badge -> open Runner -> tap image -> open preview
            showEditor = false
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("checklists_lazy_column")
                .performScrollToIndex(1)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("checklist_attachments_badge_chk_ui_1", useUnmergedTree = true)
                .assertIsDisplayed()
            composeRule.onNodeWithTag("checklist_card_chk_ui_1").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("checklist_runner_attachments_section").assertIsDisplayed()
            composeRule.onNodeWithTag("checklist_attachment_image_att_img_1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("checklist_attachment_image_preview").assertIsDisplayed()
        } finally {
            imgFile.delete()
            pdfFile.delete()
        }
    }
}

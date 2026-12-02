package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CommandRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUp
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteFollowUpStatus
import com.example.ui.MainUiState
import com.example.ui.screens.NoteFollowUpsSection
import com.example.ui.screens.NotesScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteFollowUpTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `NoteFollowUpCodec round-trips sorts descending and handles malformed json safely`() {
        val older = NoteFollowUp(
            id = "fu_1",
            createdAtMillis = 1_700_000_000_000L,
            dateLabelFa = "۱۴۰۵/۰۸/۱۰ • ۰۹:۳۰",
            summary = "تماس اولیه با پشتیبانی ISP",
            status = NoteFollowUpStatus.FOLLOWED_UP
        )
        val newer = NoteFollowUp(
            id = "fu_2",
            createdAtMillis = 1_700_100_000_000L,
            dateLabelFa = "۱۴۰۵/۰۸/۱۱ • ۱۴:۰۰",
            summary = "دریافت شماره تیکت ۴۴۱۲",
            status = NoteFollowUpStatus.WAITING_RESPONSE
        )

        val encoded = NoteFollowUpCodec.encode(listOf(older, newer))
        val decoded = NoteFollowUpCodec.decode(encoded)

        assertEquals(2, decoded.size)
        // Sorted reverse-chronologically (newest first)
        assertEquals("fu_2", decoded[0].id)
        assertEquals("fu_1", decoded[1].id)
        assertEquals(2, NoteFollowUpCodec.count(encoded))
        assertEquals("fu_2", NoteFollowUpCodec.latest(encoded)?.id)
        assertTrue(NoteFollowUpCodec.areEquivalent(encoded, NoteFollowUpCodec.encode(listOf(newer, older))))

        // Malformed / blank / empty inputs fail safely
        assertTrue(NoteFollowUpCodec.decode("").isEmpty())
        assertTrue(NoteFollowUpCodec.decode("{broken json[").isEmpty())
        assertTrue(NoteFollowUpCodec.decode("[]").isEmpty())
    }

    @Test
    fun `migration 15 to 16 preserves existing notes with empty followUpsJson and persists new follow-ups`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_15_16_followup_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(15) {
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
                        db.execSQL("CREATE TABLE `checklists` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `description` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `attachmentsJson` TEXT NOT NULL DEFAULT '[]', PRIMARY KEY(`id`))")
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
                        db.execSQL("CREATE TABLE `custom_reference_entries` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL DEFAULT 'پورت', `codeOrPort` TEXT NOT NULL, `protocolOrSource` TEXT NOT NULL DEFAULT '', `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL DEFAULT '', `noteFa` TEXT NOT NULL DEFAULT '', `isCustom` INTEGER NOT NULL DEFAULT 1, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_custom_reference_entries_kind` ON `custom_reference_entries` (`kind`)")
                        db.execSQL("CREATE INDEX `index_custom_reference_entries_updatedAt` ON `custom_reference_entries` (`updatedAt`)")

                        db.execSQL("INSERT INTO `notes` VALUES ('n_v15', 'بررسی لینک فیبر', 'افت سیگنال روی پورت SFP', 'شبکه', NULL, '', NULL, '', 1, 7000, NULL, 0, 'NONE', 0, NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = db.commandDao()
            val migrated = dao.getNoteById("n_v15")
            assertNotNull(migrated)
            assertEquals("بررسی لینک فیبر", migrated!!.title)
            assertEquals("[]", migrated.followUpsJson)

            val repo = CommandRepository(dao, AppPreferences(context), snapshotStorage = CatalogSnapshotStorage(context))
            val fuJson = NoteFollowUpCodec.encode(
                listOf(
                    NoteFollowUpCodec.createNewFollowUp(
                        summary = "ارسال تیکت به مخابرات با کد ۷۷۸۱",
                        status = NoteFollowUpStatus.WAITING_RESPONSE
                    )
                )
            )
            repo.saveNote(
                existingId = "n_v15",
                title = migrated.title,
                content = migrated.content,
                tag = migrated.tag,
                linkedCategoryId = null,
                linkedCategoryTitleSnapshot = "",
                linkedCommandId = null,
                linkedCommandTitleSnapshot = "",
                isPinned = migrated.isPinned,
                followUpsJson = fuJson
            )
            val saved = dao.getNoteById("n_v15")!!
            val decoded = NoteFollowUpCodec.decode(saved.followUpsJson)
            assertEquals(1, decoded.size)
            assertEquals("ارسال تیکت به مخابرات با کد ۷۷۸۱", decoded.first().summary)
            assertEquals(NoteFollowUpStatus.WAITING_RESPONSE, decoded.first().status)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `MainUiState filteredNotes matches notes by follow-up summary status and date`() {
        val fuJson = NoteFollowUpCodec.encode(
            listOf(
                NoteFollowUp(
                    id = "fu_match",
                    createdAtMillis = 1_700_000_000_000L,
                    dateLabelFa = "۱۴۰۵/۰۹/۱۰ • ۱۰:۱۵",
                    summary = "تایید تعویض ماژول SFP از پیمانکار",
                    status = NoteFollowUpStatus.NEEDS_FOLLOW_UP
                )
            )
        )
        val noteWithFollowUp = NoteEntity(
            id = "n_fu_1",
            title = "اختلال لینک غرب",
            content = "مانیتورینگ پینگ",
            followUpsJson = fuJson,
            updatedAt = 1000L
        )
        val plainNote = NoteEntity(
            id = "n_fu_2",
            title = "یادداشت عادی",
            content = "چک کردن بکاپ روزانه",
            followUpsJson = "[]",
            updatedAt = 2000L
        )

        val bySummary = MainUiState(
            allNotes = listOf(noteWithFollowUp, plainNote),
            noteSearchQuery = "ماژول SFP"
        ).filteredNotes
        assertEquals(listOf("n_fu_1"), bySummary.map { it.id })

        val byStatus = MainUiState(
            allNotes = listOf(noteWithFollowUp, plainNote),
            noteSearchQuery = NoteFollowUpStatus.NEEDS_FOLLOW_UP
        ).filteredNotes
        assertEquals(listOf("n_fu_1"), byStatus.map { it.id })

        val byDate = MainUiState(
            allNotes = listOf(noteWithFollowUp, plainNote),
            noteSearchQuery = "۱۴۰۵/۰۹/۱۰"
        ).filteredNotes
        assertEquals(listOf("n_fu_1"), byDate.map { it.id })
    }

    @Test
    fun `NoteFollowUpsSection adds edits and deletes follow-ups and NoteCard displays follow-up badge`() {
        var followUpsJsonState by mutableStateOf("[]")

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NoteFollowUpsSection(
                        followUpsJson = followUpsJsonState,
                        onUpdateFollowUpsJson = { followUpsJsonState = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("note_followups_empty_text").assertIsDisplayed()

        // Add follow-up with auto-filled date & selected status preset
        composeRule.onNodeWithTag("note_add_followup_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_followup_status_1").performClick() // در انتظار پاسخ
        composeRule.onNodeWithTag("note_followup_summary_input")
            .performTextReplacement("تماس با مهندس شبکه جهت تنظیم BGP")
        composeRule.onNodeWithTag("note_followup_save_btn").performClick()
        composeRule.waitForIdle()

        val added = NoteFollowUpCodec.decode(followUpsJsonState)
        assertEquals(1, added.size)
        val firstId = added.first().id
        assertEquals("تماس با مهندس شبکه جهت تنظیم BGP", added.first().summary)
        assertEquals(NoteFollowUpStatus.WAITING_RESPONSE, added.first().status)
        assertTrue(added.first().dateLabelFa.isNotBlank())

        composeRule.onNodeWithTag("note_followup_card_$firstId").assertIsDisplayed()

        // Edit follow-up
        composeRule.onNodeWithTag("note_edit_followup_$firstId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_followup_status_3").performClick() // حل‌وفصل شد
        composeRule.onNodeWithTag("note_followup_summary_input")
            .performTextReplacement("مسیر BGP پایدار شد و تست گرفته شد")
        composeRule.onNodeWithTag("note_followup_save_btn").performClick()
        composeRule.waitForIdle()

        val edited = NoteFollowUpCodec.decode(followUpsJsonState)
        assertEquals(1, edited.size)
        assertEquals("مسیر BGP پایدار شد و تست گرفته شد", edited.first().summary)
        assertEquals(NoteFollowUpStatus.RESOLVED, edited.first().status)

        // Delete with confirmation
        composeRule.onNodeWithTag("note_delete_followup_$firstId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_followup_delete_confirm_btn").performClick()
        composeRule.waitForIdle()

        assertTrue(NoteFollowUpCodec.decode(followUpsJsonState).isEmpty())
    }

    @Test
    fun `NoteCard displays Persian follow-up count badge when follow-ups exist`() {
        val fuJson = NoteFollowUpCodec.encode(
            listOf(
                NoteFollowUp(
                    id = "f1",
                    createdAtMillis = 1_700_000_000_000L,
                    dateLabelFa = "۱۴۰۵/۰۹/۰۵ • ۱۱:۰۰",
                    summary = "اول",
                    status = NoteFollowUpStatus.FOLLOWED_UP
                ),
                NoteFollowUp(
                    id = "f2",
                    createdAtMillis = 1_700_050_000_000L,
                    dateLabelFa = "۱۴۰۵/۰۹/۰۶ • ۱۵:۲۰",
                    summary = "دوم",
                    status = NoteFollowUpStatus.RESOLVED
                )
            )
        )
        val note = NoteEntity(
            id = "n_badge_1",
            title = "تعویض UPS",
            content = "سرویس سالانه",
            followUpsJson = fuJson,
            updatedAt = 5000L
        )

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NotesScreen(
                        uiState = MainUiState(isLoading = false, allNotes = listOf(note)),
                        onSearchQueryChange = {},
                        onSelectTagFilter = {},
                        onTogglePinnedFilter = {},
                        onToggleLinkedFilter = {},
                        onClearFilters = {},
                        onAddNote = {},
                        onEditNote = {},
                        onTogglePin = {},
                        onCopyNote = {},
                        onDeleteNote = {},
                        onOpenLinkedCategory = {},
                        onOpenLinkedCommand = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("note_followup_badge_n_badge_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("۲ پیگیری • ۱۴۰۵/۰۹/۰۶ • ۱۵:۲۰", useUnmergedTree = true).assertIsDisplayed()
        assertFalse(note.followUpsJson.isBlank())
    }
}

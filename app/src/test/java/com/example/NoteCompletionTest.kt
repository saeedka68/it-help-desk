package com.example

import android.app.AlarmManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CommandRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.JalaliDate
import com.example.data.local.NoteEntity
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.PersianCalendarUtils
import com.example.data.reminder.NoteReminderScheduler
import com.example.ui.MainUiState
import com.example.ui.NoteEditorFormState
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteCompletionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `migration 12 to 13 preserves notes commands vault and contracts with completion defaults`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_12_13_test_${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL, `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL("CREATE TABLE `attachments` (`id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")
                        db.execSQL("CREATE TABLE `notes` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT, `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '', `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, `reminderAtMillis` INTEGER DEFAULT NULL, `isReminderActive` INTEGER NOT NULL DEFAULT 0, `repeatInterval` TEXT NOT NULL DEFAULT 'NONE', PRIMARY KEY(`id`))")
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

                        db.execSQL("INSERT INTO `notes` VALUES ('note_v12', 'بررسی سوئیچ طبقه ۲', 'تغییر پورت ترانک', 'شبکه', NULL, '', NULL, '', 1, 9000, 1790000000000, 1, 'NONE')")
                        db.execSQL("INSERT INTO `contracts` VALUES ('c_v12', 'قرارداد اینترنت', 'ISP', 'شبکه', '101', 1000, 2000, 30, 1, '', 1000, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = db.commandDao()
            val migrated = dao.getNoteById("note_v12")
            assertNotNull(migrated)
            assertEquals("بررسی سوئیچ طبقه ۲", migrated!!.title)
            assertTrue(migrated.isPinned)
            assertTrue(migrated.isReminderActive)
            assertEquals(1790000000000L, migrated.reminderAtMillis)
            assertFalse(migrated.isCompleted)
            assertNull(migrated.completedAtMillis)

            val keptContract = dao.getContractById("c_v12")
            assertNotNull(keptContract)
            assertEquals("قرارداد اینترنت", keptContract!!.title)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `marking note completed cancels non-recurring reminder cleanly and unchecking clears timestamp`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = AppDatabase.getInstance(context)
        val dao = db.commandDao()
        val repo = CommandRepository(
            dao = dao,
            preferences = AppPreferences(context),
            snapshotStorage = CatalogSnapshotStorage(context)
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)

        val now = System.currentTimeMillis()
        val futureOneShot = now + 300_000L
        val noteId = repo.saveNote(
            existingId = null,
            title = "آپدیت کرنل سرور",
            content = "نیاز به ریبوت زمان‌بندی‌شده",
            tag = "سیستم",
            linkedCategoryId = null,
            linkedCategoryTitleSnapshot = "",
            linkedCommandId = null,
            linkedCommandTitleSnapshot = "",
            isPinned = false,
            reminderAtMillis = futureOneShot,
            isReminderActive = true,
            repeatInterval = NoteRepeatInterval.NONE
        )

        try {
            val initial = dao.getNoteById(noteId)!!
            assertTrue(NoteReminderScheduler.syncForNote(context, initial, nowMillis = now))
            val scheduledBefore = shadowAlarm.scheduledAlarms.size
            assertTrue(scheduledBefore > 0)

            val customCompletedMillis = PersianCalendarUtils.jalaliToStartOfDayMillis(JalaliDate(1405, 9, 8))
            val completed = repo.setNoteCompleted(
                note = initial,
                isCompleted = true,
                completedAtMillis = customCompletedMillis
            )!!
            NoteReminderScheduler.syncForNote(context, completed, nowMillis = now)

            assertTrue(completed.isCompleted)
            assertEquals(customCompletedMillis, completed.completedAtMillis)
            assertFalse(completed.isReminderActive)
            assertTrue(shadowAlarm.scheduledAlarms.size < scheduledBefore)

            // Unchecking clears completedAtMillis
            val reopened = repo.setNoteCompleted(
                note = completed,
                isCompleted = false,
                completedAtMillis = null
            )!!
            assertFalse(reopened.isCompleted)
            assertNull(reopened.completedAtMillis)
        } finally {
            NoteReminderScheduler.cancel(context, noteId)
            dao.deleteNoteById(noteId)
        }
    }

    @Test
    fun `note editor checkbox toggles completion defaults jalali date and allows custom date selection`() {
        var form by mutableStateOf(
            NoteEditorFormState.fromNote(null).copy(
                title = "تغییر رمز روتر",
                content = "تعویض رمز ادمین روتر مرکزی"
            )
        )

        composeRule.setContent {
            ITCommandsTheme {
                NoteEditorScreen(
                    form = form,
                    draftSavedAt = null,
                    categories = emptyList(),
                    commands = emptyList(),
                    onUpdateForm = { transform -> form = transform(form) },
                    onRestoreDraft = {},
                    onDismissDraft = {},
                    onNavigateBackClean = {},
                    onDiscardAndExit = {},
                    onSave = { _, _ -> }
                )
            }
        }

        val checkbox = composeRule.onNodeWithTag("note_editor_completed_checkbox")
        checkbox.performScrollTo().assertIsOff().performClick()
        composeRule.waitForIdle()

        assertTrue(form.isCompleted)
        val firstCompletedAt = form.completedAtMillis
        assertNotNull(firstCompletedAt)
        val expectedInitialLabel = "تاریخ انجام: ${PersianCalendarUtils.formatJalaliNumeric(firstCompletedAt!!)}"
        composeRule.onNodeWithTag("note_completed_date_selector").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(expectedInitialLabel).assertIsDisplayed()

        // Open Jalali picker and jump +1 month to verify custom date selection
        composeRule.onNodeWithTag("note_completed_date_selector").performClick()
        composeRule.onNodeWithText("+۱ ماه").performClick()
        composeRule.onNodeWithTag("persian_date_confirm_btn").performClick()
        composeRule.waitForIdle()

        val todayJalali = PersianCalendarUtils.epochMillisToJalali(System.currentTimeMillis())
        val expectedCustomJalali = PersianCalendarUtils.addJalaliMonths(todayJalali, 1)
        val expectedCustomText = "تاریخ انجام: ${PersianCalendarUtils.formatJalaliNumeric(expectedCustomJalali)}"
        composeRule.onNodeWithText(expectedCustomText).assertIsDisplayed()

        // Unchecking clears completedAtMillis
        composeRule.onNodeWithTag("note_editor_completed_checkbox").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(form.isCompleted)
        assertNull(form.completedAtMillis)
    }

    @Test
    fun `notes screen quick checkbox toggles completion badge and renders dark mode safely`() {
        val completedDate = PersianCalendarUtils.jalaliToStartOfDayMillis(JalaliDate(1405, 9, 8))
        var notesState by mutableStateOf(
            listOf(
                NoteEntity(
                    id = "n_comp_1",
                    title = "بررسی فایروال شعبه",
                    content = "کنترل رول‌های NAT خروجی",
                    isCompleted = false,
                    completedAtMillis = null,
                    updatedAt = completedDate
                )
            )
        )

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                NotesScreen(
                    uiState = MainUiState(
                        isLoading = false,
                        allNotes = notesState
                    ),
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
                    onOpenLinkedCommand = {},
                    onToggleCompleted = { target ->
                        notesState = notesState.map {
                            if (it.id == target.id) {
                                val nextDone = !it.isCompleted
                                it.copy(
                                    isCompleted = nextDone,
                                    completedAtMillis = if (nextDone) completedDate else null
                                )
                            } else {
                                it
                            }
                        }
                    }
                )
            }
        }

        // Initially unchecked, no completion badge
        composeRule.onNodeWithTag("note_complete_checkbox_n_comp_1").assertIsOff()
        composeRule.onNodeWithTag("note_completed_badge_n_comp_1").assertDoesNotExist()

        // Click checkbox -> shows completed badge with Jalali date
        composeRule.onNodeWithTag("note_complete_checkbox_n_comp_1").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("note_complete_checkbox_n_comp_1").assertIsOn()
        composeRule.onNodeWithTag("note_completed_badge_n_comp_1").assertIsDisplayed()
        composeRule.onNodeWithText("انجام شده • 1405/09/08").assertIsDisplayed()
        composeRule.onNodeWithTag("note_title_text_n_comp_1").assertIsDisplayed()
        composeRule.onNodeWithTag("note_content_text_n_comp_1").performScrollTo().assertIsDisplayed()

        // Click checkbox again -> reverts to pending cleanly
        composeRule.onNodeWithTag("note_complete_checkbox_n_comp_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_complete_checkbox_n_comp_1").assertIsOff()
        composeRule.onNodeWithTag("note_completed_badge_n_comp_1").assertDoesNotExist()
    }
}

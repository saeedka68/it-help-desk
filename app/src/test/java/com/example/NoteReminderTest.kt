package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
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
import com.example.data.reminder.NoteReminderReceiver
import com.example.data.reminder.NoteReminderScheduler
import com.example.data.worker.ContractReminderWorker
import com.example.ui.MainUiState
import com.example.ui.NoteEditorFormState
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.PersianDateTimePickerDialog
import com.example.ui.theme.ITCommandsTheme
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
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteReminderTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `migration 10 to 11 preserves existing notes and initializes reminder columns`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_10_11_test_${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL, `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL("CREATE TABLE `attachments` (`id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")
                        db.execSQL("CREATE TABLE `notes` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT, `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '', `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)")
                        db.execSQL("CREATE INDEX `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)")
                        db.execSQL("CREATE INDEX `index_notes_isPinned` ON `notes` (`isPinned`)")
                        db.execSQL("CREATE TABLE `vault_entries` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `host` TEXT NOT NULL DEFAULT '', `username` TEXT NOT NULL DEFAULT '', `encryptedPassword` TEXT NOT NULL DEFAULT '', `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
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

                        db.execSQL("INSERT INTO `notes` VALUES ('note_v10', 'یادداشت قدیمی', 'متن کامل قدیمی', 'شبکه', NULL, '', NULL, '', 1, 5500)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16, AppDatabase.MIGRATION_16_17, AppDatabase.MIGRATION_17_18, AppDatabase.MIGRATION_18_19, AppDatabase.MIGRATION_19_20)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = db.commandDao()
            val migrated = dao.getNoteById("note_v10")
            assertNotNull(migrated)
            assertEquals("یادداشت قدیمی", migrated!!.title)
            assertTrue(migrated.isPinned)
            assertNull(migrated.reminderAtMillis)
            assertFalse(migrated.isReminderActive)
            assertEquals(NoteRepeatInterval.NONE, migrated.repeatInterval)

            val repo = CommandRepository(
                dao = dao,
                preferences = AppPreferences(context),
                snapshotStorage = CatalogSnapshotStorage(context)
            )
            val futureAt = System.currentTimeMillis() + 3_600_000L
            val newId = repo.saveNote(
                existingId = null,
                title = "بکاپ شبانه",
                content = "بررسی لاگ پشتیبان",
                tag = "یادآوری",
                linkedCategoryId = null,
                linkedCategoryTitleSnapshot = "",
                linkedCommandId = null,
                linkedCommandTitleSnapshot = "",
                isPinned = false,
                reminderAtMillis = futureAt,
                isReminderActive = true,
                repeatInterval = NoteRepeatInterval.WEEKLY
            )
            val saved = dao.getNoteById(newId)
            assertNotNull(saved)
            assertEquals(futureAt, saved!!.reminderAtMillis)
            assertTrue(saved.isReminderActive)
            assertEquals(NoteRepeatInterval.WEEKLY, saved.repeatInterval)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `jalali date-time conversion formatting and recurring intervals work accurately`() {
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val jalali = JalaliDate(year = 1405, month = 6, day = 31)
        val millis = PersianCalendarUtils.jalaliDateTimeToEpochMillis(jalali, hour = 14, minute = 30, timeZone = tz)

        val roundTrip = PersianCalendarUtils.epochMillisToJalaliDateTime(millis, timeZone = tz)
        assertEquals(1405, roundTrip.date.year)
        assertEquals(6, roundTrip.date.month)
        assertEquals(31, roundTrip.date.day)
        assertEquals(14, roundTrip.hour)
        assertEquals(30, roundTrip.minute)

        assertEquals("1405/06/31 • 14:30", PersianCalendarUtils.formatJalaliDateTimeNumeric(millis, tz))
        assertEquals("31 شهریور 1405 • 14:30", PersianCalendarUtils.formatJalaliDateTimeReadable(millis, tz))

        // Monthly recurrence from 31 Shahrivar should clamp to 30 Mehr and preserve 14:30
        val nextMonthly = PersianCalendarUtils.computeNextReminderOccurrence(
            currentTriggerMillis = millis,
            repeatInterval = NoteRepeatInterval.MONTHLY,
            nowMillis = millis + 1000L,
            timeZone = tz
        )!!
        val nextMonthlyDt = PersianCalendarUtils.epochMillisToJalaliDateTime(nextMonthly, tz)
        assertEquals(1405, nextMonthlyDt.date.year)
        assertEquals(7, nextMonthlyDt.date.month)
        assertEquals(30, nextMonthlyDt.date.day)
        assertEquals(14, nextMonthlyDt.hour)
        assertEquals(30, nextMonthlyDt.minute)

        // Daily recurrence advances by 1 day preserving hour/minute
        val nextDaily = PersianCalendarUtils.computeNextReminderOccurrence(
            currentTriggerMillis = millis,
            repeatInterval = NoteRepeatInterval.DAILY,
            nowMillis = millis + 1000L,
            timeZone = tz
        )!!
        val nextDailyDt = PersianCalendarUtils.epochMillisToJalaliDateTime(nextDaily, tz)
        assertEquals(1405, nextDailyDt.date.year)
        assertEquals(7, nextDailyDt.date.month)
        assertEquals(1, nextDailyDt.date.day)
        assertEquals(14, nextDailyDt.hour)
        assertEquals(30, nextDailyDt.minute)

        // Weekly recurrence advances by 7 days preserving hour/minute
        val nextWeekly = PersianCalendarUtils.computeNextReminderOccurrence(
            currentTriggerMillis = millis,
            repeatInterval = NoteRepeatInterval.WEEKLY,
            nowMillis = millis + 1000L,
            timeZone = tz
        )!!
        val nextWeeklyDt = PersianCalendarUtils.epochMillisToJalaliDateTime(nextWeekly, tz)
        assertEquals(7, nextWeeklyDt.date.month)
        assertEquals(7, nextWeeklyDt.date.day)
        assertEquals(14, nextWeeklyDt.hour)
        assertEquals(30, nextWeeklyDt.minute)
    }

    @Test
    fun `scheduler and receiver trigger notifications advance recurring notes and cancel cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val db = AppDatabase.getInstance(context)
        val dao = db.commandDao()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifications = Shadows.shadowOf(notificationManager)

        val now = System.currentTimeMillis()
        val futureOneShot = now + 120_000L
        val oneShotNote = NoteEntity(
            id = "test_note_oneshot",
            title = "ریستارت سرویس DNS",
            content = "بررسی لاگ‌های bind9 بعد از آپدیت",
            reminderAtMillis = futureOneShot,
            isReminderActive = true,
            repeatInterval = NoteRepeatInterval.NONE,
            updatedAt = now
        )
        val recurringNote = NoteEntity(
            id = "test_note_recurring",
            title = "چک بکاپ هفتگی",
            content = "بررسی سلامت فایل‌های بکاپ NAS",
            reminderAtMillis = now + 60_000L,
            isReminderActive = true,
            repeatInterval = NoteRepeatInterval.WEEKLY,
            updatedAt = now
        )

        try {
            dao.upsertNote(oneShotNote)
            dao.upsertNote(recurringNote)

            assertTrue(NoteReminderScheduler.syncForNote(context, oneShotNote, nowMillis = now))
            assertTrue(NoteReminderScheduler.syncForNote(context, recurringNote, nowMillis = now))
            assertTrue(shadowAlarm.scheduledAlarms.isNotEmpty())

            // Fire one-shot receiver trigger -> posts notification & deactivates isReminderActive
            NoteReminderReceiver.handleReminderTrigger(context, oneShotNote.id, nowMillis = futureOneShot + 1000L)
            val afterOneShot = dao.getNoteById(oneShotNote.id)!!
            assertFalse(afterOneShot.isReminderActive)

            val oneShotNotif = shadowNotifications.getNotification(
                NoteReminderScheduler.notificationIdForNote(oneShotNote.id)
            )
            assertNotNull(oneShotNotif)
            val openPending = oneShotNotif.contentIntent
            assertNotNull(openPending)
            val launchedIntent: Intent = Shadows.shadowOf(openPending).savedIntent
            assertEquals(
                NoteReminderScheduler.ROUTE_NOTES_TARGET,
                launchedIntent.getStringExtra(ContractReminderWorker.EXTRA_TARGET_ROUTE)
            )
            assertEquals(
                oneShotNote.id,
                launchedIntent.getStringExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID)
            )

            // Fire recurring receiver trigger -> keeps active & schedules next week
            NoteReminderReceiver.handleReminderTrigger(context, recurringNote.id, nowMillis = now + 61_000L)
            val afterRecurring = dao.getNoteById(recurringNote.id)!!
            assertTrue(afterRecurring.isReminderActive)
            assertTrue((afterRecurring.reminderAtMillis ?: 0L) > recurringNote.reminderAtMillis!!)

            // Cancel removes pending alarm & clears notification
            NoteReminderScheduler.cancel(context, oneShotNote.id)
            assertNull(
                shadowNotifications.getNotification(
                    NoteReminderScheduler.notificationIdForNote(oneShotNote.id)
                )
            )
        } finally {
            NoteReminderScheduler.cancel(context, oneShotNote.id)
            NoteReminderScheduler.cancel(context, recurringNote.id)
            dao.deleteNoteById(oneShotNote.id)
            dao.deleteNoteById(recurringNote.id)
        }
    }

    @Test
    fun `note editor reminder section validates past time selects repeat and clears reminder`() {
        val pastMillis = System.currentTimeMillis() - 3_600_000L
        var form by mutableStateOf(
            NoteEditorFormState.fromNote(null).copy(
                title = "چک فایروال",
                content = "پورت 443 بررسی شود",
                reminderAtMillis = pastMillis,
                isReminderActive = true,
                repeatInterval = NoteRepeatInterval.NONE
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

        // Past active reminder triggers validation error on Save
        composeRule.onNodeWithTag("save_note_button").performScrollTo().performClick()
        composeRule.onNodeWithText(
            "زمان انتخاب‌شده برای یادآور در گذشته است. لطفاً زمان آینده انتخاب کنید یا یادآور را غیرفعال نمایید."
        ).assertIsDisplayed()

        // Selecting DAILY repeat updates form state
        composeRule.onNodeWithTag("note_repeat_option_DAILY").performScrollTo().performClick()
        assertEquals(NoteRepeatInterval.DAILY, form.repeatInterval)

        // Clearing reminder resets fields
        composeRule.onNodeWithTag("note_clear_reminder_btn").performScrollTo().performClick()
        assertNull(form.reminderAtMillis)
        assertFalse(form.isReminderActive)
        assertEquals(NoteRepeatInterval.NONE, form.repeatInterval)
    }

    @Test
    fun `persian datetime picker preset sets future timestamp`() {
        var confirmedMillis: Long? = null
        composeRule.setContent {
            ITCommandsTheme {
                PersianDateTimePickerDialog(
                    initialMillis = null,
                    onDismiss = {},
                    onConfirmMillis = { confirmedMillis = it }
                )
            }
        }

        composeRule.onNodeWithTag("note_preset_tomorrow").performClick()
        composeRule.onNodeWithTag("note_datetime_confirm_btn").performClick()

        assertNotNull(confirmedMillis)
        assertTrue(confirmedMillis!! > System.currentTimeMillis())
    }

    @Test
    fun `notes screen displays jalali reminder badge and toggles active reminders sheet switch`() {
        val futureMillis = PersianCalendarUtils.jalaliDateTimeToEpochMillis(
            JalaliDate(1408, 2, 15),
            hour = 10,
            minute = 45
        )
        var notesState by mutableStateOf(
            listOf(
                NoteEntity(
                    id = "n_rem_1",
                    title = "تمدید گواهی SSL",
                    content = "تمدید گواهی دامنه داخلی",
                    reminderAtMillis = futureMillis,
                    isReminderActive = true,
                    repeatInterval = NoteRepeatInterval.MONTHLY,
                    updatedAt = futureMillis - 10_000L
                )
            )
        )

        composeRule.setContent {
            ITCommandsTheme {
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
                    onToggleNoteReminder = { note, enabled ->
                        notesState = notesState.map {
                            if (it.id == note.id) it.copy(isReminderActive = enabled) else it
                        }
                    }
                )
            }
        }

        // Badge on NoteCard displays Jalali timestamp + repeat label
        composeRule.onNodeWithTag("note_reminder_badge_n_rem_1").assertIsDisplayed()
        composeRule.onNodeWithText("1408/02/15 • 10:45 • ماهانه").assertIsDisplayed()

        // Open Active Reminders Sheet & toggle Switch OFF
        composeRule.onNodeWithTag("notes_reminders_sheet_btn").performClick()
        composeRule.onNodeWithTag("active_reminder_item_n_rem_1").assertIsDisplayed()
        composeRule.onNodeWithTag("active_reminder_switch_n_rem_1").assertIsOn().performClick()
        composeRule.onNodeWithTag("active_reminder_switch_n_rem_1").assertIsOff()
        assertFalse(notesState.first().isReminderActive)
    }
}

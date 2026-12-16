package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.ContractRepository
import com.example.data.local.AppDatabase
import com.example.data.local.ContractEntity
import com.example.data.local.JalaliDate
import com.example.data.local.PersianCalendarUtils
import com.example.ui.ContractEditorFormState
import com.example.ui.ContractPriorityEngine
import com.example.ui.ContractUrgencyLevel
import com.example.ui.ContractsUiState
import com.example.ui.screens.ContractEditorDialog
import com.example.ui.screens.ContractsScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContractsAndRenewalsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `persian calendar converts dates accurately and clamps leap year 1-year renewal`() {
        val j = PersianCalendarUtils.gregorianToJalali(2026, 11, 21)
        assertEquals(JalaliDate(1405, 8, 30), j)

        val g = PersianCalendarUtils.jalaliToGregorian(1405, 8, 30)
        assertEquals(Triple(2026, 11, 21), g)

        // 1403 was a Jalali leap year (30 Esfand exists); 1404 is not leap -> clamps to 29 Esfand.
        assertTrue(PersianCalendarUtils.isJalaliLeapYear(1403))
        assertFalse(PersianCalendarUtils.isJalaliLeapYear(1404))
        val renewedLeap = PersianCalendarUtils.addJalaliYears(JalaliDate(1403, 12, 30), 1)
        assertEquals(JalaliDate(1404, 12, 29), renewedLeap)
    }

    @Test
    fun `priority engine sorts nearest expiration first and classifies green to red spectrum`() {
        val now = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.NOVEMBER, 21, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val farSafe = ContractEntity(
            id = "c_safe",
            title = "سرویس ایمیل",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -30),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 200)
        )
        val expired = ContractEntity(
            id = "c_expired",
            title = "پشتیبانی فایروال",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -400),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, -5)
        )
        val orangeSoon = ContractEntity(
            id = "c_orange",
            title = "اینترنت فیبر",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -345),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 20)
        )
        val criticalRed = ContractEntity(
            id = "c_critical",
            title = "گواهینامه SSL",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -360),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 3)
        )
        val cautionYellow = ContractEntity(
            id = "c_yellow",
            title = "لایسنس آنتی‌ویروس",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -300),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 60)
        )

        val sorted = ContractPriorityEngine.toSortedDisplayItems(
            listOf(farSafe, cautionYellow, orangeSoon, expired, criticalRed),
            nowMillis = now
        )

        assertEquals(
            listOf("c_expired", "c_critical", "c_orange", "c_yellow", "c_safe"),
            sorted.map { it.contract.id }
        )
        assertEquals(ContractUrgencyLevel.EXPIRED, sorted[0].urgency)
        assertEquals(ContractUrgencyLevel.CRITICAL_RED, sorted[1].urgency)
        assertEquals(ContractUrgencyLevel.WARNING_ORANGE, sorted[2].urgency)
        assertEquals(ContractUrgencyLevel.CAUTION_YELLOW, sorted[3].urgency)
        assertEquals(ContractUrgencyLevel.SAFE_GREEN, sorted[4].urgency)

        val summary = ContractPriorityEngine.computeSummary(sorted)
        assertEquals(5, summary.totalCount)
        assertEquals(1, summary.expiredCount)
        assertEquals(2, summary.expiringSoonCount) // critical (3) + orange (20)
        assertEquals(1, summary.cautionCount)
        assertEquals(1, summary.safeCount)
    }

    @Test
    fun `migration 6 to 7 preserves existing tables and renewContractOneYear updates priority live`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL DEFAULT 'PowerShell', `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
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
                        db.execSQL("INSERT INTO `notes` VALUES ('n_keep', 'یادداشت قدیمی', 'محتوا', 'شبکه', NULL, '', NULL, '', 0, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16, AppDatabase.MIGRATION_16_17, AppDatabase.MIGRATION_17_18, AppDatabase.MIGRATION_18_19, AppDatabase.MIGRATION_19_20)
            .allowMainThreadQueries()
            .build()

        val keptNotes = db.commandDao().getAllNotesOnce()
        assertEquals(1, keptNotes.size)
        assertEquals("یادداشت قدیمی", keptNotes.first().title)

        val repo = ContractRepository(db.commandDao())
        val now = System.currentTimeMillis()
        val urgent = ContractEntity(
            id = "c1",
            title = "پشتیبانی سرور",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -360),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 4),
            updatedAt = now
        )
        val medium = ContractEntity(
            id = "c2",
            title = "دامنه شرکتی",
            startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -200),
            endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 120),
            updatedAt = now
        )
        repo.upsertContract(medium)
        repo.upsertContract(urgent)

        val beforeRenew = repo.observeAllContracts().first()
        assertEquals(listOf("c1", "c2"), beforeRenew.map { it.id })

        // Renew c1 by 1 Jalali year -> must jump after c2 (since 4 + 365 > 120)
        val renewed = repo.renewContractOneYear("c1", now + 5000)
        assertTrue(renewed != null)
        val afterRenew = repo.observeAllContracts().first()
        assertEquals(listOf("c2", "c1"), afterRenew.map { it.id })

        db.close()
        context.deleteDatabase(dbName)
        Unit
    }

    @Test
    fun `contracts screen updates counters and order live after 1-year renewal in dark and light themes`() {
        val now = System.currentTimeMillis()
        val initialEntities = listOf(
            ContractEntity(
                id = "c_soon",
                title = "قرارداد فایروال",
                partyOrVendor = "شرکت امن",
                startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -355),
                endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 5)
            ),
            ContractEntity(
                id = "c_mid",
                title = "قرارداد دامنه",
                partyOrVendor = "ثبت دامنه",
                startDateMillis = PersianCalendarUtils.addDaysToMillis(now, -250),
                endDateMillis = PersianCalendarUtils.addDaysToMillis(now, 100)
            )
        )

        var contracts by mutableStateOf(initialEntities)
        var themeMode by mutableStateOf(ThemeMode.DARK)

        composeRule.setContent {
            val sorted = ContractPriorityEngine.toSortedDisplayItems(contracts, now)
            val summary = ContractPriorityEngine.computeSummary(sorted)
            ITCommandsTheme(themeMode = themeMode) {
                ContractsScreen(
                    uiState = ContractsUiState(
                        allItemsSorted = sorted,
                        visibleItems = sorted,
                        summary = summary,
                        isLoading = false
                    ),
                    onRefreshNow = {},
                    onSearchQueryChange = {},
                    onSelectFilterChip = {},
                    onSelectCategoryFilter = {},
                    onAddContract = {},
                    onEditContract = {},
                    onRenewOneYear = { item ->
                        val nextEnd = PersianCalendarUtils.addOneJalaliYearToMillis(item.contract.endDateMillis)
                        contracts = contracts.map {
                            if (it.id == item.contract.id) it.copy(endDateMillis = nextEnd) else it
                        }
                    },
                    onDeleteContract = {}
                )
            }
        }

        composeRule.onNodeWithTag("contracts_counter_total").assertIsDisplayed()
        composeRule.onNodeWithText("کل: 2").assertIsDisplayed()
        composeRule.onNodeWithTag("contracts_counter_soon").assertTextContains("1")
        composeRule.onNodeWithTag("contracts_counter_safe").assertTextContains("1")

        composeRule.onNodeWithTag("contracts_lazy_list").performScrollToKey("c_soon")
        composeRule.onNodeWithTag("contract_status_badge_c_soon").assertIsDisplayed()

        // Click "تمدید ۱ ساله" on c_soon -> soon count drops from 1 to 0 and safe count rises from 1 to 2!
        composeRule.onNodeWithTag("contract_renew_btn_c_soon")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("contracts_lazy_list").performScrollToKey("summary_header")
        composeRule.onNodeWithTag("contracts_counter_soon").assertTextContains("0")
        composeRule.onNodeWithTag("contracts_counter_safe").assertTextContains("2")

        // Toggle theme to Light Mode dynamically and verify UI stays intact & readable
        themeMode = ThemeMode.LIGHT
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contracts_lazy_list").performScrollToKey("c_mid")
        composeRule.onNodeWithText("قرارداد دامنه").assertIsDisplayed()
        composeRule.onNodeWithTag("contracts_lazy_list").performScrollToKey("c_soon")
        composeRule.onNodeWithText("قرارداد فایروال").assertIsDisplayed()
    }

    @Test
    fun `contract editor intercepts dirty close with stay and discard options`() {
        val now = System.currentTimeMillis()
        var form by mutableStateOf<ContractEditorFormState?>(
            ContractEditorFormState.fromContract(null, now)
        )
        var dismissed = false

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                form?.let { active ->
                    ContractEditorDialog(
                        form = active,
                        onUpdateForm = { transform -> form = form?.let(transform) },
                        onDismiss = {
                            dismissed = true
                            form = null
                        },
                        onSave = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("contract_input_title").performTextInput("پشتیبانی دیتاسنتر")
        composeRule.onNodeWithTag("contract_editor_close_btn").performClick()

        composeRule.onNodeWithText("تغییرات ذخیره نشده است").assertIsDisplayed()
        composeRule.onNodeWithTag("contract_discard_stay_btn").performClick()
        assertFalse(dismissed)

        composeRule.onNodeWithTag("contract_editor_close_btn").performClick()
        composeRule.onNodeWithTag("contract_discard_confirm_btn").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `contract editor keeps Save Contract button sticky and shows Persian validation errors`() {
        val now = System.currentTimeMillis()
        var form by mutableStateOf<ContractEditorFormState?>(
            ContractEditorFormState.fromContract(null, now)
        )
        var saveCalledCount = 0

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                form?.let { active ->
                    ContractEditorDialog(
                        form = active,
                        onUpdateForm = { transform -> form = form?.let(transform) },
                        onDismiss = { form = null },
                        onSave = { saveCalledCount++ }
                    )
                }
            }
        }

        // Save button is immediately visible at launch without scrolling
        composeRule.onNodeWithTag("contract_save_btn").assertIsDisplayed()
        composeRule.onNodeWithText("ذخیره قرارداد").assertIsDisplayed()

        // Clicking save with blank title shows clear Persian error without calling onSave
        composeRule.onNodeWithTag("contract_save_btn").performClick()
        composeRule.onNodeWithTag("contract_validation_error_banner").assertIsDisplayed()
        assertEquals(0, saveCalledCount)

        // Enter title, but set invalid endDate before startDate -> validation blocks save
        composeRule.onNodeWithTag("contract_input_title").performTextInput("سرویس بکاپ ابری")
        form = form?.copy(
            endDateMillis = PersianCalendarUtils.addDaysToMillis(form!!.startDateMillis, -5)
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contract_save_btn").performClick()
        composeRule.onNodeWithTag("contract_validation_error_banner").assertIsDisplayed()
        assertEquals(0, saveCalledCount)

        // Fix endDate -> Save succeeds immediately
        form = form?.copy(
            endDateMillis = PersianCalendarUtils.addDaysToMillis(form!!.startDateMillis, 180)
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contract_save_btn").performClick()
        assertEquals(1, saveCalledCount)

        // Check validation helper for out-of-range reminder days
        val invalidReminderForm = form!!.copy(autoNotify = true, reminderDaysText = "500")
        val reminderValidation = ContractPriorityEngine.validateForm(invalidReminderForm)
        assertFalse(reminderValidation.isValid)
        assertTrue(reminderValidation.reminderError!!.contains("۳۶۵"))
    }

    @Test
    fun `contract editor top header green checkmark validates and saves beside close button`() {
        val now = System.currentTimeMillis()
        var form by mutableStateOf<ContractEditorFormState?>(
            ContractEditorFormState.fromContract(null, now)
        )
        var saveCalledCount = 0

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                form?.let { active ->
                    ContractEditorDialog(
                        form = active,
                        onUpdateForm = { transform -> form = form?.let(transform) },
                        onDismiss = { form = null },
                        onSave = {
                            saveCalledCount++
                            form = null
                        }
                    )
                }
            }
        }

        // Top green checkmark and close (X) are both clearly displayed side-by-side
        composeRule.onNodeWithTag("contract_header_save_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("contract_editor_close_btn").assertIsDisplayed()

        // Tapping green checkmark when title is empty blocks save and displays Persian error
        composeRule.onNodeWithTag("contract_header_save_btn").performClick()
        composeRule.onNodeWithTag("contract_validation_error_banner").assertIsDisplayed()
        assertEquals(0, saveCalledCount)

        // Entering valid title and tapping green checkmark triggers save and closes dialog
        composeRule.onNodeWithTag("contract_input_title").performTextInput("قرارداد پشتیبانی سرور")
        composeRule.onNodeWithTag("contract_header_save_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, saveCalledCount)
        assertEquals(null, form)
    }
}

package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.BandwidthUnit
import com.example.data.BaseAndUnitConverterEngine
import com.example.data.CalculatorEngine
import com.example.data.DataSizeUnit
import com.example.data.DiffLineType
import com.example.data.NumberBase
import com.example.data.PasswordGeneratorEngine
import com.example.data.PasswordGeneratorOptions
import com.example.data.PasswordStrengthLevel
import com.example.data.TextDiffEngine
import com.example.data.UtilitiesRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CustomReferenceEntryEntity
import com.example.data.local.CustomReferenceKind
import com.example.data.local.FullBackupManager
import com.example.data.local.JalaliDate
import com.example.data.local.PersianCalendarUtils
import com.example.ui.DateConverterUiState
import com.example.ui.UtilitiesViewModel
import com.example.ui.UtilityTab
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.screens.UtilitiesScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class UtilitiesAndDateBadgeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        runBlocking {
            AppDatabase.getInstance(context).commandDao().deleteAllCustomReferenceEntries()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            AppDatabase.getInstance(context).commandDao().deleteAllCustomReferenceEntries()
        }
    }

    // -----------------------------------------------------------------------
    // Part A: Today's Jalali + Gregorian Date Badge Tests
    // -----------------------------------------------------------------------

    @Test
    fun todayDateBadgeInfo_formatsWeekdayJalaliPersianDigitsAndGregorianIso_andUpdatesAcrossDays() {
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 30, 10, 30, 0)
        }
        val dayOne = PersianCalendarUtils.getTodayDateBadgeInfo(cal.timeInMillis, tz)
        assertEquals("دوشنبه", dayOne.weekdayFa)
        assertEquals("۱۴۰۵/۰۹/۰۹", dayOne.jalaliDateFa)
        assertEquals("2026-11-30", dayOne.gregorianDateIso)

        cal.add(Calendar.DAY_OF_MONTH, 1)
        val dayTwo = PersianCalendarUtils.getTodayDateBadgeInfo(cal.timeInMillis, tz)
        assertEquals("سه‌شنبه", dayTwo.weekdayFa)
        assertEquals("۱۴۰۵/۰۹/۱۰", dayTwo.jalaliDateFa)
        assertEquals("2026-12-01", dayTwo.gregorianDateIso)
        assertTrue(dayTwo.dayKey == dayOne.dayKey + 1L)
    }

    @Test
    fun hubDashboard_rendersTodayDateBadgeAndUtilitiesTile_andTriggersNavigation() {
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val day1Cal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 30, 9, 0, 0)
        }
        val day2Cal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 1, 9, 0, 0)
        }
        var activeDate by mutableStateOf(PersianCalendarUtils.getTodayDateBadgeInfo(day1Cal.timeInMillis, tz))
        var themeMode by mutableStateOf(ThemeMode.LIGHT)
        var navigatedRoute = ""

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeMode) {
                HubDashboardScreen(
                    catalogVersion = "1.0.0",
                    themeMode = themeMode,
                    todayDateInfo = activeDate,
                    onNavigateToSection = { route -> navigatedRoute = route },
                    onCycleThemeMode = {}
                )
            }
        }

        composeRule.onNodeWithTag("hub_today_date_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_today_jalali_text").assertTextContains("دوشنبه • ۱۴۰۵/۰۹/۰۹")
        composeRule.onNodeWithTag("hub_today_gregorian_text").assertTextContains("2026-11-30")

        // Simulate ON_RESUME day rollover + Dark mode
        activeDate = PersianCalendarUtils.getTodayDateBadgeInfo(day2Cal.timeInMillis, tz)
        themeMode = ThemeMode.DARK
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hub_today_jalali_text").assertTextContains("سه‌شنبه • ۱۴۰۵/۰۹/۱۰")
        composeRule.onNodeWithTag("hub_today_gregorian_text").assertTextContains("2026-12-01")

        composeRule.onNodeWithTag("hub_dashboard_grid")
            .performScrollToNode(hasTestTag("hub_card_utilities"))
        composeRule.onNodeWithTag("hub_card_utilities").performClick()
        assertEquals("utilities", navigatedRoute)
    }

    // -----------------------------------------------------------------------
    // Part B: Pure Engine Tests
    // -----------------------------------------------------------------------

    @Test
    fun calculatorEngine_handlesPrecedenceParenthesesPercentPersianDigitsAndZeroDivision() {
        assertEquals("14", CalculatorEngine.evaluate("2+3×4").getOrThrow())
        assertEquals("20", CalculatorEngine.evaluate("(2+3)*4").getOrThrow())
        assertEquals("30", CalculatorEngine.evaluate("200*15%").getOrThrow())
        assertEquals("14", CalculatorEngine.evaluate("۲+۳×۴").getOrThrow())
        assertEquals("20", CalculatorEngine.tryEvaluatePreview("2*(5+5)"))

        val divZero = CalculatorEngine.evaluate("10÷0")
        assertTrue(divZero.isFailure)
        assertTrue(divZero.exceptionOrNull()?.message?.contains("صفر") == true)
    }

    @Test
    fun passwordGeneratorEngine_usesSecurePools_excludesAmbiguous_andRatesStrength() {
        val res = PasswordGeneratorEngine.generate(
            PasswordGeneratorOptions(
                length = 24,
                includeUpper = true,
                includeLower = true,
                includeDigits = true,
                includeSymbols = true,
                excludeAmbiguous = true
            )
        ).getOrThrow()

        assertEquals(24, res.password.length)
        assertEquals(PasswordStrengthLevel.VERY_STRONG, res.strength)
        val ambiguous = setOf('0', 'O', '1', 'l', 'I')
        assertTrue(res.password.none { it in ambiguous })
        assertTrue(res.password.any { it in 'A'..'Z' })
        assertTrue(res.password.any { it in 'a'..'z' })
        assertTrue(res.password.any { it in '2'..'9' })

        val noPool = PasswordGeneratorEngine.generate(
            PasswordGeneratorOptions(
                length = 12,
                includeUpper = false,
                includeLower = false,
                includeDigits = false,
                includeSymbols = false
            )
        )
        assertTrue(noPool.isFailure)

        val (weakLevel, _) = PasswordGeneratorEngine.evaluateStrength("12345")
        assertEquals(PasswordStrengthLevel.WEAK, weakLevel)
    }

    @Test
    fun baseAndUnitConverterEngine_convertsBasesStorageAndBandwidthAccurately() {
        val hexConv = BaseAndUnitConverterEngine.convertBase("0xFF", NumberBase.HEXADECIMAL)
        assertNull(hexConv.errorFa)
        assertEquals("255", hexConv.decimal)
        assertEquals("11111111", hexConv.binary)
        assertEquals("FF", hexConv.hexadecimal)

        val invalidBin = BaseAndUnitConverterEngine.convertBase("102", NumberBase.BINARY)
        assertNotNull(invalidBin.errorFa)

        val binStorage = BaseAndUnitConverterEngine.convertStorageSizes("1", DataSizeUnit.GB, useBinary1024 = true).getOrThrow()
        assertEquals("1024", binStorage[DataSizeUnit.MB])
        assertEquals("1048576", binStorage[DataSizeUnit.KB])

        val siStorage = BaseAndUnitConverterEngine.convertStorageSizes("1", DataSizeUnit.GB, useBinary1024 = false).getOrThrow()
        assertEquals("1000", siStorage[DataSizeUnit.MB])

        val bw = BaseAndUnitConverterEngine.convertBandwidth("100", BandwidthUnit.MBPS).getOrThrow()
        assertEquals("12.5", bw[BandwidthUnit.MB_PER_SEC])
        assertEquals("0.1", bw[BandwidthUnit.GBPS])
    }

    @Test
    fun dateConverterState_convertsBidirectionallyAndCalculatesDaysBetweenDates() {
        val state = DateConverterUiState.computeAll(
            DateConverterUiState(
                jYearInput = "1405",
                jMonthInput = "9",
                jDayInput = "9",
                gYearInput = "2026",
                gMonthInput = "12",
                gDayInput = "1",
                diffStartDate = JalaliDate(1405, 9, 9),
                diffEndDate = JalaliDate(1405, 9, 19)
            )
        )

        assertNull(state.jalaliErrorFa)
        assertEquals("2026-11-30", state.jalaliToGregorianIso)
        assertEquals("دوشنبه", state.jalaliToGregorianWeekdayFa)

        assertNull(state.gregorianErrorFa)
        assertEquals("۱۴۰۵/۰۹/۱۰", state.gregorianToJalaliFa)
        assertEquals("سه‌شنبه", state.gregorianWeekdayFa)
        assertEquals(10L, state.daysDifference)
    }

    @Test
    fun textDiffEngine_computesLcsDiffAndCleansDuplicatesAndBlankLines() {
        val before = "line 1\nline 2\nline 3"
        val after = "line 1\nline 2 updated\nline 3\nline 4"

        val diff = TextDiffEngine.computeLineDiff(before, after)
        assertEquals(2, diff.unchangedCount)
        assertEquals(1, diff.removedCount)
        assertEquals(2, diff.addedCount)
        assertTrue(diff.lines.any { it.type == DiffLineType.REMOVED && it.text == "line 2" })
        assertTrue(diff.lines.any { it.type == DiffLineType.ADDED && it.text == "line 2 updated" })
        assertTrue(diff.lines.any { it.type == DiffLineType.ADDED && it.text == "line 4" })

        val deduped = TextDiffEngine.removeDuplicateLines("a\nb\na\nc\nb")
        assertEquals("a\nb\nc", deduped)

        val cleanedBlanks = TextDiffEngine.removeExtraBlankLines("a\n\n\n   \nb\n\n")
        assertEquals("a\n\nb", cleanedBlanks)
    }

    // -----------------------------------------------------------------------
    // Part B: Room Migration 14 -> 15 & FullBackupManager Round-Trip
    // -----------------------------------------------------------------------

    @Test
    fun roomMigration14To15_preservesExistingDataAndSupportsCustomReferencesAndBackup() = runBlocking {
        val dbName = "migration_14_15_utilities_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(14) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL DEFAULT 'PowerShell', `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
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
                        db.execSQL("CREATE TABLE `remote_profiles` (`id` TEXT NOT NULL, `protocol` TEXT NOT NULL, `title` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `username` TEXT NOT NULL, `domain` TEXT NOT NULL, `authType` TEXT NOT NULL, `saveSecret` INTEGER NOT NULL, `encryptedPassword` TEXT NOT NULL, `encryptedPrivateKey` TEXT NOT NULL, `encryptedKeyPassphrase` TEXT NOT NULL, `rdpFullscreen` INTEGER NOT NULL, `rdpWidth` INTEGER NOT NULL, `rdpHeight` INTEGER NOT NULL, `notes` TEXT NOT NULL, `lastConnectedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_remote_profiles_protocol` ON `remote_profiles` (`protocol`)")
                        db.execSQL("CREATE INDEX `index_remote_profiles_updatedAt` ON `remote_profiles` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `ssh_known_hosts` (`hostPortKey` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `keyType` TEXT NOT NULL, `fingerprintSha256` TEXT NOT NULL, `publicKeyBase64` TEXT NOT NULL, `firstTrustedAt` INTEGER NOT NULL, `lastVerifiedAt` INTEGER NOT NULL, PRIMARY KEY(`hostPortKey`))")
                        db.execSQL("CREATE INDEX `index_ssh_known_hosts_host` ON `ssh_known_hosts` (`host`)")
                        db.execSQL("CREATE TABLE `contracts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `partyOrVendor` TEXT NOT NULL, `category` TEXT NOT NULL, `contractCode` TEXT NOT NULL, `startDateMillis` INTEGER NOT NULL, `endDateMillis` INTEGER NOT NULL, `reminderDaysBefore` INTEGER NOT NULL, `autoNotify` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_contracts_endDateMillis` ON `contracts` (`endDateMillis`)")
                        db.execSQL("CREATE INDEX `index_contracts_category` ON `contracts` (`category`)")
                        db.execSQL("CREATE TABLE `topology_maps` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `filePath` TEXT NOT NULL, `fileType` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_topology_maps_category` ON `topology_maps` (`category`)")
                        db.execSQL("CREATE INDEX `index_topology_maps_updatedAt` ON `topology_maps` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `checklists` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `attachmentsJson` TEXT NOT NULL DEFAULT '[]', PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_checklists_category` ON `checklists` (`category`)")
                        db.execSQL("CREATE INDEX `index_checklists_updatedAt` ON `checklists` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `checklist_steps` (`id` TEXT NOT NULL, `checklistId` TEXT NOT NULL, `title` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL DEFAULT 0, `sortOrder` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_checklist_steps_checklistId` ON `checklist_steps` (`checklistId`)")
                        db.execSQL("CREATE TABLE `directory_contacts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `roleOrCompany` TEXT NOT NULL, `phone` TEXT NOT NULL, `extensionOrEmail` TEXT NOT NULL, `notes` TEXT NOT NULL, `tag` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_directory_contacts_tag` ON `directory_contacts` (`tag`)")
                        db.execSQL("CREATE INDEX `index_directory_contacts_updatedAt` ON `directory_contacts` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `parameter_profiles` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `commandId` TEXT NOT NULL DEFAULT '', `valuesJson` TEXT NOT NULL DEFAULT '{}', `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_parameter_profiles_commandId` ON `parameter_profiles` (`commandId`)")
                        db.execSQL("CREATE INDEX `index_parameter_profiles_updatedAt` ON `parameter_profiles` (`updatedAt`)")

                        db.execSQL("INSERT INTO `notes` VALUES ('n_keep_15', 'یادداشت قدیمی', 'متن باقی‌مانده', 'شبکه', NULL, '', NULL, '', 1, 1000, NULL, 0, 'NONE', 0, NULL)")
                        db.execSQL("INSERT INTO `contracts` VALUES ('c_keep_15', 'قرارداد اینترنت', 'آسیاتک', 'ISP', 'CON-9', 1000, 9000, 30, 1, 'توضیح', 1000, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        val dao = db.commandDao()
        assertEquals(1, dao.getAllNotesOnce().size)
        assertEquals("یادداشت قدیمی", dao.getAllNotesOnce().first().title)
        assertEquals(1, dao.getAllContractsOnce().size)

        val repo = UtilitiesRepository(dao)
        val created = repo.saveCustomEntry(
            existingId = null,
            kind = CustomReferenceKind.PORT,
            codeOrPort = "8443",
            protocolOrSource = "TCP",
            titleFa = "پنل مدیریت فایروال",
            descriptionFa = "دسترسی HTTPS سفارشی فایروال شعب",
            noteFa = "فقط از رنج VPN مجاز است"
        )
        assertEquals(1, dao.getAllCustomReferenceEntriesOnce().size)

        val backupFile = File(context.cacheDir, "test_utilities_backup.zip")
        backupFile.delete()
        val backupUri = Uri.fromFile(backupFile)
        FullBackupManager.exportBackupToUri(context, dao, backupUri).getOrThrow()

        val preview = FullBackupManager.inspectBackupUri(context, backupUri).getOrThrow()
        assertEquals(1, preview.customReferenceCount)
        assertEquals(1, preview.noteCount)

        dao.deleteAllCustomReferenceEntries()
        dao.deleteAllNotes()
        assertEquals(0, dao.getAllCustomReferenceEntriesOnce().size)

        FullBackupManager.restoreBackupFromUri(context, dao, backupUri).getOrThrow()
        val restored = dao.getAllCustomReferenceEntriesOnce()
        assertEquals(1, restored.size)
        assertEquals(created.id, restored.first().id)
        assertEquals("8443", restored.first().codeOrPort)
        assertEquals("پنل مدیریت فایروال", restored.first().titleFa)

        backupFile.delete()
        db.close()
        context.deleteDatabase(dbName)
        Unit
    }

    // -----------------------------------------------------------------------
    // Part B: UtilitiesScreen Compose UI Flows (Light & Dark Modes)
    // -----------------------------------------------------------------------

    @Test
    fun utilitiesScreen_calculatorAndPasswordAndCustomReferenceCrudWorkInUi() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = UtilitiesViewModel(app)
        var copiedValue = ""

        composeRule.setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                UtilitiesScreen(
                    uiState = state,
                    onSelectTab = vm::selectTab,
                    onCalcAppendToken = vm::appendCalcToken,
                    onCalcBackspace = vm::backspaceCalc,
                    onCalcClear = vm::clearCalc,
                    onCalcEvaluate = vm::evaluateCalc,
                    onCalcApplyHistory = vm::applyCalcHistoryItem,
                    onCalcClearHistory = vm::clearCalcHistory,
                    onPasswordOptionsChange = vm::updatePasswordOptions,
                    onRegeneratePassword = vm::regeneratePassword,
                    onBaseInputChange = vm::updateBaseInput,
                    onStorageInputChange = vm::updateStorageConversion,
                    onBandwidthInputChange = vm::updateBandwidthConversion,
                    onJalaliInputChange = vm::updateJalaliInput,
                    onGregorianInputChange = vm::updateGregorianInput,
                    onSetDateConverterToday = vm::setConverterToToday,
                    onDiffDatesChange = vm::updateDiffDates,
                    formatDaysDifferenceFa = vm::formatDaysDifferenceFa,
                    onBeforeTextChange = vm::updateBeforeText,
                    onAfterTextChange = vm::updateAfterText,
                    onRemoveDuplicatesBefore = vm::removeDuplicateLinesInBeforeText,
                    onRemoveBlankLinesBefore = vm::removeExtraBlankLinesInBeforeText,
                    onRemoveDuplicatesAfter = vm::removeDuplicateLinesInAfterText,
                    onRemoveBlankLinesAfter = vm::removeExtraBlankLinesInAfterText,
                    onSwapDiffTexts = vm::swapDiffTexts,
                    onClearDiffTexts = vm::clearDiffTexts,
                    onReferenceSearchChange = vm::updateReferenceSearch,
                    onReferenceFilterSelect = vm::selectReferenceFilter,
                    onOpenAddCustomReference = { vm.openNewCustomReference() },
                    onOpenEditCustomReference = vm::openEditCustomReference,
                    onRequestDeleteCustomReference = vm::requestDeleteCustomReference,
                    onDismissDeleteCustomReference = vm::dismissDeleteCustomReference,
                    onConfirmDeleteCustomReference = { vm.confirmDeleteCustomReference() },
                    onUpdateReferenceEditorForm = vm::updateReferenceEditorForm,
                    onCloseReferenceEditor = vm::closeReferenceEditor,
                    onSaveReferenceEditor = { vm.saveReferenceEntry {} },
                    onCopyText = { text, _ -> copiedValue = text }
                )
            }
        }

        // 1. Calculator tab
        composeRule.onNodeWithTag("calc_key_7").performClick()
        composeRule.onNodeWithTag("calc_key_plus").performClick()
        composeRule.onNodeWithTag("calc_key_5").performClick()
        composeRule.onNodeWithTag("calc_live_preview").assertTextContains("12", substring = true)
        composeRule.onNodeWithTag("calc_key_equals").performClick()
        composeRule.onNodeWithTag("calc_display_expression").assertTextContains("12", substring = true)
        composeRule.onNodeWithTag("calc_history_item_0").assertIsDisplayed()
        composeRule.onNodeWithTag("calc_copy_result_btn").performClick()
        assertEquals("12", copiedValue)

        // 2. Password Generator tab
        composeRule.onNodeWithTag("utility_tab_password").performScrollTo().performClick()
        val firstPwd = vm.uiState.value.password.generatedPassword
        assertTrue(firstPwd.isNotBlank())
        composeRule.onNodeWithTag("pwd_copy_btn").performClick()
        assertEquals(firstPwd, copiedValue)
        composeRule.onNodeWithTag("pwd_regenerate_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.password.generatedPassword.isNotBlank())

        // 3. Port & Error Reference tab + Custom Add/Edit/Delete
        composeRule.onNodeWithTag("utility_tab_reference").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Built-in item (port 443) has copy button but no edit/delete buttons
        composeRule.onNodeWithTag("ref_search_input").performTextReplacement("443")
        composeRule.waitForIdle()
        val builtIn443 = vm.uiState.value.reference.filteredItems.firstOrNull { !it.isCustom && it.codeOrPort == "443" }
        assertNotNull(builtIn443)
        composeRule.onNodeWithTag("ref_edit_btn_${builtIn443!!.id}").assertDoesNotExist()
        composeRule.onNodeWithTag("ref_delete_btn_${builtIn443.id}").assertDoesNotExist()
        composeRule.onNodeWithTag("ref_search_input").performTextReplacement("")

        // Add custom entry + test validation
        composeRule.onNodeWithTag("ref_add_custom_btn").performClick()
        composeRule.onNodeWithTag("ref_editor_save_btn").performClick()
        composeRule.onNodeWithTag("ref_editor_error_text").assertIsDisplayed()

        composeRule.onNodeWithTag("ref_editor_code_input").performScrollTo().performTextReplacement("9443")
        composeRule.onNodeWithTag("ref_editor_protocol_input").performScrollTo().performTextReplacement("TCP")
        composeRule.onNodeWithTag("ref_editor_title_input").performScrollTo().performTextReplacement("سرویس مانیتورینگ داخلی")
        composeRule.onNodeWithTag("ref_editor_desc_input").performScrollTo().performTextReplacement("پورت پرامیتئوس داخلی")
        composeRule.onNodeWithTag("ref_editor_save_btn").performClick()

        val waitStart1 = System.currentTimeMillis()
        while (vm.uiState.value.reference.filteredItems.none { it.isCustom && it.codeOrPort == "9443" } &&
            System.currentTimeMillis() - waitStart1 < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        val customEntry = vm.uiState.value.reference.filteredItems.firstOrNull { it.isCustom && it.codeOrPort == "9443" }
        assertNotNull(
            "Expected custom entry 9443; editorForm=${vm.uiState.value.reference.editorForm}",
            customEntry
        )
        customEntry!!

        composeRule.onNodeWithTag("ref_filter_custom").performScrollTo().performClick()
        composeRule.onNodeWithTag("ref_custom_badge_${customEntry.id}").performScrollTo().assertIsDisplayed()

        // Edit custom entry
        composeRule.onNodeWithTag("ref_edit_btn_${customEntry.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("ref_editor_title_input").performScrollTo().performTextReplacement("پورت گرافانا داخلی")
        composeRule.onNodeWithTag("ref_editor_save_btn").performClick()

        val waitStart2 = System.currentTimeMillis()
        while (vm.uiState.value.reference.filteredItems.none { it.id == customEntry.id && it.titleFa == "پورت گرافانا داخلی" } &&
            System.currentTimeMillis() - waitStart2 < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertTrue(
            "Expected edited title; items=${vm.uiState.value.reference.filteredItems.filter { it.isCustom }}",
            vm.uiState.value.reference.filteredItems.any { it.id == customEntry.id && it.titleFa == "پورت گرافانا داخلی" }
        )

        // Delete custom entry with confirmation
        composeRule.onNodeWithTag("ref_delete_btn_${customEntry.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("ref_delete_confirm_btn").performClick()

        val waitStart3 = System.currentTimeMillis()
        while (vm.uiState.value.reference.filteredItems.any { it.id == customEntry.id } &&
            System.currentTimeMillis() - waitStart3 < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertFalse(vm.uiState.value.reference.filteredItems.any { it.id == customEntry.id })
    }
}

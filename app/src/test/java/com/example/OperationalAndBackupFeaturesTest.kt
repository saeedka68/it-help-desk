package com.example

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChecklistRepository
import com.example.data.ChecklistWithSteps
import com.example.data.ContactsDirectoryRepository
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistEntity
import com.example.data.local.ChecklistStepEntity
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.ContractEntity
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.FullBackupManager
import com.example.data.local.NoteEntity
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import com.example.data.network.IpToolsEngine
import com.example.data.network.TcpPortStatus
import com.example.ui.ChecklistsUiState
import com.example.ui.ContactsDirectoryUiState
import com.example.ui.components.DEVELOPER_TELEGRAM_HANDLE
import com.example.ui.components.DeveloperTelegramChip
import com.example.ui.screens.ChecklistsScreen
import com.example.ui.screens.ContactsDirectoryScreen
import com.example.ui.screens.safeDialContactNumber
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OperationalAndBackupFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun roomMigration8To9_preservesTopologyAndSupportsChecklistsAndContacts() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_8_9_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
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
                        db.execSQL("CREATE TABLE `contracts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `partyOrVendor` TEXT NOT NULL DEFAULT '', `category` TEXT NOT NULL DEFAULT '', `contractCode` TEXT NOT NULL DEFAULT '', `startDateMillis` INTEGER NOT NULL, `endDateMillis` INTEGER NOT NULL, `reminderDaysBefore` INTEGER NOT NULL DEFAULT 30, `autoNotify` INTEGER NOT NULL DEFAULT 1, `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_contracts_endDateMillis` ON `contracts` (`endDateMillis`)")
                        db.execSQL("CREATE INDEX `index_contracts_category` ON `contracts` (`category`)")
                        db.execSQL("CREATE TABLE `topology_maps` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `filePath` TEXT NOT NULL, `fileType` TEXT NOT NULL, `description` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_topology_maps_category` ON `topology_maps` (`category`)")
                        db.execSQL("CREATE INDEX `index_topology_maps_updatedAt` ON `topology_maps` (`updatedAt`)")
                        db.execSQL("INSERT INTO `topology_maps` VALUES ('t_keep', 'نقشه رک اصلی', 'دیتاسنتر', '/tmp/rack.png', 'IMAGE', 'توضیح', 1000, 2000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        val dao = db.commandDao()
        val keptMaps = dao.getAllTopologyMapsOnce()
        assertEquals(1, keptMaps.size)
        assertEquals("نقشه رک اصلی", keptMaps.first().title)

        val checklistRepo = ChecklistRepository(dao)
        checklistRepo.seedStarterRunbooksIfEmpty()
        val checklists = dao.getAllChecklistsOnce()
        assertTrue(checklists.size >= 2)

        val contactsRepo = ContactsDirectoryRepository(dao)
        val savedContact = contactsRepo.saveContact(
            existingId = null,
            name = "پشتیبانی آسیاتک",
            roleOrCompany = "NOC شرکتی",
            phone = "021-1544",
            extensionOrEmail = "noc@asiatech.ir",
            notes = "کد اشتراک 9912",
            tag = "ISP / دیتاسنتر",
            isPinned = true
        )
        val loadedContact = dao.getDirectoryContactById(savedContact.id)
        assertNotNull(loadedContact)
        assertTrue(loadedContact!!.isPinned)

        db.close()
        context.deleteDatabase(dbName)
        Unit
    }

    @Test
    fun tcpPortScanner_parsesCustomRangesAndDetectsOpenAndClosedLoopbackPorts() = runBlocking {
        val parsed = IpToolsEngine.parsePortSpec("22, 80, 8000-8003, 22").getOrThrow()
        assertEquals(listOf(22, 80, 8000, 8001, 8002, 8003), parsed)

        assertTrue(IpToolsEngine.parsePortSpec("").isFailure)
        assertTrue(IpToolsEngine.parsePortSpec("9000-8000").isFailure)
        assertTrue(IpToolsEngine.parsePortSpec("70000").isFailure)
        assertTrue(IpToolsEngine.parsePortSpec("1-500").isFailure)

        val serverSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val openPort = serverSocket.localPort
        val closedSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val closedPort = closedSocket.localPort
        closedSocket.close()

        try {
            val result = IpToolsEngine.scanTcpPorts(
                host = "127.0.0.1",
                ports = listOf(openPort, closedPort),
                timeoutMs = 500
            ).getOrThrow()

            val openEntry = result.entries.first { it.port == openPort }
            val closedEntry = result.entries.first { it.port == closedPort }
            assertEquals(TcpPortStatus.OPEN, openEntry.status)
            assertEquals(TcpPortStatus.CLOSED, closedEntry.status)

            val formatted = result.toFormattedText()
            assertTrue(formatted.contains(openPort.toString()))
            assertTrue(formatted.contains("باز"))
        } finally {
            serverSocket.close()
        }
    }

    @Test
    fun checklistScreen_displaysProgress_togglesSteps_andResetsInLightAndDarkModes() {
        var checklistState by mutableStateOf(
            ChecklistWithSteps(
                checklist = ChecklistEntity(
                    id = "chk_ui_1",
                    title = "بررسی سوئیچ جدید",
                    category = "عیب‌یابی شبکه",
                    description = "چک کردن VLAN و پورت ترانک"
                ),
                steps = listOf(
                    ChecklistStepEntity("s1", "chk_ui_1", "تنظیم VLAN مدیریت", true, 0),
                    ChecklistStepEntity("s2", "chk_ui_1", "تست پینگ Gateway", false, 1)
                )
            )
        )
        var themeState by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeState) {
                ChecklistsScreen(
                    uiState = ChecklistsUiState(items = listOf(checklistState)),
                    onSearchQueryChange = {},
                    onSelectCategory = {},
                    onAddChecklist = {},
                    onEditChecklist = {},
                    onToggleStep = { stepId, done ->
                        checklistState = checklistState.copy(
                            steps = checklistState.steps.map {
                                if (it.id == stepId) it.copy(isCompleted = done) else it
                            }
                        )
                    },
                    onResetSteps = {
                        checklistState = checklistState.copy(
                            steps = checklistState.steps.map { it.copy(isCompleted = false) }
                        )
                    },
                    onDeleteChecklist = {}
                )
            }
        }

        composeRule.onNodeWithText("1 از 2 (50%)").assertIsDisplayed()
        composeRule.onNodeWithTag("checklist_card_chk_ui_1").performClick()
        composeRule.onNodeWithTag("checklist_step_s2").performClick()
        composeRule.onNodeWithTag("runner_progress_text").assertTextEquals("2 از 2 (100%)")

        composeRule.onNodeWithTag("runner_reset_steps_btn").performClick()
        composeRule.onNodeWithTag("runner_progress_text").assertTextEquals("0 از 2 (0%)")
        composeRule.onNodeWithTag("runner_close_btn").performClick()

        themeState = ThemeMode.DARK
        composeRule.onNodeWithText("بررسی سوئیچ جدید").assertIsDisplayed()
    }

    @Test
    fun contactsDirectoryScreen_filtersAndHandlesCopyAndDialFallbackSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val contacts = listOf(
            DirectoryContactEntity(
                id = "c_isp",
                name = "واحد دیتاسنتر افرانت",
                roleOrCompany = "پشتیبانی شبکه",
                phone = "021-81001",
                extensionOrEmail = "noc@afranet.ir",
                notes = "پاسخگویی ۲۴ ساعته",
                tag = "ISP / دیتاسنتر",
                isPinned = true
            ),
            DirectoryContactEntity(
                id = "c_int",
                name = "تیم داخلی سرور",
                roleOrCompany = "ادمین لینوکس",
                phone = "09121112233",
                extensionOrEmail = "Ext: 401",
                notes = "",
                tag = "تیم داخلی",
                isPinned = false
            )
        )
        var searchQuery by mutableStateOf("")
        var selectedTag by mutableStateOf("همه")
        var copiedValue = ""

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                ContactsDirectoryScreen(
                    uiState = ContactsDirectoryUiState(
                        allContacts = contacts,
                        searchQuery = searchQuery,
                        selectedTag = selectedTag
                    ),
                    onSearchQueryChange = { searchQuery = it },
                    onSelectTag = { selectedTag = it },
                    onAddContact = {},
                    onEditContact = {},
                    onTogglePin = {},
                    onDeleteContact = {},
                    onCopyText = { text, _ -> copiedValue = text }
                )
            }
        }

        composeRule.onNodeWithText("واحد دیتاسنتر افرانت").assertIsDisplayed()

        composeRule.onNodeWithTag("contacts_lazy_list")
            .performScrollToNode(hasTestTag("contact_card_c_isp"))
        composeRule.onNodeWithTag("contact_copy_phone_c_isp").performScrollTo().performClick()
        assertEquals("021-81001", copiedValue)

        composeRule.onNodeWithTag("contacts_lazy_list")
            .performScrollToNode(hasTestTag("contacts_header_card"))
        composeRule.onNodeWithTag("contacts_tag_chip_تیم داخلی").performScrollTo().performClick()
        composeRule.onNodeWithTag("contacts_lazy_list")
            .performScrollToNode(hasTestTag("contact_card_c_int"))
        composeRule.onNodeWithText("تیم داخلی سرور").assertIsDisplayed()
        composeRule.onNodeWithText("واحد دیتاسنتر افرانت").assertDoesNotExist()

        // Safe dial fallback does not throw even in headless context
        var dialFallback = ""
        safeDialContactNumber(context, "021-99887766") { value, _ ->
            dialFallback = value
        }
        // In Robolectric ACTION_DIAL may resolve or fallback; either way must not crash
        assertTrue(dialFallback.isEmpty() || dialFallback == "021-99887766")
    }

    @Test
    fun fullBackupManager_roundtripExportsInspectsAndRestoresAllData_andRejectsCorruptArchives() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.commandDao()

        val topologiesDir = TopologyStorage.getTopologiesDir(context)
        topologiesDir.listFiles()?.forEach { it.delete() }
        val topoFile = File(topologiesDir, "branch_diagram.png")
        val originalTopoBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4, 5)
        topoFile.writeBytes(originalTopoBytes)

        dao.upsertCategories(
            listOf(
                CommandCategoryEntity("cat_b1", "شبکه تست", "توضیح", "network", 0xFF0284C7, 0, true, 1000L)
            )
        )
        dao.upsertCommands(
            listOf(
                CommandItemEntity("cmd_b1", "cat_b1", "ping 1.1.1.1", "تست پینگ", "پینگ", "", "CMD", false, true, true, 0L, 2, 0, 1000L)
            )
        )
        dao.upsertNote(
            NoteEntity("note_b1", "یادداشت بکاپ", "محتوای بکاپ", "شبکه", "cat_b1", "شبکه تست", "cmd_b1", "تست پینگ", true, 1000L)
        )
        dao.upsertContract(
            ContractEntity("cnt_b1", "قرارداد فایروال", "شرکت امن", "امنیت", "SEC-1", 1000L, 5000L, 15, true, "مهم", 1000L, 1000L)
        )
        dao.upsertTopologyMap(
            TopologyMapEntity("topo_b1", "توپولوژی شعبه", "ارتباط شعب", topoFile.absolutePath, "IMAGE", "شرح", 1000L, 1000L)
        )
        dao.saveChecklistWithSteps(
            ChecklistEntity("chk_b1", "چک‌لیست بکاپ", "امنیت و بکاپ", "توضیح", 1000L, 1000L),
            listOf(ChecklistStepEntity("step_b1", "chk_b1", "مرحله ۱", true, 0))
        )
        dao.upsertDirectoryContact(
            DirectoryContactEntity("dir_b1", "مخاطب بکاپ", "ISP", "021-4455", "noc@isp.ir", "فوری", "ISP / دیتاسنتر", true, 1000L, 1000L)
        )

        val backupZipFile = File(context.cacheDir, "test_full_backup.zip").apply { delete() }
        val backupUri = Uri.fromFile(backupZipFile)

        val exportSummary = FullBackupManager.exportBackupToUri(context, dao, backupUri).getOrThrow()
        assertTrue(exportSummary.totalRecords >= 7)
        assertEquals(1, exportSummary.topologyFileCount)
        assertTrue(backupZipFile.exists() && backupZipFile.length() > 0L)

        val preview = FullBackupManager.inspectBackupUri(context, backupUri).getOrThrow()
        assertEquals(1, preview.categoryCount)
        assertEquals(1, preview.commandCount)
        assertEquals(1, preview.topologyCount)
        assertEquals(1, preview.checklistCount)
        assertEquals(1, preview.contactCount)

        // Wipe local DB and delete internal topology file before restore
        dao.restoreFullDatabaseBackup(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
        )
        topoFile.delete()
        assertFalse(topoFile.exists())
        assertTrue(dao.getAllCommandsOnce().isEmpty())

        val restoreSummary = FullBackupManager.restoreBackupFromUri(context, dao, backupUri).getOrThrow()
        assertEquals(1, restoreSummary.restoredTopologyFiles)
        assertEquals(0, restoreSummary.missingTopologyFilesCount)
        assertTrue(topoFile.exists())
        assertArrayEquals(originalTopoBytes, topoFile.readBytes())
        assertEquals("تست پینگ", dao.getCommandById("cmd_b1")?.titleFa)
        assertEquals("یادداشت بکاپ", dao.getNoteById("note_b1")?.title)
        assertEquals("چک‌لیست بکاپ", dao.getChecklistById("chk_b1")?.title)
        assertEquals("مخاطب بکاپ", dao.getDirectoryContactById("dir_b1")?.name)

        // Corrupt non-ZIP rejection
        val badNonZip = File(context.cacheDir, "bad_nonzip.zip").apply {
            writeText("NOT_A_ZIP_FILE_AT_ALL")
        }
        assertTrue(FullBackupManager.inspectBackupUri(context, Uri.fromFile(badNonZip)).isFailure)
        assertTrue(FullBackupManager.restoreBackupFromUri(context, dao, Uri.fromFile(badNonZip)).isFailure)

        // Valid ZIP missing backup_data.json rejection
        val badEmptyZip = File(context.cacheDir, "bad_nojson.zip")
        ZipOutputStream(badEmptyZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("random.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
        }
        assertTrue(FullBackupManager.inspectBackupUri(context, Uri.fromFile(badEmptyZip)).isFailure)

        backupZipFile.delete()
        badNonZip.delete()
        badEmptyZip.delete()
        db.close()
    }

    @Test
    fun developerTelegramChip_rendersInLightAndDarkAndCopiesHandleOnLongPress() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var themeState by mutableStateOf(ThemeMode.LIGHT)
        var callbackMsg = ""

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeState) {
                DeveloperTelegramChip(
                    testTag = "test_telegram_chip",
                    onFallbackOrCopied = { callbackMsg = it }
                )
            }
        }

        composeRule.onNodeWithText("تلگرام").assertIsDisplayed()
        composeRule.onNodeWithText(DEVELOPER_TELEGRAM_HANDLE).assertIsDisplayed()

        composeRule.onNodeWithTag("test_telegram_chip").performTouchInput {
            longClick()
        }

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals(DEVELOPER_TELEGRAM_HANDLE, copied)
        assertTrue(callbackMsg.contains(DEVELOPER_TELEGRAM_HANDLE))

        themeState = ThemeMode.DARK
        composeRule.onNodeWithText(DEVELOPER_TELEGRAM_HANDLE).assertIsDisplayed()
    }
}

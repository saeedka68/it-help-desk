package com.example

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultSnapshotStorage
import com.example.ui.VaultViewModel
import com.example.ui.screens.VaultEntryEditorSheet
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class VaultMultiCredAndMergeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 31).toByte() }, "AES")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        VaultCrypto.localKeyProviderOverride = { testLocalAesKey }
        runBlocking {
            AppDatabase.getInstance(context).commandDao().deleteAllVaultEntries()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            AppDatabase.getInstance(context).commandDao().deleteAllVaultEntries()
        }
        VaultCrypto.localKeyProviderOverride = null
    }

    @Test
    fun `migration 11 to 12 preserves legacy vault entry and supports multi-IP and encrypted multi-pair storage`() = runBlocking {
        val dbName = "migration_11_12_vault_test.db"
        context.deleteDatabase(dbName)

        val legacyEncPass = VaultCrypto.encryptLocal("LegacyPass#1").getOrThrow()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL DEFAULT 'PowerShell', `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL("CREATE TABLE `attachments` (`id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")
                        db.execSQL("CREATE TABLE `notes` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT, `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '', `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, `reminderAtMillis` INTEGER DEFAULT NULL, `isReminderActive` INTEGER NOT NULL DEFAULT 0, `repeatInterval` TEXT NOT NULL DEFAULT 'NONE', PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)")
                        db.execSQL("CREATE INDEX `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)")
                        db.execSQL("CREATE INDEX `index_notes_isPinned` ON `notes` (`isPinned`)")
                        db.execSQL("CREATE TABLE `vault_entries` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `host` TEXT NOT NULL, `username` TEXT NOT NULL, `encryptedPassword` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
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
                        db.execSQL("CREATE TABLE `checklists` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_checklists_category` ON `checklists` (`category`)")
                        db.execSQL("CREATE INDEX `index_checklists_updatedAt` ON `checklists` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `checklist_steps` (`id` TEXT NOT NULL, `checklistId` TEXT NOT NULL, `title` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL DEFAULT 0, `sortOrder` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_checklist_steps_checklistId` ON `checklist_steps` (`checklistId`)")
                        db.execSQL("CREATE TABLE `directory_contacts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `roleOrCompany` TEXT NOT NULL DEFAULT '', `phone` TEXT NOT NULL DEFAULT '', `extensionOrEmail` TEXT NOT NULL DEFAULT '', `notes` TEXT NOT NULL DEFAULT '', `tag` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_directory_contacts_tag` ON `directory_contacts` (`tag`)")
                        db.execSQL("CREATE INDEX `index_directory_contacts_updatedAt` ON `directory_contacts` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `parameter_profiles` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `commandId` TEXT NOT NULL, `valuesJson` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_parameter_profiles_commandId` ON `parameter_profiles` (`commandId`)")
                        db.execSQL("CREATE INDEX `index_parameter_profiles_updatedAt` ON `parameter_profiles` (`updatedAt`)")

                        db.execSQL(
                            "INSERT INTO `vault_entries` VALUES ('v_legacy', 'سوئیچ قدیمی', 'شبکه', '192.168.1.254', 'netops', ?, 'یادداشت قدیمی', 1000, 1000)",
                            arrayOf(legacyEncPass)
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migratedDb.commandDao()
            val repo = VaultRepository(dao, AppPreferences(context), snapshotStorage = VaultSnapshotStorage(context))

            val legacy = dao.getVaultEntryById("v_legacy")
            assertNotNull(legacy)
            assertEquals(listOf("192.168.1.254"), VaultEntryCodec.extractIps(legacy!!))
            val legacyPairs = repo.decryptEntryCredentialPairs(legacy).getOrThrow()
            assertEquals(listOf(VaultCredentialPair("netops", "LegacyPass#1")), legacyPairs)

            // Upgrade legacy record with multiple IPs and multiple User/Pass pairs
            repo.saveVaultEntry(
                existingId = legacy.id,
                title = legacy.title,
                category = legacy.category,
                ips = listOf("192.168.1.254", "10.10.20.254"),
                credentialPairs = listOf(
                    VaultCredentialPair("netops", "LegacyPass#1"),
                    VaultCredentialPair("backup_admin", "SecondSecret#22")
                ),
                notes = legacy.notes
            ).getOrThrow()

            val updated = dao.getVaultEntryById("v_legacy")!!
            assertEquals(listOf("192.168.1.254", "10.10.20.254"), VaultEntryCodec.extractIps(updated))
            assertFalse(updated.encryptedCredentialsJson.contains("LegacyPass#1"))
            assertFalse(updated.encryptedCredentialsJson.contains("SecondSecret#22"))
            assertFalse(updated.credentialsMetaJson.contains("LegacyPass#1"))
            assertFalse(updated.credentialsMetaJson.contains("SecondSecret#22"))

            val roundTripped = repo.decryptEntryCredentialPairs(updated).getOrThrow()
            assertEquals(
                listOf(
                    VaultCredentialPair("netops", "LegacyPass#1"),
                    VaultCredentialPair("backup_admin", "SecondSecret#22")
                ),
                roundTripped
            )
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `editor sheet adds and removes dynamic IPs and side-by-side User-Pass rows in RTL`() {
        var savedTitle: String? = null
        var savedIps: List<String>? = null
        var savedPairs: List<VaultCredentialPair>? = null

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    VaultEntryEditorSheet(
                        editingEntry = null,
                        onDismiss = {},
                        onSaveStructured = { _, title, _, ips, pairs, _ ->
                            savedTitle = title
                            savedIps = ips
                            savedPairs = pairs
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Verify side-by-side orientation in RTL: User on Right, Pass on Left
        val userBox = composeRule.onNodeWithTag("vault_editor_user_0").getUnclippedBoundsInRoot()
        val passBox = composeRule.onNodeWithTag("vault_editor_pass_0").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected User field (${userBox.left}..${userBox.right}) on Right of Pass (${passBox.left}..${passBox.right}) in RTL",
            userBox.left >= passBox.right
        )

        composeRule.onNodeWithTag("vault_editor_title").performTextReplacement("سرور هسته")

        // Add 2nd & 3rd IP, then remove 2nd
        composeRule.onNodeWithTag("vault_editor_ip_0").performTextReplacement("192.168.10.1")
        composeRule.onNodeWithTag("vault_editor_add_ip_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("vault_editor_ip_1").performScrollTo().performTextReplacement("10.0.0.1")
        composeRule.onNodeWithTag("vault_editor_add_ip_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("vault_editor_ip_2").performScrollTo().performTextReplacement("172.16.0.10")
        composeRule.onNodeWithTag("vault_editor_remove_ip_1").performScrollTo().performClick()

        // Fill 1st pair, add 2nd pair
        composeRule.onNodeWithTag("vault_editor_user_0").performScrollTo().performTextReplacement("root")
        composeRule.onNodeWithTag("vault_editor_pass_0").performScrollTo().performTextReplacement("RootSecret#1")
        composeRule.onNodeWithTag("vault_editor_add_pair_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("vault_editor_user_1").performScrollTo().performTextReplacement("karimi")
        composeRule.onNodeWithTag("vault_editor_pass_1").performScrollTo().performTextReplacement("KarimiSecret#2")

        composeRule.onNodeWithTag("vault_editor_save_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("سرور هسته", savedTitle)
        assertEquals(listOf("192.168.10.1", "172.16.0.10"), savedIps)
        assertEquals(
            listOf(
                VaultCredentialPair("root", "RootSecret#1"),
                VaultCredentialPair("karimi", "KarimiSecret#2")
            ),
            savedPairs
        )
    }

    @Test
    fun `vault screen renders multi-IP and side-by-side User-Pass cards with independent reveal and executes merge workflow`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getInstance(app)
        val dao = db.commandDao()
        val repo = VaultRepository(dao, AppPreferences(app), snapshotStorage = VaultSnapshotStorage(app))

        val (id1, id2, id3) = runBlocking {
            val a = repo.saveVaultEntry(
                existingId = null,
                title = "فایروال شعبه الف",
                category = "فایروال / VPN",
                ips = listOf("10.10.1.1", "192.168.100.1"),
                credentialPairs = listOf(
                    VaultCredentialPair("admin", "PassAdmin#1"),
                    VaultCredentialPair("karimi", "PassKarimi#2")
                ),
                notes = "خط اول مشترک\nیادداشت فایروال الف"
            ).getOrThrow()

            val b = repo.saveVaultEntry(
                existingId = null,
                title = "فایروال شعبه ب (تکراری)",
                category = "فایروال / VPN",
                ips = listOf("192.168.100.1", "172.16.20.1:8443"),
                credentialPairs = listOf(
                    VaultCredentialPair("admin", "PassAdmin#1"),
                    VaultCredentialPair("admin", "PassAdminNew#3"),
                    VaultCredentialPair("noc", "PassNoc#4")
                ),
                notes = "خط اول مشترک\nیادداشت شعبه ب"
            ).getOrThrow()

            val c = repo.saveVaultEntry(
                existingId = null,
                title = "حساب مجزا",
                category = "سرورها",
                ips = listOf("10.99.99.99"),
                credentialPairs = listOf(VaultCredentialPair("sys", "KeepAlone#9")),
                notes = "باید دست‌نخورده بماند"
            ).getOrThrow()

            Triple(a, b, c)
        }

        val viewModel = VaultViewModel(app)
        viewModel.onUnlockSucceeded()
        var mergeSuccessCount = 0
        var revealError: String? = null

        composeRule.setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    VaultScreen(
                        uiState = uiState,
                        onRequestUnlock = {},
                        onOpenDeviceSecuritySettings = {},
                        onLockNow = {},
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onSelectCategory = viewModel::selectCategory,
                        onAddEntry = {},
                        onEditEntry = {},
                        onDeleteEntry = { viewModel.deleteVaultEntry(it.id) },
                        onToggleRevealPassword = { viewModel.togglePasswordReveal(it) { revealError = it } },
                        onToggleRevealPairPassword = { entry, idx -> viewModel.togglePairPasswordReveal(entry, idx) { revealError = it } },
                        onCopyIp = { entry, ip -> viewModel.copyIp(entry.title, ip) {} },
                        onCopyUsername = { viewModel.copyUsername(it) {} },
                        onCopyPairUsername = { entry, u -> viewModel.copyPairUsername(entry.title, u) {} },
                        onCopyPassword = { viewModel.copyPasswordWithAutoClear(it) {} },
                        onCopyPairPassword = { entry, idx -> viewModel.copyPairPasswordWithAutoClear(entry, idx) {} },
                        onClearClipboardNow = viewModel::clearSensitiveClipboardNow,
                        onOpenImportSheet = {},
                        onOpenVaultSync = {},
                        onToggleMultiSelect = viewModel::toggleMultiSelectMode,
                        onStartMultiSelectWithEntry = viewModel::startMultiSelectWithEntry,
                        onToggleSelectEntry = viewModel::toggleSelectEntry,
                        onSelectAllEntries = viewModel::selectAllVisibleEntries,
                        onCancelSelection = viewModel::cancelMultiSelectMode,
                        onDeleteSelected = { viewModel.deleteSelectedEntries {} },
                        onDeleteAll = { viewModel.deleteAllEntries {} },
                        onMergeSelected = { primaryId, mergedTitle, mergedCategory, onDone ->
                            viewModel.mergeSelectedEntries(primaryId, mergedTitle, mergedCategory) { res ->
                                if (res.isSuccess) mergeSuccessCount++
                                onDone(res)
                            }
                        }
                    )
                }
            }
        }

        val startLoad = System.currentTimeMillis()
        while (viewModel.uiState.value.entries.size != 3 &&
            System.currentTimeMillis() - startLoad < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(3, viewModel.uiState.value.entries.size)
        composeRule.waitForIdle()

        // Verify side-by-side User (Right) / Pass (Left) on Card 1 in RTL + independent reveal
        composeRule.onNodeWithTag("vault_entries_list").performScrollToNode(hasTestTag("vault_card_$id1"))
        val userPane = composeRule.onNodeWithTag("vault_user_pane_${id1}_0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val passPane = composeRule.onNodeWithTag("vault_pass_pane_${id1}_0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected card User pane on Right of Pass pane in RTL",
            userPane.left >= passPane.right
        )

        // Reveal pair 1 only -> pair 0 remains hidden, pair 1 shows plaintext
        composeRule.onNodeWithTag("vault_reveal_${id1}_1", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        val startReveal = System.currentTimeMillis()
        while (viewModel.uiState.value.revealedPairPasswords[id1]?.get(1) != "PassKarimi#2" &&
            revealError == null &&
            System.currentTimeMillis() - startReveal < 4_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(
            "revealError=$revealError revealed=${viewModel.uiState.value.revealedPairPasswords}",
            "PassKarimi#2",
            viewModel.uiState.value.revealedPairPasswords[id1]?.get(1)
        )
        composeRule.onNodeWithText("PassKarimi#2", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("vault_copy_ip_${id1}_1", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("192.168.100.1", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        // Enter multi-select mode -> Merge button hidden when < 2 selected
        composeRule.onNodeWithTag("vault_toggle_multiselect_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_merge_selected_btn").assertDoesNotExist()

        // Select 1 item -> still hidden
        composeRule.onNodeWithTag("vault_entries_list").performScrollToNode(hasTestTag("vault_card_$id1"))
        composeRule.onNodeWithTag("vault_checkbox_$id1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_merge_selected_btn").assertDoesNotExist()

        // Select 2nd item -> Merge button becomes visible
        composeRule.onNodeWithTag("vault_entries_list").performScrollToNode(hasTestTag("vault_card_$id2"))
        composeRule.onNodeWithTag("vault_checkbox_$id2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_merge_selected_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Pick id2 as primary title choice, then customize final merged title and confirm
        composeRule.onNodeWithTag("vault_merge_choice_$id2").performScrollTo().performClick()
        composeRule.onNodeWithTag("vault_merge_title_input").performScrollTo().performTextReplacement("فایروال یکپارچه شعب")
        composeRule.onNodeWithTag("confirm_vault_merge_btn").performClick()

        val startMerge = System.currentTimeMillis()
        while ((mergeSuccessCount < 1 || viewModel.uiState.value.entries.size != 2) &&
            System.currentTimeMillis() - startMerge < 5_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(1, mergeSuccessCount)
        assertEquals(2, viewModel.uiState.value.entries.size)

        assertFalse(viewModel.uiState.value.isMultiSelectMode)
        assertTrue(viewModel.uiState.value.selectedEntryIds.isEmpty())

        val allAfterMerge = runBlocking { dao.getAllVaultEntriesOnce() }
        assertEquals(2, allAfterMerge.size)
        val merged = allAfterMerge.first { it.title == "فایروال یکپارچه شعب" }
        val untouched = allAfterMerge.first { it.id == id3 }
        assertEquals("حساب مجزا", untouched.title)

        // Merged IPs deduplicated preserving order
        assertEquals(
            listOf("192.168.100.1", "172.16.20.1:8443", "10.10.1.1"),
            VaultEntryCodec.extractIps(merged)
        )

        // Merged pairs preserve all distinct (user, pass) pairs without overwriting
        val mergedPairs = repo.decryptEntryCredentialPairs(merged).getOrThrow()
        assertEquals(
            listOf(
                VaultCredentialPair("admin", "PassAdmin#1"),
                VaultCredentialPair("admin", "PassAdminNew#3"),
                VaultCredentialPair("noc", "PassNoc#4"),
                VaultCredentialPair("karimi", "PassKarimi#2")
            ),
            mergedPairs
        )

        // Merged notes deduplicate repeated lines
        assertEquals(
            "خط اول مشترک\nیادداشت شعبه ب\nیادداشت فایروال الف",
            merged.notes
        )
    }
}

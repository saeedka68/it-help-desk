package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CommandItemEntity
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultSnapshotStorage
import com.example.ui.VaultViewModel
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class VaultBatchDeleteTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 13).toByte() }, "AES")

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
    fun `repository batch delete and delete all remove correct records and preserve unrelated data`() {
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val dao = db.commandDao()
                dao.upsertCommand(
                    CommandItemEntity(
                        id = "cmd_keep_1",
                        categoryId = "cat_linux",
                        command = "systemctl status",
                        titleFa = "بررسی سرویس",
                        descriptionFa = "وضعیت سرویس‌ها"
                    )
                )

                val repo = VaultRepository(
                    dao = dao,
                    preferences = AppPreferences(context),
                    snapshotStorage = VaultSnapshotStorage(context)
                )

                val id1 = repo.saveVaultEntry(null, "سرویس ۱", "سرورها", "10.0.0.1", "admin", "pwd1", "").getOrThrow()
                val id2 = repo.saveVaultEntry(null, "سرویس ۲", "فایروال", "10.0.0.2", "admin", "pwd2", "").getOrThrow()
                val id3 = repo.saveVaultEntry(null, "سرویس ۳", "شبکه", "10.0.0.3", "admin", "pwd3", "").getOrThrow()

                assertTrue(id1.isNotBlank() && id2.isNotBlank() && id3.isNotBlank())
                assertEquals(3, setOf(id1, id2, id3).size)
                assertEquals(3, dao.getAllVaultEntriesOnce().size)

                // Batch delete two entries
                val deletedSelected = repo.deleteVaultEntries(listOf(id1, id2)).getOrThrow()
                assertEquals(2, deletedSelected)
                val remaining = dao.getAllVaultEntriesOnce()
                assertEquals(1, remaining.size)
                assertEquals(id3, remaining.first().id)

                // Delete all remaining entries
                val deletedAll = repo.deleteAllVaultEntries().getOrThrow()
                assertEquals(1, deletedAll)
                assertTrue(dao.getAllVaultEntriesOnce().isEmpty())

                // Unrelated command data stays intact
                assertEquals(1, dao.getAllCommandsOnce().size)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `vault screen wired with viewmodel toggles multi select, selects all, cancels, and deletes all persistently`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getInstance(app)
        val dao = db.commandDao()
        val repo = VaultRepository(
            dao = dao,
            preferences = AppPreferences(app),
            snapshotStorage = VaultSnapshotStorage(app)
        )

        val (id1, id2) = runBlocking {
            val a = repo.saveVaultEntry(null, "سرور اول", "سرورها", "192.168.1.10", "root", "passA", "").getOrThrow()
            val b = repo.saveVaultEntry(null, "فایروال دوم", "فایروال", "192.168.1.20", "admin", "passB", "").getOrThrow()
            a to b
        }

        val viewModel = VaultViewModel(app)
        viewModel.onUnlockSucceeded()

        var deletedSelectedResult: Int? = null
        var deletedSelectedError: Throwable? = null
        var deletedAllResult: Int? = null
        var deletedAllError: Throwable? = null

        composeRule.setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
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
                    onToggleRevealPassword = { },
                    onCopyUsername = {},
                    onCopyPassword = {},
                    onClearClipboardNow = {},
                    onOpenImportSheet = {},
                    onOpenVaultSync = {},
                    onToggleMultiSelect = viewModel::toggleMultiSelectMode,
                    onStartMultiSelectWithEntry = viewModel::startMultiSelectWithEntry,
                    onToggleSelectEntry = viewModel::toggleSelectEntry,
                    onSelectAllEntries = viewModel::selectAllVisibleEntries,
                    onCancelSelection = viewModel::cancelMultiSelectMode,
                    onDeleteSelected = {
                        viewModel.deleteSelectedEntries { res ->
                            deletedSelectedResult = res.getOrNull()
                            deletedSelectedError = res.exceptionOrNull()
                        }
                    },
                    onDeleteAll = {
                        viewModel.deleteAllEntries { res ->
                            deletedAllResult = res.getOrNull()
                            deletedAllError = res.exceptionOrNull()
                        }
                    }
                )
            }
        }

        val startLoad = System.currentTimeMillis()
        while (viewModel.uiState.value.entries.size != 2 &&
            System.currentTimeMillis() - startLoad < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(2, viewModel.uiState.value.entries.size)
        composeRule.waitForIdle()

        // 1. Click "انتخاب" button -> enters multi-select mode and shows checkboxes + action bar
        composeRule.onNodeWithTag("vault_toggle_multiselect_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(viewModel.uiState.value.isMultiSelectMode)
        composeRule.onNodeWithTag("vault_select_all_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_clear_selection_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_entries_list").performScrollToNode(hasTestTag("vault_card_$id1"))
        composeRule.onNodeWithTag("vault_checkbox_$id1").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_entries_list").performScrollToNode(hasTestTag("vault_card_$id2"))
        composeRule.onNodeWithTag("vault_checkbox_$id2").assertIsDisplayed()

        // 2. Click "انتخاب همه" -> selects both IDs
        composeRule.onNodeWithTag("vault_select_all_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf(id1, id2), viewModel.uiState.value.selectedEntryIds)
        composeRule.onNodeWithText("2 مورد انتخاب شد").assertIsDisplayed()

        // 3. Click "لغو انتخاب" -> clears selection and exits selection mode
        composeRule.onNodeWithTag("vault_clear_selection_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(viewModel.uiState.value.isMultiSelectMode)
        assertTrue(viewModel.uiState.value.selectedEntryIds.isEmpty())

        // 4. Long-press first card -> enters multi-select mode and selects card 1
        composeRule.onNodeWithTag("vault_entries_list").performScrollToNode(hasTestTag("vault_card_$id1"))
        composeRule.onNodeWithTag("vault_card_$id1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertTrue(viewModel.uiState.value.isMultiSelectMode)
        assertEquals(setOf(id1), viewModel.uiState.value.selectedEntryIds)

        // 5. Delete selected -> confirms dialog, deletes id1 from Room, keeps id2, exits selection mode
        composeRule.onNodeWithTag("vault_delete_selected_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_selected_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val startDeleteSel = System.currentTimeMillis()
        while ((deletedSelectedResult == null && deletedSelectedError == null || viewModel.uiState.value.entries.size != 1) &&
            System.currentTimeMillis() - startDeleteSel < 5_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("error=$deletedSelectedError db=${runBlocking { dao.getAllVaultEntriesOnce().map { it.id } }}", 1, deletedSelectedResult)
        assertEquals(1, viewModel.uiState.value.entries.size)
        assertFalse(viewModel.uiState.value.isMultiSelectMode)
        assertEquals(id2, viewModel.uiState.value.entries.single().id)

        // 6. Click "حذف همه" and confirm -> deletes remaining item from Room and shows empty state
        composeRule.onNodeWithTag("vault_delete_all_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_all_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val startDeleteAll = System.currentTimeMillis()
        while ((deletedAllResult == null && deletedAllError == null || viewModel.uiState.value.entries.isNotEmpty()) &&
            System.currentTimeMillis() - startDeleteAll < 5_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("error=$deletedAllError", 1, deletedAllResult)
        assertTrue(viewModel.uiState.value.entries.isEmpty())
        assertTrue(runBlocking { dao.getAllVaultEntriesOnce().isEmpty() })
        composeRule.onNodeWithText("خزانه حساب‌ها خالی است").assertIsDisplayed()
    }
}

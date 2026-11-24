package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultSnapshotStorage
import com.example.ui.VaultUiState
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultBatchDeleteTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 13).toByte() }, "AES")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        VaultCrypto.localKeyProviderOverride = { testLocalAesKey }
    }

    @After
    fun tearDown() {
        VaultCrypto.localKeyProviderOverride = null
    }

    @Test
    fun `repository batch delete and delete all remove correct records and preserve unrelated data`() {
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val repo = VaultRepository(
                    dao = db.commandDao(),
                    preferences = AppPreferences(context),
                    snapshotStorage = VaultSnapshotStorage(context)
                )

                val id1 = repo.saveVaultEntry(null, "سرویس ۱", "سرورها", "10.0.0.1", "admin", "pwd1", "").getOrThrow()
                val id2 = repo.saveVaultEntry(null, "سرویس ۲", "فایروال", "10.0.0.2", "admin", "pwd2", "").getOrThrow()
                val id3 = repo.saveVaultEntry(null, "سرویس ۳", "شبکه", "10.0.0.3", "admin", "pwd3", "").getOrThrow()

                assertEquals(3, db.commandDao().getAllVaultEntriesOnce().size)

                // Batch delete two entries
                repo.deleteVaultEntries(listOf(id1, id2)).getOrThrow()
                val remaining = db.commandDao().getAllVaultEntriesOnce()
                assertEquals(1, remaining.size)
                assertEquals(id3, remaining.first().id)

                // Delete all remaining entries
                repo.deleteAllVaultEntries().getOrThrow()
                assertTrue(db.commandDao().getAllVaultEntriesOnce().isEmpty())
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `vault screen renders bulk delete and select all controls in multi select mode`() {
        var multiSelectToggled = false
        var selectAllClicked = false
        var deleteAllClicked = false

        val sampleEntries = listOf(
            com.example.data.local.VaultEntryEntity(
                id = "vault_1",
                title = "سرور تست",
                category = "سرورها",
                host = "192.168.1.10",
                username = "admin",
                encryptedPassword = "enc_1",
                notes = ""
            )
        )

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                VaultScreen(
                    uiState = VaultUiState(
                        isUnlocked = true,
                        entries = sampleEntries,
                        isMultiSelectMode = true,
                        selectedEntryIds = setOf("vault_1")
                    ),
                    onRequestUnlock = {},
                    onOpenDeviceSecuritySettings = {},
                    onLockNow = {},
                    onSearchQueryChange = {},
                    onSelectCategory = {},
                    onAddEntry = {},
                    onEditEntry = {},
                    onDeleteEntry = {},
                    onToggleRevealPassword = {},
                    onCopyUsername = {},
                    onCopyPassword = {},
                    onClearClipboardNow = {},
                    onOpenImportSheet = {},
                    onOpenVaultSync = {},
                    onToggleMultiSelect = { multiSelectToggled = true },
                    onToggleSelectEntry = {},
                    onSelectAllEntries = { selectAllClicked = true },
                    onClearSelection = {},
                    onDeleteSelected = {},
                    onDeleteAll = { deleteAllClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("vault_select_all_btn").assertIsDisplayed().performClick()
        assertTrue(selectAllClicked)

        composeRule.onNodeWithTag("vault_delete_selected_btn").assertIsDisplayed()
    }
}

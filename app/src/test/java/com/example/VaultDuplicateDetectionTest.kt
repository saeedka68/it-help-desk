package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultSnapshotStorage
import com.example.ui.VaultViewModel
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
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
class VaultDuplicateDetectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 47).toByte() }, "AES")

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
    fun `detectDuplicateGroups normalizes IPs URLs Arabic-Persian letters and punctuation without auto modifying entries`() {
        val e1 = VaultEntryEntity(
            id = "e1",
            title = "Core_Switch-01",
            host = "https://192.168.10.1/",
            ipsJson = VaultEntryCodec.encodeIps(listOf("https://192.168.10.1/"))
        )
        val e2 = VaultEntryEntity(
            id = "e2",
            title = "  core switch 01  ",
            host = "10.0.0.2",
            ipsJson = VaultEntryCodec.encodeIps(listOf("10.0.0.2"))
        )
        val e3 = VaultEntryEntity(
            id = "e3",
            title = "فایروال شعبه اول",
            host = "192.168.10.1",
            ipsJson = VaultEntryCodec.encodeIps(listOf("۱۹۲.۱۶۸.۱۰.۱"))
        )
        val e4 = VaultEntryEntity(
            id = "e4",
            title = "سرور ميكروتيك مركزي",
            host = "http://Mikrotik.local:80/",
            ipsJson = VaultEntryCodec.encodeIps(listOf("http://Mikrotik.local:80/"))
        )
        val e5 = VaultEntryEntity(
            id = "e5",
            title = "سرور میکروتیک مرکزی",
            host = "mikrotik.local",
            ipsJson = VaultEntryCodec.encodeIps(listOf("mikrotik.local"))
        )
        val e6 = VaultEntryEntity(
            id = "e6",
            title = "سرور مانیتورینگ",
            host = "",
            ipsJson = "[]"
        )
        val e7 = VaultEntryEntity(
            id = "e7",
            title = "بکاپ آفلاین",
            host = "",
            ipsJson = "[]"
        )

        val groups = VaultEntryCodec.detectDuplicateGroups(listOf(e1, e2, e3, e4, e5, e6, e7))

        assertEquals(2, groups.size)

        val group1 = groups.first { "e1" in it.entryIds }
        assertEquals(setOf("e1", "e2", "e3"), group1.entryIds.toSet())
        assertEquals("IP مشترک و عنوان مشابه", group1.reasonLabelFa)

        val group2 = groups.first { "e4" in it.entryIds }
        assertEquals(setOf("e4", "e5"), group2.entryIds.toSet())
        assertEquals("IP مشترک و عنوان مشابه", group2.reasonLabelFa)

        // Blank IPs and distinct titles must not be grouped
        assertTrue(groups.none { "e6" in it.entryIds || "e7" in it.entryIds })
    }

    @Test
    fun `vault screen hides duplicate banner when unique and shows banner plus review sheet with preselection when duplicates exist`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getInstance(app)
        val dao = db.commandDao()
        val repo = VaultRepository(dao, AppPreferences(app), snapshotStorage = VaultSnapshotStorage(app))

        val ids = runBlocking {
            val a = repo.saveVaultEntry(
                existingId = null,
                title = "سوئیچ طبقه اول",
                category = "شبکه",
                ips = listOf("10.20.30.1"),
                credentialPairs = listOf(VaultCredentialPair("admin", "PwdA#1")),
                notes = ""
            ).getOrThrow()
            val b = repo.saveVaultEntry(
                existingId = null,
                title = "فایروال مجزا",
                category = "فایروال",
                ips = listOf("10.20.30.2"),
                credentialPairs = listOf(VaultCredentialPair("root", "PwdB#2")),
                notes = ""
            ).getOrThrow()
            a to b
        }

        val viewModel = VaultViewModel(app)
        viewModel.onUnlockSucceeded()

        composeRule.setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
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
                        onToggleRevealPassword = {},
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
                        onDeleteSelected = { viewModel.deleteSelectedEntries {} },
                        onDeleteAll = { viewModel.deleteAllEntries {} },
                        onMergeSelected = { primaryId, mergedTitle, mergedCategory, onDone ->
                            viewModel.mergeSelectedEntries(primaryId, mergedTitle, mergedCategory, onDone)
                        },
                        onSelectDuplicateGroupForMerge = viewModel::selectDuplicateGroupForMerge
                    )
                }
            }
        }

        val startInit = System.currentTimeMillis()
        while (viewModel.uiState.value.entries.size != 2 &&
            System.currentTimeMillis() - startInit < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(2, viewModel.uiState.value.entries.size)
        assertTrue(viewModel.uiState.value.duplicateGroups.isEmpty())
        composeRule.onNodeWithTag("vault_duplicate_banner").assertDoesNotExist()

        // Insert two duplicates: one sharing IP with `a` ("IP مشترک"), and one sharing normalized title with `b` ("عنوان مشابه")
        val dupIds = runBlocking {
            val c = repo.saveVaultEntry(
                existingId = null,
                title = "سوئیچ پشتیبان اتاق سرور",
                category = "شبکه",
                ips = listOf("https://10.20.30.1/"),
                credentialPairs = listOf(VaultCredentialPair("netops", "PwdC#3")),
                notes = ""
            ).getOrThrow()
            val d = repo.saveVaultEntry(
                existingId = null,
                title = "فایروال-مجزا",
                category = "فایروال",
                ips = listOf("172.16.1.99"),
                credentialPairs = listOf(VaultCredentialPair("secadmin", "PwdD#4")),
                notes = ""
            ).getOrThrow()
            c to d
        }

        val startDupLoad = System.currentTimeMillis()
        while (viewModel.uiState.value.duplicateGroups.size != 2 &&
            System.currentTimeMillis() - startDupLoad < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(2, viewModel.uiState.value.duplicateGroups.size)

        // Banner is visible with Persian count & Review button, without auto-merging
        composeRule.onNodeWithTag("vault_duplicate_banner").assertIsDisplayed()
        composeRule.onNodeWithText("۲ گروه احتمالی تکراری شناسایی شد").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_review_duplicates_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Review sheet lists both groups with reason labels and "انتخاب برای ادغام"
        composeRule.onNodeWithText("بررسی موارد احتمالی تکراری").assertIsDisplayed()
        composeRule.onNodeWithText("IP مشترک").assertIsDisplayed()
        composeRule.onNodeWithText("عنوان مشابه").assertIsDisplayed()

        val ipGroup = viewModel.uiState.value.duplicateGroups.first { ids.first in it.entryIds }
        assertEquals(setOf(ids.first, dupIds.first), ipGroup.entryIds.toSet())
        assertEquals("IP مشترک", ipGroup.reasonLabelFa)

        composeRule.onNodeWithTag("vault_select_duplicate_group_${ipGroup.id}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Sheet closes, multi-select mode opens with exact group items pre-selected and Merge button visible
        assertTrue(viewModel.uiState.value.isMultiSelectMode)
        assertEquals(setOf(ids.first, dupIds.first), viewModel.uiState.value.selectedEntryIds)
        composeRule.onNodeWithTag("vault_merge_selected_btn").assertIsDisplayed()
        composeRule.onNodeWithText("ادغام (2)").assertIsDisplayed()

        // Merge that group and verify only 1 duplicate group remains (no auto-deletion of other entries)
        composeRule.onNodeWithTag("vault_merge_selected_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_vault_merge_btn").performClick()

        val startAfterMerge = System.currentTimeMillis()
        while (viewModel.uiState.value.duplicateGroups.size != 1 &&
            System.currentTimeMillis() - startAfterMerge < 8_000L
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(1, viewModel.uiState.value.duplicateGroups.size)
        assertEquals(3, viewModel.uiState.value.entries.size)
        assertFalse(viewModel.uiState.value.isMultiSelectMode)
        composeRule.onNodeWithText("۱ گروه احتمالی تکراری شناسایی شد").assertIsDisplayed()
    }
}

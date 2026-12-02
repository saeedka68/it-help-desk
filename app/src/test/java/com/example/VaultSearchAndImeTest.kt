package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultSnapshotStorage
import com.example.ui.VaultViewModel
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.LocalCloudTokens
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
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class VaultSearchAndImeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 29).toByte() }, "AES")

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

    private fun seedVaultEntries(): Pair<String, String> {
        val db = AppDatabase.getInstance(context)
        val repo = VaultRepository(db.commandDao(), AppPreferences(context), snapshotStorage = VaultSnapshotStorage(context))
        return runBlocking {
            val id1 = repo.saveVaultEntry(null, "Mikrotik Core Router", "شبکه", "10.0.0.1", "admin", "Pass#1", "").getOrThrow()
            val id2 = repo.saveVaultEntry(null, "فایروال شعبه مرکزی", "فایروال", "192.168.1.1", "secadmin", "Pass#2", "").getOrThrow()
            id1 to id2
        }
    }

    @Test
    fun `password manager title displays, search filters entries, and clear button resets query`() {
        val (id1, id2) = seedVaultEntries()
        val app = ApplicationProvider.getApplicationContext<Application>()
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
                        onDeleteEntry = {},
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
                        onDeleteSelected = {},
                        onDeleteAll = {}
                    )
                }
            }
        }

        val startLoad = System.currentTimeMillis()
        while (viewModel.uiState.value.entries.size != 2 && System.currentTimeMillis() - startLoad < 8_000L) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(2, viewModel.uiState.value.entries.size)

        composeRule.onNodeWithTag("vault_header_title").assertIsDisplayed().assertTextEquals("Password Manager")
        composeRule.onNodeWithTag("vault_search_clear_btn").assertDoesNotExist()

        composeRule.onNodeWithTag("vault_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_search_input").performTextInput("Mikrotik")
        composeRule.waitForIdle()

        assertEquals("Mikrotik", viewModel.uiState.value.searchQuery)
        composeRule.onNodeWithTag("vault_card_$id1").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_card_$id2").assertDoesNotExist()
        composeRule.onNodeWithTag("vault_search_clear_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals("", viewModel.uiState.value.searchQuery)
        composeRule.onNodeWithTag("vault_card_$id1").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_card_$id2").assertIsDisplayed()
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun `focusing search or opening ime hides fab and keeps search input and results unclipped above keyboard`() {
        val (id1, _) = seedVaultEntries()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = VaultViewModel(app)
        viewModel.onUnlockSucceeded()

        var hostView: android.view.View? = null
        var imeHeightPx = 0
        var lastFocusedCallback = false

        composeRule.setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            hostView = LocalView.current
            imeHeightPx = with(LocalDensity.current) { 300.dp.roundToPx() }

            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val isImeVisible = WindowInsets.isImeVisible
                    var isSearchFocused by remember { mutableStateOf(false) }
                    val showAddFab = uiState.isUnlocked && !uiState.isMultiSelectMode && !isImeVisible && !isSearchFocused
                    val cloudTokens = LocalCloudTokens.current

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        floatingActionButton = {
                            if (showAddFab) {
                                ExtendedFloatingActionButton(
                                    onClick = {},
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text("حساب جدید") },
                                    shape = RoundedCornerShape(50),
                                    containerColor = cloudTokens.navVaultAccent,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("fab_add_vault")
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                        ) {
                            VaultScreen(
                                uiState = uiState,
                                onRequestUnlock = {},
                                onOpenDeviceSecuritySettings = {},
                                onLockNow = {},
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onAddEntry = {},
                                onEditEntry = {},
                                onDeleteEntry = {},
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
                                onDeleteSelected = {},
                                onDeleteAll = {},
                                onSearchFocusChanged = { focused ->
                                    isSearchFocused = focused
                                    lastFocusedCallback = focused
                                }
                            )
                        }
                    }
                }
            }
        }

        val startLoad = System.currentTimeMillis()
        while (viewModel.uiState.value.entries.size != 2 && System.currentTimeMillis() - startLoad < 8_000L) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals(2, viewModel.uiState.value.entries.size)

        // Before search focus: FAB is visible and full header shows Password Manager
        composeRule.onNodeWithTag("fab_add_vault").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_header_title").assertIsDisplayed().assertTextEquals("Password Manager")

        // Tap search input -> focus active, FAB hides, compact Password Manager header shows
        composeRule.onNodeWithTag("vault_search_input").performClick()
        composeRule.waitForIdle()
        assertTrue(lastFocusedCallback)
        composeRule.onNodeWithTag("fab_add_vault").assertDoesNotExist()
        composeRule.onNodeWithTag("vault_compact_search_header").assertIsDisplayed()

        // Dispatch simulated 300dp soft keyboard (IME) inset on a 640dp-tall screen
        composeRule.runOnUiThread {
            val view = hostView ?: return@runOnUiThread
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeightPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeRule.waitForIdle()

        // Verify search bar is NOT clipped, height >= 54dp, and sits completely above the 300dp keyboard (<= 340dp)
        val searchBounds = composeRule.onNodeWithTag("vault_search_input").getUnclippedBoundsInRoot()
        assertTrue("Expected unclipped search field height >= 54dp, got ${searchBounds.height}", searchBounds.height >= 54.dp)
        assertTrue("Expected search field bottom (${searchBounds.bottom}) above 300dp keyboard (<= 340dp)", searchBounds.bottom <= 340.dp)

        // Verify filtered result card is visible above the keyboard too
        composeRule.onNodeWithTag("vault_search_input").performTextInput("Mikrotik")
        composeRule.waitForIdle()
        val cardBounds = composeRule.onNodeWithTag("vault_card_$id1").getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag("vault_card_$id1").assertIsDisplayed()
        assertTrue("Expected top result card (${cardBounds.top}) to start above 300dp keyboard", cardBounds.top < 340.dp)

        // Close IME and clear focus -> FAB returns cleanly
        composeRule.runOnUiThread {
            val view = hostView ?: return@runOnUiThread
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeRule.waitForIdle()
        assertFalse(lastFocusedCallback)
        composeRule.onNodeWithTag("fab_add_vault").assertIsDisplayed()
    }
}

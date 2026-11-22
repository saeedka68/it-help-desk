package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppChangelogEntryDto
import com.example.data.local.AppPreferences
import com.example.data.local.ChangelogRepository
import com.example.ui.GitHubPushUiState
import com.example.ui.MainUiState
import com.example.ui.UpdateUiState
import com.example.ui.components.ChangelogHistoryDialog
import com.example.ui.components.WhatsNewAfterUpdateDialog
import com.example.ui.screens.UpdateAndManageScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChangelogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun changelogRepository_loadsSortedAsset_handlesCorruptJson_andDetectsUpdates() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val entries = ChangelogRepository.loadChangelogEntries(context)
        assertTrue(entries.isNotEmpty())
        assertTrue(
            entries.zipWithNext().all { (newer, older) -> newer.versionCode >= older.versionCode }
        )

        val currentEntry = ChangelogRepository.resolveEntryForVersion(
            entries = entries,
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME
        )
        assertEquals(BuildConfig.VERSION_CODE, currentEntry.versionCode)
        assertTrue(currentEntry.features.isNotEmpty())

        assertNull(ChangelogRepository.parseChangelogJson(""))
        assertNull(ChangelogRepository.parseChangelogJson("{not valid json"))

        val fallback = ChangelogRepository.defaultFallbackEntries("بهبود سرعت همگام‌سازی")
        assertTrue(fallback.isNotEmpty())
        assertTrue(fallback.first().features.any { it.contains("بهبود سرعت همگام‌سازی") })

        assertTrue(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 0, currentVersionCode = 2))
        assertTrue(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 1, currentVersionCode = 2))
        assertFalse(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 2, currentVersionCode = 2))
        assertFalse(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 3, currentVersionCode = 2))
        assertFalse(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 0, currentVersionCode = 0))
    }

    @Test
    fun appPreferences_markAppVersionChangelogSeen_persistsVersionCode() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)

        prefs.markAppVersionChangelogSeen(0)
        val resetSettings = prefs.settingsFlow.first()
        assertEquals(0, resetSettings.lastSeenAppVersionCode)
        assertTrue(
            ChangelogRepository.shouldShowWhatsNew(
                lastSeenVersionCode = resetSettings.lastSeenAppVersionCode,
                currentVersionCode = BuildConfig.VERSION_CODE
            )
        )

        prefs.markAppVersionChangelogSeen(BuildConfig.VERSION_CODE)
        val savedSettings = prefs.settingsFlow.first()
        assertEquals(BuildConfig.VERSION_CODE, savedSettings.lastSeenAppVersionCode)
        assertFalse(
            ChangelogRepository.shouldShowWhatsNew(
                lastSeenVersionCode = savedSettings.lastSeenAppVersionCode,
                currentVersionCode = BuildConfig.VERSION_CODE
            )
        )
    }

    @Test
    fun settingsChangelogCard_opensChangelogDialog_inLightMode_andHandlesEmptyListInDarkMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loadedEntries = ChangelogRepository.loadChangelogEntries(context)

        var showDialog by mutableStateOf(false)
        var entriesState by mutableStateOf(loadedEntries)
        var themeState by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeState) {
                UpdateAndManageScreen(
                    uiState = MainUiState(isLoading = false),
                    updateState = UpdateUiState.Idle,
                    gitHubPushState = GitHubPushUiState.Idle,
                    sampleManifestJson = "{}",
                    onCheckOnlineUpdate = {},
                    onApplyUpdate = {},
                    onClearUpdateState = {},
                    onSaveGitHubSyncConfig = { _, _, _, _, _, _ -> },
                    onToggleGitHubAutoPush = {},
                    onPushToGitHubNow = {},
                    onClearGitHubToken = {},
                    onClearGitHubPushState = {},
                    onOpenAddCommand = {},
                    onOpenAddCategory = {},
                    onExportJson = { _, _ -> },
                    onImportJson = { _, _ -> },
                    onChangeTheme = {},
                    onResetDefaults = {},
                    onCopyText = { _, _ -> },
                    onShowMessage = {},
                    onOpenChangelog = { showDialog = true }
                )

                if (showDialog) {
                    ChangelogHistoryDialog(
                        entries = entriesState,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        onDismiss = { showDialog = false }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("settings_changelog_card").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("changelog_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("نسخه فعلی").assertIsDisplayed()
        composeRule.onNodeWithText("ویژگی‌های جدید").assertIsDisplayed()

        // Switch to Dark Mode + empty list to verify safe fallback without crashing
        composeRule.runOnIdle {
            themeState = ThemeMode.DARK
            entriesState = emptyList()
        }
        composeRule.onNodeWithTag("changelog_empty_fallback").assertIsDisplayed()

        composeRule.onNodeWithTag("changelog_close_btn").performClick()
        assertFalse(showDialog)
    }

    @Test
    fun whatsNewAfterUpdateDialog_handlesConfirmAndViewAllActions() {
        var confirmed = false
        var viewedAll = false
        val sampleEntry = AppChangelogEntryDto(
            versionCode = 2,
            versionName = "1.0",
            releaseDateFa = "۱۴۰۴/۰۹/۰۱",
            headlineFa = "نسخه جدید آماده است",
            features = listOf("افزودن بخش تغییرات نسخه‌ها"),
            improvements = listOf("بهبود خوانایی تم تیره و روشن"),
            fixes = listOf("رفع خطای نمایشگر")
        )

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                WhatsNewAfterUpdateDialog(
                    entry = sampleEntry,
                    onConfirm = { confirmed = true },
                    onViewFullHistory = { viewedAll = true }
                )
            }
        }

        composeRule.onNodeWithTag("whats_new_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("تازه‌های نسخه 1.0").assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_view_all_btn").performClick()
        assertTrue(viewedAll)

        composeRule.onNodeWithTag("whats_new_confirm_btn").performClick()
        assertTrue(confirmed)
    }
}

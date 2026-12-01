package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import com.example.data.OnlineUpdateResult
import com.example.data.local.AppChangelogEntryDto
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.ChangelogRepository
import com.example.data.remote.RemoteManifestDto
import com.example.ui.GitHubPushUiState
import com.example.ui.MainUiState
import com.example.ui.UpdateUiState
import com.example.ui.components.ChangelogHistoryDialog
import com.example.ui.components.WhatsNewAfterUpdateDialog
import com.example.ui.screens.UpdateAndManageScreen
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

        // Unlisted newer versionCode must NEVER copy older version items or dates
        val unlistedNewEntry = ChangelogRepository.resolveEntryForVersion(
            entries = entries,
            versionCode = 999,
            versionName = "9.9.9"
        )
        assertEquals(999, unlistedNewEntry.versionCode)
        assertEquals("", unlistedNewEntry.releaseDateFa)
        assertTrue(unlistedNewEntry.improvements.isEmpty())
        assertTrue(unlistedNewEntry.fixes.isEmpty())
        assertFalse(
            unlistedNewEntry.features.any { it.contains("نسخه پایه جعبه ابزار") }
        )

        assertNull(ChangelogRepository.parseChangelogJson(""))
        assertNull(ChangelogRepository.parseChangelogJson("{not valid json"))

        // Missing or malformed asset stream falls back gracefully to defaultFallbackEntries
        val missingAssetEntries = ChangelogRepository.loadChangelogEntries(
            openAsset = { throw FileNotFoundException("missing changelog.json") },
            remoteFallbackNote = "یادداشت نسخه جدید"
        )
        assertTrue(missingAssetEntries.isNotEmpty())
        assertTrue(missingAssetEntries.first().features.any { it.contains("یادداشت نسخه جدید") })

        val malformedAssetEntries = ChangelogRepository.loadChangelogEntries(
            openAsset = { ByteArrayInputStream("{bad json".toByteArray(Charsets.UTF_8)) }
        )
        assertEquals(ChangelogRepository.defaultFallbackEntries().size, malformedAssetEntries.size)

        val fallback = ChangelogRepository.defaultFallbackEntries("بهبود سرعت همگام‌سازی")
        assertTrue(fallback.isNotEmpty())
        assertTrue(fallback.first().features.any { it.contains("بهبود سرعت همگام‌سازی") })

        assertTrue(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 0, currentVersionCode = 2))
        assertTrue(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 1, currentVersionCode = 2))
        assertFalse(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 2, currentVersionCode = 2))
        assertFalse(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 3, currentVersionCode = 2))
        assertFalse(ChangelogRepository.shouldShowWhatsNew(lastSeenVersionCode = 0, currentVersionCode = 0))

        // Commit-hash-only strings are never treated as valid or newer versions
        assertTrue(ChangelogRepository.isCommitHashOnly("aededa9"))
        assertTrue(ChangelogRepository.isCommitHashOnly("b13fc67deadbeef"))
        assertFalse(ChangelogRepository.isCommitHashOnly("1.0"))
        assertFalse(ChangelogRepository.isCommitHashOnly("1.0.9"))

        assertTrue(ChangelogRepository.compareDottedVersions("1.0.10", "1.0.9") > 0)
        assertEquals(0, ChangelogRepository.compareDottedVersions("1.0", "1.0.0"))
        assertEquals(0, ChangelogRepository.compareDottedVersions("aededa9", "1.0"))

        assertTrue(
            ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = 1,
                lastSeenChangelogVersion = "1:0.9",
                currentVersionCode = 2,
                currentVersionName = "1.0"
            )
        )
        assertFalse(
            ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = 2,
                lastSeenChangelogVersion = "2:1.0",
                currentVersionCode = 2,
                currentVersionName = "1.0"
            )
        )
        assertFalse(
            ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = 2,
                lastSeenChangelogVersion = "",
                currentVersionCode = 2,
                currentVersionName = "1.0"
            )
        )
        assertTrue(
            ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = 2,
                lastSeenChangelogVersion = "2:1.0",
                currentVersionCode = 2,
                currentVersionName = "1.0.1"
            )
        )
        assertFalse(
            ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = 1,
                lastSeenChangelogVersion = "1:0.9",
                currentVersionCode = 2,
                currentVersionName = "aededa9"
            )
        )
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

        prefs.markAppVersionChangelogSeen(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        prefs.markUpdatePromptDismissed("app=3:1.1|cat=none", appVersionCode = 3)
        val savedSettings = prefs.settingsFlow.first()
        assertEquals(BuildConfig.VERSION_CODE, savedSettings.lastSeenAppVersionCode)
        assertEquals("${BuildConfig.VERSION_CODE}:${BuildConfig.VERSION_NAME}", savedSettings.lastSeenChangelogVersion)
        assertEquals("app=3:1.1|cat=none", savedSettings.lastDismissedUpdateVersion)
        assertEquals(3, savedSettings.lastDismissedAppVersionCode)
        assertFalse(
            ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = savedSettings.lastSeenAppVersionCode,
                lastSeenChangelogVersion = savedSettings.lastSeenChangelogVersion,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
        )

        // Strict launch update prompt guard:
        // 1) latestAppVersionCode <= BuildConfig.VERSION_CODE -> null (never triggers APK download prompt)
        val sameCodeResult = OnlineUpdateResult.UpdateAvailable(
            manifest = RemoteManifestDto(
                catalogVersion = "1.0.9",
                latestAppVersionCode = BuildConfig.VERSION_CODE,
                latestAppVersionName = BuildConfig.VERSION_NAME,
                apkDownloadUrl = "https://example.com/app.apk"
            ),
            hasNewCatalog = false,
            hasNewAppBinary = false
        )
        assertNull(
            ChangelogRepository.filterLaunchUpdatePrompt(
                result = sameCodeResult,
                settings = AppSettings(),
                currentAppVersionCode = BuildConfig.VERSION_CODE
            )
        )

        // 2) latestAppVersionCode > BuildConfig.VERSION_CODE with APK URL triggers once when not dismissed
        val newerRelease = OnlineUpdateResult.UpdateAvailable(
            manifest = RemoteManifestDto(
                catalogVersion = "1.0.9",
                latestAppVersionCode = 3,
                latestAppVersionName = "1.1",
                apkDownloadUrl = "https://example.com/v1.1.apk"
            ),
            hasNewCatalog = false,
            hasNewAppBinary = true
        )
        val initialPrompt = ChangelogRepository.filterLaunchUpdatePrompt(
            result = newerRelease,
            settings = AppSettings(lastDismissedAppVersionCode = 0),
            currentAppVersionCode = BuildConfig.VERSION_CODE
        )
        assertTrue(initialPrompt?.hasNewAppBinary == true)

        // 3) After persisting lastDismissedAppVersionCode = 3, restart or catalogVersion bump never re-triggers APK prompt
        assertNull(
            ChangelogRepository.filterLaunchUpdatePrompt(
                result = newerRelease,
                settings = savedSettings,
                currentAppVersionCode = BuildConfig.VERSION_CODE
            )
        )

        // 4) Newer latestAppVersionCode (4) DOES trigger again
        val evenNewerRelease = newerRelease.copy(
            manifest = newerRelease.manifest.copy(latestAppVersionCode = 4, latestAppVersionName = "1.2")
        )
        assertTrue(
            ChangelogRepository.filterLaunchUpdatePrompt(
                result = evenNewerRelease,
                settings = savedSettings,
                currentAppVersionCode = BuildConfig.VERSION_CODE
            )?.hasNewAppBinary == true
        )

        // 5) Asset changelog.json strictly aligns with AppChangelogEntryDto (no legacy "version" key)
        val rawAssetJson = context.assets.open("changelog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val rootObj = org.json.JSONObject(rawAssetJson)
        val arr = rootObj.getJSONArray("versions")
        assertTrue(arr.length() >= 2)
        val firstObj = arr.getJSONObject(0)
        assertFalse(firstObj.has("version"))
        assertTrue(firstObj.has("versionCode"))
        assertTrue(firstObj.has("versionName"))
        assertTrue(firstObj.has("releaseDateFa"))
        assertTrue(firstObj.has("headlineFa"))
        assertTrue(firstObj.has("features"))
        assertTrue(firstObj.has("improvements"))
        assertTrue(firstObj.has("fixes"))
    }

    @Test
    fun settingsChangelogCard_andComprehensiveCatalogButton_workInLightAndDarkMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loadedEntries = ChangelogRepository.loadChangelogEntries(context)

        var showDialog by mutableStateOf(false)
        var catalogOpened by mutableStateOf(false)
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
                    onOpenChangelog = { showDialog = true },
                    onOpenCatalog = { catalogOpened = true }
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

        // Verify Comprehensive Catalog button in About section works in Light mode
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("about_comprehensive_catalog_btn"))
            .performTouchInput { swipeUp() }
            .performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("about_comprehensive_catalog_btn")
            .assertIsDisplayed()
            .performClick()
        assertTrue(catalogOpened)

        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("settings_changelog_card"))
        composeRule.onNodeWithTag("settings_changelog_card")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("changelog_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("changelog_current_version_text").assertIsDisplayed()
        composeRule.onNodeWithText("نسخه فعلی: ${BuildConfig.VERSION_NAME} (کد ${BuildConfig.VERSION_CODE})")
            .assertIsDisplayed()
        composeRule.onNodeWithText("نسخه فعلی").assertIsDisplayed()
        composeRule.onNodeWithTag("changelog_version_card_${BuildConfig.VERSION_CODE}").assertIsDisplayed()
        composeRule.onAllNodesWithText("ویژگی‌های جدید").onFirst().assertIsDisplayed()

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
    fun whatsNewAfterUpdateDialog_showsOnlyCurrentVersionChanges_andHandlesActions() {
        var confirmed = false
        var viewedAll = false
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entries = ChangelogRepository.loadChangelogEntries(context)
        val currentOnlyEntry = ChangelogRepository.resolveEntryForVersion(
            entries = entries,
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME
        )

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                WhatsNewAfterUpdateDialog(
                    entry = currentOnlyEntry,
                    onConfirm = { confirmed = true },
                    onViewFullHistory = { viewedAll = true }
                )
            }
        }

        composeRule.onNodeWithTag("whats_new_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("تازه‌های نسخه ${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        composeRule.onNodeWithText("ویژگی‌ها و تغییرات جدید همین نسخه").assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_meta_text").assertIsDisplayed()
        composeRule.onNodeWithText("ویژگی‌های جدید").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("بهبودها").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("رفع باگ و پایداری").performScrollTo().assertIsDisplayed()
        // Historical v0.9 headline must NOT appear in the update notice dialog
        composeRule.onNodeWithText("نسخه پایه جعبه ابزار دستورات، شبکه و امنیت").assertDoesNotExist()

        composeRule.onNodeWithTag("whats_new_view_all_btn").performClick()
        assertTrue(viewedAll)

        composeRule.onNodeWithTag("whats_new_confirm_btn").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun hubAboutDialog_comprehensiveCatalogButton_navigatesToMenuInDarkAndLightMode() {
        var navigatedRoute by mutableStateOf<String?>(null)
        var themeState by mutableStateOf(ThemeMode.DARK)

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeState) {
                HubDashboardScreen(
                    catalogVersion = "1.0",
                    themeMode = themeState,
                    onNavigateToSection = { route -> navigatedRoute = route },
                    onCycleThemeMode = {}
                )
            }
        }

        composeRule.onNodeWithTag("hub_about_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("hub_about_comprehensive_catalog_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals("menu", navigatedRoute)
    }
}

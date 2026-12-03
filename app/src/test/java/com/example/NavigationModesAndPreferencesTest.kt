package com.example

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.FullBackupManager
import com.example.data.local.NavigationDisplayMode
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUp
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteFollowUpStatus
import com.example.ui.components.ConfigurableBottomNavigationBar
import com.example.ui.components.ConfigurableTopNavigationChrome
import com.example.ui.components.HubSectionCard
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationModesAndPreferencesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `AppPreferences persists all NavigationDisplayMode options compact density and survives FullBackupManager round-trip`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            for (mode in NavigationDisplayMode.entries) {
                prefs.setNavigationDisplayMode(mode)
                assertEquals(mode, prefs.settingsFlow.first().navigationDisplayMode)
            }

            prefs.setNavigationDisplayMode(NavigationDisplayMode.TELEGRAM_TABS)
            prefs.setCompactCardDensity(true)
            val beforeSettings = prefs.settingsFlow.first()
            assertEquals(NavigationDisplayMode.TELEGRAM_TABS, beforeSettings.navigationDisplayMode)
            assertTrue(beforeSettings.compactCardDensity)

            val fuJson = NoteFollowUpCodec.encode(
                listOf(
                    NoteFollowUp(
                        id = "fu_bk_1",
                        createdAtMillis = 1_700_000_000_000L,
                        dateLabelFa = "۱۴۰۵/۰۹/۱۱ • ۰۸:۰۰",
                        summary = "بکاپ با پیگیری ذخیره شد",
                        status = NoteFollowUpStatus.RESOLVED
                    )
                )
            )
            val dao = db.commandDao()
            dao.upsertNote(
                NoteEntity(
                    id = "note_nav_bk",
                    title = "یادداشت با پیگیری",
                    content = "توضیح بکاپ",
                    followUpsJson = fuJson,
                    updatedAt = 3000L
                )
            )

            val backupFile = File(context.cacheDir, "nav_followup_backup_${System.nanoTime()}.zip")
            val backupUri = Uri.fromFile(backupFile)
            try {
                FullBackupManager.exportBackupToUri(
                    context = context,
                    dao = dao,
                    outputUri = backupUri,
                    preferences = prefs
                ).getOrThrow()

                // Mutate preferences and wipe DB before restore
                prefs.setNavigationDisplayMode(NavigationDisplayMode.HOME_GRID)
                prefs.setCompactCardDensity(false)
                dao.deleteNoteById("note_nav_bk")

                FullBackupManager.restoreBackupFromUri(
                    context = context,
                    dao = dao,
                    inputUri = backupUri,
                    preferences = prefs
                ).getOrThrow()

                val afterSettings = prefs.settingsFlow.first()
                assertEquals(NavigationDisplayMode.TELEGRAM_TABS, afterSettings.navigationDisplayMode)
                assertTrue(afterSettings.compactCardDensity)

                val restoredNote = dao.getNoteById("note_nav_bk")!!
                val restoredFollowUps = NoteFollowUpCodec.decode(restoredNote.followUpsJson)
                assertEquals(1, restoredFollowUps.size)
                assertEquals("بکاپ با پیگیری ذخیره شد", restoredFollowUps.first().summary)
            } finally {
                backupFile.delete()
            }
        } finally {
            prefs.setNavigationDisplayMode(NavigationDisplayMode.HOME_GRID)
            prefs.setCompactCardDensity(false)
            db.close()
        }
    }

    @Test
    fun `ConfigurableNavigationChrome renders TelegramTabs TopFilterChips QuickDrawer and CompactBottomBar`() {
        var modeState by mutableStateOf(NavigationDisplayMode.TELEGRAM_TABS)
        var routeState by mutableStateOf("hub")
        var globalSearchOpened = 0

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ConfigurableTopNavigationChrome(
                        navigationMode = modeState,
                        currentRoute = routeState,
                        onSelectRoute = { routeState = it },
                        onBackToHub = { routeState = "hub" },
                        onOpenGlobalSearch = { globalSearchOpened++ }
                    )
                    ConfigurableBottomNavigationBar(
                        navigationMode = modeState,
                        currentRoute = routeState,
                        onSelectRoute = { routeState = it },
                        onBackToHub = { routeState = "hub" },
                        onOpenGlobalSearch = { globalSearchOpened++ }
                    )
                }
            }
        }

        // TELEGRAM_TABS
        composeRule.onNodeWithTag("nav_telegram_tabs_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_telegram_tab_hub").assertIsSelected()
        composeRule.onNodeWithTag("nav_telegram_active_indicator_hub").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_telegram_tab_notes").performClick()
        assertEquals("notes", routeState)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_telegram_tab_notes").assertIsSelected()
        composeRule.onNodeWithTag("nav_telegram_active_indicator_notes").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_telegram_search_btn").performClick()
        assertEquals(1, globalSearchOpened)

        // TOP_FILTER_CHIPS
        modeState = NavigationDisplayMode.TOP_FILTER_CHIPS
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_top_filter_chips_bar")
            .assertIsDisplayed()
            .performScrollToNode(hasTestTag("nav_filter_chip_vault"))
        composeRule.onNodeWithText("Password Manager").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_filter_chip_vault").performClick()
        assertEquals("vault", routeState)

        // QUICK_DRAWER_SHEET
        modeState = NavigationDisplayMode.QUICK_DRAWER_SHEET
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_quick_drawer_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_open_quick_drawer_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_quick_drawer_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_sheet_item_contacts").performScrollTo().performClick()
        assertEquals("contacts", routeState)

        // COMPACT_BOTTOM_BAR + More sheet
        modeState = NavigationDisplayMode.COMPACT_BOTTOM_BAR
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_compact_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_bottom_more_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_more_sections_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_sheet_item_checklists").performScrollTo().performClick()
        assertEquals("checklists", routeState)
    }

    @Test
    fun `HubSectionCard renders cleanly in compact density mode in Dark theme`() {
        var clicked = false
        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val tokens = LocalCloudTokens.current
                    HubSectionCard(
                        titleFa = "ابزارهای کاربردی",
                        subtitleFa = "پورت‌ها و کدهای خطا",
                        badgeText = "۷ ابزار",
                        icon = Icons.Rounded.Terminal,
                        style = tokens.utilitiesStyle,
                        isCompact = true,
                        testTag = "compact_hub_card_test",
                        onClick = { clicked = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("compact_hub_card_test").assertIsDisplayed()
        composeRule.onNodeWithText("ابزارهای کاربردی").assertIsDisplayed()
        composeRule.onNodeWithTag("compact_hub_card_test").performClick()
        assertTrue(clicked)
    }

    @Test
    fun `HubDashboardScreen shows Password Manager vault card and switches navigation display modes`() {
        var modeState by mutableStateOf(NavigationDisplayMode.HOME_GRID)
        var navigatedRoute = ""

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HubDashboardScreen(
                        catalogVersion = "1.0.0",
                        themeMode = ThemeMode.LIGHT,
                        onNavigateToSection = { navigatedRoute = it },
                        onCycleThemeMode = {},
                        navigationDisplayMode = modeState,
                        onChangeNavigationDisplayMode = { modeState = it }
                    )
                }
            }
        }

        // Verify navigation mode switcher pill on Home screen switches to TELEGRAM_TABS
        composeRule.onNodeWithTag("hub_nav_mode_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_nav_mode_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_nav_mode_option_TELEGRAM_TABS").performClick()
        assertEquals(NavigationDisplayMode.TELEGRAM_TABS, modeState)

        // Scroll to Vault card and verify "Password Manager" title with Persian subtitle preserved
        composeRule.onNodeWithTag("hub_dashboard_grid")
            .performScrollToNode(hasTestTag("hub_card_vault"))
        composeRule.onNodeWithText("Password Manager").assertIsDisplayed()
        composeRule.onNodeWithText("نگهداری امن رمزها با Keystore و ورود بیومتریک").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_card_vault").performClick()
        assertEquals("vault", navigatedRoute)
    }
}

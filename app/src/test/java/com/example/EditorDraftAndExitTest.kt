package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.DraftAttachmentDto
import com.example.data.local.DraftStorage
import com.example.data.local.NoteEntity
import com.example.data.local.SavedAttachmentFile
import com.example.ui.CommandEditorFormState
import com.example.ui.NoteEditorFormState
import com.example.ui.screens.CommandEditorScreen
import com.example.ui.screens.NoteEditorScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.HomeFilter
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.FavoritesAndRecentScreen
import com.example.ui.theme.ITCommandsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditorDraftAndExitTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `note hasUnsavedChanges accurately detects create and edit diffs`() {
        val freshNew = NoteEditorFormState.fromNote(
            editingNote = null,
            initialLinkedCategoryId = "cat_net",
            initialLinkedCommandId = "cmd_1"
        )
        assertFalse(freshNew.hasUnsavedChanges)

        val typedNew = freshNew.copy(content = "بررسی پینگ گیت‌وی")
        assertTrue(typedNew.hasUnsavedChanges)
        assertFalse(typedNew.copy(content = "   ").hasUnsavedChanges)

        val existing = NoteEntity(
            id = "n1",
            title = "DNS داخلی",
            content = "10.0.0.2",
            tag = "شبکه",
            linkedCategoryId = "cat_net",
            linkedCategoryTitleSnapshot = "شبکه",
            linkedCommandId = null,
            linkedCommandTitleSnapshot = "",
            isPinned = false,
            updatedAt = 200L
        )
        val editForm = NoteEditorFormState.fromNote(existing)
        assertFalse(editForm.hasUnsavedChanges)

        val editedTitle = editForm.copy(title = "DNS داخلی جدید")
        assertTrue(editedTitle.hasUnsavedChanges)
        assertFalse(editedTitle.copy(title = "DNS داخلی").hasUnsavedChanges)

        val pinnedToggle = editForm.copy(isPinned = true)
        assertTrue(pinnedToggle.hasUnsavedChanges)
    }

    @Test
    fun `command hasUnsavedChanges detects code changes and deferred attachment deletions`() {
        val cats = listOf(
            CommandCategoryEntity(
                id = "cat1",
                titleFa = "شبکه",
                subtitleFa = "توضیح",
                iconKey = "network",
                accentHex = 0xFF1565C0L,
                sortOrder = 1,
                isCustom = false
            )
        )
        val newCmd = CommandEditorFormState.fromCommand(
            editingCommand = null,
            initialCategoryId = "cat1",
            categories = cats
        )
        assertFalse(newCmd.hasUnsavedChanges)
        assertTrue(newCmd.copy(command = "ipconfig /flushdns").hasUnsavedChanges)
        assertTrue(newCmd.copy(requiresAdmin = false).hasUnsavedChanges)

        val existingCmd = CommandItemEntity(
            id = "c1",
            categoryId = "cat1",
            command = "ping 8.8.8.8",
            titleFa = "تست پینگ",
            descriptionFa = "بررسی اتصال",
            notesFa = "",
            shellType = "CMD",
            requiresAdmin = false,
            isFavorite = false,
            isCustom = true,
            lastCopiedAt = 0L,
            copyCount = 0,
            sortOrder = 1
        )
        val editForm = CommandEditorFormState.fromCommand(existingCmd, "cat1", cats)
        assertFalse(editForm.hasUnsavedChanges)
        assertTrue(editForm.copy(pendingDeleteAttachmentIds = setOf("att_1")).hasUnsavedChanges)
    }

    @Test
    fun `draft storage persists, restores, and cleans up note and command auto-drafts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draftFile = File(context.filesDir, "editor_drafts.json")
        if (draftFile.exists()) draftFile.delete()

        val tempAttachment = File(context.filesDir, "draft_temp_attach.txt").apply {
            writeText("test attachment")
        }

        val storage = DraftStorage(context)
        val noteForm = NoteEditorFormState.fromNote(null).copy(
            title = "پیش‌نویس یادداشت",
            content = "متن مهم ذخیره‌نشده",
            selectedTagPreset = "__CUSTOM__",
            customTagInput = "فایروال"
        )
        storage.saveNoteDraft(noteForm.toDraftDto(12345L))

        val cmdForm = CommandEditorFormState.fromCommand(null, "cat1", emptyList()).copy(
            titleFa = "دستور پیش‌نویس",
            command = "netstat -ano",
            pendingFiles = listOf(
                SavedAttachmentFile(
                    id = "att_temp",
                    fileName = "draft_temp_attach.txt",
                    mimeType = "text/plain",
                    localPath = tempAttachment.absolutePath,
                    sizeBytes = tempAttachment.length(),
                    isImage = false
                )
            )
        )
        storage.saveCommandDraft(cmdForm.toDraftDto(23456L))

        // Simulate fresh app restart
        val reloaded = DraftStorage(context)
        val restoredNoteDraft = reloaded.getNoteDraft(DraftStorage.KEY_NEW)
        val restoredCmdDraft = reloaded.getCommandDraft(DraftStorage.KEY_NEW)
        assertNotNull(restoredNoteDraft)
        assertNotNull(restoredCmdDraft)
        assertEquals("پیش‌نویس یادداشت", restoredNoteDraft!!.title)
        assertEquals("فایروال", restoredNoteDraft.customTagInput)
        assertEquals("netstat -ano", restoredCmdDraft!!.command)

        val restoredNoteForm = NoteEditorFormState.fromNote(null, recoveryDraft = restoredNoteDraft)
            .let { it.withRestoredDraft(it.availableRecoveryDraft!!) }
        assertEquals("متن مهم ذخیره‌نشده", restoredNoteForm.content)

        // Clear note draft and clear command draft with file cleanup
        reloaded.clearNoteDraft(DraftStorage.KEY_NEW)
        reloaded.clearCommandDraft(DraftStorage.KEY_NEW, deletePendingAttachmentFiles = true)

        assertNull(reloaded.getNoteDraft(DraftStorage.KEY_NEW))
        assertNull(reloaded.getCommandDraft(DraftStorage.KEY_NEW))
        assertFalse(tempAttachment.exists())
        assertTrue(DraftAttachmentDto.fromSavedAttachmentFile(cmdForm.pendingFiles.first()).fileName == "draft_temp_attach.txt")
    }

    @Test
    fun `note editor blocks top-back and system-back with unsaved changes dialog`() {
        var formState by mutableStateOf(NoteEditorFormState.fromNote(null))
        var cleanExitCount = 0
        var discardExitCount = 0

        composeRule.setContent {
            ITCommandsTheme {
                NoteEditorScreen(
                    form = formState,
                    draftSavedAt = null,
                    categories = emptyList(),
                    commands = emptyList(),
                    onUpdateForm = { transform -> formState = transform(formState) },
                    onRestoreDraft = {},
                    onDismissDraft = {},
                    onNavigateBackClean = { cleanExitCount++ },
                    onDiscardAndExit = { discardExitCount++ },
                    onSave = { _, _ -> }
                )
            }
        }

        // Empty form exits cleanly on TopAppBar back without dialog
        composeRule.onNodeWithTag("note_editor_top_back").performClick()
        composeRule.waitForIdle()
        assertEquals(1, cleanExitCount)
        assertEquals(0, discardExitCount)

        // Type unsaved text
        composeRule.onNodeWithTag("input_note_content").performTextInput("تغییرات جدید تست")
        composeRule.waitForIdle()
        assertTrue(formState.hasUnsavedChanges)

        // TopAppBar back opens discard warning dialog
        composeRule.onNodeWithTag("note_editor_top_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_stay_continue_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("note_discard_exit_btn").assertIsDisplayed()

        // Choose "ماندن و ادامه" -> keeps text and stays open
        composeRule.onNodeWithTag("note_stay_continue_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(0, discardExitCount)
        assertEquals("تغییرات جدید تست", formState.content)

        // System Back gesture / button triggers the same discard dialog
        composeRule.runOnUiThread {
            (composeRule.activity as OnBackPressedDispatcherOwner).onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_discard_exit_btn").assertIsDisplayed()

        // Choose "خروج بدون ذخیره" -> triggers discard callback
        composeRule.onNodeWithTag("note_discard_exit_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, discardExitCount)
    }

    @Test
    fun `command editor intercepts top-back with two-option discard dialog`() {
        val cats = listOf(
            CommandCategoryEntity(
                id = "cat1",
                titleFa = "شبکه",
                subtitleFa = "دستورات شبکه",
                iconKey = "network",
                accentHex = 0xFF1565C0L,
                sortOrder = 1,
                isCustom = false
            )
        )
        var formState by mutableStateOf(
            CommandEditorFormState.fromCommand(
                editingCommand = null,
                initialCategoryId = "cat1",
                categories = cats
            )
        )
        var discardCount = 0

        composeRule.setContent {
            ITCommandsTheme {
                CommandEditorScreen(
                    form = formState,
                    draftSavedAt = null,
                    categories = cats,
                    onUpdateForm = { transform -> formState = transform(formState) },
                    onAddPendingAttachment = {},
                    onRemoveAttachment = {},
                    onRestoreDraft = {},
                    onDismissDraft = {},
                    onNavigateBackClean = {},
                    onDiscardAndExit = { discardCount++ },
                    onSave = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("input_command_code").performTextInput("tracert 1.1.1.1")
        composeRule.waitForIdle()
        assertTrue(formState.hasUnsavedChanges)

        composeRule.onNodeWithTag("command_editor_top_back").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("ماندن و ادامه").assertIsDisplayed()
        composeRule.onNodeWithText("خروج بدون ذخیره").assertIsDisplayed()

        composeRule.onNodeWithTag("command_discard_exit_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, discardCount)
    }

    @Test
    fun `saving new note from notes route preserves active notes route and avoids double-pop to hub`() {
        var navController: NavHostController? = null
        var noteEditorState by mutableStateOf<NoteEditorFormState?>(null)

        fun exitEditorRoute(controller: NavHostController, expectedRoute: String) {
            if (controller.currentDestination?.route != expectedRoute) return
            if (controller.previousBackStackEntry != null) {
                controller.popBackStack(expectedRoute, inclusive = true)
            }
        }

        composeRule.setContent {
            val controller = rememberNavController()
            navController = controller
            ITCommandsTheme {
                NavHost(
                    navController = controller,
                    startDestination = ROUTE_HUB
                ) {
                    composable(ROUTE_HUB) {
                        Text("Hub Screen")
                    }
                    composable(ROUTE_NOTES) {
                        Text("Notes Active Tab")
                    }
                    composable(ROUTE_NOTE_EDITOR) { backStackEntry ->
                        val activeForm = noteEditorState
                        if (activeForm == null) {
                            LaunchedEffect(backStackEntry.id) {
                                val isCurrentTop = controller.currentBackStackEntry?.id == backStackEntry.id
                                if (isCurrentTop) {
                                    exitEditorRoute(controller, ROUTE_NOTE_EDITOR)
                                }
                            }
                            Box(modifier = Modifier.fillMaxSize())
                        } else {
                            NoteEditorScreen(
                                form = activeForm,
                                draftSavedAt = null,
                                categories = emptyList(),
                                commands = emptyList(),
                                onUpdateForm = { transform -> noteEditorState = transform(activeForm) },
                                onRestoreDraft = {},
                                onDismissDraft = {},
                                onNavigateBackClean = {
                                    exitEditorRoute(controller, ROUTE_NOTE_EDITOR)
                                    noteEditorState = null
                                },
                                onDiscardAndExit = {
                                    exitEditorRoute(controller, ROUTE_NOTE_EDITOR)
                                    noteEditorState = null
                                },
                                onSave = { _, _ ->
                                    exitEditorRoute(controller, ROUTE_NOTE_EDITOR)
                                    noteEditorState = null
                                }
                            )
                        }
                    }
                }
            }
        }

        composeRule.runOnUiThread {
            val controller = navController!!
            controller.navigate(ROUTE_NOTES) { launchSingleTop = true }
            noteEditorState = NoteEditorFormState.fromNote(null).copy(
                title = "یادداشت جدید شبکه",
                content = "محتوای بررسی روتینگ"
            )
            controller.navigate(ROUTE_NOTE_EDITOR) { launchSingleTop = true }
        }
        composeRule.waitForIdle()
        assertEquals(ROUTE_NOTE_EDITOR, navController?.currentDestination?.route)

        // Click save and wait for any exit transitions/LaunchedEffects to settle
        composeRule.onNodeWithTag("note_editor_top_save").performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.waitForIdle()

        assertEquals(ROUTE_NOTES, navController?.currentDestination?.route)
        composeRule.onNodeWithText("Notes Active Tab").assertIsDisplayed()
    }

    @Test
    fun `saving new command from favorites tab preserves favorites route and inner selected tab`() {
        val cats = listOf(
            CommandCategoryEntity(
                id = "cat1",
                titleFa = "شبکه",
                subtitleFa = "دستورات شبکه",
                iconKey = "network",
                accentHex = 0xFF1565C0L,
                sortOrder = 1,
                isCustom = false
            )
        )
        var navController: NavHostController? = null
        var commandEditorState by mutableStateOf<CommandEditorFormState?>(null)

        fun exitEditorRoute(controller: NavHostController, expectedRoute: String) {
            if (controller.currentDestination?.route != expectedRoute) return
            if (controller.previousBackStackEntry != null) {
                controller.popBackStack(expectedRoute, inclusive = true)
            }
        }

        composeRule.setContent {
            val controller = rememberNavController()
            navController = controller
            ITCommandsTheme {
                NavHost(
                    navController = controller,
                    startDestination = ROUTE_HUB
                ) {
                    composable(ROUTE_HUB) {
                        Text("Hub Screen")
                    }
                    composable(ROUTE_FAVORITES) {
                        FavoritesAndRecentScreen(
                            uiState = MainUiState(isLoading = false, allCategoriesRaw = cats),
                            onCopyCommand = {},
                            onShareCommand = {},
                            onToggleFavorite = {},
                            onEditCommand = {},
                            onDeleteCommand = {},
                            onCustomizeParams = { _, _ -> }
                        )
                    }
                    composable(ROUTE_COMMAND_EDITOR) { backStackEntry ->
                        val activeForm = commandEditorState
                        if (activeForm == null) {
                            LaunchedEffect(backStackEntry.id) {
                                val isCurrentTop = controller.currentBackStackEntry?.id == backStackEntry.id
                                if (isCurrentTop) {
                                    exitEditorRoute(controller, ROUTE_COMMAND_EDITOR)
                                }
                            }
                            Box(modifier = Modifier.fillMaxSize())
                        } else {
                            CommandEditorScreen(
                                form = activeForm,
                                draftSavedAt = null,
                                categories = cats,
                                onUpdateForm = { transform -> commandEditorState = transform(activeForm) },
                                onAddPendingAttachment = {},
                                onRemoveAttachment = {},
                                onRestoreDraft = {},
                                onDismissDraft = {},
                                onNavigateBackClean = {
                                    exitEditorRoute(controller, ROUTE_COMMAND_EDITOR)
                                    commandEditorState = null
                                },
                                onDiscardAndExit = {
                                    exitEditorRoute(controller, ROUTE_COMMAND_EDITOR)
                                    commandEditorState = null
                                },
                                onSave = { _, _ ->
                                    exitEditorRoute(controller, ROUTE_COMMAND_EDITOR)
                                    commandEditorState = null
                                }
                            )
                        }
                    }
                }
            }
        }

        // Navigate to Favorites and switch inner tab to MEDIA_FILES ("فایل‌ها")
        composeRule.runOnUiThread {
            navController!!.navigate(ROUTE_FAVORITES) { launchSingleTop = true }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_media_files_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("upload_general_photo_btn").assertIsDisplayed()

        // Navigate to Command Editor and save a valid command
        composeRule.runOnUiThread {
            commandEditorState = CommandEditorFormState.fromCommand(
                editingCommand = null,
                initialCategoryId = "cat1",
                categories = cats
            ).copy(
                titleFa = "تست پورت",
                command = "Test-NetConnection 10.0.0.1 -Port 443",
                descriptionFa = "بررسی باز بودن پورت"
            )
            navController!!.navigate(ROUTE_COMMAND_EDITOR) { launchSingleTop = true }
        }
        composeRule.waitForIdle()
        assertEquals(ROUTE_COMMAND_EDITOR, navController?.currentDestination?.route)

        composeRule.onNodeWithTag("command_editor_top_save").performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.waitForIdle()

        // Both route and inner tab ("فایل‌ها") must remain preserved
        assertEquals(ROUTE_FAVORITES, navController?.currentDestination?.route)
        composeRule.onNodeWithTag("upload_general_photo_btn").assertIsDisplayed()
    }

    @Test
    fun `viewModel saveActiveCommand and saveActiveNote preserve active filters and guard duplicate save`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = MainViewModel(app)
        val uiCollectorJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            vm.uiState.collect {}
        }
        try {
            vm.selectFilter(HomeFilter.CUSTOM)
            vm.selectNoteTagFilter("فوری")
            vm.toggleNotePinnedFilter()

            vm.openNewNoteEditor(categoryId = null, commandId = null)
            vm.updateNoteEditorForm {
                it.copy(title = "یادداشت تستی پایدار", content = "محتوای تستی")
            }
            var noteDoneCount = 0
            vm.saveActiveNote("", "") { noteDoneCount++ }
            vm.saveActiveNote("", "") { noteDoneCount++ } // duplicate rapid save must be ignored

            val noteDeadline = System.currentTimeMillis() + 5_000L
            while ((noteDoneCount < 1 || vm.noteEditorState.value != null) && System.currentTimeMillis() < noteDeadline) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

            assertEquals(1, noteDoneCount)
            assertNull(vm.noteEditorState.value)
            assertEquals("فوری", vm.uiState.value.selectedNoteTagFilter)
            assertTrue(vm.uiState.value.selectedNotePinnedOnly)

            vm.openNewCommandEditor("")
            vm.updateCommandEditorForm {
                it.copy(
                    titleFa = "دستور پایدار",
                    command = "ipconfig /all",
                    descriptionFa = "نمایش تنظیمات شبکه"
                )
            }
            var cmdDoneCount = 0
            vm.saveActiveCommand("net_cat", "CMD") { cmdDoneCount++ }
            vm.saveActiveCommand("net_cat", "CMD") { cmdDoneCount++ } // duplicate rapid save must be ignored

            val cmdDeadline = System.currentTimeMillis() + 5_000L
            while ((cmdDoneCount < 1 || vm.commandEditorState.value != null) && System.currentTimeMillis() < cmdDeadline) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

            assertEquals(1, cmdDoneCount)
            assertNull(vm.commandEditorState.value)
            assertEquals(HomeFilter.CUSTOM, vm.uiState.value.selectedFilter)
        } finally {
            uiCollectorJob.cancel()
        }
    }
}

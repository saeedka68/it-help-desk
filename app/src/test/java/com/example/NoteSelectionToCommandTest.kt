package com.example

import android.app.Application
import android.content.Context
import android.view.Menu
import android.view.View
import android.widget.PopupMenu
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.example.data.CommandRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDraftDto
import com.example.data.local.DraftStorage
import com.example.ui.CommandEditorFormState
import com.example.ui.MainViewModel
import com.example.ui.components.CapturingClipboardManager
import com.example.ui.components.NoteSelectionMenuIds
import com.example.ui.components.NoteSelectionTextToolbar
import com.example.ui.components.extractSelectedText
import com.example.ui.components.normalizeSelectedCommandText
import com.example.ui.screens.CommandEditorScreen
import com.example.ui.theme.ITCommandsTheme
import android.os.Looper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteSelectionToCommandTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `normalizeSelectedCommandText and extractSelectedText preserve newlines, empty lines, and indentation`() {
        val raw = "\r\n  if [ -f /etc/hosts ]; then\r\n    cat /etc/hosts\r\n\r\n  fi\r\n"
        val normalized = normalizeSelectedCommandText(raw)

        val expected = "  if [ -f /etc/hosts ]; then\n    cat /etc/hosts\n\n  fi"
        assertEquals(expected, normalized)

        val fullNote = "توضیح اولیه\n\n$expected\n\nتوضیح پایانی"
        val start = fullNote.indexOf(expected)
        val end = start + expected.length
        val extracted = extractSelectedText(
            TextFieldValue(
                text = fullNote,
                selection = TextRange(start, end)
            )
        )
        assertEquals(expected, normalizeSelectedCommandText(extracted))

        // Reverse selection order (end -> start) must produce identical slice
        val reversedExtracted = extractSelectedText(
            TextFieldValue(
                text = fullNote,
                selection = TextRange(end, start)
            )
        )
        assertEquals(expected, normalizeSelectedCommandText(reversedExtracted))
    }

    @Test
    fun `NoteSelectionTextToolbar menu shows Save to Commands alongside Copy and SelectAll and dispatches clicks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val label = context.getString(R.string.action_save_to_commands)
        assertEquals("ذخیره در دستورات", label)

        var canSave = true
        var copyClicks = 0
        var selectAllClicks = 0
        var saveToCommandClicks = 0
        var receivedCopyHookPresent = false

        val toolbar = NoteSelectionTextToolbar(
            view = View(context),
            saveToCommandsLabel = label,
            canSaveSelection = { canSave },
            onSaveToCommands = { copyHook ->
                receivedCopyHookPresent = (copyHook != null)
                saveToCommandClicks++
            }
        )

        val popup = PopupMenu(context, View(context))
        val menu: Menu = popup.menu

        // 1. With active selection -> Copy, Save to Commands, and SelectAll all present
        toolbar.callback.contentRect = Rect(10f, 20f, 200f, 80f)
        toolbar.callback.onCopyRequested = { copyClicks++ }
        toolbar.callback.onSelectAllRequested = { selectAllClicks++ }
        toolbar.callback.onPasteRequested = null
        toolbar.callback.onCutRequested = null

        assertTrue(toolbar.callback.onCreateActionMode(null, menu))
        assertNotNull(menu.findItem(NoteSelectionMenuIds.COPY))
        assertNotNull(menu.findItem(NoteSelectionMenuIds.SELECT_ALL))
        val saveItem = menu.findItem(NoteSelectionMenuIds.SAVE_TO_COMMANDS)
        assertNotNull(saveItem)
        assertEquals("ذخیره در دستورات", saveItem.title.toString())

        // Standard Copy & Select All still fire normally
        assertTrue(toolbar.callback.onActionItemClicked(null, menu.findItem(NoteSelectionMenuIds.COPY)))
        assertTrue(toolbar.callback.onActionItemClicked(null, menu.findItem(NoteSelectionMenuIds.SELECT_ALL)))
        assertTrue(toolbar.callback.onActionItemClicked(null, saveItem))
        assertEquals(1, copyClicks)
        assertEquals(1, selectAllClicks)
        assertEquals(1, saveToCommandClicks)
        assertTrue(receivedCopyHookPresent)

        // 2. When selection is collapsed (onCopyRequested == null), Save to Commands is hidden
        toolbar.callback.onCopyRequested = null
        assertTrue(toolbar.callback.onPrepareActionMode(null, menu))
        assertNull(menu.findItem(NoteSelectionMenuIds.COPY))
        assertNull(menu.findItem(NoteSelectionMenuIds.SAVE_TO_COMMANDS))
        assertNotNull(menu.findItem(NoteSelectionMenuIds.SELECT_ALL))

        // 3. When canSaveSelection() is false (whitespace-only), Save to Commands is hidden
        canSave = false
        toolbar.callback.onCopyRequested = { copyClicks++ }
        assertTrue(toolbar.callback.onPrepareActionMode(null, menu))
        assertNotNull(menu.findItem(NoteSelectionMenuIds.COPY))
        assertNull(menu.findItem(NoteSelectionMenuIds.SAVE_TO_COMMANDS))
    }

    @Test
    fun `CapturingClipboardManager isolates command capture from normal system clipboard writes`() {
        val writtenToSystem = mutableListOf<String>()
        val fakeSystemClipboard = object : ClipboardManager {
            override fun setText(annotatedString: AnnotatedString) {
                writtenToSystem += annotatedString.text
            }
            override fun getText(): AnnotatedString? =
                writtenToSystem.lastOrNull()?.let { AnnotatedString(it) }
            override fun setClip(clipEntry: ClipEntry?) {}
        }

        val wrapper = CapturingClipboardManager(fakeSystemClipboard)
        val multiLineSelection = "  for h in 1 2; do\n    ping -c 1 10.0.0.\$h\n  done"

        // Normal Copy goes to system clipboard
        wrapper.setText(AnnotatedString("existing clipboard"))
        assertEquals(listOf("existing clipboard"), writtenToSystem)

        // Capturing for "ذخیره در دستورات" leaves system clipboard untouched
        val captured = wrapper.captureSelectionFrom {
            wrapper.setText(AnnotatedString(multiLineSelection))
        }
        assertEquals(multiLineSelection, captured)
        assertEquals(listOf("existing clipboard"), writtenToSystem)
    }

    @Test
    fun `CommandRepository and ViewModel preserve multi-line command indentation and newlines on prefill and save`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dao = AppDatabase.getInstance(app).commandDao()
        val repo = CommandRepository(dao = dao, preferences = AppPreferences(app))

        val multiLineScript = "  if Test-Path C:\\Logs; then\n    Get-ChildItem C:\\Logs\n\n  fi"
        val savedId = runBlocking {
            repo.saveCommand(
                existingId = null,
                categoryId = "cat_net",
                titleFa = "اسکریپت چندخطی تست",
                command = "\n$multiLineScript\n",
                descriptionFa = "تست حفظ تورفتگی و خطوط خالی",
                notesFa = "",
                requiresAdmin = false,
                shellType = "PowerShell"
            )
        }
        val persisted = runBlocking { dao.getCommandById(savedId) }
        assertNotNull(persisted)
        assertEquals(multiLineScript, persisted!!.command)

        // ViewModel prefill clears stale new-command draft banner and preserves indentation
        val draftStorage = DraftStorage(app)
        draftStorage.saveCommandDraft(
            CommandDraftDto(
                targetKey = DraftStorage.KEY_NEW,
                titleFa = "پیش‌نویس قدیمی",
                command = "old draft",
                updatedAt = 100L
            )
        )
        val vm = MainViewModel(app)
        vm.openNewCommandEditor(categoryId = "cat_net", prefilledCommand = "\r\n$multiLineScript\r\n")
        val form = vm.commandEditorState.value
        assertNotNull(form)
        assertEquals(multiLineScript, form!!.command)
        assertEquals("cat_net", form.selectedCategoryId)
        assertNull(form.availableRecoveryDraft)

        // Saving through ViewModel preserves multi-line text in Room
        vm.updateCommandEditorForm {
            it.copy(
                titleFa = "اسکریپت ذخیره از یادداشت",
                descriptionFa = "ساخته شده از متن انتخاب‌شده"
            )
        }
        var doneIsNew: Boolean? = null
        vm.saveActiveCommand("cat_net", "Bash / Linux") { isNew -> doneIsNew = isNew }

        val deadline = System.currentTimeMillis() + 5_000L
        while (doneIsNew == null && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(true, doneIsNew)

        val storedList = runBlocking { dao.observeAllCommands().first() }
        // Verify latest custom command with matching title kept exact newlines & indentation
        val savedFromVm = storedList.find { it.titleFa == "اسکریپت ذخیره از یادداشت" }
        assertNotNull(savedFromVm)
        assertEquals(multiLineScript, savedFromVm!!.command)
    }

    @Test
    fun `CommandEditorScreen displays prefilled multi-line command and returns to active Notes route on save or cancel`() {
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
        val multiLineScript = "  echo \"Checking...\";\n  netstat -tulnp\n\n  ss -s"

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
                    composable(ROUTE_NOTES) {
                        Text("Notes Active Tab")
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

        // Navigate from Notes with prefilled multi-line selection
        composeRule.runOnUiThread {
            navController!!.navigate(ROUTE_NOTES) { launchSingleTop = true }
            commandEditorState = CommandEditorFormState.fromCommand(
                editingCommand = null,
                initialCategoryId = "cat1",
                categories = cats,
                prefilledCommand = multiLineScript
            )
            navController.navigate(ROUTE_COMMAND_EDITOR) { launchSingleTop = true }
        }
        composeRule.waitForIdle()
        assertEquals(ROUTE_COMMAND_EDITOR, navController?.currentDestination?.route)
        assertEquals(multiLineScript, commandEditorState?.command)

        // Cancel via Back -> Discard returns directly to Notes (not Hub)
        composeRule.onNodeWithTag("command_editor_top_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("command_discard_exit_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ROUTE_NOTES, navController?.currentDestination?.route)
        composeRule.onNodeWithText("Notes Active Tab").assertIsDisplayed()

        // Re-open with prefilled multi-line script, fill title + desc, and Save -> returns to Notes
        composeRule.runOnUiThread {
            commandEditorState = CommandEditorFormState.fromCommand(
                editingCommand = null,
                initialCategoryId = "cat1",
                categories = cats,
                prefilledCommand = multiLineScript
            ).copy(
                titleFa = "بررسی پورت‌های فعال",
                descriptionFa = "نمایش پورت‌های باز سیستم"
            )
            navController!!.navigate(ROUTE_COMMAND_EDITOR) { launchSingleTop = true }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("command_editor_top_save").performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()

        assertEquals(ROUTE_NOTES, navController?.currentDestination?.route)
        composeRule.onNodeWithText("Notes Active Tab").assertIsDisplayed()
    }
}

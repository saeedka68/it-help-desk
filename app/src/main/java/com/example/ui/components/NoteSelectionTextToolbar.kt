package com.example.ui.components

import android.content.ClipData
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.math.roundToInt

/**
 * Normalizes selected text for command creation while strictly preserving
 * internal line breaks (`\n`), empty lines, and leading/internal indentation.
 * Only CRLF/CR line endings are unified and accidental leading/trailing newline
 * characters are trimmed.
 */
fun normalizeSelectedCommandText(raw: String): String {
    if (raw.isEmpty()) return ""
    return raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .trim('\n')
}

fun extractSelectedText(value: TextFieldValue): String {
    if (value.selection.collapsed) return ""
    val length = value.text.length
    val start = minOf(value.selection.start, value.selection.end).coerceIn(0, length)
    val end = maxOf(value.selection.start, value.selection.end).coerceIn(0, length)
    if (end <= start) return ""
    return value.text.substring(start, end)
}

internal object NoteSelectionMenuIds {
    const val COPY = android.R.id.copy
    const val SAVE_TO_COMMANDS = 10_001
    const val CUT = android.R.id.cut
    const val SELECT_ALL = android.R.id.selectAll
    const val PASTE = android.R.id.paste
}

internal class NoteFloatingActionModeCallback(
    private val saveToCommandsLabel: String,
    private val canSaveSelection: () -> Boolean,
    private val onSaveToCommands: (copyRequested: (() -> Unit)?) -> Unit,
    private val onActionModeDestroyed: () -> Unit
) : ActionMode.Callback2() {

    var contentRect: Rect = Rect.Zero
    var onCopyRequested: (() -> Unit)? = null
    var onPasteRequested: (() -> Unit)? = null
    var onCutRequested: (() -> Unit)? = null
    var onSelectAllRequested: (() -> Unit)? = null

    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        populateMenu(menu)
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        menu.clear()
        populateMenu(menu)
        return true
    }

    private fun populateMenu(menu: Menu) {
        onCopyRequested?.let {
            menu.add(Menu.NONE, NoteSelectionMenuIds.COPY, 0, android.R.string.copy)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        if (onCopyRequested != null && canSaveSelection()) {
            menu.add(Menu.NONE, NoteSelectionMenuIds.SAVE_TO_COMMANDS, 1, saveToCommandsLabel)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        onCutRequested?.let {
            menu.add(Menu.NONE, NoteSelectionMenuIds.CUT, 2, android.R.string.cut)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onSelectAllRequested?.let {
            menu.add(Menu.NONE, NoteSelectionMenuIds.SELECT_ALL, 3, android.R.string.selectAll)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onPasteRequested?.let {
            menu.add(Menu.NONE, NoteSelectionMenuIds.PASTE, 4, android.R.string.paste)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
    }

    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
        return when (item?.itemId) {
            NoteSelectionMenuIds.COPY -> {
                onCopyRequested?.invoke()
                mode?.finish()
                true
            }
            NoteSelectionMenuIds.SAVE_TO_COMMANDS -> {
                onSaveToCommands(onCopyRequested)
                mode?.finish()
                true
            }
            NoteSelectionMenuIds.CUT -> {
                onCutRequested?.invoke()
                mode?.finish()
                true
            }
            NoteSelectionMenuIds.SELECT_ALL -> {
                onSelectAllRequested?.invoke()
                true
            }
            NoteSelectionMenuIds.PASTE -> {
                onPasteRequested?.invoke()
                mode?.finish()
                true
            }
            else -> false
        }
    }

    override fun onDestroyActionMode(mode: ActionMode?) {
        onActionModeDestroyed()
    }

    override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: AndroidRect?) {
        outRect?.set(
            contentRect.left.roundToInt(),
            contentRect.top.roundToInt(),
            contentRect.right.roundToInt(),
            contentRect.bottom.roundToInt()
        )
    }
}

class NoteSelectionTextToolbar(
    private val view: View,
    saveToCommandsLabel: String,
    canSaveSelection: () -> Boolean,
    onSaveToCommands: (copyRequested: (() -> Unit)?) -> Unit
) : TextToolbar {

    private var actionMode: ActionMode? = null

    override var status: TextToolbarStatus = TextToolbarStatus.Hidden
        private set

    internal val callback = NoteFloatingActionModeCallback(
        saveToCommandsLabel = saveToCommandsLabel,
        canSaveSelection = canSaveSelection,
        onSaveToCommands = onSaveToCommands,
        onActionModeDestroyed = {
            actionMode = null
            status = TextToolbarStatus.Hidden
        }
    )

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        callback.contentRect = rect
        callback.onCopyRequested = onCopyRequested
        callback.onPasteRequested = onPasteRequested
        callback.onCutRequested = onCutRequested
        callback.onSelectAllRequested = onSelectAllRequested

        val currentMode = actionMode
        if (currentMode == null) {
            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.startActionMode(callback, ActionMode.TYPE_FLOATING)
            } else {
                view.startActionMode(callback)
            }
            actionMode = started
            status = if (started != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden
        } else {
            status = TextToolbarStatus.Shown
            currentMode.invalidate()
        }
    }

    override fun hide() {
        status = TextToolbarStatus.Hidden
        actionMode?.finish()
        actionMode = null
    }
}

/**
 * Intercepts Compose SelectionContainer copy writes ONLY while capturing a
 * "Save to Commands" selection, keeping the user's system clipboard untouched
 * during command capture while delegating normal Copy actions unmodified.
 */
class CapturingClipboardManager(
    private val delegate: ClipboardManager
) : ClipboardManager {
    private var captureNextWrite = false
    private var capturedText: String? = null

    fun captureSelectionFrom(invokeCopy: () -> Unit): String {
        capturedText = null
        captureNextWrite = true
        return try {
            invokeCopy()
            capturedText.orEmpty()
        } finally {
            captureNextWrite = false
            capturedText = null
        }
    }

    override fun setText(annotatedString: AnnotatedString) {
        if (captureNextWrite) {
            capturedText = annotatedString.text
            captureNextWrite = false
        } else {
            delegate.setText(annotatedString)
        }
    }

    override fun getText(): AnnotatedString? = delegate.getText()

    override fun hasText(): Boolean = delegate.hasText()

    override fun getClip(): ClipEntry? = delegate.getClip()

    override fun setClip(clipEntry: ClipEntry?) {
        if (captureNextWrite) {
            capturedText = extractTextFromClipData(clipEntry?.clipData)
            captureNextWrite = false
        } else {
            delegate.setClip(clipEntry)
        }
    }

    private fun extractTextFromClipData(clipData: ClipData?): String {
        if (clipData == null || clipData.itemCount <= 0) return ""
        return buildString {
            for (i in 0 until clipData.itemCount) {
                if (i > 0) append('\n')
                append(clipData.getItemAt(i).text?.toString().orEmpty())
            }
        }
    }
}

@Composable
fun rememberCapturingClipboardManager(): CapturingClipboardManager {
    val systemClipboard = LocalClipboardManager.current
    return remember(systemClipboard) { CapturingClipboardManager(systemClipboard) }
}

@Composable
fun rememberNoteSelectionTextToolbar(
    saveToCommandsLabel: String,
    canSaveSelection: () -> Boolean,
    onSaveToCommands: (copyRequested: (() -> Unit)?) -> Unit
): NoteSelectionTextToolbar {
    val view = LocalView.current
    val latestCanSave by rememberUpdatedState(canSaveSelection)
    val latestOnSave by rememberUpdatedState(onSaveToCommands)

    val toolbar = remember(view, saveToCommandsLabel) {
        NoteSelectionTextToolbar(
            view = view,
            saveToCommandsLabel = saveToCommandsLabel,
            canSaveSelection = { latestCanSave() },
            onSaveToCommands = { copyRequested -> latestOnSave(copyRequested) }
        )
    }

    DisposableEffect(toolbar) {
        onDispose { toolbar.hide() }
    }

    return toolbar
}

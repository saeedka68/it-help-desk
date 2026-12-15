package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.NoteDraftDto
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.VaultEntryCodec
import com.example.ui.MainUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.components.normalizeSelectedCommandText
import com.example.ui.components.rememberCapturingClipboardManager
import com.example.ui.components.rememberNoteSelectionTextToolbar
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.delay

@Composable
fun NotesScreen(
    uiState: MainUiState,
    latestNoteDraft: NoteDraftDto? = null,
    onRestoreNoteDraft: (NoteDraftDto) -> Unit = {},
    onDismissNoteDraft: (String) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSelectTagFilter: (String) -> Unit,
    onTogglePinnedFilter: () -> Unit,
    onToggleLinkedFilter: () -> Unit,
    onClearFilters: () -> Unit,
    onAddNote: () -> Unit,
    onEditNote: (NoteEntity) -> Unit,
    onTogglePin: (NoteEntity) -> Unit,
    onCopyNote: (NoteEntity) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onOpenLinkedCategory: (String) -> Unit,
    onOpenLinkedCommand: (CommandItemEntity) -> Unit,
    onSaveSelectionToCommands: (selectedCommandText: String, linkedCategoryId: String?) -> Unit = { _, _ -> },
    onToggleNoteReminder: (NoteEntity, Boolean) -> Unit = { _, _ -> },
    onToggleCompleted: (NoteEntity) -> Unit = {},
    modifier: Modifier = Modifier,
    focusedNoteId: String? = null,
    focusedNoteTick: Int = 0
) {
    val cloudTokens = LocalCloudTokens.current
    val notesListState = rememberLazyListState()
    val categoryById = remember(uiState.allCategoriesRaw) {
        uiState.allCategoriesRaw.associateBy { it.id }
    }
    val commandById = remember(uiState.allCommands) {
        uiState.allCommands.associateBy { it.id }
    }
    var deleteConfirmTarget by remember { mutableStateOf<NoteEntity?>(null) }
    var showActiveRemindersDialog by remember { mutableStateOf(false) }
    var activeHighlightNoteId by remember { mutableStateOf<String?>(null) }

    val notesWithReminders = remember(uiState.allNotes) {
        uiState.allNotes.filter { it.reminderAtMillis != null }
    }
    val activeReminderCount = remember(notesWithReminders) {
        notesWithReminders.count { it.isReminderActive }
    }

    if (showActiveRemindersDialog) {
        ActiveNoteRemindersDialog(
            notesWithReminders = notesWithReminders,
            onToggleReminder = onToggleNoteReminder,
            onOpenNote = { note ->
                showActiveRemindersDialog = false
                onEditNote(note)
            },
            onDismiss = { showActiveRemindersDialog = false }
        )
    }

    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            title = { Text("حذف یادداشت") },
            text = { Text("آیا می‌خواهید یادداشت «${target.title}» را حذف کنید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirmTarget = null
                        onDeleteNote(target)
                    },
                    modifier = Modifier.testTag("confirm_delete_note_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    val displayedNotes = uiState.filteredNotes
    val pinnedCount = remember(uiState.allNotes) { uiState.allNotes.count { it.isPinned } }
    val hasActiveFilters = uiState.noteSearchQuery.isNotBlank() ||
        uiState.selectedNoteTagFilter.isNotBlank() ||
        uiState.selectedNotePinnedOnly ||
        uiState.selectedNoteLinkedOnly

    LaunchedEffect(focusedNoteId, focusedNoteTick, displayedNotes) {
        val targetId = focusedNoteId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val idx = displayedNotes.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            notesListState.animateScrollToItem(idx)
            activeHighlightNoteId = targetId
            delay(2500L)
            if (activeHighlightNoteId == targetId) {
                activeHighlightNoteId = null
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header Card
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 28.dp,
            elevation = 10.dp,
            accentBorderColor = cloudTokens.navNotesAccent.copy(alpha = 0.35f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = cloudTokens.navNotesAccent.copy(alpha = 0.4f),
                                    spotColor = cloudTokens.navNotesAccent.copy(alpha = 0.45f)
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(cloudTokens.navNotesAccent.copy(alpha = if (cloudTokens.isDark) 0.25f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StickyNote2,
                                contentDescription = null,
                                tint = cloudTokens.navNotesAccent,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "دفترچه یادداشت فنی",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiState.allNotes.size} یادداشت • $pinnedCount سنجاق‌شده",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    CloudPillButton(
                        text = "یادداشت جدید",
                        icon = Icons.Rounded.Add,
                        isCompact = true,
                        containerColor = cloudTokens.navNotesAccent,
                        contentColor = Color.White,
                        onClick = onAddNote,
                        modifier = Modifier.testTag("notes_header_add_btn")
                    )
                }

                // Active Reminders entry pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (activeReminderCount > 0) {
                        cloudTokens.navNotesAccent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (activeReminderCount > 0) {
                            cloudTokens.navNotesAccent.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable { showActiveRemindersDialog = true }
                        .testTag("notes_reminders_sheet_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (activeReminderCount > 0) cloudTokens.navNotesAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "یادآورهای فعال",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (activeReminderCount > 0) cloudTokens.navNotesAccent else MaterialTheme.colorScheme.outline
                        ) {
                            Text(
                                text = activeReminderCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Search field
        OutlinedTextField(
            value = uiState.noteSearchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = "جستجو در عنوان، متن، برچسب یا دستور مرتبط...",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = cloudTokens.navNotesAccent
                )
            },
            trailingIcon = {
                if (uiState.noteSearchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = stringResource(R.string.cd_clear_search)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cloudTokens.cloudSurface,
                unfocusedContainerColor = cloudTokens.cloudSurface,
                focusedBorderColor = cloudTokens.navNotesAccent,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .shadow(4.dp, RoundedCornerShape(24.dp), ambientColor = cloudTokens.cloudShadow)
                .testTag("notes_search_input")
        )

        // Filter Chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NoteFilterPill(
                label = "همه",
                icon = Icons.Rounded.StickyNote2,
                selected = !hasActiveFilters,
                accentColor = cloudTokens.navNotesAccent,
                onClick = onClearFilters,
                testTag = "notes_filter_all"
            )
            NoteFilterPill(
                label = "سنجاق‌شده",
                icon = Icons.Rounded.PushPin,
                selected = uiState.selectedNotePinnedOnly,
                accentColor = cloudTokens.notePinText,
                onClick = onTogglePinnedFilter,
                testTag = "notes_filter_pinned"
            )
            NoteFilterPill(
                label = "متصل به دستور/دسته",
                icon = Icons.Rounded.Link,
                selected = uiState.selectedNoteLinkedOnly,
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = onToggleLinkedFilter,
                testTag = "notes_filter_linked"
            )
            uiState.availableNoteTags.forEach { tag ->
                NoteFilterPill(
                    label = tag,
                    icon = Icons.Rounded.Bookmark,
                    selected = uiState.selectedNoteTagFilter.equals(tag, ignoreCase = true),
                    accentColor = noteTagColor(tag, cloudTokens.isDark),
                    onClick = { onSelectTagFilter(tag) },
                    testTag = "notes_filter_tag_$tag"
                )
            }
        }

        latestNoteDraft?.let { draft ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, cloudTokens.navNotesAccent.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .testTag("notes_banner_draft_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = cloudTokens.navNotesAccent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "پیش‌نویس ذخیره‌نشده یادداشت",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val snippet = draft.title.ifBlank { draft.content }.trim()
                        if (snippet.isNotEmpty()) {
                            Text(
                                text = snippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TextButton(
                        onClick = { onRestoreNoteDraft(draft) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("notes_banner_restore_draft")
                    ) {
                        Text("ادامه و بازیابی", color = cloudTokens.navNotesAccent, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = { onDismissNoteDraft(draft.targetKey) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "حذف پیش‌نویس"
                        )
                    }
                }
            }
        }

        if (displayedNotes.isEmpty()) {
            NotesEmptyState(
                hasActiveFilters = hasActiveFilters,
                accentColor = cloudTokens.navNotesAccent,
                onClearFilters = onClearFilters,
                onAddNote = onAddNote
            )
        } else {
            LazyColumn(
                state = notesListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = displayedNotes,
                    key = { it.id }
                ) { note ->
                    val linkedCat = note.linkedCategoryId?.let { categoryById[it] }
                    val linkedCmd = note.linkedCommandId?.let { commandById[it] }
                    NoteCard(
                        note = note,
                        linkedCategory = linkedCat,
                        linkedCommand = linkedCmd,
                        isFocused = note.id == activeHighlightNoteId,
                        onTogglePin = { onTogglePin(note) },
                        onCopy = { onCopyNote(note) },
                        onEdit = { onEditNote(note) },
                        onDelete = { deleteConfirmTarget = note },
                        onOpenLinkedCategory = onOpenLinkedCategory,
                        onOpenLinkedCommand = onOpenLinkedCommand,
                        onSaveSelectionToCommands = onSaveSelectionToCommands,
                        onToggleCompleted = { onToggleCompleted(note) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    linkedCategory: CommandCategoryEntity?,
    linkedCommand: CommandItemEntity?,
    isFocused: Boolean = false,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenLinkedCategory: (String) -> Unit,
    onOpenLinkedCommand: (CommandItemEntity) -> Unit,
    onSaveSelectionToCommands: (selectedCommandText: String, linkedCategoryId: String?) -> Unit,
    onToggleCompleted: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val completedAccent = if (cloudTokens.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val tagAccent = if (note.tag.isNotBlank()) {
        noteTagColor(note.tag, cloudTokens.isDark)
    } else {
        cloudTokens.navNotesAccent
    }
    val borderAccent = when {
        isFocused -> cloudTokens.navNotesAccent
        note.isCompleted -> completedAccent.copy(alpha = 0.45f)
        note.isPinned -> cloudTokens.notePinText.copy(alpha = 0.45f)
        else -> tagAccent.copy(alpha = 0.25f)
    }
    val contentAlpha = if (note.isCompleted) 0.62f else 1f
    val completedTextDecoration = if (note.isCompleted) TextDecoration.LineThrough else null

    CloudSurfaceCard(
        cornerRadius = 24.dp,
        elevation = if (isFocused) 13.dp else if (note.isPinned && !note.isCompleted) 10.dp else 7.dp,
        accentBorderColor = borderAccent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_card_${note.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top completion checkbox + title + quick action icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val checkboxCd = if (note.isCompleted) {
                        "لغو وضعیت انجام‌شده"
                    } else {
                        "علامت‌گذاری به عنوان انجام‌شده"
                    }
                    Checkbox(
                        checked = note.isCompleted,
                        onCheckedChange = { onToggleCompleted() },
                        colors = CheckboxDefaults.colors(
                            checkedColor = completedAccent,
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = checkboxCd }
                            .testTag("note_complete_checkbox_${note.id}")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDecoration = completedTextDecoration
                            ),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                            modifier = Modifier.testTag("note_title_text_${note.id}")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatNoteTimestamp(note.updatedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pin_note_btn_${note.id}")
                    ) {
                        Icon(
                            imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (note.isPinned) "لغو سنجاق" else "سنجاق کردن",
                            tint = if (note.isPinned) cloudTokens.notePinText else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("edit_note_btn_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش یادداشت",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_note_btn_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف یادداشت",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Tag + Completed + Pin + Reminder + FollowUps + Linked References Badges
            val followUpsList = remember(note.followUpsJson) { NoteFollowUpCodec.decode(note.followUpsJson) }
            val followUpCount = followUpsList.size
            val latestFollowUp = followUpsList.firstOrNull()
            val hasActiveReminderBadge = note.isReminderActive && note.reminderAtMillis != null
            val hasBadges = note.isCompleted ||
                note.isPinned ||
                hasActiveReminderBadge ||
                followUpCount > 0 ||
                note.tag.isNotBlank() ||
                !note.linkedCategoryId.isNullOrBlank() ||
                !note.linkedCommandId.isNullOrBlank()

            AnimatedVisibility(visible = hasBadges) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (note.isCompleted) {
                        val completedDateText = PersianCalendarUtils.formatJalaliNumeric(
                            note.completedAtMillis ?: note.updatedAt
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = completedAccent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.13f),
                            border = BorderStroke(0.8.dp, completedAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("note_completed_badge_${note.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "انجام شده",
                                    tint = completedAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "انجام شده • $completedDateText",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = completedAccent
                                )
                            }
                        }
                    }
                    if (hasActiveReminderBadge && note.reminderAtMillis != null) {
                        val repeat = NoteRepeatInterval.normalize(note.repeatInterval)
                        val reminderText = buildString {
                            append(PersianCalendarUtils.formatJalaliDateTimeNumeric(note.reminderAtMillis))
                            if (repeat != NoteRepeatInterval.NONE) {
                                append(" • ")
                                append(NoteRepeatInterval.labelFa(repeat))
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.navNotesAccent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.13f),
                            border = BorderStroke(0.8.dp, cloudTokens.navNotesAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("note_reminder_badge_${note.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (repeat != NoteRepeatInterval.NONE) {
                                        Icons.Rounded.Repeat
                                    } else {
                                        Icons.Rounded.NotificationsActive
                                    },
                                    contentDescription = "یادآور فعال",
                                    tint = cloudTokens.navNotesAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = reminderText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cloudTokens.navNotesAccent
                                )
                            }
                        }
                    }

                    if (followUpCount > 0) {
                        val followUpLabel = buildString {
                            append(VaultEntryCodec.toPersianDigits(followUpCount))
                            append(" پیگیری")
                            val latestDate = latestFollowUp?.dateLabelFa.orEmpty()
                            if (latestDate.isNotBlank()) {
                                append(" • ")
                                append(latestDate)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.navNotesAccent.copy(alpha = if (cloudTokens.isDark) 0.18f else 0.10f),
                            border = BorderStroke(0.8.dp, cloudTokens.navNotesAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("note_followup_badge_${note.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = "تعداد پیگیری‌ها",
                                    tint = cloudTokens.navNotesAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = followUpLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cloudTokens.navNotesAccent
                                )
                            }
                        }
                    }

                    if (note.isPinned) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.notePinBg,
                            border = BorderStroke(0.8.dp, cloudTokens.notePinText.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = cloudTokens.notePinText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "سنجاق‌شده",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cloudTokens.notePinText
                                )
                            }
                        }
                    }

                    if (note.tag.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tagAccent.copy(alpha = if (cloudTokens.isDark) 0.24f else 0.13f),
                            border = BorderStroke(0.8.dp, tagAccent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = tagAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = note.tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tagAccent
                                )
                            }
                        }
                    }

                    // Linked Command Badge (highest specificity)
                    if (!note.linkedCommandId.isNullOrBlank()) {
                        if (linkedCommand != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenLinkedCommand(linkedCommand) }
                                    .testTag("note_link_cmd_${note.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Terminal,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "دستور: ${linkedCommand.titleFa}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "باز کردن دستور",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        } else {
                            DeletedReferenceChip(
                                label = if (note.linkedCommandTitleSnapshot.isNotBlank()) {
                                    "دستور حذف‌شده: ${note.linkedCommandTitleSnapshot}"
                                } else {
                                    "دستور مرتبط حذف‌شده"
                                }
                            )
                        }
                    }

                    // Linked Category Badge
                    if (!note.linkedCategoryId.isNullOrBlank()) {
                        if (linkedCategory != null) {
                            val catAccent = Color(linkedCategory.accentHex)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = catAccent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.12f),
                                border = BorderStroke(0.8.dp, catAccent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenLinkedCategory(linkedCategory.id) }
                                    .testTag("note_link_cat_${note.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = catAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "دسته: ${linkedCategory.titleFa}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = catAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "باز کردن دسته‌بندی",
                                        tint = catAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        } else {
                            DeletedReferenceChip(
                                label = if (note.linkedCategoryTitleSnapshot.isNotBlank()) {
                                    "دسته حذف‌شده: ${note.linkedCategoryTitleSnapshot}"
                                } else {
                                    "دسته‌بندی مرتبط حذف‌شده"
                                }
                            )
                        }
                    }
                }
            }

            // Note body text (selectable with "ذخیره در دستورات" alongside Copy & Select All)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                val saveToCommandsLabel = stringResource(R.string.action_save_to_commands)
                val capturingClipboard = rememberCapturingClipboardManager()
                val selectionToolbar = rememberNoteSelectionTextToolbar(
                    saveToCommandsLabel = saveToCommandsLabel,
                    canSaveSelection = { note.content.isNotBlank() },
                    onSaveToCommands = { copyAction ->
                        val rawSelected = if (copyAction != null) {
                            capturingClipboard.captureSelectionFrom(copyAction)
                        } else {
                            ""
                        }
                        val normalized = normalizeSelectedCommandText(rawSelected)
                        if (normalized.isNotBlank()) {
                            onSaveSelectionToCommands(normalized, note.linkedCategoryId)
                        }
                    }
                )
                CompositionLocalProvider(
                    LocalClipboardManager provides capturingClipboard,
                    LocalTextToolbar provides selectionToolbar
                ) {
                    SelectionContainer {
                        Text(
                            text = note.content,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = completedTextDecoration
                            ),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .testTag("note_content_text_${note.id}")
                        )
                    }
                }
            }

            // Copy & Edit actions row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CloudPillButton(
                    text = "کپی متن",
                    icon = Icons.Rounded.ContentCopy,
                    isCompact = true,
                    containerColor = cloudTokens.navNotesAccent,
                    contentColor = Color.White,
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_note_btn_${note.id}")
                )
                CloudPillButton(
                    text = "ویرایش",
                    icon = Icons.Rounded.Edit,
                    isCompact = true,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shadowTint = MaterialTheme.colorScheme.secondary,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DeletedReferenceChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LinkOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NoteFilterPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val cloudTokens = LocalCloudTokens.current
    val bg = if (selected) accentColor else cloudTokens.cloudSurface
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        shadowElevation = if (selected) 6.dp else 2.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg
            )
        }
    }
}

@Composable
private fun NotesEmptyState(
    hasActiveFilters: Boolean,
    accentColor: Color,
    onClearFilters: () -> Unit,
    onAddNote: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.StickyNote2,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasActiveFilters) {
                "یادداشتی مطابق جستجو یا فیلتر فعلی پیدا نشد"
            } else {
                "دفترچه یادداشت شما هنوز خالی است"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasActiveFilters) {
                "می‌توانید فیلترها را پاک کنید یا یک یادداشت جدید ثبت نمایید."
            } else {
                "نکات عیب‌یابی، آدرس سرورها و تجربیات هر دستور را همراه با برچسب و لینک مستقیم به دستور ذخیره کنید."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(18.dp))
        if (hasActiveFilters) {
            CloudPillButton(
                text = "نمایش همه یادداشت‌ها",
                icon = Icons.Rounded.Clear,
                containerColor = MaterialTheme.colorScheme.secondary,
                onClick = onClearFilters
            )
        } else {
            CloudPillButton(
                text = "ایجاد اولین یادداشت",
                icon = Icons.Rounded.Add,
                containerColor = accentColor,
                contentColor = Color.White,
                onClick = onAddNote,
                modifier = Modifier.testTag("empty_add_note_btn")
            )
        }
    }
}

fun noteTagColor(tag: String, isDark: Boolean): Color {
    return when (tag.trim()) {
        "شبکه" -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        "عیب‌یابی" -> if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C)
        "یادآوری" -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
        "امنیت" -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
        "اسکریپت" -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
        else -> if (isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9)
    }
}

private fun formatNoteTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return PersianCalendarUtils.formatJalaliDateTimeNumeric(timestamp)
}

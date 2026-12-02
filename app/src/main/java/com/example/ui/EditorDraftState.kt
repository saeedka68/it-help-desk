package com.example.ui

import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDraftDto
import com.example.data.local.CommandItemEntity
import com.example.data.local.DraftAttachmentDto
import com.example.data.local.DraftStorage
import com.example.data.local.NoteDraftDto
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.SavedAttachmentFile
import java.io.File

val editorPresetNoteTags = listOf(
    "شبکه",
    "عیب‌یابی",
    "یادآوری",
    "امنیت",
    "اسکریپت",
    "عمومی"
)

val editorPresetShellRunners = listOf(
    "Terminal",
    "CMD",
    "PowerShell",
    "Bash / Linux",
    "Python",
    "SQL"
)

data class NoteEditorFormState(
    val editingNoteId: String? = null,
    val initialTitle: String = "",
    val initialContent: String = "",
    val initialTag: String = "",
    val initialCatId: String? = null,
    val initialCmdId: String? = null,
    val initialPinned: Boolean = false,
    val initialCategoryTitleSnapshot: String = "",
    val initialCommandTitleSnapshot: String = "",
    val initialReminderAtMillis: Long? = null,
    val initialReminderActive: Boolean = false,
    val initialRepeatInterval: String = NoteRepeatInterval.NONE,
    val initialCompleted: Boolean = false,
    val initialCompletedAtMillis: Long? = null,
    val initialFollowUpsJson: String = "[]",
    val title: String = "",
    val content: String = "",
    val selectedTagPreset: String = "",
    val customTagInput: String = "",
    val linkedCategoryId: String? = null,
    val linkedCommandId: String? = null,
    val isPinned: Boolean = false,
    val reminderAtMillis: Long? = null,
    val isReminderActive: Boolean = false,
    val repeatInterval: String = NoteRepeatInterval.NONE,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val followUpsJson: String = "[]",
    val availableRecoveryDraft: NoteDraftDto? = null
) {
    val targetKey: String
        get() = editingNoteId?.let { DraftStorage.editKey(it) } ?: DraftStorage.KEY_NEW

    val resolvedTag: String
        get() = when (selectedTagPreset) {
            "__CUSTOM__" -> customTagInput.trim()
            else -> selectedTagPreset
        }

    val hasUnsavedChanges: Boolean
        get() = if (editingNoteId == null) {
            title.isNotBlank() ||
                content.isNotBlank() ||
                resolvedTag.isNotBlank() ||
                isPinned != initialPinned ||
                linkedCategoryId != initialCatId ||
                linkedCommandId != initialCmdId ||
                reminderAtMillis != initialReminderAtMillis ||
                isReminderActive != initialReminderActive ||
                NoteRepeatInterval.normalize(repeatInterval) != NoteRepeatInterval.normalize(initialRepeatInterval) ||
                isCompleted != initialCompleted ||
                completedAtMillis != initialCompletedAtMillis ||
                !NoteFollowUpCodec.areEquivalent(followUpsJson, initialFollowUpsJson)
        } else {
            title != initialTitle ||
                content != initialContent ||
                resolvedTag != initialTag ||
                linkedCategoryId != initialCatId ||
                linkedCommandId != initialCmdId ||
                isPinned != initialPinned ||
                reminderAtMillis != initialReminderAtMillis ||
                isReminderActive != initialReminderActive ||
                NoteRepeatInterval.normalize(repeatInterval) != NoteRepeatInterval.normalize(initialRepeatInterval) ||
                isCompleted != initialCompleted ||
                completedAtMillis != initialCompletedAtMillis ||
                !NoteFollowUpCodec.areEquivalent(followUpsJson, initialFollowUpsJson)
        }

    fun toDraftDto(now: Long = System.currentTimeMillis()): NoteDraftDto = NoteDraftDto(
        targetKey = targetKey,
        editingNoteId = editingNoteId,
        title = title,
        content = content,
        selectedTagPreset = selectedTagPreset,
        customTagInput = customTagInput,
        linkedCategoryId = linkedCategoryId,
        linkedCommandId = linkedCommandId,
        isPinned = isPinned,
        updatedAt = now,
        reminderAtMillis = reminderAtMillis,
        isReminderActive = isReminderActive,
        repeatInterval = NoteRepeatInterval.normalize(repeatInterval),
        isCompleted = isCompleted,
        completedAtMillis = completedAtMillis,
        followUpsJson = followUpsJson
    )

    fun withRestoredDraft(draft: NoteDraftDto): NoteEditorFormState = copy(
        title = draft.title,
        content = draft.content,
        selectedTagPreset = draft.selectedTagPreset,
        customTagInput = draft.customTagInput,
        linkedCategoryId = draft.linkedCategoryId,
        linkedCommandId = draft.linkedCommandId,
        isPinned = draft.isPinned,
        reminderAtMillis = draft.reminderAtMillis,
        isReminderActive = draft.isReminderActive,
        repeatInterval = NoteRepeatInterval.normalize(draft.repeatInterval),
        isCompleted = draft.isCompleted,
        completedAtMillis = if (draft.isCompleted) draft.completedAtMillis else null,
        followUpsJson = NoteFollowUpCodec.encode(NoteFollowUpCodec.decode(draft.followUpsJson)),
        availableRecoveryDraft = null
    )

    companion object {
        fun fromNote(
            editingNote: NoteEntity?,
            initialLinkedCategoryId: String? = null,
            initialLinkedCommandId: String? = null,
            recoveryDraft: NoteDraftDto? = null
        ): NoteEditorFormState {
            val initTitle = editingNote?.title.orEmpty()
            val initContent = editingNote?.content.orEmpty()
            val initTag = editingNote?.tag.orEmpty()
            val initTagPreset = when {
                initTag.isBlank() -> ""
                editorPresetNoteTags.any { it.equals(initTag, ignoreCase = true) } ->
                    editorPresetNoteTags.first { it.equals(initTag, ignoreCase = true) }
                else -> "__CUSTOM__"
            }
            val initCustomTag = if (initTagPreset == "__CUSTOM__") initTag else ""
            val initCatId = editingNote?.linkedCategoryId ?: initialLinkedCategoryId?.takeIf { it.isNotBlank() }
            val initCmdId = editingNote?.linkedCommandId ?: initialLinkedCommandId?.takeIf { it.isNotBlank() }
            val initPinned = editingNote?.isPinned ?: false
            val initReminderAt = editingNote?.reminderAtMillis
            val initReminderActive = editingNote?.isReminderActive ?: false
            val initRepeat = NoteRepeatInterval.normalize(editingNote?.repeatInterval)
            val initCompleted = editingNote?.isCompleted ?: false
            val initCompletedAt = if (initCompleted) editingNote?.completedAtMillis else null
            val initFollowUpsJson = NoteFollowUpCodec.encode(
                NoteFollowUpCodec.decode(editingNote?.followUpsJson)
            )

            return NoteEditorFormState(
                editingNoteId = editingNote?.id,
                initialTitle = initTitle,
                initialContent = initContent,
                initialTag = initTag,
                initialCatId = initCatId,
                initialCmdId = initCmdId,
                initialPinned = initPinned,
                initialCategoryTitleSnapshot = editingNote?.linkedCategoryTitleSnapshot.orEmpty(),
                initialCommandTitleSnapshot = editingNote?.linkedCommandTitleSnapshot.orEmpty(),
                initialReminderAtMillis = initReminderAt,
                initialReminderActive = initReminderActive,
                initialRepeatInterval = initRepeat,
                initialCompleted = initCompleted,
                initialCompletedAtMillis = initCompletedAt,
                initialFollowUpsJson = initFollowUpsJson,
                title = initTitle,
                content = initContent,
                selectedTagPreset = initTagPreset,
                customTagInput = initCustomTag,
                linkedCategoryId = initCatId,
                linkedCommandId = initCmdId,
                isPinned = initPinned,
                reminderAtMillis = initReminderAt,
                isReminderActive = initReminderActive,
                repeatInterval = initRepeat,
                isCompleted = initCompleted,
                completedAtMillis = initCompletedAt,
                followUpsJson = initFollowUpsJson,
                availableRecoveryDraft = recoveryDraft?.takeIf { hasDraftContent(it, editingNote) }
            )
        }

        private fun hasDraftContent(draft: NoteDraftDto, editingNote: NoteEntity?): Boolean {
            if (editingNote == null) {
                return draft.title.isNotBlank() ||
                    draft.content.isNotBlank() ||
                    draft.customTagInput.isNotBlank() ||
                    draft.selectedTagPreset.isNotBlank() ||
                    draft.isPinned ||
                    draft.reminderAtMillis != null ||
                    draft.isReminderActive ||
                    draft.isCompleted ||
                    NoteFollowUpCodec.count(draft.followUpsJson) > 0
            }
            val resolvedTag = if (draft.selectedTagPreset == "__CUSTOM__") {
                draft.customTagInput.trim()
            } else {
                draft.selectedTagPreset
            }
            return draft.title != editingNote.title ||
                draft.content != editingNote.content ||
                resolvedTag != editingNote.tag ||
                draft.linkedCategoryId != editingNote.linkedCategoryId ||
                draft.linkedCommandId != editingNote.linkedCommandId ||
                draft.isPinned != editingNote.isPinned ||
                draft.reminderAtMillis != editingNote.reminderAtMillis ||
                draft.isReminderActive != editingNote.isReminderActive ||
                NoteRepeatInterval.normalize(draft.repeatInterval) != NoteRepeatInterval.normalize(editingNote.repeatInterval) ||
                draft.isCompleted != editingNote.isCompleted ||
                draft.completedAtMillis != editingNote.completedAtMillis ||
                !NoteFollowUpCodec.areEquivalent(draft.followUpsJson, editingNote.followUpsJson)
        }
    }
}

data class CommandEditorFormState(
    val editingCommandId: String? = null,
    val initialCategoryId: String = "",
    val initialTitleFa: String = "",
    val initialCommandText: String = "",
    val initialDescriptionFa: String = "",
    val initialNotesFa: String = "",
    val initialRequiresAdmin: Boolean = true,
    val initialShell: String = "Terminal",
    val selectedCategoryId: String = "",
    val titleFa: String = "",
    val command: String = "",
    val descriptionFa: String = "",
    val notesFa: String = "",
    val requiresAdmin: Boolean = true,
    val selectedShellPreset: String = "Terminal",
    val customShellInput: String = "",
    val pendingFiles: List<SavedAttachmentFile> = emptyList(),
    val pendingDeleteAttachmentIds: Set<String> = emptySet(),
    val availableRecoveryDraft: CommandDraftDto? = null
) {
    val targetKey: String
        get() = editingCommandId?.let { DraftStorage.editKey(it) } ?: DraftStorage.KEY_NEW

    val currentResolvedShell: String
        get() = if (selectedShellPreset == "__CUSTOM__") customShellInput.trim() else selectedShellPreset

    val hasUnsavedChanges: Boolean
        get() = if (editingCommandId == null) {
            titleFa.isNotBlank() ||
                command.isNotBlank() ||
                descriptionFa.isNotBlank() ||
                notesFa.isNotBlank() ||
                requiresAdmin != initialRequiresAdmin ||
                selectedCategoryId != initialCategoryId ||
                currentResolvedShell != initialShell ||
                pendingFiles.isNotEmpty()
        } else {
            titleFa != initialTitleFa ||
                command != initialCommandText ||
                descriptionFa != initialDescriptionFa ||
                notesFa != initialNotesFa ||
                requiresAdmin != initialRequiresAdmin ||
                selectedCategoryId != initialCategoryId ||
                currentResolvedShell != initialShell ||
                pendingFiles.isNotEmpty() ||
                pendingDeleteAttachmentIds.isNotEmpty()
        }

    fun toDraftDto(now: Long = System.currentTimeMillis()): CommandDraftDto = CommandDraftDto(
        targetKey = targetKey,
        editingCommandId = editingCommandId,
        selectedCategoryId = selectedCategoryId,
        titleFa = titleFa,
        command = command,
        descriptionFa = descriptionFa,
        notesFa = notesFa,
        requiresAdmin = requiresAdmin,
        selectedShellPreset = selectedShellPreset,
        customShellInput = customShellInput,
        pendingAttachments = pendingFiles.map { DraftAttachmentDto.fromSavedAttachmentFile(it) },
        deletedAttachmentIds = pendingDeleteAttachmentIds.toList(),
        updatedAt = now
    )

    fun withRestoredDraft(draft: CommandDraftDto, categories: List<CommandCategoryEntity>): CommandEditorFormState {
        val validCatId = draft.selectedCategoryId.takeIf { id ->
            categories.isEmpty() || categories.any { it.id == id }
        } ?: selectedCategoryId
        val validPending = draft.pendingAttachments
            .filter { File(it.localPath).exists() }
            .map { it.toSavedAttachmentFile() }
        return copy(
            selectedCategoryId = validCatId,
            titleFa = draft.titleFa,
            command = draft.command,
            descriptionFa = draft.descriptionFa,
            notesFa = draft.notesFa,
            requiresAdmin = draft.requiresAdmin,
            selectedShellPreset = draft.selectedShellPreset,
            customShellInput = draft.customShellInput,
            pendingFiles = validPending,
            pendingDeleteAttachmentIds = draft.deletedAttachmentIds.toSet(),
            availableRecoveryDraft = null
        )
    }

    companion object {
        fun fromCommand(
            editingCommand: CommandItemEntity?,
            initialCategoryId: String,
            categories: List<CommandCategoryEntity>,
            recoveryDraft: CommandDraftDto? = null,
            prefilledCommand: String = ""
        ): CommandEditorFormState {
            val initCat = editingCommand?.categoryId
                ?: initialCategoryId.ifBlank { categories.firstOrNull()?.id.orEmpty() }
            val initTitle = editingCommand?.titleFa.orEmpty()
            val initCmd = editingCommand?.command.orEmpty()
            val currentCmd = editingCommand?.command ?: prefilledCommand
            val initDesc = editingCommand?.descriptionFa.orEmpty()
            val initNotes = editingCommand?.notesFa.orEmpty()
            val initAdmin = editingCommand?.requiresAdmin ?: true
            val initShell = editingCommand?.shellType?.trim()?.ifBlank { "Terminal" } ?: "Terminal"
            val initMatch = editorPresetShellRunners.find { it.equals(initShell, ignoreCase = true) }
            val initPreset = initMatch ?: "__CUSTOM__"
            val initCustomShell = if (initMatch == null) initShell else ""

            return CommandEditorFormState(
                editingCommandId = editingCommand?.id,
                initialCategoryId = initCat,
                initialTitleFa = initTitle,
                initialCommandText = initCmd,
                initialDescriptionFa = initDesc,
                initialNotesFa = initNotes,
                initialRequiresAdmin = initAdmin,
                initialShell = initShell,
                selectedCategoryId = initCat,
                titleFa = initTitle,
                command = currentCmd,
                descriptionFa = initDesc,
                notesFa = initNotes,
                requiresAdmin = initAdmin,
                selectedShellPreset = initPreset,
                customShellInput = initCustomShell,
                availableRecoveryDraft = if (prefilledCommand.isNotBlank()) {
                    null
                } else {
                    recoveryDraft?.takeIf { hasDraftContent(it, editingCommand) }
                }
            )
        }

        private fun hasDraftContent(draft: CommandDraftDto, editingCommand: CommandItemEntity?): Boolean {
            if (editingCommand == null) {
                return draft.titleFa.isNotBlank() ||
                    draft.command.isNotBlank() ||
                    draft.descriptionFa.isNotBlank() ||
                    draft.notesFa.isNotBlank() ||
                    !draft.requiresAdmin ||
                    draft.pendingAttachments.isNotEmpty()
            }
            val resolvedShell = if (draft.selectedShellPreset == "__CUSTOM__") {
                draft.customShellInput.trim()
            } else {
                draft.selectedShellPreset
            }
            return draft.titleFa != editingCommand.titleFa ||
                draft.command != editingCommand.command ||
                draft.descriptionFa != editingCommand.descriptionFa ||
                draft.notesFa != editingCommand.notesFa ||
                draft.requiresAdmin != editingCommand.requiresAdmin ||
                draft.selectedCategoryId != editingCommand.categoryId ||
                resolvedShell != editingCommand.shellType.ifBlank { "Terminal" } ||
                draft.pendingAttachments.isNotEmpty() ||
                draft.deletedAttachmentIds.isNotEmpty()
        }
    }
}

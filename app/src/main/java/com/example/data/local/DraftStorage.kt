package com.example.data.local

import android.content.Context
import com.example.data.remote.UpdateApi
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.File

@JsonClass(generateAdapter = true)
data class NoteDraftDto(
    val targetKey: String,
    val editingNoteId: String? = null,
    val title: String = "",
    val content: String = "",
    val selectedTagPreset: String = "",
    val customTagInput: String = "",
    val linkedCategoryId: String? = null,
    val linkedCommandId: String? = null,
    val isPinned: Boolean = false,
    val updatedAt: Long = 0L,
    val reminderAtMillis: Long? = null,
    val isReminderActive: Boolean = false,
    val repeatInterval: String = NoteRepeatInterval.NONE,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val followUpsJson: String = "[]"
)

@JsonClass(generateAdapter = true)
data class DraftAttachmentDto(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long,
    val isImage: Boolean,
    val captionFa: String = ""
) {
    fun toSavedAttachmentFile(): SavedAttachmentFile = SavedAttachmentFile(
        id = id,
        fileName = fileName,
        mimeType = mimeType,
        localPath = localPath,
        sizeBytes = sizeBytes,
        isImage = isImage
    )

    companion object {
        fun fromSavedAttachmentFile(file: SavedAttachmentFile): DraftAttachmentDto = DraftAttachmentDto(
            id = file.id,
            fileName = file.fileName,
            mimeType = file.mimeType,
            localPath = file.localPath,
            sizeBytes = file.sizeBytes,
            isImage = file.isImage
        )
    }
}

@JsonClass(generateAdapter = true)
data class CommandDraftDto(
    val targetKey: String,
    val editingCommandId: String? = null,
    val selectedCategoryId: String = "",
    val titleFa: String = "",
    val command: String = "",
    val descriptionFa: String = "",
    val notesFa: String = "",
    val requiresAdmin: Boolean = true,
    val selectedShellPreset: String = "Terminal",
    val customShellInput: String = "",
    val pendingAttachments: List<DraftAttachmentDto> = emptyList(),
    val deletedAttachmentIds: List<String> = emptyList(),
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class EditorDraftsBundleDto(
    val formatVersion: Int = 1,
    val noteDrafts: Map<String, NoteDraftDto> = emptyMap(),
    val commandDrafts: Map<String, CommandDraftDto> = emptyMap()
)

class DraftStorage(
    context: Context,
    private val moshi: Moshi = UpdateApi.createMoshi()
) {
    private val appContext = context.applicationContext
    private val draftFile = File(appContext.filesDir, "editor_drafts.json")
    private val tempFile = File(appContext.filesDir, "editor_drafts.json.tmp")
    private val adapter = moshi.adapter(EditorDraftsBundleDto::class.java)

    @Synchronized
    fun loadBundle(): EditorDraftsBundleDto {
        if (!draftFile.exists()) return EditorDraftsBundleDto()
        return runCatching {
            val raw = draftFile.readText(Charsets.UTF_8)
            adapter.fromJson(raw) ?: EditorDraftsBundleDto()
        }.getOrElse { EditorDraftsBundleDto() }
    }

    @Synchronized
    private fun writeBundle(bundle: EditorDraftsBundleDto) {
        if (bundle.noteDrafts.isEmpty() && bundle.commandDrafts.isEmpty()) {
            if (draftFile.exists()) draftFile.delete()
            if (tempFile.exists()) tempFile.delete()
            return
        }
        val json = adapter.indent("  ").toJson(bundle)
        draftFile.parentFile?.mkdirs()
        tempFile.writeText(json, Charsets.UTF_8)
        if (draftFile.exists()) {
            draftFile.delete()
        }
        if (!tempFile.renameTo(draftFile)) {
            draftFile.writeText(json, Charsets.UTF_8)
            tempFile.delete()
        }
    }

    @Synchronized
    fun saveNoteDraft(draft: NoteDraftDto): EditorDraftsBundleDto {
        val current = loadBundle()
        val updated = current.copy(
            noteDrafts = current.noteDrafts + (draft.targetKey to draft)
        )
        writeBundle(updated)
        return updated
    }

    @Synchronized
    fun clearNoteDraft(targetKey: String): EditorDraftsBundleDto {
        val current = loadBundle()
        if (!current.noteDrafts.containsKey(targetKey)) return current
        val updated = current.copy(
            noteDrafts = current.noteDrafts - targetKey
        )
        writeBundle(updated)
        return updated
    }

    @Synchronized
    fun saveCommandDraft(draft: CommandDraftDto): EditorDraftsBundleDto {
        val current = loadBundle()
        val updated = current.copy(
            commandDrafts = current.commandDrafts + (draft.targetKey to draft)
        )
        writeBundle(updated)
        return updated
    }

    @Synchronized
    fun clearCommandDraft(targetKey: String, deletePendingAttachmentFiles: Boolean = false): EditorDraftsBundleDto {
        val current = loadBundle()
        val existing = current.commandDrafts[targetKey] ?: return current
        if (deletePendingAttachmentFiles) {
            existing.pendingAttachments.forEach { att ->
                AttachmentStorage.deleteLocalFile(att.localPath)
            }
        }
        val updated = current.copy(
            commandDrafts = current.commandDrafts - targetKey
        )
        writeBundle(updated)
        return updated
    }

    fun getNoteDraft(targetKey: String): NoteDraftDto? = loadBundle().noteDrafts[targetKey]

    fun getLatestNoteDraft(): NoteDraftDto? =
        loadBundle().noteDrafts.values.maxByOrNull { it.updatedAt }

    fun getCommandDraft(targetKey: String): CommandDraftDto? = loadBundle().commandDrafts[targetKey]

    fun getLatestCommandDraft(): CommandDraftDto? =
        loadBundle().commandDrafts.values.maxByOrNull { it.updatedAt }

    companion object {
        const val KEY_NEW = "new"
        fun editKey(id: String): String = "edit:$id"
    }
}

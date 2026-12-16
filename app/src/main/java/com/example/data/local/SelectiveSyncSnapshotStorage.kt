package com.example.data.local

import android.content.Context
import com.example.data.remote.SelectiveSyncAppSettingsDto
import com.example.data.remote.UpdateApi
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.File

@JsonClass(generateAdapter = true)
data class SelectiveSyncSnapshotDto(
    val formatVersion: Int = 2,
    val createdAt: Long,
    val reasonFa: String,
    val lastFileSha: String,
    val hasPendingChanges: Boolean,
    val categories: List<BackupCategoryDto> = emptyList(),
    val commands: List<BackupCommandDto> = emptyList(),
    val checklists: List<BackupChecklistDto> = emptyList(),
    val checklistSteps: List<BackupChecklistStepDto> = emptyList(),
    val notes: List<BackupNoteDto> = emptyList(),
    val contracts: List<BackupContractDto> = emptyList(),
    val parameterProfiles: List<BackupParameterProfileDto> = emptyList(),
    val directoryContacts: List<BackupDirectoryContactDto> = emptyList(),
    val customReferenceEntries: List<BackupCustomReferenceEntryDto> = emptyList(),
    val settingsSnapshot: SelectiveSyncAppSettingsDto? = null
)

data class RestoredSelectiveSnapshotData(
    val createdAt: Long,
    val reasonFa: String,
    val lastFileSha: String,
    val hasPendingChanges: Boolean,
    val categories: List<CommandCategoryEntity>,
    val commands: List<CommandItemEntity>,
    val checklists: List<ChecklistEntity>,
    val checklistSteps: List<ChecklistStepEntity>,
    val notes: List<NoteEntity>,
    val contracts: List<ContractEntity>,
    val parameterProfiles: List<ParameterProfileEntity>,
    val directoryContacts: List<DirectoryContactEntity> = emptyList(),
    val customReferenceEntries: List<CustomReferenceEntryEntity> = emptyList(),
    val settingsSnapshot: SelectiveSyncAppSettingsDto? = null
)

class SelectiveSyncSnapshotStorage(
    context: Context,
    private val moshi: Moshi = UpdateApi.createMoshi()
) {
    private val snapshotFile = File(context.applicationContext.filesDir, "pre_selective_sync_snapshot.json")
    private val tempFile = File(context.applicationContext.filesDir, "pre_selective_sync_snapshot.json.tmp")

    fun saveSnapshot(
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>,
        checklists: List<ChecklistEntity>,
        checklistSteps: List<ChecklistStepEntity>,
        notes: List<NoteEntity>,
        contracts: List<ContractEntity>,
        parameterProfiles: List<ParameterProfileEntity>,
        lastFileSha: String,
        hasPendingChanges: Boolean,
        reasonFa: String,
        directoryContacts: List<DirectoryContactEntity> = emptyList(),
        customReferenceEntries: List<CustomReferenceEntryEntity> = emptyList(),
        settingsSnapshot: SelectiveSyncAppSettingsDto? = null
    ): Long {
        val now = System.currentTimeMillis()
        val dto = SelectiveSyncSnapshotDto(
            createdAt = now,
            reasonFa = reasonFa,
            lastFileSha = lastFileSha,
            hasPendingChanges = hasPendingChanges,
            categories = categories.map {
                BackupCategoryDto(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
            },
            commands = commands.map {
                BackupCommandDto(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
            },
            checklists = checklists.map {
                BackupChecklistDto(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt, it.attachmentsJson)
            },
            checklistSteps = checklistSteps.map {
                BackupChecklistStepDto(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
            },
            notes = notes.map {
                BackupNoteDto(it.id, it.title, it.content, it.tag, it.linkedCategoryId, it.linkedCategoryTitleSnapshot, it.linkedCommandId, it.linkedCommandTitleSnapshot, it.isPinned, it.updatedAt, it.reminderAtMillis, it.isReminderActive, it.repeatInterval, it.isCompleted, it.completedAtMillis, it.followUpsJson)
            },
            contracts = contracts.map {
                BackupContractDto(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt, it.attachmentsJson)
            },
            parameterProfiles = parameterProfiles.map {
                BackupParameterProfileDto(it.id, it.name, it.commandId, it.valuesJson, it.notes, it.createdAt, it.updatedAt)
            },
            directoryContacts = directoryContacts.map {
                BackupDirectoryContactDto(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
            },
            customReferenceEntries = customReferenceEntries.map {
                BackupCustomReferenceEntryDto(
                    id = it.id,
                    kind = it.kind,
                    codeOrPort = it.codeOrPort,
                    protocolOrSource = it.protocolOrSource,
                    titleFa = it.titleFa,
                    descriptionFa = it.descriptionFa,
                    noteFa = it.noteFa,
                    isCustom = it.isCustom,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            },
            settingsSnapshot = settingsSnapshot
        )
        val json = moshi.adapter(SelectiveSyncSnapshotDto::class.java).toJson(dto)
        snapshotFile.parentFile?.mkdirs()
        tempFile.writeText(json, Charsets.UTF_8)
        if (snapshotFile.exists()) {
            snapshotFile.delete()
        }
        if (!tempFile.renameTo(snapshotFile)) {
            snapshotFile.writeText(json, Charsets.UTF_8)
            tempFile.delete()
        }
        return now
    }

    fun loadSnapshot(): RestoredSelectiveSnapshotData? {
        if (!snapshotFile.exists()) return null
        return runCatching {
            val raw = snapshotFile.readText(Charsets.UTF_8)
            val dto = moshi.adapter(SelectiveSyncSnapshotDto::class.java).fromJson(raw) ?: return null
            RestoredSelectiveSnapshotData(
                createdAt = dto.createdAt,
                reasonFa = dto.reasonFa,
                lastFileSha = dto.lastFileSha,
                hasPendingChanges = dto.hasPendingChanges,
                categories = dto.categories.map {
                    CommandCategoryEntity(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
                },
                commands = dto.commands.map {
                    CommandItemEntity(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
                },
                checklists = dto.checklists.map {
                    ChecklistEntity(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt, it.attachmentsJson)
                },
                checklistSteps = dto.checklistSteps.map {
                    ChecklistStepEntity(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
                },
                notes = dto.notes.map {
                    NoteEntity(it.id, it.title, it.content, it.tag, it.linkedCategoryId, it.linkedCategoryTitleSnapshot, it.linkedCommandId, it.linkedCommandTitleSnapshot, it.isPinned, it.updatedAt, it.reminderAtMillis, it.isReminderActive, NoteRepeatInterval.normalize(it.repeatInterval), it.isCompleted, if (it.isCompleted) it.completedAtMillis else null, NoteFollowUpCodec.encode(NoteFollowUpCodec.decode(it.followUpsJson)))
                },
                contracts = dto.contracts.map {
                    ContractEntity(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt, it.attachmentsJson)
                },
                parameterProfiles = dto.parameterProfiles.map {
                    ParameterProfileEntity(it.id, it.name, it.commandId, it.valuesJson, it.notes, it.createdAt, it.updatedAt)
                },
                directoryContacts = dto.directoryContacts.map {
                    DirectoryContactEntity(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
                },
                customReferenceEntries = dto.customReferenceEntries.map {
                    CustomReferenceEntryEntity(
                        id = it.id,
                        kind = CustomReferenceKind.normalize(it.kind),
                        codeOrPort = it.codeOrPort,
                        protocolOrSource = it.protocolOrSource,
                        titleFa = it.titleFa,
                        descriptionFa = it.descriptionFa,
                        noteFa = it.noteFa,
                        isCustom = true,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt
                    )
                },
                settingsSnapshot = dto.settingsSnapshot
            )
        }.getOrNull()
    }

    fun hasSnapshot(): Boolean = snapshotFile.exists() && snapshotFile.length() > 0L
}

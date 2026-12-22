package com.example.data.local

import com.example.data.GlobalSearchEngine
import com.example.data.remote.UpdateApi
import com.example.data.remote.VaultEncryptedEnvelopeDto
import com.squareup.moshi.Moshi
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ExchangeDomain(val labelFa: String) {
    COMMANDS("دستورات و دسته‌بندی‌ها"),
    NOTES("یادداشت‌ها و پیگیری‌ها"),
    CONTACTS("ارتباط با پشتیبان‌ها"),
    CHECKLISTS("چک‌لیست‌ها و راهنماها")
}

enum class ExchangeFileFormat(val labelFa: String, val extension: String, val mimeType: String) {
    CSV("CSV (اکسل UTF-8)", "csv", "text/csv"),
    JSON("JSON ساختاریافته", "json", "application/json")
}

enum class ImportConflictResolution(val labelFa: String) {
    SKIP("رد کردن"),
    REPLACE("جایگزین"),
    MERGE("ادغام")
}

data class ImportDuplicatePreviewItem(
    val key: String,
    val incomingTitle: String,
    val existingTitle: String,
    val reasonFa: String,
    val resolution: ImportConflictResolution = ImportConflictResolution.SKIP
)

data class VaultImportPreparedRow(
    val key: String,
    val title: String,
    val category: String,
    val host: String,
    val username: String,
    val password: String,
    val notes: String,
    val matchedExistingId: String? = null,
    val matchedExistingTitle: String? = null,
    val duplicateReasonFa: String? = null,
    val resolution: ImportConflictResolution = ImportConflictResolution.SKIP,
    val deviceId: String = "",
    val credentialPairs: List<VaultCredentialPair> = emptyList(),
    val ips: List<String> = emptyList(),
    val deviceEntry: DeviceEntry? = null,
    val preserveDuplicatePasswords: Boolean = false
) {
    val effectiveCredentialPairs: List<VaultCredentialPair>
        get() = if (credentialPairs.isNotEmpty()) {
            if (preserveDuplicatePasswords) {
                VaultEntryCodec.cleanCredentialPairsPreservingDuplicates(credentialPairs)
            } else {
                VaultEntryCodec.normalizeCredentialPairs(credentialPairs)
            }
        } else {
            val cleanUser = username.trim()
            if (cleanUser.isNotEmpty() || password.isNotEmpty()) {
                listOf(VaultCredentialPair(username = cleanUser, password = password))
            } else {
                emptyList()
            }
        }

    val effectiveIps: List<String>
        get() = if (ips.isNotEmpty()) {
            VaultEntryCodec.normalizeIps(ips)
        } else {
            VaultEntryCodec.normalizeIps(
                host.split('|', '\n', '\r', ';').map { it.trim() }.filter { it.isNotEmpty() }
            )
        }
}

data class StagedCommandsImport(
    val categories: List<CommandCategoryEntity>,
    val commands: List<CommandItemEntity>,
    val duplicates: List<ImportDuplicatePreviewItem>,
    val duplicateKeyToExistingId: Map<String, String>
)

data class StagedNotesImport(
    val notes: List<NoteEntity>,
    val duplicates: List<ImportDuplicatePreviewItem>,
    val duplicateKeyToExistingId: Map<String, String>
)

data class StagedContactsImport(
    val contacts: List<DirectoryContactEntity>,
    val duplicates: List<ImportDuplicatePreviewItem>,
    val duplicateKeyToExistingId: Map<String, String>
)

data class StagedChecklistWithSteps(
    val checklist: ChecklistEntity,
    val steps: List<ChecklistStepEntity>
)

data class StagedChecklistsImport(
    val items: List<StagedChecklistWithSteps>,
    val duplicates: List<ImportDuplicatePreviewItem>,
    val duplicateKeyToExistingId: Map<String, String>
)

data class WorkspaceImportApplySummary(
    val insertedCount: Int,
    val replacedCount: Int,
    val mergedCount: Int,
    val skippedCount: Int,
    val mergedCredentialsCount: Int = 0,
    val totalCredentialsCount: Int = 0,
    val skippedReasons: List<String> = emptyList(),
    val totalUsersCount: Int = 0,
    val totalPasswordsCount: Int = 0,
    val partialRowsCount: Int = 0,
    val mergedDevicesCount: Int = 0
) {
    val summaryFa: String
        get() = buildString {
            append("درون‌ریزی انجام شد: $insertedCount جدید، $replacedCount جایگزین، $mergedCount ادغام، $skippedCount رد شده")
            if (totalUsersCount > 0 || totalPasswordsCount > 0) {
                append(" ($totalUsersCount کاربر، $totalPasswordsCount رمز")
                if (partialRowsCount > 0) append("، $partialRowsCount ردیف ناقص")
                append(")")
            } else if (mergedCredentialsCount > 0) {
                append(" ($mergedCredentialsCount حساب ادغام‌شده)")
            }
            append(".")
        }
}

object WorkspaceCsvJsonExchange {

    // region Commands Export / Stage / Apply
    fun exportCommandsCsv(
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>
    ): String {
        val catMap = categories.associateBy { it.id }
        val headers = listOf(
            "id", "categoryId", "categoryTitleFa", "titleFa", "command",
            "descriptionFa", "notesFa", "shellType", "requiresAdmin", "isFavorite"
        )
        val rows = commands.map { cmd ->
            listOf(
                cmd.id,
                cmd.categoryId,
                catMap[cmd.categoryId]?.titleFa.orEmpty(),
                cmd.titleFa,
                cmd.command,
                cmd.descriptionFa,
                cmd.notesFa,
                cmd.shellType,
                cmd.requiresAdmin.toString(),
                cmd.isFavorite.toString()
            )
        }
        return CsvVaultParser.formatCsvDocument(headers, rows)
    }

    fun exportCommandsJson(
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>
    ): String {
        val root = JSONObject().apply {
            put("format", "IT_TOOLKIT_COMMANDS_V1")
            put("exportedAt", System.currentTimeMillis())
            put("categories", JSONArray().apply {
                categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("titleFa", c.titleFa)
                        put("subtitleFa", c.subtitleFa)
                        put("iconKey", c.iconKey)
                        put("accentHex", c.accentHex)
                        put("sortOrder", c.sortOrder)
                        put("isCustom", c.isCustom)
                    })
                }
            })
            put("commands", JSONArray().apply {
                commands.forEach { cmd ->
                    put(JSONObject().apply {
                        put("id", cmd.id)
                        put("categoryId", cmd.categoryId)
                        put("titleFa", cmd.titleFa)
                        put("command", cmd.command)
                        put("descriptionFa", cmd.descriptionFa)
                        put("notesFa", cmd.notesFa)
                        put("shellType", cmd.shellType)
                        put("requiresAdmin", cmd.requiresAdmin)
                        put("isFavorite", cmd.isFavorite)
                        put("sortOrder", cmd.sortOrder)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun stageCommandsImport(
        rawText: String,
        format: ExchangeFileFormat,
        existingCategories: List<CommandCategoryEntity>,
        existingCommands: List<CommandItemEntity>
    ): Result<StagedCommandsImport> {
        return runCatching {
            val parsedCats = mutableListOf<CommandCategoryEntity>()
            val parsedCmds = mutableListOf<CommandItemEntity>()
            val existingCatById = existingCategories.associateBy { it.id }
            val existingCatByNormTitle = existingCategories.associateBy {
                GlobalSearchEngine.normalizeForSearch(it.titleFa)
            }
            val now = System.currentTimeMillis()

            if (format == ExchangeFileFormat.JSON) {
                val clean = rawText.removePrefix(CsvVaultParser.UTF8_BOM).trim()
                val root = if (clean.startsWith("[")) {
                    JSONObject().put("commands", JSONArray(clean))
                } else {
                    JSONObject(clean)
                }
                val catsArr = root.optJSONArray("categories")
                if (catsArr != null) {
                    for (i in 0 until catsArr.length()) {
                        val obj = catsArr.optJSONObject(i) ?: continue
                        val titleFa = obj.optString("titleFa", "").trim()
                        if (titleFa.isEmpty()) continue
                        val cid = obj.optString("id", "").trim()
                            .ifBlank { "custom_cat_${UUID.randomUUID().toString().take(8)}" }
                        parsedCats += CommandCategoryEntity(
                            id = cid,
                            titleFa = titleFa,
                            subtitleFa = obj.optString("subtitleFa", ""),
                            iconKey = obj.optString("iconKey", "terminal"),
                            accentHex = obj.optLong("accentHex", 0xFF0A84FF),
                            sortOrder = obj.optInt("sortOrder", 100 + i),
                            isCustom = true,
                            updatedAt = now
                        )
                    }
                }
                val cmdsArr = root.optJSONArray("commands") ?: JSONArray()
                for (i in 0 until cmdsArr.length()) {
                    val obj = cmdsArr.optJSONObject(i) ?: continue
                    val commandText = obj.optString("command", "").trim()
                    val titleFa = obj.optString("titleFa", "").trim().ifBlank { commandText.take(48) }
                    if (commandText.isEmpty() && titleFa.isEmpty()) continue
                    val rawCatId = obj.optString("categoryId", "").trim()
                    val resolvedCatId = resolveCategoryIdForImport(
                        rawCatId = rawCatId,
                        rawCatTitle = obj.optString("categoryTitleFa", ""),
                        parsedCats = parsedCats,
                        existingCatById = existingCatById,
                        existingCatByNormTitle = existingCatByNormTitle,
                        existingCategories = existingCategories,
                        now = now
                    )
                    parsedCmds += CommandItemEntity(
                        id = obj.optString("id", "").trim().ifBlank { "custom_cmd_${UUID.randomUUID().toString().take(8)}" },
                        categoryId = resolvedCatId,
                        command = commandText,
                        titleFa = titleFa,
                        descriptionFa = obj.optString("descriptionFa", ""),
                        notesFa = obj.optString("notesFa", ""),
                        shellType = obj.optString("shellType", "PowerShell").ifBlank { "PowerShell" },
                        requiresAdmin = obj.optBoolean("requiresAdmin", true),
                        isFavorite = obj.optBoolean("isFavorite", false),
                        isCustom = true,
                        sortOrder = obj.optInt("sortOrder", 100 + i),
                        updatedAt = now
                    )
                }
            } else {
                val table = CsvVaultParser.parseText(rawText).getOrThrow()
                val headerIndex = indexHeaders(table.headers)
                table.rows.forEachIndexed { idx, row ->
                    val commandText = cell(row, headerIndex, listOf("command", "cmd", "دستور")).trim()
                    val titleFa = cell(row, headerIndex, listOf("titlefa", "title", "عنوان")).trim()
                        .ifBlank { commandText.take(48) }
                    if (commandText.isEmpty() && titleFa.isEmpty()) return@forEachIndexed
                    val rawCatId = cell(row, headerIndex, listOf("categoryid", "category_id")).trim()
                    val rawCatTitle = cell(row, headerIndex, listOf("categorytitlefa", "category", "دسته‌بندی", "دسته")).trim()
                    val resolvedCatId = resolveCategoryIdForImport(
                        rawCatId = rawCatId,
                        rawCatTitle = rawCatTitle,
                        parsedCats = parsedCats,
                        existingCatById = existingCatById,
                        existingCatByNormTitle = existingCatByNormTitle,
                        existingCategories = existingCategories,
                        now = now
                    )
                    parsedCmds += CommandItemEntity(
                        id = cell(row, headerIndex, listOf("id")).trim()
                            .ifBlank { "custom_cmd_${UUID.randomUUID().toString().take(8)}" },
                        categoryId = resolvedCatId,
                        command = commandText,
                        titleFa = titleFa,
                        descriptionFa = cell(row, headerIndex, listOf("descriptionfa", "description", "توضیح")).trim(),
                        notesFa = cell(row, headerIndex, listOf("notesfa", "notes", "یادداشت")).trim(),
                        shellType = cell(row, headerIndex, listOf("shelltype", "shell")).trim().ifBlank { "PowerShell" },
                        requiresAdmin = cell(row, headerIndex, listOf("requiresadmin")).equals("true", ignoreCase = true),
                        isFavorite = cell(row, headerIndex, listOf("isfavorite")).equals("true", ignoreCase = true),
                        isCustom = true,
                        sortOrder = 100 + idx,
                        updatedAt = now
                    )
                }
            }

            if (parsedCmds.isEmpty() && parsedCats.isEmpty()) {
                throw IllegalArgumentException("هیچ دستور یا دسته‌بندی معتبری در فایل یافت نشد.")
            }

            val existingById = existingCommands.associateBy { it.id }
            val existingByCmdNorm = existingCommands.associateBy {
                GlobalSearchEngine.normalizeForSearch(it.command)
            }
            val existingByTitleNorm = existingCommands.associateBy {
                "${it.categoryId}|${GlobalSearchEngine.normalizeForSearch(it.titleFa)}"
            }

            val duplicates = mutableListOf<ImportDuplicatePreviewItem>()
            val dupMap = LinkedHashMap<String, String>()
            parsedCmds.forEachIndexed { idx, inc ->
                val byId = existingById[inc.id]
                val byCmd = existingByCmdNorm[GlobalSearchEngine.normalizeForSearch(inc.command)]
                    ?.takeIf { inc.command.isNotBlank() }
                val byTitle = existingByTitleNorm["${inc.categoryId}|${GlobalSearchEngine.normalizeForSearch(inc.titleFa)}"]
                    ?.takeIf { inc.titleFa.isNotBlank() }
                val matched = byId ?: byCmd ?: byTitle
                if (matched != null) {
                    val key = "cmd_${idx}_${inc.id}"
                    val reason = when {
                        byId != null -> "شناسه یکسان"
                        byCmd != null -> "متن دستور تکراری"
                        else -> "عنوان تکراری در همین دسته"
                    }
                    dupMap[key] = matched.id
                    duplicates += ImportDuplicatePreviewItem(
                        key = key,
                        incomingTitle = inc.titleFa,
                        existingTitle = matched.titleFa,
                        reasonFa = reason
                    )
                }
            }

            StagedCommandsImport(
                categories = parsedCats,
                commands = parsedCmds,
                duplicates = duplicates,
                duplicateKeyToExistingId = dupMap
            )
        }
    }

    private fun resolveCategoryIdForImport(
        rawCatId: String,
        rawCatTitle: String,
        parsedCats: MutableList<CommandCategoryEntity>,
        existingCatById: Map<String, CommandCategoryEntity>,
        existingCatByNormTitle: Map<String, CommandCategoryEntity>,
        existingCategories: List<CommandCategoryEntity>,
        now: Long
    ): String {
        if (rawCatId.isNotBlank() && (existingCatById.containsKey(rawCatId) || parsedCats.any { it.id == rawCatId })) {
            return rawCatId
        }
        val normTitle = GlobalSearchEngine.normalizeForSearch(rawCatTitle)
        if (normTitle.isNotEmpty()) {
            existingCatByNormTitle[normTitle]?.let { return it.id }
            parsedCats.firstOrNull { GlobalSearchEngine.normalizeForSearch(it.titleFa) == normTitle }
                ?.let { return it.id }
            val createdId = rawCatId.ifBlank { "custom_cat_${UUID.randomUUID().toString().take(8)}" }
            parsedCats += CommandCategoryEntity(
                id = createdId,
                titleFa = rawCatTitle.trim(),
                subtitleFa = "واردشده از فایل",
                iconKey = "terminal",
                accentHex = 0xFF0A84FF,
                sortOrder = 100 + parsedCats.size,
                isCustom = true,
                updatedAt = now
            )
            return createdId
        }
        return rawCatId.ifBlank {
            existingCategories.firstOrNull()?.id ?: run {
                val fallbackId = "custom_cat_imported"
                if (parsedCats.none { it.id == fallbackId }) {
                    parsedCats += CommandCategoryEntity(
                        id = fallbackId,
                        titleFa = "دستورات واردشده",
                        subtitleFa = "",
                        iconKey = "terminal",
                        accentHex = 0xFF0A84FF,
                        sortOrder = 100,
                        isCustom = true,
                        updatedAt = now
                    )
                }
                fallbackId
            }
        }
    }

    suspend fun applyCommandsImport(
        dao: CommandDao,
        staged: StagedCommandsImport,
        resolutionsByKey: Map<String, ImportConflictResolution>
    ): WorkspaceImportApplySummary {
        val existingCatIds = dao.getAllCategoriesOnce().map { it.id }.toSet()
        val catsToInsert = staged.categories.filter { it.id !in existingCatIds }
        if (catsToInsert.isNotEmpty()) {
            dao.upsertCategories(catsToInsert)
        }

        val existingMap = dao.getAllCommandsOnce().associateBy { it.id }
        val dupIndexToKey = staged.duplicateKeyToExistingId
        val toWrite = mutableListOf<CommandItemEntity>()
        var inserted = 0
        var replaced = 0
        var merged = 0
        var skipped = 0

        staged.commands.forEachIndexed { idx, inc ->
            val key = "cmd_${idx}_${inc.id}"
            val existingId = dupIndexToKey[key]
            val existing = existingId?.let { existingMap[it] }
            if (existing == null) {
                toWrite += inc
                inserted++
            } else {
                when (resolutionsByKey[key] ?: ImportConflictResolution.SKIP) {
                    ImportConflictResolution.SKIP -> skipped++
                    ImportConflictResolution.REPLACE -> {
                        toWrite += inc.copy(
                            id = existing.id,
                            copyCount = existing.copyCount,
                            lastCopiedAt = existing.lastCopiedAt
                        )
                        replaced++
                    }
                    ImportConflictResolution.MERGE -> {
                        toWrite += existing.copy(
                            titleFa = inc.titleFa.ifBlank { existing.titleFa },
                            command = inc.command.ifBlank { existing.command },
                            descriptionFa = mergeText(existing.descriptionFa, inc.descriptionFa),
                            notesFa = mergeText(existing.notesFa, inc.notesFa),
                            isFavorite = existing.isFavorite || inc.isFavorite,
                            updatedAt = System.currentTimeMillis()
                        )
                        merged++
                    }
                }
            }
        }
        if (toWrite.isNotEmpty()) dao.upsertCommands(toWrite)
        return WorkspaceImportApplySummary(inserted, replaced, merged, skipped)
    }
    // endregion

    // region Notes Export / Stage / Apply (Preserving followUpsJson)
    fun exportNotesCsv(notes: List<NoteEntity>): String {
        val headers = listOf(
            "id", "title", "content", "tag", "isPinned", "isCompleted",
            "linkedCategoryId", "linkedCommandId", "followUpsJson"
        )
        val rows = notes.map { note ->
            listOf(
                note.id,
                note.title,
                note.content,
                note.tag,
                note.isPinned.toString(),
                note.isCompleted.toString(),
                note.linkedCategoryId.orEmpty(),
                note.linkedCommandId.orEmpty(),
                note.followUpsJson
            )
        }
        return CsvVaultParser.formatCsvDocument(headers, rows)
    }

    fun exportNotesJson(notes: List<NoteEntity>): String {
        val array = JSONArray()
        notes.forEach { n ->
            array.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("content", n.content)
                put("tag", n.tag)
                put("isPinned", n.isPinned)
                put("isCompleted", n.isCompleted)
                put("completedAtMillis", n.completedAtMillis ?: JSONObject.NULL)
                put("linkedCategoryId", n.linkedCategoryId ?: JSONObject.NULL)
                put("linkedCategoryTitleSnapshot", n.linkedCategoryTitleSnapshot)
                put("linkedCommandId", n.linkedCommandId ?: JSONObject.NULL)
                put("linkedCommandTitleSnapshot", n.linkedCommandTitleSnapshot)
                put("reminderAtMillis", n.reminderAtMillis ?: JSONObject.NULL)
                put("isReminderActive", n.isReminderActive)
                put("repeatInterval", n.repeatInterval)
                put("followUpsJson", n.followUpsJson)
                put("updatedAt", n.updatedAt)
            })
        }
        return array.toString(2)
    }

    fun stageNotesImport(
        rawText: String,
        format: ExchangeFileFormat,
        existingNotes: List<NoteEntity>
    ): Result<StagedNotesImport> {
        return runCatching {
            val now = System.currentTimeMillis()
            val parsedNotes = mutableListOf<NoteEntity>()
            if (format == ExchangeFileFormat.JSON) {
                val clean = rawText.removePrefix(CsvVaultParser.UTF8_BOM).trim()
                val arr = if (clean.startsWith("[")) {
                    JSONArray(clean)
                } else {
                    JSONObject(clean).optJSONArray("notes") ?: JSONArray()
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    val content = obj.optString("content", "")
                    if (title.isEmpty() && content.isBlank()) continue
                    val followUpsRaw = when (val fu = obj.opt("followUps")) {
                        is JSONArray -> fu.toString()
                        else -> obj.optString("followUpsJson", "[]")
                    }
                    val completed = obj.optBoolean("isCompleted", false)
                    parsedNotes += NoteEntity(
                        id = obj.optString("id", "").trim().ifBlank { "note_${UUID.randomUUID().toString().take(8)}" },
                        title = title.ifBlank { content.lineSequence().firstOrNull().orEmpty().take(40) },
                        content = content,
                        tag = obj.optString("tag", "").trim(),
                        linkedCategoryId = obj.optString("linkedCategoryId", "").takeIf { it.isNotBlank() && it != "null" },
                        linkedCategoryTitleSnapshot = obj.optString("linkedCategoryTitleSnapshot", ""),
                        linkedCommandId = obj.optString("linkedCommandId", "").takeIf { it.isNotBlank() && it != "null" },
                        linkedCommandTitleSnapshot = obj.optString("linkedCommandTitleSnapshot", ""),
                        isPinned = obj.optBoolean("isPinned", false),
                        updatedAt = obj.optLong("updatedAt", now).takeIf { it > 0L } ?: now,
                        reminderAtMillis = if (obj.isNull("reminderAtMillis")) null else obj.optLong("reminderAtMillis").takeIf { it > 0L },
                        isReminderActive = obj.optBoolean("isReminderActive", false),
                        repeatInterval = NoteRepeatInterval.normalize(obj.optString("repeatInterval", NoteRepeatInterval.NONE)),
                        isCompleted = completed,
                        completedAtMillis = if (completed && !obj.isNull("completedAtMillis")) obj.optLong("completedAtMillis").takeIf { it > 0L } else null,
                        followUpsJson = NoteFollowUpCodec.encode(NoteFollowUpCodec.decode(followUpsRaw))
                    )
                }
            } else {
                val table = CsvVaultParser.parseText(rawText).getOrThrow()
                val headerIndex = indexHeaders(table.headers)
                table.rows.forEach { row ->
                    val title = cell(row, headerIndex, listOf("title", "عنوان")).trim()
                    val content = cell(row, headerIndex, listOf("content", "body", "متن", "یادداشت"))
                    if (title.isEmpty() && content.isBlank()) return@forEach
                    val followUpsRaw = cell(row, headerIndex, listOf("followupsjson", "followups", "پیگیری"))
                    parsedNotes += NoteEntity(
                        id = cell(row, headerIndex, listOf("id")).trim().ifBlank { "note_${UUID.randomUUID().toString().take(8)}" },
                        title = title.ifBlank { content.lineSequence().firstOrNull().orEmpty().take(40) },
                        content = content,
                        tag = cell(row, headerIndex, listOf("tag", "برچسب")).trim(),
                        linkedCategoryId = cell(row, headerIndex, listOf("linkedcategoryid")).trim().takeIf { it.isNotEmpty() },
                        linkedCommandId = cell(row, headerIndex, listOf("linkedcommandid")).trim().takeIf { it.isNotEmpty() },
                        isPinned = cell(row, headerIndex, listOf("ispinned")).equals("true", ignoreCase = true),
                        updatedAt = now,
                        isCompleted = cell(row, headerIndex, listOf("iscompleted")).equals("true", ignoreCase = true),
                        followUpsJson = NoteFollowUpCodec.encode(NoteFollowUpCodec.decode(followUpsRaw))
                    )
                }
            }

            if (parsedNotes.isEmpty()) {
                throw IllegalArgumentException("هیچ یادداشت معتبری در فایل یافت نشد.")
            }

            val existingById = existingNotes.associateBy { it.id }
            val existingByTitleTag = existingNotes.associateBy {
                "${GlobalSearchEngine.normalizeForSearch(it.title)}|${GlobalSearchEngine.normalizeForSearch(it.tag)}"
            }
            val duplicates = mutableListOf<ImportDuplicatePreviewItem>()
            val dupMap = LinkedHashMap<String, String>()
            parsedNotes.forEachIndexed { idx, inc ->
                val byId = existingById[inc.id]
                val byTitleTag = existingByTitleTag["${GlobalSearchEngine.normalizeForSearch(inc.title)}|${GlobalSearchEngine.normalizeForSearch(inc.tag)}"]
                    ?.takeIf { inc.title.isNotBlank() }
                val matched = byId ?: byTitleTag
                if (matched != null) {
                    val key = "note_${idx}_${inc.id}"
                    dupMap[key] = matched.id
                    duplicates += ImportDuplicatePreviewItem(
                        key = key,
                        incomingTitle = inc.title,
                        existingTitle = matched.title,
                        reasonFa = if (byId != null) "شناسه یکسان" else "عنوان و برچسب مشابه"
                    )
                }
            }
            StagedNotesImport(parsedNotes, duplicates, dupMap)
        }
    }

    suspend fun applyNotesImport(
        dao: CommandDao,
        staged: StagedNotesImport,
        resolutionsByKey: Map<String, ImportConflictResolution>
    ): WorkspaceImportApplySummary {
        val existingMap = dao.getAllNotesOnce().associateBy { it.id }
        val toWrite = mutableListOf<NoteEntity>()
        var inserted = 0
        var replaced = 0
        var merged = 0
        var skipped = 0

        staged.notes.forEachIndexed { idx, inc ->
            val key = "note_${idx}_${inc.id}"
            val existing = staged.duplicateKeyToExistingId[key]?.let { existingMap[it] }
            if (existing == null) {
                toWrite += inc
                inserted++
            } else {
                when (resolutionsByKey[key] ?: ImportConflictResolution.SKIP) {
                    ImportConflictResolution.SKIP -> skipped++
                    ImportConflictResolution.REPLACE -> {
                        toWrite += inc.copy(id = existing.id)
                        replaced++
                    }
                    ImportConflictResolution.MERGE -> {
                        val combinedFollowUps = NoteFollowUpCodec.encode(
                            NoteFollowUpCodec.decode(existing.followUpsJson) +
                                NoteFollowUpCodec.decode(inc.followUpsJson)
                        )
                        toWrite += existing.copy(
                            content = mergeText(existing.content, inc.content),
                            tag = existing.tag.ifBlank { inc.tag },
                            isPinned = existing.isPinned || inc.isPinned,
                            followUpsJson = combinedFollowUps,
                            updatedAt = System.currentTimeMillis()
                        )
                        merged++
                    }
                }
            }
        }
        if (toWrite.isNotEmpty()) dao.upsertNotes(toWrite)
        return WorkspaceImportApplySummary(inserted, replaced, merged, skipped)
    }
    // endregion

    // region Contacts Export / Stage / Apply
    fun exportContactsCsv(contacts: List<DirectoryContactEntity>): String {
        val headers = listOf("id", "name", "roleOrCompany", "phone", "extensionOrEmail", "tag", "notes", "isPinned")
        val rows = contacts.map { c ->
            listOf(c.id, c.name, c.roleOrCompany, c.phone, c.extensionOrEmail, c.tag, c.notes, c.isPinned.toString())
        }
        return CsvVaultParser.formatCsvDocument(headers, rows)
    }

    fun exportContactsJson(contacts: List<DirectoryContactEntity>): String {
        val array = JSONArray()
        contacts.forEach { c ->
            array.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("roleOrCompany", c.roleOrCompany)
                put("phone", c.phone)
                put("extensionOrEmail", c.extensionOrEmail)
                put("tag", c.tag)
                put("notes", c.notes)
                put("isPinned", c.isPinned)
                put("createdAt", c.createdAt)
                put("updatedAt", c.updatedAt)
            })
        }
        return array.toString(2)
    }

    fun stageContactsImport(
        rawText: String,
        format: ExchangeFileFormat,
        existingContacts: List<DirectoryContactEntity>
    ): Result<StagedContactsImport> {
        return runCatching {
            val now = System.currentTimeMillis()
            val parsed = mutableListOf<DirectoryContactEntity>()
            if (format == ExchangeFileFormat.JSON) {
                val clean = rawText.removePrefix(CsvVaultParser.UTF8_BOM).trim()
                val arr = if (clean.startsWith("[")) JSONArray(clean) else JSONObject(clean).optJSONArray("contacts") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    parsed += DirectoryContactEntity(
                        id = obj.optString("id", "").trim().ifBlank { "contact_${UUID.randomUUID().toString().take(8)}" },
                        name = name,
                        roleOrCompany = obj.optString("roleOrCompany", "").trim(),
                        phone = obj.optString("phone", "").trim(),
                        extensionOrEmail = obj.optString("extensionOrEmail", "").trim(),
                        notes = obj.optString("notes", "").trim(),
                        tag = obj.optString("tag", "").trim(),
                        isPinned = obj.optBoolean("isPinned", false),
                        createdAt = obj.optLong("createdAt", now).takeIf { it > 0L } ?: now,
                        updatedAt = now
                    )
                }
            } else {
                val table = CsvVaultParser.parseText(rawText).getOrThrow()
                val headerIndex = indexHeaders(table.headers)
                table.rows.forEach { row ->
                    val name = cell(row, headerIndex, listOf("name", "نام", "نام پشتیبان", "نام مخاطب")).trim()
                    if (name.isEmpty()) return@forEach
                    parsed += DirectoryContactEntity(
                        id = cell(row, headerIndex, listOf("id")).trim().ifBlank { "contact_${UUID.randomUUID().toString().take(8)}" },
                        name = name,
                        roleOrCompany = cell(row, headerIndex, listOf("roleorcompany", "role", "company", "سمت", "شرکت")).trim(),
                        phone = cell(row, headerIndex, listOf("phone", "mobile", "تلفن", "شماره")).trim(),
                        extensionOrEmail = cell(row, headerIndex, listOf("extensionoremail", "email", "extension", "ایمیل", "داخلی")).trim(),
                        tag = cell(row, headerIndex, listOf("tag", "برچسب")).trim(),
                        notes = cell(row, headerIndex, listOf("notes", "note", "توضیحات")).trim(),
                        isPinned = cell(row, headerIndex, listOf("ispinned")).equals("true", ignoreCase = true),
                        createdAt = now,
                        updatedAt = now
                    )
                }
            }

            if (parsed.isEmpty()) {
                throw IllegalArgumentException("هیچ پشتیبان معتبری در فایل یافت نشد.")
            }

            val existingById = existingContacts.associateBy { it.id }
            val existingByNamePhone = existingContacts.associateBy {
                "${GlobalSearchEngine.normalizeForSearch(it.name)}|${GlobalSearchEngine.normalizeForSearch(it.phone)}"
            }
            val duplicates = mutableListOf<ImportDuplicatePreviewItem>()
            val dupMap = LinkedHashMap<String, String>()
            parsed.forEachIndexed { idx, inc ->
                val byId = existingById[inc.id]
                val byNamePhone = existingByNamePhone["${GlobalSearchEngine.normalizeForSearch(inc.name)}|${GlobalSearchEngine.normalizeForSearch(inc.phone)}"]
                val matched = byId ?: byNamePhone
                if (matched != null) {
                    val key = "contact_${idx}_${inc.id}"
                    dupMap[key] = matched.id
                    duplicates += ImportDuplicatePreviewItem(
                        key = key,
                        incomingTitle = inc.name,
                        existingTitle = matched.name,
                        reasonFa = if (byId != null) "شناسه یکسان" else "نام و شماره تماس تکراری"
                    )
                }
            }
            StagedContactsImport(parsed, duplicates, dupMap)
        }
    }

    suspend fun applyContactsImport(
        dao: CommandDao,
        staged: StagedContactsImport,
        resolutionsByKey: Map<String, ImportConflictResolution>
    ): WorkspaceImportApplySummary {
        val existingMap = dao.getAllDirectoryContactsOnce().associateBy { it.id }
        val toWrite = mutableListOf<DirectoryContactEntity>()
        var inserted = 0
        var replaced = 0
        var merged = 0
        var skipped = 0

        staged.contacts.forEachIndexed { idx, inc ->
            val key = "contact_${idx}_${inc.id}"
            val existing = staged.duplicateKeyToExistingId[key]?.let { existingMap[it] }
            if (existing == null) {
                toWrite += inc
                inserted++
            } else {
                when (resolutionsByKey[key] ?: ImportConflictResolution.SKIP) {
                    ImportConflictResolution.SKIP -> skipped++
                    ImportConflictResolution.REPLACE -> {
                        toWrite += inc.copy(id = existing.id, createdAt = existing.createdAt)
                        replaced++
                    }
                    ImportConflictResolution.MERGE -> {
                        toWrite += existing.copy(
                            roleOrCompany = existing.roleOrCompany.ifBlank { inc.roleOrCompany },
                            phone = existing.phone.ifBlank { inc.phone },
                            extensionOrEmail = existing.extensionOrEmail.ifBlank { inc.extensionOrEmail },
                            tag = existing.tag.ifBlank { inc.tag },
                            notes = mergeText(existing.notes, inc.notes),
                            isPinned = existing.isPinned || inc.isPinned,
                            updatedAt = System.currentTimeMillis()
                        )
                        merged++
                    }
                }
            }
        }
        if (toWrite.isNotEmpty()) dao.upsertDirectoryContacts(toWrite)
        return WorkspaceImportApplySummary(inserted, replaced, merged, skipped)
    }
    // endregion

    // region Checklists Export / Stage / Apply
    fun exportChecklistsCsv(
        checklists: List<ChecklistEntity>,
        steps: List<ChecklistStepEntity>
    ): String {
        val stepsByChecklist = steps.groupBy { it.checklistId }
        val headers = listOf("id", "title", "category", "description", "stepsJson")
        val rows = checklists.map { chk ->
            val stepsArr = JSONArray().apply {
                stepsByChecklist[chk.id].orEmpty().sortedBy { it.sortOrder }.forEach { step ->
                    put(JSONObject().apply {
                        put("id", step.id)
                        put("title", step.title)
                        put("isCompleted", step.isCompleted)
                        put("sortOrder", step.sortOrder)
                    })
                }
            }
            listOf(chk.id, chk.title, chk.category, chk.description, stepsArr.toString())
        }
        return CsvVaultParser.formatCsvDocument(headers, rows)
    }

    fun exportChecklistsJson(
        checklists: List<ChecklistEntity>,
        steps: List<ChecklistStepEntity>
    ): String {
        val stepsByChecklist = steps.groupBy { it.checklistId }
        val array = JSONArray()
        checklists.forEach { chk ->
            val stepsArr = JSONArray().apply {
                stepsByChecklist[chk.id].orEmpty().sortedBy { it.sortOrder }.forEach { step ->
                    put(JSONObject().apply {
                        put("id", step.id)
                        put("title", step.title)
                        put("isCompleted", step.isCompleted)
                        put("sortOrder", step.sortOrder)
                    })
                }
            }
            array.put(JSONObject().apply {
                put("id", chk.id)
                put("title", chk.title)
                put("category", chk.category)
                put("description", chk.description)
                put("steps", stepsArr)
                put("createdAt", chk.createdAt)
                put("updatedAt", chk.updatedAt)
            })
        }
        return array.toString(2)
    }

    fun stageChecklistsImport(
        rawText: String,
        format: ExchangeFileFormat,
        existingChecklists: List<ChecklistEntity>
    ): Result<StagedChecklistsImport> {
        return runCatching {
            val now = System.currentTimeMillis()
            val staged = mutableListOf<StagedChecklistWithSteps>()

            if (format == ExchangeFileFormat.JSON) {
                val clean = rawText.removePrefix(CsvVaultParser.UTF8_BOM).trim()
                val arr = if (clean.startsWith("[")) JSONArray(clean) else JSONObject(clean).optJSONArray("checklists") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val chkId = obj.optString("id", "").trim().ifBlank { "chk_${UUID.randomUUID().toString().take(8)}" }
                    val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                    val steps = parseStepsJsonArray(chkId, stepsArr)
                    staged += StagedChecklistWithSteps(
                        checklist = ChecklistEntity(
                            id = chkId,
                            title = title,
                            category = obj.optString("category", "").trim(),
                            description = obj.optString("description", "").trim(),
                            createdAt = obj.optLong("createdAt", now).takeIf { it > 0L } ?: now,
                            updatedAt = now
                        ),
                        steps = steps
                    )
                }
            } else {
                val table = CsvVaultParser.parseText(rawText).getOrThrow()
                val headerIndex = indexHeaders(table.headers)
                table.rows.forEach { row ->
                    val title = cell(row, headerIndex, listOf("title", "عنوان")).trim()
                    if (title.isEmpty()) return@forEach
                    val chkId = cell(row, headerIndex, listOf("id")).trim().ifBlank { "chk_${UUID.randomUUID().toString().take(8)}" }
                    val rawSteps = cell(row, headerIndex, listOf("stepsjson", "steps", "مراحل")).trim()
                    val steps = if (rawSteps.startsWith("[")) {
                        runCatching { parseStepsJsonArray(chkId, JSONArray(rawSteps)) }.getOrDefault(emptyList())
                    } else {
                        rawSteps.split('|', '\n')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .mapIndexed { idx, stepTitle ->
                                ChecklistStepEntity(
                                    id = "step_${UUID.randomUUID().toString().take(8)}",
                                    checklistId = chkId,
                                    title = stepTitle,
                                    isCompleted = false,
                                    sortOrder = idx
                                )
                            }
                    }
                    staged += StagedChecklistWithSteps(
                        checklist = ChecklistEntity(
                            id = chkId,
                            title = title,
                            category = cell(row, headerIndex, listOf("category", "دسته‌بندی")).trim(),
                            description = cell(row, headerIndex, listOf("description", "توضیحات")).trim(),
                            createdAt = now,
                            updatedAt = now
                        ),
                        steps = steps
                    )
                }
            }

            if (staged.isEmpty()) {
                throw IllegalArgumentException("هیچ چک‌لیست معتبری در فایل یافت نشد.")
            }

            val existingById = existingChecklists.associateBy { it.id }
            val existingByTitleCat = existingChecklists.associateBy {
                "${GlobalSearchEngine.normalizeForSearch(it.title)}|${GlobalSearchEngine.normalizeForSearch(it.category)}"
            }
            val duplicates = mutableListOf<ImportDuplicatePreviewItem>()
            val dupMap = LinkedHashMap<String, String>()
            staged.forEachIndexed { idx, item ->
                val byId = existingById[item.checklist.id]
                val byTitleCat = existingByTitleCat["${GlobalSearchEngine.normalizeForSearch(item.checklist.title)}|${GlobalSearchEngine.normalizeForSearch(item.checklist.category)}"]
                val matched = byId ?: byTitleCat
                if (matched != null) {
                    val key = "chk_${idx}_${item.checklist.id}"
                    dupMap[key] = matched.id
                    duplicates += ImportDuplicatePreviewItem(
                        key = key,
                        incomingTitle = item.checklist.title,
                        existingTitle = matched.title,
                        reasonFa = if (byId != null) "شناسه یکسان" else "عنوان و دسته‌بندی تکراری"
                    )
                }
            }
            StagedChecklistsImport(staged, duplicates, dupMap)
        }
    }

    private fun parseStepsJsonArray(checklistId: String, arr: JSONArray): List<ChecklistStepEntity> {
        val list = mutableListOf<ChecklistStepEntity>()
        for (j in 0 until arr.length()) {
            val stepObj = arr.optJSONObject(j) ?: continue
            val stepTitle = stepObj.optString("title", "").trim()
            if (stepTitle.isEmpty()) continue
            list += ChecklistStepEntity(
                id = stepObj.optString("id", "").trim().ifBlank { "step_${UUID.randomUUID().toString().take(8)}" },
                checklistId = checklistId,
                title = stepTitle,
                isCompleted = stepObj.optBoolean("isCompleted", false),
                sortOrder = stepObj.optInt("sortOrder", j)
            )
        }
        return list
    }

    suspend fun applyChecklistsImport(
        dao: CommandDao,
        staged: StagedChecklistsImport,
        resolutionsByKey: Map<String, ImportConflictResolution>
    ): WorkspaceImportApplySummary {
        val existingMap = dao.getAllChecklistsOnce().associateBy { it.id }
        val existingStepsByChecklist = dao.getAllChecklistStepsOnce().groupBy { it.checklistId }
        var inserted = 0
        var replaced = 0
        var merged = 0
        var skipped = 0

        staged.items.forEachIndexed { idx, item ->
            val key = "chk_${idx}_${item.checklist.id}"
            val existing = staged.duplicateKeyToExistingId[key]?.let { existingMap[it] }
            if (existing == null) {
                dao.saveChecklistWithSteps(item.checklist, item.steps)
                inserted++
            } else {
                when (resolutionsByKey[key] ?: ImportConflictResolution.SKIP) {
                    ImportConflictResolution.SKIP -> skipped++
                    ImportConflictResolution.REPLACE -> {
                        val updatedSteps = item.steps.mapIndexed { sIdx, st ->
                            st.copy(checklistId = existing.id, sortOrder = sIdx)
                        }
                        dao.saveChecklistWithSteps(
                            item.checklist.copy(
                                id = existing.id,
                                createdAt = existing.createdAt,
                                attachmentsJson = existing.attachmentsJson
                            ),
                            updatedSteps
                        )
                        replaced++
                    }
                    ImportConflictResolution.MERGE -> {
                        val curSteps = existingStepsByChecklist[existing.id].orEmpty()
                        val seenTitles = curSteps.map { GlobalSearchEngine.normalizeForSearch(it.title) }.toMutableSet()
                        val extraSteps = item.steps
                            .filter { seenTitles.add(GlobalSearchEngine.normalizeForSearch(it.title)) }
                            .mapIndexed { extraIdx, st ->
                                st.copy(
                                    id = "step_${UUID.randomUUID().toString().take(8)}",
                                    checklistId = existing.id,
                                    sortOrder = curSteps.size + extraIdx
                                )
                            }
                        dao.saveChecklistWithSteps(
                            existing.copy(
                                description = mergeText(existing.description, item.checklist.description),
                                updatedAt = System.currentTimeMillis()
                            ),
                            curSteps + extraSteps
                        )
                        merged++
                    }
                }
            }
        }
        return WorkspaceImportApplySummary(inserted, replaced, merged, skipped)
    }
    // endregion

    // region Vault Export (CSV / JSON / Encrypted) & Duplicate Detection
    fun buildVaultPlainCsv(
        entries: List<VaultEntryEntity>,
        decryptPairs: (VaultEntryEntity) -> Result<List<VaultCredentialPair>>
    ): Result<String> {
        return runCatching {
            val headers = listOf("title", "category", "url", "username", "password", "notes")
            val rows = entries.map { entry ->
                val ips = VaultEntryCodec.extractIps(entry)
                val pairs = decryptPairs(entry).getOrThrow()
                val primaryPair = pairs.firstOrNull()
                val extraPairsNote = if (pairs.size > 1) {
                    pairs.drop(1).joinToString("\n") { p -> "کاربر اضافی: ${p.username} | رمز: ${p.password}" }
                } else ""
                val fullNotes = mergeText(entry.notes, extraPairsNote)
                listOf(
                    entry.title,
                    entry.category,
                    ips.joinToString(" | "),
                    primaryPair?.username ?: entry.username,
                    primaryPair?.password.orEmpty(),
                    fullNotes
                )
            }
            CsvVaultParser.formatCsvDocument(headers, rows)
        }
    }

    fun buildVaultPlainJson(
        entries: List<VaultEntryEntity>,
        decryptPairs: (VaultEntryEntity) -> Result<List<VaultCredentialPair>>
    ): Result<String> {
        return runCatching {
            val array = JSONArray()
            entries.forEach { entry ->
                val ips = VaultEntryCodec.extractIps(entry)
                val pairs = decryptPairs(entry).getOrThrow()
                val primaryPair = pairs.firstOrNull()
                val extraPairsNote = if (pairs.size > 1) {
                    pairs.drop(1).joinToString("\n") { p -> "کاربر اضافی: ${p.username} | رمز: ${p.password}" }
                } else ""
                array.put(JSONObject().apply {
                    put("title", entry.title)
                    put("category", entry.category)
                    put("url", ips.joinToString(" | "))
                    put("username", primaryPair?.username ?: entry.username)
                    put("password", primaryPair?.password.orEmpty())
                    put("notes", mergeText(entry.notes, extraPairsNote))
                })
            }
            array.toString(2)
        }
    }

    fun buildVaultEncryptedExport(
        entries: List<VaultEntryEntity>,
        decryptPairs: (VaultEntryEntity) -> Result<List<VaultCredentialPair>>,
        passphrase: String,
        moshi: Moshi = UpdateApi.createMoshi()
    ): Result<String> {
        return runCatching {
            BackupCrypto.validateCreationPassphrase(passphrase).getOrThrow()
            val plainJson = buildVaultPlainJson(entries, decryptPairs).getOrThrow()
            val envelope = VaultCrypto.encryptPayloadWithMasterPassword(plainJson, passphrase).getOrThrow()
            moshi.adapter(VaultEncryptedEnvelopeDto::class.java).indent("  ").toJson(envelope)
        }
    }

    fun decryptVaultEncryptedExport(
        rawJson: String,
        passphrase: String,
        moshi: Moshi = UpdateApi.createMoshi()
    ): Result<JsonVaultParseResult> {
        return runCatching {
            val envelope = moshi.adapter(VaultEncryptedEnvelopeDto::class.java).fromJson(rawJson)
                ?: throw IllegalArgumentException("ساختار فایل خزانه رمزنگاری‌شده معتبر نیست.")
            val plainJson = VaultCrypto.decryptPayloadWithMasterPassword(envelope, passphrase).getOrThrow()
            JsonVaultParser.parseText(plainJson).getOrThrow()
        }
    }

    fun prepareVaultRowsWithDuplicates(
        rows: List<MappedCsvVaultRow>,
        existingEntries: List<VaultEntryEntity>
    ): List<VaultImportPreparedRow> {
        return rows.mapIndexed { idx, row ->
            val effectiveIps = row.effectiveIps
            val effectivePairs = row.effectiveCredentialPairs
            val combinedHost = if (effectiveIps.isNotEmpty()) effectiveIps.joinToString(" | ") else row.host.trim()
            val matched = findMatchingVaultEntry(
                title = row.title,
                host = combinedHost,
                username = row.username,
                existingEntries = existingEntries,
                usernames = effectivePairs.map { it.username }
            )
            VaultImportPreparedRow(
                key = "vault_row_$idx",
                title = row.title.trim(),
                category = row.category.trim(),
                host = combinedHost,
                username = row.username.trim().ifBlank { effectivePairs.firstOrNull()?.username.orEmpty() },
                password = row.password.ifEmpty { effectivePairs.firstOrNull()?.password.orEmpty() },
                notes = row.notes.trim(),
                matchedExistingId = matched?.first?.id,
                matchedExistingTitle = matched?.first?.title,
                duplicateReasonFa = matched?.second,
                resolution = ImportConflictResolution.SKIP,
                deviceId = row.deviceId,
                credentialPairs = effectivePairs,
                ips = effectiveIps,
                deviceEntry = row.deviceEntry,
                preserveDuplicatePasswords = row.preserveDuplicatePasswords
            )
        }
    }

    fun prepareVaultJsonWithDuplicates(
        items: List<JsonVaultItem>,
        existingEntries: List<VaultEntryEntity>
    ): List<VaultImportPreparedRow> {
        return items.mapIndexed { idx, item ->
            val matched = findMatchingVaultEntry(item.title, item.url, item.username, existingEntries)
            VaultImportPreparedRow(
                key = "vault_json_$idx",
                title = item.title.trim(),
                category = item.category.trim(),
                host = item.url.trim(),
                username = item.username.trim(),
                password = item.password,
                notes = item.notes.trim(),
                matchedExistingId = matched?.first?.id,
                matchedExistingTitle = matched?.first?.title,
                duplicateReasonFa = matched?.second,
                resolution = ImportConflictResolution.SKIP
            )
        }
    }

    private fun findMatchingVaultEntry(
        title: String,
        host: String,
        username: String,
        existingEntries: List<VaultEntryEntity>,
        usernames: List<String> = listOfNotNull(username.takeIf { it.isNotBlank() })
    ): Pair<VaultEntryEntity, String>? {
        val normTitle = VaultEntryCodec.normalizeTitleForMatch(title)
        val incHosts = host.split(Regex("[|,;\\n\\r]+"))
            .mapNotNull { CompanionCompat.normalizeHostOrNull(it) }
            .distinct()
        val normUsers = (usernames + username)
            .map { GlobalSearchEngine.normalizeForSearch(it) }
            .filter { it.isNotEmpty() }
            .distinct()

        for (existing in existingEntries) {
            val exTitle = VaultEntryCodec.normalizeTitleForMatch(existing.title)
            val exHosts = VaultEntryCodec.extractIps(existing)
                .mapNotNull { CompanionCompat.normalizeHostOrNull(it) }
                .toSet()
            val exUsers = VaultEntryCodec.extractCredentialMetas(existing)
                .map { GlobalSearchEngine.normalizeForSearch(it.username) }

            val hasSharedHost = incHosts.isNotEmpty() && incHosts.any { it in exHosts }
            val sameHostAndUser = hasSharedHost && normUsers.isNotEmpty() && exUsers.any { it in normUsers }
            if (sameHostAndUser) return existing to "آدرس و نام کاربری یکسان"

            val sameTitleAndUser = normTitle.isNotEmpty() && exTitle == normTitle &&
                (normUsers.isEmpty() || exUsers.any { it in normUsers })
            if (sameTitleAndUser) return existing to "عنوان مشابه در خزانه"

            if (hasSharedHost) return existing to "آدرس / IP مشترک"

            if (normTitle.isNotEmpty() && exTitle == normTitle) {
                return existing to "عنوان مشابه در خزانه"
            }
        }
        return null
    }
    // endregion

    private fun indexHeaders(headers: List<String>): Map<String, Int> {
        val map = LinkedHashMap<String, Int>()
        headers.forEachIndexed { idx, h ->
            val norm = GlobalSearchEngine.normalizeForSearch(h)
                .replace(" ", "")
                .replace("_", "")
                .replace("-", "")
            if (norm.isNotEmpty() && norm !in map) {
                map[norm] = idx
            }
        }
        return map
    }

    private fun cell(row: List<String>, headerIndex: Map<String, Int>, candidates: List<String>): String {
        for (c in candidates) {
            val norm = GlobalSearchEngine.normalizeForSearch(c)
                .replace(" ", "")
                .replace("_", "")
                .replace("-", "")
            val idx = headerIndex[norm]
            if (idx != null) return row.getOrNull(idx).orEmpty()
        }
        return ""
    }

    private fun mergeText(existing: String, incoming: String): String {
        val a = existing.trim()
        val b = incoming.trim()
        return when {
            a.isEmpty() -> b
            b.isEmpty() -> a
            a == b || a.contains(b) -> a
            b.contains(a) -> b
            else -> "$a\n$b"
        }
    }
}

private object CompanionCompat {
    fun normalizeHostOrNull(raw: String): String? =
        VaultEntryCodec.normalizeHostOrIpForMatch(raw).takeIf { it.isNotEmpty() }
}

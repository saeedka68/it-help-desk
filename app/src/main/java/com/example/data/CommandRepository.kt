package com.example.data

import android.util.Base64
import com.example.BuildConfig
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.ChangelogRepository
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDao
import com.example.data.local.CommandItemEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.ParameterProfileEntity
import com.example.data.local.SavedAttachmentFile
import com.example.data.local.SeedCatalog
import com.example.data.local.TokenCrypto
import com.example.data.remote.CatalogExportBundleDto
import com.example.data.remote.GitHubPutContentRequestDto
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.RemoteCategoryDto
import com.example.data.remote.RemoteCommandDto
import com.example.data.remote.RemoteManifestDto
import com.example.data.remote.UpdateApi
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

sealed class OnlineUpdateResult {
    data class UpdateAvailable(
        val manifest: RemoteManifestDto,
        val hasNewCatalog: Boolean,
        val hasNewAppBinary: Boolean
    ) : OnlineUpdateResult() {
        fun versionKey(): String {
            val appPart = if (hasNewAppBinary) {
                "${manifest.latestAppVersionCode}:${manifest.latestAppVersionName.trim()}"
            } else {
                "none"
            }
            val catPart = if (hasNewCatalog) {
                manifest.catalogVersion.trim()
            } else {
                "none"
            }
            return "app=$appPart|cat=$catPart"
        }
    }

    data class UpToDate(val currentVersion: String) : OnlineUpdateResult()
    data class Error(val messageFa: String) : OnlineUpdateResult()
}

sealed class GitHubPushResult {
    data class Success(
        val catalogVersion: String,
        val fileSha: String,
        val messageFa: String
    ) : GitHubPushResult()

    data class Conflict(
        val remoteSha: String,
        val messageFa: String
    ) : GitHubPushResult()

    data class Error(val messageFa: String) : GitHubPushResult()
}

sealed class GitHubPullResult {
    data class AlreadyUpToDate(
        val sha: String,
        val catalogVersion: String,
        val hasPendingLocalChanges: Boolean
    ) : GitHubPullResult()

    data class Updated(
        val sha: String,
        val catalogVersion: String,
        val categoriesCount: Int,
        val commandsCount: Int,
        val hasNewAppBinary: Boolean,
        val manifest: RemoteManifestDto
    ) : GitHubPullResult()

    data class Error(
        val messageFa: String,
        val rolledBack: Boolean = false
    ) : GitHubPullResult()
}

sealed class GitHubTwoWaySyncResult {
    data class AlreadySynced(
        val sha: String,
        val catalogVersion: String,
        val messageFa: String
    ) : GitHubTwoWaySyncResult()

    data class Synced(
        val directionFa: String,
        val sha: String,
        val catalogVersion: String,
        val messageFa: String
    ) : GitHubTwoWaySyncResult()

    data class Conflict(
        val remoteSha: String,
        val messageFa: String
    ) : GitHubTwoWaySyncResult()

    data class Error(
        val messageFa: String,
        val rolledBack: Boolean = false
    ) : GitHubTwoWaySyncResult()
}

class CommandRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences,
    private val updateApi: UpdateApi = UpdateApi.create(),
    private val moshi: Moshi = UpdateApi.createMoshi(),
    private val gitHubSyncApi: GitHubSyncApi = GitHubSyncApi.create(moshi),
    private val snapshotStorage: CatalogSnapshotStorage? = null,
    private val tokenDecryptor: (String) -> String = { TokenCrypto.decrypt(it) }
) {
    private val gitHubSyncMutex = Mutex()

    val categoriesFlow: Flow<List<CommandCategoryEntity>> = dao.observeCategories()
    val commandsFlow: Flow<List<CommandItemEntity>> = dao.observeAllCommands()
    val attachmentsFlow: Flow<List<AttachmentEntity>> = dao.observeAllAttachments()
    val notesFlow: Flow<List<NoteEntity>> = dao.observeAllNotes()
    val parameterProfilesFlow: Flow<List<ParameterProfileEntity>> = dao.observeAllParameterProfiles()
    val settingsFlow: Flow<AppSettings> = preferences.settingsFlow

    suspend fun ensureSeeded() {
        withContext(Dispatchers.IO) {
            val hasData = dao.getCategoryCount() > 0 || dao.getCommandCount() > 0
            val alreadySeeded = preferences.isCatalogStarterSeeded()
            if (!hasData && !alreadySeeded) {
                dao.upsertCategories(SeedCatalog.categories)
                dao.upsertCommands(SeedCatalog.commands)
                preferences.markCatalogStarterSeeded()
            } else if (hasData && !alreadySeeded) {
                preferences.markCatalogStarterSeeded()
            }
        }
    }

    suspend fun toggleFavorite(commandId: String, current: Boolean) {
        withContext(Dispatchers.IO) {
            dao.setFavorite(commandId, !current)
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    suspend fun markCommandCopied(commandId: String) {
        withContext(Dispatchers.IO) {
            dao.markCopied(commandId, System.currentTimeMillis())
        }
    }

    suspend fun saveCommand(
        existingId: String?,
        categoryId: String,
        titleFa: String,
        command: String,
        descriptionFa: String,
        notesFa: String,
        requiresAdmin: Boolean,
        shellType: String = "PowerShell"
    ): String {
        return withContext(Dispatchers.IO) {
            val existing = existingId?.let { dao.getCommandById(it) }
            val normalizedShell = shellType.trim().ifBlank { "Terminal" }
            val normalizedCommand = command
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .trim('\n')
            val entity = if (existing != null) {
                existing.copy(
                    categoryId = categoryId,
                    titleFa = titleFa.trim(),
                    command = normalizedCommand,
                    descriptionFa = descriptionFa.trim(),
                    notesFa = notesFa.trim(),
                    shellType = normalizedShell,
                    requiresAdmin = requiresAdmin,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                val count = dao.getCommandCount()
                CommandItemEntity(
                    id = "custom_cmd_${UUID.randomUUID().toString().take(8)}",
                    categoryId = categoryId,
                    command = normalizedCommand,
                    titleFa = titleFa.trim(),
                    descriptionFa = descriptionFa.trim(),
                    notesFa = notesFa.trim(),
                    shellType = normalizedShell,
                    requiresAdmin = requiresAdmin,
                    isCustom = true,
                    sortOrder = 1000 + count,
                    updatedAt = System.currentTimeMillis()
                )
            }
            dao.upsertCommand(entity)
            preferences.markLocalChangesPending(true)
            preferences.markSelectiveSyncChangesPending(true)
            entity.id
        }
    }

    suspend fun deleteCommand(commandId: String) {
        withContext(Dispatchers.IO) {
            val attached = dao.getAttachmentsForCommandOnce(commandId)
            attached.forEach { AttachmentStorage.deleteLocalFile(it.localPath) }
            dao.deleteAttachmentsForCommand(commandId)
            dao.deleteCommandById(commandId)
            preferences.markLocalChangesPending(true)
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    suspend fun saveAttachment(
        commandId: String,
        savedFile: SavedAttachmentFile,
        captionFa: String = ""
    ) {
        withContext(Dispatchers.IO) {
            dao.upsertAttachment(
                AttachmentEntity(
                    id = savedFile.id,
                    commandId = commandId,
                    fileName = savedFile.fileName,
                    mimeType = savedFile.mimeType,
                    localPath = savedFile.localPath,
                    sizeBytes = savedFile.sizeBytes,
                    isImage = savedFile.isImage,
                    captionFa = captionFa.trim(),
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteAttachment(attachmentId: String) {
        withContext(Dispatchers.IO) {
            val existing = dao.getAttachmentById(attachmentId)
            if (existing != null) {
                AttachmentStorage.deleteLocalFile(existing.localPath)
                dao.deleteAttachmentById(attachmentId)
            }
        }
    }

    suspend fun saveCategory(
        existingId: String?,
        titleFa: String,
        subtitleFa: String,
        iconKey: String,
        accentHex: Long
    ): String {
        return withContext(Dispatchers.IO) {
            val existing = existingId?.let { dao.getCategoryById(it) }
            val entity = if (existing != null) {
                existing.copy(
                    titleFa = titleFa.trim(),
                    subtitleFa = subtitleFa.trim(),
                    iconKey = iconKey,
                    accentHex = accentHex,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                val count = dao.getCategoryCount()
                CommandCategoryEntity(
                    id = "custom_cat_${UUID.randomUUID().toString().take(8)}",
                    titleFa = titleFa.trim(),
                    subtitleFa = subtitleFa.trim(),
                    iconKey = iconKey,
                    accentHex = accentHex,
                    sortOrder = 100 + count,
                    isCustom = true,
                    updatedAt = System.currentTimeMillis()
                )
            }
            dao.upsertCategory(entity)
            preferences.markLocalChangesPending(true)
            preferences.markSelectiveSyncChangesPending(true)
            entity.id
        }
    }

    suspend fun deleteCategory(categoryId: String) {
        withContext(Dispatchers.IO) {
            val commandsInCategory = dao.getAllCommandsOnce().filter { it.categoryId == categoryId }
            commandsInCategory.forEach { cmd ->
                val attached = dao.getAttachmentsForCommandOnce(cmd.id)
                attached.forEach { AttachmentStorage.deleteLocalFile(it.localPath) }
                dao.deleteAttachmentsForCommand(cmd.id)
            }
            dao.deleteCustomCategoryWithCommands(categoryId)
            preferences.markCatalogStarterSeeded()
            preferences.markLocalChangesPending(true)
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    suspend fun saveNote(
        existingId: String?,
        title: String,
        content: String,
        tag: String,
        linkedCategoryId: String?,
        linkedCategoryTitleSnapshot: String,
        linkedCommandId: String?,
        linkedCommandTitleSnapshot: String,
        isPinned: Boolean,
        reminderAtMillis: Long? = null,
        isReminderActive: Boolean = false,
        repeatInterval: String = NoteRepeatInterval.NONE,
        isCompleted: Boolean = false,
        completedAtMillis: Long? = null,
        followUpsJson: String = "[]"
    ): String {
        return withContext(Dispatchers.IO) {
            val cleanCatId = linkedCategoryId?.trim()?.takeIf { it.isNotEmpty() }
            val cleanCmdId = linkedCommandId?.trim()?.takeIf { it.isNotEmpty() }
            val existing = existingId?.let { dao.getNoteById(it) }
            val cleanReminderAt = reminderAtMillis?.takeIf { it > 0L }
            val cleanRepeat = if (cleanReminderAt != null) {
                NoteRepeatInterval.normalize(repeatInterval)
            } else {
                NoteRepeatInterval.NONE
            }
            val cleanActive = cleanReminderAt != null &&
                isReminderActive &&
                !(isCompleted && cleanRepeat == NoteRepeatInterval.NONE)
            val cleanCompletedAt = if (isCompleted) {
                completedAtMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
            } else {
                null
            }
            val normalizedFollowUpsJson = NoteFollowUpCodec.encode(
                NoteFollowUpCodec.decode(followUpsJson)
            )
            val entity = NoteEntity(
                id = existing?.id ?: "note_${UUID.randomUUID().toString().take(8)}",
                title = title.trim(),
                content = content.trim(),
                tag = tag.trim(),
                linkedCategoryId = cleanCatId,
                linkedCategoryTitleSnapshot = if (cleanCatId != null) linkedCategoryTitleSnapshot.trim() else "",
                linkedCommandId = cleanCmdId,
                linkedCommandTitleSnapshot = if (cleanCmdId != null) linkedCommandTitleSnapshot.trim() else "",
                isPinned = isPinned,
                updatedAt = System.currentTimeMillis(),
                reminderAtMillis = cleanReminderAt,
                isReminderActive = cleanActive,
                repeatInterval = cleanRepeat,
                isCompleted = isCompleted,
                completedAtMillis = cleanCompletedAt,
                followUpsJson = normalizedFollowUpsJson
            )
            dao.upsertNote(entity)
            preferences.markSelectiveSyncChangesPending(true)
            entity.id
        }
    }

    suspend fun updateNoteReminder(
        noteId: String,
        reminderAtMillis: Long?,
        isReminderActive: Boolean,
        repeatInterval: String
    ): NoteEntity? {
        return withContext(Dispatchers.IO) {
            val cleanReminderAt = reminderAtMillis?.takeIf { it > 0L }
            val cleanActive = cleanReminderAt != null && isReminderActive
            val cleanRepeat = if (cleanReminderAt != null) {
                NoteRepeatInterval.normalize(repeatInterval)
            } else {
                NoteRepeatInterval.NONE
            }
            dao.updateNoteReminder(
                noteId = noteId,
                reminderAtMillis = cleanReminderAt,
                isReminderActive = cleanActive,
                repeatInterval = cleanRepeat,
                updatedAt = System.currentTimeMillis()
            )
            preferences.markSelectiveSyncChangesPending(true)
            dao.getNoteById(noteId)
        }
    }

    suspend fun getNoteById(noteId: String): NoteEntity? = withContext(Dispatchers.IO) {
        dao.getNoteById(noteId)
    }

    suspend fun toggleNotePinned(noteId: String, currentPinned: Boolean) {
        withContext(Dispatchers.IO) {
            dao.setNotePinned(
                noteId = noteId,
                isPinned = !currentPinned,
                updatedAt = System.currentTimeMillis()
            )
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    suspend fun setNoteCompleted(
        note: NoteEntity,
        isCompleted: Boolean,
        completedAtMillis: Long?
    ): NoteEntity? {
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val cleanCompletedAt = if (isCompleted) {
                completedAtMillis?.takeIf { it > 0L } ?: now
            } else {
                null
            }
            dao.setNoteCompletion(
                noteId = note.id,
                isCompleted = isCompleted,
                completedAtMillis = cleanCompletedAt,
                updatedAt = now
            )
            val repeat = NoteRepeatInterval.normalize(note.repeatInterval)
            if (isCompleted && note.isReminderActive && repeat == NoteRepeatInterval.NONE) {
                dao.updateNoteReminder(
                    noteId = note.id,
                    reminderAtMillis = note.reminderAtMillis,
                    isReminderActive = false,
                    repeatInterval = repeat,
                    updatedAt = now
                )
            }
            preferences.markSelectiveSyncChangesPending(true)
            dao.getNoteById(note.id)
        }
    }

    suspend fun deleteNote(noteId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteNoteById(noteId)
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    suspend fun saveParameterProfile(
        existingId: String?,
        name: String,
        commandId: String,
        valuesJson: String,
        notes: String = ""
    ): ParameterProfileEntity {
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { dao.getParameterProfileById(it) }
            val entity = ParameterProfileEntity(
                id = existing?.id ?: "param_prof_${UUID.randomUUID().toString().take(10)}",
                name = name.trim(),
                commandId = commandId.trim(),
                valuesJson = valuesJson,
                notes = notes.trim(),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            dao.upsertParameterProfile(entity)
            preferences.markSelectiveSyncChangesPending(true)
            entity
        }
    }

    suspend fun deleteParameterProfile(profileId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteParameterProfileById(profileId)
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    suspend fun setNavigationDisplayMode(mode: com.example.data.local.NavigationDisplayMode) {
        preferences.setNavigationDisplayMode(mode)
    }

    suspend fun setCompactCardDensity(compact: Boolean) {
        preferences.setCompactCardDensity(compact)
    }

    suspend fun saveManifestUrl(url: String) {
        preferences.setRemoteManifestUrl(url)
    }

    suspend fun saveGitHubSyncConfig(
        repo: String,
        branch: String,
        filePath: String,
        plainToken: String?,
        autoPushEnabled: Boolean
    ) {
        preferences.saveGitHubSyncConfig(
            repo = repo,
            branch = branch,
            filePath = filePath,
            plainToken = plainToken,
            autoPushEnabled = autoPushEnabled
        )
    }

    suspend fun setGitHubAutoPushEnabled(enabled: Boolean) {
        preferences.setGitHubAutoPushEnabled(enabled)
    }

    suspend fun clearGitHubToken() {
        preferences.clearGitHubToken()
    }

    fun hasPreSyncSnapshot(): Boolean = snapshotStorage?.hasSnapshot() == true

    suspend fun createPreSyncSnapshot(reasonFa: String): Long? {
        val storage = snapshotStorage ?: return null
        return withContext(Dispatchers.IO) {
            val categories = dao.getAllCategoriesOnce()
            val commands = dao.getAllCommandsOnce()
            val settings = preferences.settingsFlow.first()
            val timestamp = storage.saveSnapshot(
                categories = categories,
                commands = commands,
                catalogVersion = settings.catalogVersion,
                lastGitHubFileSha = settings.lastGitHubFileSha,
                hasPendingLocalChanges = settings.hasPendingLocalChanges,
                reasonFa = reasonFa
            )
            preferences.recordSnapshot(timestamp, reasonFa)
            timestamp
        }
    }

    suspend fun restoreLastSnapshot(): Result<String> {
        val storage = snapshotStorage
            ?: return Result.failure(IllegalStateException("ذخیره‌ساز بکاپ در دسترس نیست."))
        return withContext(Dispatchers.IO) {
            try {
                val restored = storage.loadSnapshot()
                    ?: return@withContext Result.failure(IllegalStateException("هیچ بکاپ خودکاری برای بازیابی یافت نشد."))
                if (restored.categories.isEmpty() && restored.commands.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("فایل بکاپ معتبر نیست یا خالی است."))
                }
                dao.restoreFromSnapshot(restored.categories, restored.commands)
                val msg = "آخرین بکاپ سالم بازیابی شد (${restored.commands.size} دستور در ${restored.categories.size} دسته)"
                preferences.restoreSnapshotSyncState(
                    catalogVersion = restored.catalogVersion,
                    lastGitHubFileSha = restored.lastGitHubFileSha,
                    hasPendingLocalChanges = restored.hasPendingLocalChanges,
                    message = msg
                )
                Result.success(msg)
            } catch (e: Exception) {
                Result.failure(Exception("خطا در بازیابی بکاپ: ${sanitizeExceptionMessage(e, null)}"))
            }
        }
    }

    suspend fun pullFromGitHub(forceApply: Boolean = false): GitHubPullResult {
        return gitHubSyncMutex.withLock {
            pullFromGitHubInternal(forceApply = forceApply)
        }
    }

    suspend fun twoWaySyncWithGitHub(): GitHubTwoWaySyncResult {
        return gitHubSyncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext GitHubTwoWaySyncResult.Error(
                            "نام مخزن GitHub نامعتبر است (فرمت صحیح: owner/repo)."
                        )
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.githubFilePath.trimStart('/').ifBlank { "update.json" }

                    val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                    val token = tokenDecryptor(encryptedToken).trim()
                    tokenForSanitize = token
                    val authHeader = token.takeIf { it.isNotEmpty() }?.let { "Bearer $it" }

                    val remoteResp = gitHubSyncApi.getFileContent(
                        authHeader = authHeader,
                        owner = owner,
                        repo = repo,
                        path = filePath,
                        branch = branch
                    )

                    if (remoteResp.code() == 404) {
                        if (token.isEmpty()) {
                            val msg = "فایل «$filePath» در مخزن یافت نشد و توکن برای ایجاد آن تنظیم نشده است."
                            preferences.recordGitHubPull(message = msg)
                            return@withContext GitHubTwoWaySyncResult.Error(msg)
                        }
                        return@withContext when (val pushRes = pushCatalogToGitHubInternal(changelogFa = null, forceOverwriteSha = null)) {
                            is GitHubPushResult.Success -> GitHubTwoWaySyncResult.Synced(
                                directionFa = "ارسال اولیه به گیت‌هاب",
                                sha = pushRes.fileSha,
                                catalogVersion = pushRes.catalogVersion,
                                messageFa = pushRes.messageFa
                            )
                            is GitHubPushResult.Conflict -> GitHubTwoWaySyncResult.Conflict(
                                remoteSha = pushRes.remoteSha,
                                messageFa = pushRes.messageFa
                            )
                            is GitHubPushResult.Error -> GitHubTwoWaySyncResult.Error(pushRes.messageFa)
                        }
                    }

                    if (!remoteResp.isSuccessful) {
                        val errMsg = mapHttpError(remoteResp.code(), owner, repo, branch, filePath, forWrite = false)
                        preferences.recordGitHubPull(message = errMsg)
                        return@withContext GitHubTwoWaySyncResult.Error(errMsg)
                    }

                    val remoteBody = remoteResp.body()
                        ?: return@withContext GitHubTwoWaySyncResult.Error("پاسخ مخزن GitHub خالی است.")
                    val remoteSha = remoteBody.sha.trim()

                    // Case 1: Remote SHA matches local SHA AND no pending local changes -> Skip completely
                    if (remoteSha.isNotBlank() && remoteSha == settings.lastGitHubFileSha && !settings.hasPendingLocalChanges) {
                        val msg = "مخزن و برنامه کاملاً همگام هستند (SHA بدون تغییر)"
                        preferences.recordGitHubPull(
                            newFileSha = remoteSha,
                            keepPendingLocalChanges = false,
                            message = msg
                        )
                        return@withContext GitHubTwoWaySyncResult.AlreadySynced(
                            sha = remoteSha,
                            catalogVersion = settings.catalogVersion,
                            messageFa = msg
                        )
                    }

                    // Case 2: Remote SHA matches local SHA AND local changes are pending -> Push directly
                    if (remoteSha.isNotBlank() && remoteSha == settings.lastGitHubFileSha && settings.hasPendingLocalChanges) {
                        if (token.isEmpty()) {
                            val msg = "تغییرات محلی آماده ارسال هستند، اما توکن GitHub تنظیم نشده است."
                            return@withContext GitHubTwoWaySyncResult.Error(msg)
                        }
                        return@withContext when (val pushRes = pushCatalogToGitHubInternal(changelogFa = null, forceOverwriteSha = remoteSha)) {
                            is GitHubPushResult.Success -> GitHubTwoWaySyncResult.Synced(
                                directionFa = "ارسال به گیت‌هاب",
                                sha = pushRes.fileSha,
                                catalogVersion = pushRes.catalogVersion,
                                messageFa = pushRes.messageFa
                            )
                            is GitHubPushResult.Conflict -> GitHubTwoWaySyncResult.Conflict(
                                remoteSha = pushRes.remoteSha,
                                messageFa = pushRes.messageFa
                            )
                            is GitHubPushResult.Error -> GitHubTwoWaySyncResult.Error(pushRes.messageFa)
                        }
                    }

                    // Case 3: Remote SHA changed -> Pull & Merge safely with Pre-Sync Snapshot first
                    val pullRes = applyRemoteGitHubContent(
                        encodedContent = remoteBody.content.orEmpty(),
                        remoteSha = remoteSha,
                        settings = settings,
                        preservePendingEdits = settings.hasPendingLocalChanges
                    )

                    when (pullRes) {
                        is GitHubPullResult.Error -> {
                            return@withContext GitHubTwoWaySyncResult.Error(
                                messageFa = pullRes.messageFa,
                                rolledBack = pullRes.rolledBack
                            )
                        }
                        is GitHubPullResult.AlreadyUpToDate -> {
                            return@withContext GitHubTwoWaySyncResult.AlreadySynced(
                                sha = remoteSha,
                                catalogVersion = settings.catalogVersion,
                                messageFa = "مخزن و برنامه همگام هستند."
                            )
                        }
                        is GitHubPullResult.Updated -> {
                            // If local edits were also pending AND we have a token, push the merged catalog back
                            if (settings.hasPendingLocalChanges && token.isNotEmpty()) {
                                return@withContext when (
                                    val pushRes = pushCatalogToGitHubInternal(
                                        changelogFa = "ادغام دوطرفه از IT Toolkit",
                                        forceOverwriteSha = remoteSha
                                    )
                                ) {
                                    is GitHubPushResult.Success -> GitHubTwoWaySyncResult.Synced(
                                        directionFa = "همگام‌سازی دوطرفه (دریافت + ارسال)",
                                        sha = pushRes.fileSha,
                                        catalogVersion = pushRes.catalogVersion,
                                        messageFa = "دریافت نسخه مخزن، ادغام ایمن با تغییرات محلی و ارسال مجدد با موفقیت انجام شد (نسخه ${pushRes.catalogVersion})."
                                    )
                                    is GitHubPushResult.Conflict -> GitHubTwoWaySyncResult.Conflict(
                                        remoteSha = pushRes.remoteSha,
                                        messageFa = pushRes.messageFa
                                    )
                                    is GitHubPushResult.Error -> GitHubTwoWaySyncResult.Error(pushRes.messageFa)
                                }
                            } else {
                                val msg = "تغییرات جدید از GitHub دریافت و ادغام شد (نسخه ${pullRes.catalogVersion})"
                                return@withContext GitHubTwoWaySyncResult.Synced(
                                    directionFa = "دریافت از گیت‌هاب",
                                    sha = pullRes.sha,
                                    catalogVersion = pullRes.catalogVersion,
                                    messageFa = msg
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    val msg = mapNetworkOrGeneralError(e, tokenForSanitize)
                    preferences.recordGitHubPull(message = msg)
                    GitHubTwoWaySyncResult.Error(msg)
                }
            }
        }
    }

    suspend fun pushCatalogToGitHub(
        changelogFa: String? = null,
        forceOverwriteSha: String? = null
    ): GitHubPushResult {
        return gitHubSyncMutex.withLock {
            pushCatalogToGitHubInternal(changelogFa = changelogFa, forceOverwriteSha = forceOverwriteSha)
        }
    }

    private suspend fun pullFromGitHubInternal(forceApply: Boolean): GitHubPullResult {
        return withContext(Dispatchers.IO) {
            var tokenForSanitize: String? = null
            try {
                val settings = preferences.settingsFlow.first()
                val repoParts = parseRepoParts(settings.githubRepo)
                    ?: return@withContext GitHubPullResult.Error(
                        "نام مخزن GitHub نامعتبر است (فرمت صحیح: owner/repo)."
                    )
                val (owner, repo) = repoParts
                val branch = settings.githubBranch.ifBlank { "main" }
                val filePath = settings.githubFilePath.trimStart('/').ifBlank { "update.json" }

                val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                val token = tokenDecryptor(encryptedToken).trim()
                tokenForSanitize = token
                val authHeader = token.takeIf { it.isNotEmpty() }?.let { "Bearer $it" }

                val resp = gitHubSyncApi.getFileContent(
                    authHeader = authHeader,
                    owner = owner,
                    repo = repo,
                    path = filePath,
                    branch = branch
                )

                if (!resp.isSuccessful) {
                    val errMsg = mapHttpError(resp.code(), owner, repo, branch, filePath, forWrite = false)
                    preferences.recordGitHubPull(message = errMsg)
                    return@withContext GitHubPullResult.Error(errMsg)
                }

                val body = resp.body()
                    ?: return@withContext GitHubPullResult.Error("فایل پاسخ مخزن خالی است.")
                val remoteSha = body.sha.trim()

                if (!forceApply && remoteSha.isNotBlank() && remoteSha == settings.lastGitHubFileSha) {
                    val msg = if (settings.hasPendingLocalChanges) {
                        "فایل گیت‌هاب تغییر نکرده است (تغییرات محلی در انتظار Push)"
                    } else {
                        "تغییر جدیدی در گیت‌هاب وجود ندارد (SHA برابر است)"
                    }
                    preferences.recordGitHubPull(
                        newFileSha = remoteSha,
                        keepPendingLocalChanges = settings.hasPendingLocalChanges,
                        message = msg
                    )
                    return@withContext GitHubPullResult.AlreadyUpToDate(
                        sha = remoteSha,
                        catalogVersion = settings.catalogVersion,
                        hasPendingLocalChanges = settings.hasPendingLocalChanges
                    )
                }

                applyRemoteGitHubContent(
                    encodedContent = body.content.orEmpty(),
                    remoteSha = remoteSha,
                    settings = settings,
                    preservePendingEdits = settings.hasPendingLocalChanges
                )
            } catch (e: Exception) {
                val msg = mapNetworkOrGeneralError(e, tokenForSanitize)
                preferences.recordGitHubPull(message = msg)
                GitHubPullResult.Error(msg)
            }
        }
    }

    private suspend fun applyRemoteGitHubContent(
        encodedContent: String,
        remoteSha: String,
        settings: AppSettings,
        preservePendingEdits: Boolean
    ): GitHubPullResult {
        // Save Pre-Sync Snapshot before decoding, validating, or touching Room DB
        createPreSyncSnapshot("بکاپ خودکار پیش از همگام‌سازی با GitHub")

        val cleanBase64 = encodedContent.replace("\n", "").replace("\r", "").trim()
        if (cleanBase64.isEmpty()) {
            val rollbackRes = restoreLastSnapshot()
            return GitHubPullResult.Error(
                messageFa = "محتوای فایل مخزن در GitHub خالی است.",
                rolledBack = rollbackRes.isSuccess
            )
        }

        val manifest = runCatching {
            val decodedJson = String(Base64.decode(cleanBase64, Base64.DEFAULT), Charsets.UTF_8)
            moshi.adapter(RemoteManifestDto::class.java).fromJson(decodedJson)
        }.getOrElse { parseErr ->
            val rollbackRes = restoreLastSnapshot()
            return GitHubPullResult.Error(
                messageFa = "خطا در خواندن یا پارس JSON مخزن GitHub و بازگشت به آخرین بکاپ سالم: ${sanitizeExceptionMessage(parseErr, null)}",
                rolledBack = rollbackRes.isSuccess
            )
        } ?: run {
            val rollbackRes = restoreLastSnapshot()
            return GitHubPullResult.Error(
                messageFa = "ساختار JSON دریافت‌شده از GitHub معتبر نیست.",
                rolledBack = rollbackRes.isSuccess
            )
        }

        if (manifest.catalogVersion.isBlank()) {
            val rollbackRes = restoreLastSnapshot()
            return GitHubPullResult.Error(
                messageFa = "فایل مخزن فاقد شماره نسخه کاتالوگ (catalogVersion) معتبر است.",
                rolledBack = rollbackRes.isSuccess
            )
        }

        val hasInvalidCommand = manifest.commands.any { it.id.isBlank() || it.categoryId.isBlank() || it.command.isBlank() }
        val hasInvalidCategory = manifest.categories.any { it.id.isBlank() || it.titleFa.isBlank() }
        if (hasInvalidCommand || hasInvalidCategory) {
            val rollbackRes = restoreLastSnapshot()
            return GitHubPullResult.Error(
                messageFa = "برخی از آیتم‌های فایل مخزن فاقد شناسه یا متن دستور معتبر هستند؛ وضعیت قبلی حفظ شد.",
                rolledBack = rollbackRes.isSuccess
            )
        }

        return try {
            val categories = manifest.categories.map { dto ->
                CommandCategoryEntity(
                    id = dto.id,
                    titleFa = dto.titleFa,
                    subtitleFa = dto.subtitleFa,
                    iconKey = dto.iconKey,
                    accentHex = dto.accentHex,
                    sortOrder = dto.sortOrder,
                    isCustom = false,
                    updatedAt = System.currentTimeMillis()
                )
            }
            val commands = manifest.commands.map { dto ->
                CommandItemEntity(
                    id = dto.id,
                    categoryId = dto.categoryId,
                    command = dto.command,
                    titleFa = dto.titleFa,
                    descriptionFa = dto.descriptionFa,
                    notesFa = dto.notesFa,
                    shellType = dto.shellType.trim().ifBlank { "Terminal" },
                    requiresAdmin = dto.requiresAdmin,
                    isCustom = false,
                    sortOrder = dto.sortOrder,
                    updatedAt = System.currentTimeMillis()
                )
            }

            val (mergedCats, mergedCmds) = if (categories.isNotEmpty() || commands.isNotEmpty()) {
                dao.mergeRemoteCatalog(
                    newCategories = categories,
                    newCommands = commands,
                    preserveNewerLocalEdits = preservePendingEdits
                )
            } else {
                0 to 0
            }

            val msg = if (mergedCmds > 0 || mergedCats > 0) {
                "از گیت‌هاب همگام‌سازی شد (نسخه ${manifest.catalogVersion} • $mergedCmds دستور)"
            } else {
                "متادیتا و SHA فایل از گیت‌هاب همگام‌سازی شد (نسخه ${manifest.catalogVersion})"
            }
            preferences.recordGitHubPull(
                newCatalogVersion = manifest.catalogVersion,
                newFileSha = remoteSha,
                keepPendingLocalChanges = preservePendingEdits,
                message = msg
            )

            GitHubPullResult.Updated(
                sha = remoteSha,
                catalogVersion = manifest.catalogVersion,
                categoriesCount = mergedCats,
                commandsCount = mergedCmds,
                hasNewAppBinary = manifest.latestAppVersionCode > BuildConfig.VERSION_CODE,
                manifest = manifest
            )
        } catch (e: Exception) {
            val rollbackRes = restoreLastSnapshot()
            GitHubPullResult.Error(
                messageFa = "خطا در ادغام داده‌های مخزن و بازگشت خودکار به آخرین بکاپ سالم: ${sanitizeExceptionMessage(e, null)}",
                rolledBack = rollbackRes.isSuccess
            )
        }
    }

    private suspend fun pushCatalogToGitHubInternal(
        changelogFa: String?,
        forceOverwriteSha: String?
    ): GitHubPushResult {
        return withContext(Dispatchers.IO) {
            var tokenForSanitize: String? = null
            try {
                val settings = preferences.settingsFlow.first()
                val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                val token = tokenDecryptor(encryptedToken).trim()
                tokenForSanitize = token
                if (token.isEmpty()) {
                    val msg = "توکن دسترسی GitHub (PAT) تنظیم نشده است."
                    preferences.recordGitHubPush(message = msg)
                    return@withContext GitHubPushResult.Error(msg)
                }

                val repoParts = parseRepoParts(settings.githubRepo)
                if (repoParts == null) {
                    val msg = "نام مخزن GitHub نامعتبر است (فرمت صحیح: owner/repo)."
                    preferences.recordGitHubPush(message = msg)
                    return@withContext GitHubPushResult.Error(msg)
                }

                val (owner, repo) = repoParts
                val branch = settings.githubBranch.ifBlank { "main" }
                val filePath = settings.githubFilePath.trimStart('/').ifBlank { "update.json" }
                val authHeader = "Bearer $token"

                val existingResp = gitHubSyncApi.getFileContent(
                    authHeader = authHeader,
                    owner = owner,
                    repo = repo,
                    path = filePath,
                    branch = branch
                )

                var remoteSha: String? = null
                var remoteManifest: RemoteManifestDto? = null
                if (existingResp.isSuccessful) {
                    val body = existingResp.body()
                    remoteSha = body?.sha?.takeIf { it.isNotBlank() }
                    val encoded = body?.content.orEmpty().replace("\n", "").replace("\r", "")
                    if (encoded.isNotBlank()) {
                        runCatching {
                            val decodedJson = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                            moshi.adapter(RemoteManifestDto::class.java).fromJson(decodedJson)
                        }.onSuccess { parsed ->
                            remoteManifest = parsed
                        }
                    }

                    // Conflict protection: if remote SHA differs from last known local SHA (unless explicitly resolved/forced)
                    if (
                        remoteSha != null &&
                        settings.lastGitHubFileSha.isNotBlank() &&
                        remoteSha != settings.lastGitHubFileSha &&
                        forceOverwriteSha != remoteSha
                    ) {
                        val conflictMsg = "تغییر جدیدی در گیت‌هاب ثبت شده است (عدم تطابق SHA). برای جلوگیری از بازنویسی ناخواسته، ابتدا «همگام‌سازی دوطرفه» یا «دریافت و ادغام» را بزنید."
                        preferences.recordGitHubPush(message = conflictMsg)
                        return@withContext GitHubPushResult.Conflict(
                            remoteSha = remoteSha,
                            messageFa = conflictMsg
                        )
                    }
                } else if (existingResp.code() != 404) {
                    val msg = mapHttpError(existingResp.code(), owner, repo, branch, filePath, forWrite = true)
                    preferences.recordGitHubPush(message = msg)
                    return@withContext GitHubPushResult.Error(msg)
                }

                // Create Pre-Sync Snapshot before advancing local catalog version
                createPreSyncSnapshot("بکاپ پیش از ارسال به GitHub")

                val categories = dao.getAllCategoriesOnce()
                val commands = dao.getAllCommandsOnce()
                val nextCatalogVersion = computeNextCatalogVersion(
                    localVersion = settings.catalogVersion,
                    remoteVersion = remoteManifest?.catalogVersion
                )
                val summaryChangelog = changelogFa?.takeIf { it.isNotBlank() }
                    ?: "به‌روزرسانی خودکار از IT Toolkit (${commands.size} دستور در ${categories.size} دسته)"

                val hasRemoteApkRelease = !remoteManifest?.apkDownloadUrl.isNullOrBlank()
                val resolvedLatestAppCode = if (hasRemoteApkRelease) {
                    remoteManifest?.latestAppVersionCode?.takeIf { it > 0 } ?: BuildConfig.VERSION_CODE
                } else {
                    BuildConfig.VERSION_CODE
                }
                val resolvedLatestAppName = if (hasRemoteApkRelease) {
                    remoteManifest?.latestAppVersionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
                } else {
                    BuildConfig.VERSION_NAME
                }

                val manifest = RemoteManifestDto(
                    catalogVersion = nextCatalogVersion,
                    minAppVersionCode = remoteManifest?.minAppVersionCode ?: 1,
                    latestAppVersionCode = resolvedLatestAppCode,
                    latestAppVersionName = resolvedLatestAppName,
                    apkDownloadUrl = remoteManifest?.apkDownloadUrl,
                    changelogFa = summaryChangelog,
                    categories = categories.map { cat ->
                        RemoteCategoryDto(
                            id = cat.id,
                            titleFa = cat.titleFa,
                            subtitleFa = cat.subtitleFa,
                            iconKey = cat.iconKey,
                            accentHex = cat.accentHex,
                            sortOrder = cat.sortOrder
                        )
                    },
                    commands = commands.map { cmd ->
                        RemoteCommandDto(
                            id = cmd.id,
                            categoryId = cmd.categoryId,
                            command = cmd.command,
                            titleFa = cmd.titleFa,
                            descriptionFa = cmd.descriptionFa,
                            notesFa = cmd.notesFa,
                            shellType = cmd.shellType,
                            requiresAdmin = cmd.requiresAdmin,
                            sortOrder = cmd.sortOrder
                        )
                    }
                )

                val jsonText = moshi.adapter(RemoteManifestDto::class.java).indent("  ").toJson(manifest)
                val base64Content = Base64.encodeToString(jsonText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

                val putResp = gitHubSyncApi.putFileContent(
                    authHeader = authHeader,
                    owner = owner,
                    repo = repo,
                    path = filePath,
                    body = GitHubPutContentRequestDto(
                        message = "Sync $filePath v$nextCatalogVersion from IT Toolkit",
                        content = base64Content,
                        branch = branch,
                        sha = remoteSha
                    )
                )

                if (putResp.isSuccessful) {
                    val newSha = putResp.body()?.content?.sha?.takeIf { it.isNotBlank() } ?: remoteSha.orEmpty()
                    val successMsg = "با موفقیت به گیت‌هاب پوش شد (نسخه $nextCatalogVersion • ${commands.size} دستور)"
                    preferences.recordGitHubPush(
                        newCatalogVersion = nextCatalogVersion,
                        newFileSha = newSha,
                        clearPendingLocalChanges = true,
                        message = successMsg
                    )
                    GitHubPushResult.Success(nextCatalogVersion, newSha, successMsg)
                } else if (putResp.code() == 409) {
                    val conflictMsg = "تداخل نسخه (HTTP 409) در گیت‌هاب رخ داد؛ فایل هم‌زمان تغییر کرده است. ابتدا دریافت و ادغام کنید."
                    preferences.recordGitHubPush(message = conflictMsg)
                    GitHubPushResult.Conflict(remoteSha = remoteSha.orEmpty(), messageFa = conflictMsg)
                } else {
                    val errMsg = mapHttpError(putResp.code(), owner, repo, branch, filePath, forWrite = true)
                    preferences.recordGitHubPush(message = errMsg)
                    GitHubPushResult.Error(errMsg)
                }
            } catch (e: Exception) {
                val errMsg = mapNetworkOrGeneralError(e, tokenForSanitize)
                preferences.recordGitHubPush(message = errMsg)
                GitHubPushResult.Error(errMsg)
            }
        }
    }

    private fun parseRepoParts(githubRepo: String): Pair<String, String>? {
        val parts = githubRepo.trim('/').split('/')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        return parts[0] to parts[1]
    }

    private fun mapHttpError(
        code: Int,
        owner: String,
        repo: String,
        branch: String,
        filePath: String,
        forWrite: Boolean
    ): String {
        return when (code) {
            401 -> "احراز هویت GitHub ناموفق بود (401). توکن نامعتبر یا منقضی است."
            403 -> if (forWrite) {
                "دسترسی نوشتن در مخزن «$owner/$repo» رد شد (403). مجوز Contents: Read & Write را بررسی کنید."
            } else {
                "دسترسی به مخزن «$owner/$repo» مسدود یا محدود شده است (403)."
            }
            404 -> "مخزن «$owner/$repo»، شاخه «$branch» یا فایل «$filePath» در GitHub یافت نشد (404)."
            409 -> "تداخل نسخه (409) در مخزن GitHub رخ داد؛ لطفاً ابتدا دریافت و ادغام انجام دهید."
            422 -> "اطلاعات ارسال‌شده به GitHub معتبر نیست (422)؛ نام شاخه یا مسیر فایل را بررسی کنید."
            else -> "خطای سرور GitHub (کد $code). در حال حاضر می‌توانید به صورت آفلاین از دستورات استفاده کنید."
        }
    }

    private fun mapNetworkOrGeneralError(e: Exception, token: String?): String {
        return when (e) {
            is HttpException -> when (e.code()) {
                404 -> "فایل مانیفست یا مخزن مورد نظر در سرور یافت نشد (404)."
                401, 403 -> "دسترسی به فایل مانیفست محدود یا غیرمجاز است (${e.code()})."
                else -> "خطای سرور هنگام دریافت اطلاعات (کد ${e.code()}). دسترسی آفلاین فعال است."
            }
            is JsonDataException, is JsonEncodingException, is java.io.EOFException ->
                "ساختار فایل JSON دریافتی معتبر نیست یا ناقص است."
            is UnknownHostException, is ConnectException ->
                "اتصال به اینترنت یا سرور GitHub برقرار نیست. دسترسی آفلاین به دستورات محلی فعال است."
            is SocketTimeoutException ->
                "پاسخ سرور GitHub با تاخیر مواجه شد (Timeout). لطفاً دوباره تلاش کنید."
            is SSLException ->
                "خطا در برقراری ارتباط امن (SSL) با GitHub."
            is IOException ->
                "خطای شبکه هنگام ارتباط با GitHub. لطفاً اتصال اینترنت را بررسی کنید."
            else ->
                "خطا در همگام‌سازی با GitHub: ${sanitizeExceptionMessage(e, token)}"
        }
    }

    private fun sanitizeExceptionMessage(t: Throwable, secretToken: String?): String {
        var msg = t.localizedMessage ?: t.message ?: "خطای نامشخص"
        if (!secretToken.isNullOrBlank()) {
            msg = msg.replace(secretToken, "***")
        }
        msg = msg.replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer ***")
        msg = msg.replace(Regex("github_pat_[A-Za-z0-9_]+"), "github_pat_***")
        msg = msg.replace(Regex("gh[pousr]_[A-Za-z0-9_]+"), "gh_***")
        msg = msg.replace(Regex("(access_token|token|password|secret)=([^&\\s]+)", RegexOption.IGNORE_CASE), "$1=***")
        msg = msg.replace(Regex("https?://[^/@\\s]+:[^/@\\s]+@"), "https://***:***@")
        return msg.take(180)
    }

    private fun computeNextCatalogVersion(localVersion: String, remoteVersion: String?): String {
        val base = listOfNotNull(localVersion.trim().ifBlank { null }, remoteVersion?.trim()?.ifBlank { null })
            .maxWithOrNull { a, b -> compareDottedVersions(a, b) }
            ?: "1.0.0"
        val parts = base.split('.').toMutableList()
        val lastNum = parts.lastOrNull()?.toIntOrNull()
        return if (lastNum != null) {
            parts[parts.lastIndex] = (lastNum + 1).toString()
            parts.joinToString(".")
        } else {
            "$base.1"
        }
    }

    private fun compareDottedVersions(v1: String, v2: String): Int =
        ChangelogRepository.compareDottedVersions(v1, v2)

    suspend fun checkOnlineUpdate(manifestUrl: String, currentCatalogVersion: String): OnlineUpdateResult {
        val normalizedUrl = normalizeManifestUrl(manifestUrl)
        if (normalizedUrl.isBlank()) {
            return OnlineUpdateResult.Error("آدرس مخزن آپدیت آنلاین وارد نشده است. آدرس فایل JSON مانیفست را وارد کنید.")
        }
        if (!normalizedUrl.startsWith("https://") && !normalizedUrl.startsWith("http://")) {
            return OnlineUpdateResult.Error("آدرس باید با https:// یا http:// شروع شود.")
        }

        val requestUrl = appendCacheBusterIfGitHubRaw(normalizedUrl)
        return withContext(Dispatchers.IO) {
            try {
                val manifest = updateApi.fetchManifest(requestUrl)
                val cleanRemoteCatalog = manifest.catalogVersion.trim()
                val hasNewCatalog = cleanRemoteCatalog.isNotBlank() &&
                    !ChangelogRepository.isCommitHashOnly(cleanRemoteCatalog) &&
                    ChangelogRepository.compareDottedVersions(cleanRemoteCatalog, currentCatalogVersion) > 0 &&
                    (manifest.categories.isNotEmpty() || manifest.commands.isNotEmpty())
                val hasNewApp = manifest.latestAppVersionCode > BuildConfig.VERSION_CODE

                if (!hasNewCatalog && !hasNewApp) {
                    preferences.recordUpdateCheck(
                        message = "بررسی شد: برنامه (${BuildConfig.VERSION_NAME}) و کاتالوگ (${currentCatalogVersion}) به‌روز هستند"
                    )
                    OnlineUpdateResult.UpToDate(currentCatalogVersion)
                } else {
                    val foundMsg = when {
                        hasNewApp && hasNewCatalog ->
                            "نسخه جدید برنامه (${manifest.latestAppVersionName}) و کاتالوگ (${manifest.catalogVersion}) یافت شد"
                        hasNewApp ->
                            "نسخه جدید برنامه یافت شد: ${manifest.latestAppVersionName} (کد ${manifest.latestAppVersionCode})"
                        else ->
                            "نسخه جدید یافت شد: کاتالوگ ${manifest.catalogVersion}"
                    }
                    preferences.recordUpdateCheck(message = foundMsg)
                    OnlineUpdateResult.UpdateAvailable(
                        manifest = manifest,
                        hasNewCatalog = hasNewCatalog,
                        hasNewAppBinary = hasNewApp
                    )
                }
            } catch (e: Exception) {
                val storedToken = runCatching {
                    val enc = preferences.encryptedGitHubTokenFlow.first()
                    tokenDecryptor(enc).trim().ifBlank { null }
                }.getOrNull()
                val msg = mapNetworkOrGeneralError(e, storedToken)
                preferences.recordUpdateCheck(message = "خطا در بررسی آپدیت")
                OnlineUpdateResult.Error(msg)
            }
        }
    }

    private fun normalizeManifestUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        val blobRegex = Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$", RegexOption.IGNORE_CASE)
        val match = blobRegex.matchEntire(clean) ?: return clean
        val (owner, repo, rest) = match.destructured
        return "https://raw.githubusercontent.com/$owner/$repo/$rest"
    }

    private fun appendCacheBusterIfGitHubRaw(url: String): String {
        val shouldBust = url.contains("raw.githubusercontent.com", ignoreCase = true) ||
            url.contains("gist.githubusercontent.com", ignoreCase = true) ||
            url.contains("cdn.jsdelivr.net", ignoreCase = true) ||
            url.substringBefore('?').endsWith(".json", ignoreCase = true)
        if (!shouldBust) return url
        val baseWithoutOldCb = url
            .replace(Regex("([?&])cb=[^&]*"), "$1")
            .replace("?&", "?")
            .trimEnd('?', '&')
        val separator = if ('?' in baseWithoutOldCb) '&' else '?'
        return "${baseWithoutOldCb}${separator}cb=${System.currentTimeMillis()}"
    }

    suspend fun applyRemoteManifest(manifest: RemoteManifestDto): Result<Int> {
        return withContext(Dispatchers.IO) {
            if (manifest.catalogVersion.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("نسخه کاتالوگ نامعتبر است"))
            }
            createPreSyncSnapshot("بکاپ خودکار پیش از اعمال آپدیت کاتالوگ")
            try {
                val categories = manifest.categories.map { dto ->
                    CommandCategoryEntity(
                        id = dto.id,
                        titleFa = dto.titleFa,
                        subtitleFa = dto.subtitleFa,
                        iconKey = dto.iconKey,
                        accentHex = dto.accentHex,
                        sortOrder = dto.sortOrder,
                        isCustom = false,
                        updatedAt = System.currentTimeMillis()
                    )
                }
                val commands = manifest.commands.map { dto ->
                    CommandItemEntity(
                        id = dto.id,
                        categoryId = dto.categoryId,
                        command = dto.command,
                        titleFa = dto.titleFa,
                        descriptionFa = dto.descriptionFa,
                        notesFa = dto.notesFa,
                        shellType = dto.shellType.trim().ifBlank { "Terminal" },
                        requiresAdmin = dto.requiresAdmin,
                        isCustom = false,
                        sortOrder = dto.sortOrder,
                        updatedAt = System.currentTimeMillis()
                    )
                }
                val currentSettings = preferences.settingsFlow.first()
                dao.mergeRemoteCatalog(
                    newCategories = categories,
                    newCommands = commands,
                    preserveNewerLocalEdits = currentSettings.hasPendingLocalChanges
                )
                preferences.recordUpdateCheck(
                    newCatalogVersion = manifest.catalogVersion,
                    message = "آپدیت کاتالوگ به نسخه ${manifest.catalogVersion} با موفقیت اعمال شد"
                )
                Result.success(commands.size)
            } catch (e: Exception) {
                restoreLastSnapshot()
                Result.failure(
                    Exception("خطا در اعمال آپدیت؛ وضعیت قبلی بازیابی شد: ${sanitizeExceptionMessage(e, null)}")
                )
            }
        }
    }

    suspend fun exportCatalogJson(catalogVersion: String, onlyCustom: Boolean): String {
        return withContext(Dispatchers.IO) {
            val allCategories = dao.getAllCategoriesOnce()
            val allCommands = dao.getAllCommandsOnce()
            val filteredCommands = if (onlyCustom) allCommands.filter { it.isCustom } else allCommands
            val neededCatIds = filteredCommands.map { it.categoryId }.toSet()
            val filteredCategories = if (onlyCustom) {
                allCategories.filter { it.isCustom || it.id in neededCatIds }
            } else {
                allCategories
            }

            val bundle = CatalogExportBundleDto(
                catalogVersion = catalogVersion,
                exportedAt = System.currentTimeMillis(),
                categories = filteredCategories.map {
                    RemoteCategoryDto(
                        id = it.id,
                        titleFa = it.titleFa,
                        subtitleFa = it.subtitleFa,
                        iconKey = it.iconKey,
                        accentHex = it.accentHex,
                        sortOrder = it.sortOrder
                    )
                },
                commands = filteredCommands.map {
                    RemoteCommandDto(
                        id = it.id,
                        categoryId = it.categoryId,
                        command = it.command,
                        titleFa = it.titleFa,
                        descriptionFa = it.descriptionFa,
                        notesFa = it.notesFa,
                        shellType = it.shellType,
                        requiresAdmin = it.requiresAdmin,
                        sortOrder = it.sortOrder
                    )
                }
            )
            moshi.adapter(CatalogExportBundleDto::class.java).indent("  ").toJson(bundle)
        }
    }

    suspend fun importCatalogJson(rawJson: String): Result<Pair<Int, Int>> {
        return withContext(Dispatchers.IO) {
            try {
                val trimmed = rawJson.trim()
                val bundleAdapter = moshi.adapter(CatalogExportBundleDto::class.java)
                val manifestAdapter = moshi.adapter(RemoteManifestDto::class.java)

                val (cats, cmds) = runCatching {
                    val bundle = bundleAdapter.fromJson(trimmed)
                    if (bundle != null && (bundle.categories.isNotEmpty() || bundle.commands.isNotEmpty())) {
                        bundle.categories to bundle.commands
                    } else null
                }.getOrNull() ?: run {
                    val manifest = manifestAdapter.fromJson(trimmed)
                        ?: return@withContext Result.failure(IllegalArgumentException("ساختار JSON معتبر نیست"))
                    manifest.categories to manifest.commands
                }

                if (cats.isEmpty() && cmds.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("هیچ دسته یا دستوری در فایل یافت نشد"))
                }

                createPreSyncSnapshot("بکاپ خودکار پیش از ورود فایل JSON")

                val existingCats = dao.getAllCategoriesOnce().associateBy { it.id }
                val existingCmds = dao.getAllCommandsOnce().associateBy { it.id }

                val catEntities = cats.map { dto ->
                    val old = existingCats[dto.id]
                    CommandCategoryEntity(
                        id = dto.id,
                        titleFa = dto.titleFa,
                        subtitleFa = dto.subtitleFa,
                        iconKey = dto.iconKey,
                        accentHex = dto.accentHex,
                        sortOrder = dto.sortOrder,
                        isCustom = old?.isCustom ?: true,
                        updatedAt = System.currentTimeMillis()
                    )
                }

                val cmdEntities = cmds.map { dto ->
                    val old = existingCmds[dto.id]
                    CommandItemEntity(
                        id = dto.id,
                        categoryId = dto.categoryId,
                        command = dto.command,
                        titleFa = dto.titleFa,
                        descriptionFa = dto.descriptionFa,
                        notesFa = dto.notesFa,
                        shellType = dto.shellType.trim().ifBlank { "Terminal" },
                        requiresAdmin = dto.requiresAdmin,
                        isFavorite = old?.isFavorite ?: false,
                        isCustom = old?.isCustom ?: true,
                        lastCopiedAt = old?.lastCopiedAt ?: 0L,
                        copyCount = old?.copyCount ?: 0,
                        sortOrder = dto.sortOrder,
                        updatedAt = System.currentTimeMillis()
                    )
                }

                try {
                    dao.upsertCategories(catEntities)
                    dao.upsertCommands(cmdEntities)
                    preferences.markLocalChangesPending(true)
                    preferences.markSelectiveSyncChangesPending(true)
                    Result.success(catEntities.size to cmdEntities.size)
                } catch (dbErr: Exception) {
                    restoreLastSnapshot()
                    Result.failure(
                        Exception("خطا در ذخیره فایل JSON و بازگشت به بکاپ قبلی: ${sanitizeExceptionMessage(dbErr, null)}")
                    )
                }
            } catch (e: Exception) {
                Result.failure(Exception("خطا در خواندن JSON: ${sanitizeExceptionMessage(e, null)}"))
            }
        }
    }

    suspend fun resetToDefaults() {
        withContext(Dispatchers.IO) {
            createPreSyncSnapshot("بکاپ خودکار پیش از بازنشانی به نسخه پایه")
            dao.resetToBundledDefaults(SeedCatalog.categories, SeedCatalog.commands)
            preferences.markCatalogStarterSeeded()
            preferences.resetCatalogVersion()
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    fun buildSampleManifestTemplate(): String {
        val sample = RemoteManifestDto(
            catalogVersion = "1.1.0",
            minAppVersionCode = 1,
            latestAppVersionCode = 2,
            latestAppVersionName = "1.1",
            apkDownloadUrl = "https://example.com/releases/it-commands-v1.1.apk",
            changelogFa = "افزودن دستورات جدید عیب‌یابی شبکه و بهبود توضیحات فارسی",
            categories = listOf(
                RemoteCategoryDto(
                    id = "cat_12",
                    titleFa = "عیب‌یابی پیشرفته شبکه",
                    subtitleFa = "دستورات تکمیلی DNS و مسیرهای شبکه",
                    iconKey = "network",
                    accentHex = 0xFF00897BL,
                    sortOrder = 12
                )
            ),
            commands = listOf(
                RemoteCommandDto(
                    id = "cmd_12_1",
                    categoryId = "cat_12",
                    command = "ipconfig /flushdns",
                    titleFa = "پاک‌سازی کش DNS ویندوز",
                    descriptionFa = "خالی کردن حافظه موقت DNS برای دریافت رکوردهای جدید از سرور",
                    notesFa = "قابل اجرا در CMD یا PowerShell (با دستور معادل Clear-DnsClientCache)",
                    shellType = "CMD",
                    requiresAdmin = false,
                    sortOrder = 1
                )
            )
        )
        return moshi.adapter(RemoteManifestDto::class.java).indent("  ").toJson(sample)
    }
}

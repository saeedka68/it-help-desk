package com.example.data

import android.util.Base64
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.BackupCrypto
import com.example.data.local.ChecklistEntity
import com.example.data.local.ChecklistStepEntity
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDao
import com.example.data.local.CommandItemEntity
import com.example.data.local.ContractEntity
import com.example.data.local.CustomReferenceEntryEntity
import com.example.data.local.CustomReferenceKind
import com.example.data.local.DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.NavigationDisplayMode
import com.example.data.local.NoteEntity
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.ParameterProfileEntity
import com.example.data.local.SelectiveSyncSnapshotStorage
import com.example.data.local.TokenCrypto
import com.example.data.remote.GitHubPutContentRequestDto
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.SelectiveSyncAppSettingsDto
import com.example.data.remote.SelectiveSyncCategoryDto
import com.example.data.remote.SelectiveSyncChecklistDto
import com.example.data.remote.SelectiveSyncChecklistStepDto
import com.example.data.remote.SelectiveSyncCommandDto
import com.example.data.remote.SelectiveSyncContractDto
import com.example.data.remote.SelectiveSyncCustomReferenceEntryDto
import com.example.data.remote.SelectiveSyncDirectoryContactDto
import com.example.data.remote.SelectiveSyncNoteDto
import com.example.data.remote.SelectiveSyncParameterProfileDto
import com.example.data.remote.SelectiveWorkspaceBundleDto
import com.example.data.remote.UpdateApi
import com.example.data.remote.VaultEncryptedEnvelopeDto
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed class SelectiveGitHubSyncResult {
    data class AlreadySynced(
        val sha: String,
        val messageFa: String
    ) : SelectiveGitHubSyncResult()

    data class Synced(
        val directionFa: String,
        val sha: String,
        val syncedItemsCount: Int,
        val messageFa: String
    ) : SelectiveGitHubSyncResult()

    data class Conflict(
        val remoteSha: String,
        val messageFa: String
    ) : SelectiveGitHubSyncResult()

    data class Error(
        val messageFa: String,
        val rolledBack: Boolean = false
    ) : SelectiveGitHubSyncResult()
}

/**
 * Syncs commands, categories, favorites, playbooks (checklists/steps), notes, contracts, and
 * parameter profiles with GitHub using AES-256-GCM encryption + SHA conflict checking + rollback.
 * Strictly EXCLUDES credential vault passwords, remote SSH/RDP secrets, and topology maps/files,
 * and NEVER deletes or modifies local passwords or topologies during Pull/Merge/Rollback.
 */
class SelectiveGitHubSyncRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences,
    private val moshi: Moshi = UpdateApi.createMoshi(),
    private val gitHubSyncApi: GitHubSyncApi = GitHubSyncApi.create(moshi),
    private val snapshotStorage: SelectiveSyncSnapshotStorage? = null,
    private val tokenDecryptor: (String) -> String = { TokenCrypto.decrypt(it) }
) {
    private val syncMutex = Mutex()

    fun hasSnapshot(): Boolean = snapshotStorage?.hasSnapshot() == true

    suspend fun createPreSyncSnapshot(reasonFa: String): Long? {
        val storage = snapshotStorage ?: return null
        return withContext(Dispatchers.IO) {
            val settings = preferences.settingsFlow.first()
            val settingsDto = SelectiveSyncAppSettingsDto(
                themeMode = settings.themeMode.name,
                weeklyBackupReminderEnabled = settings.weeklyBackupReminderEnabled,
                appBiometricLockEnabled = settings.appBiometricLockEnabled,
                navigationDisplayMode = settings.navigationDisplayMode.name,
                compactCardDensity = settings.compactCardDensity
            )
            val ts = storage.saveSnapshot(
                categories = dao.getAllCategoriesOnce(),
                commands = dao.getAllCommandsOnce(),
                checklists = dao.getAllChecklistsOnce(),
                checklistSteps = dao.getAllChecklistStepsOnce(),
                notes = dao.getAllNotesOnce(),
                contracts = dao.getAllContractsOnce(),
                parameterProfiles = dao.getAllParameterProfilesOnce(),
                lastFileSha = settings.lastSelectiveSyncGitHubFileSha,
                hasPendingChanges = settings.hasPendingSelectiveSyncChanges,
                reasonFa = reasonFa,
                directoryContacts = dao.getAllDirectoryContactsOnce(),
                customReferenceEntries = dao.getAllCustomReferenceEntriesOnce(),
                settingsSnapshot = settingsDto
            )
            preferences.recordSelectiveSyncSnapshot(ts)
            ts
        }
    }

    suspend fun restoreLastSnapshot(): Result<String> {
        val storage = snapshotStorage
            ?: return Result.failure(IllegalStateException("ذخیره‌ساز اسنپ‌شات همگام‌سازی در دسترس نیست."))
        return withContext(Dispatchers.IO) {
            try {
                val restored = storage.loadSnapshot()
                    ?: return@withContext Result.failure(IllegalStateException("هیچ اسنپ‌شات خودکاری برای همگام‌سازی یافت نشد."))
                dao.restoreSelectiveWorkspaceSnapshot(
                    categories = restored.categories,
                    commands = restored.commands,
                    checklists = restored.checklists,
                    checklistSteps = restored.checklistSteps,
                    notes = restored.notes,
                    contracts = restored.contracts,
                    parameterProfiles = restored.parameterProfiles,
                    directoryContacts = restored.directoryContacts,
                    customReferenceEntries = restored.customReferenceEntries
                )
                restored.settingsSnapshot?.let { snapSettings ->
                    val themeMode = runCatching { ThemeMode.valueOf(snapSettings.themeMode) }
                        .getOrDefault(ThemeMode.SYSTEM)
                    preferences.applySyncedNonSecretAppSettings(
                        themeMode = themeMode,
                        weeklyBackupReminderEnabled = snapSettings.weeklyBackupReminderEnabled,
                        appBiometricLockEnabled = snapSettings.appBiometricLockEnabled,
                        navigationDisplayMode = NavigationDisplayMode.fromStoredName(snapSettings.navigationDisplayMode),
                        compactCardDensity = snapSettings.compactCardDensity
                    )
                }
                val msg = "آخرین وضعیت سالم داده‌های کاری بازیابی شد (Password Manager و توپولوژی‌ها حفظ شدند)."
                preferences.restoreSelectiveSyncSnapshotState(
                    lastFileSha = restored.lastFileSha,
                    hasPendingChanges = restored.hasPendingChanges,
                    message = msg
                )
                Result.success(msg)
            } catch (e: Exception) {
                Result.failure(Exception("خطا در بازیابی اسنپ‌شات همگام‌سازی: ${sanitizeMessage(e, null, null)}"))
            }
        }
    }

    suspend fun twoWaySync(passphrase: String, customPath: String? = null): SelectiveGitHubSyncResult {
        return syncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    if (passphrase.isBlank()) {
                        return@withContext SelectiveGitHubSyncResult.Error("لطفاً رمز عبور رمزنگاری همگام‌سازی ابری را وارد کنید.")
                    }
                    customPath?.let { preferences.setSelectiveSyncGitHubFilePath(it) }

                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext SelectiveGitHubSyncResult.Error("نام مخزن GitHub نامعتبر است (فرمت صحیح: owner/repo).")
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.selectiveSyncGitHubFilePath.trimStart('/')
                        .ifBlank { DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH }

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
                        if (authHeader != null) {
                            return@withContext pushInternal(
                                passphrase = passphrase,
                                owner = owner,
                                repo = repo,
                                branch = branch,
                                filePath = filePath,
                                authHeader = authHeader,
                                tokenForSanitize = token,
                                knownRemoteSha = null
                            )
                        }
                        val errMsg = mapHttpError(404, owner, repo, branch, filePath, forWrite = false)
                        preferences.recordSelectiveSync(message = errMsg)
                        return@withContext SelectiveGitHubSyncResult.Error(errMsg)
                    }

                    if (!remoteResp.isSuccessful) {
                        val errMsg = mapHttpError(remoteResp.code(), owner, repo, branch, filePath, forWrite = false)
                        preferences.recordSelectiveSync(message = errMsg)
                        return@withContext SelectiveGitHubSyncResult.Error(errMsg)
                    }

                    val remoteBody = remoteResp.body()
                        ?: return@withContext SelectiveGitHubSyncResult.Error("پاسخ مخزن GitHub خالی است.")
                    val remoteSha = remoteBody.sha.trim()

                    if (remoteSha.isNotBlank() &&
                        remoteSha == settings.lastSelectiveSyncGitHubFileSha &&
                        !settings.hasPendingSelectiveSyncChanges
                    ) {
                        val msg = "همه داده‌های انتخابی با نسخه رمزنگاری‌شده گیت‌هاب همگام هستند."
                        preferences.recordSelectiveSync(
                            newFileSha = remoteSha,
                            clearPendingChanges = true,
                            message = msg
                        )
                        return@withContext SelectiveGitHubSyncResult.AlreadySynced(remoteSha, msg)
                    }

                    if (remoteSha.isNotBlank() &&
                        remoteSha == settings.lastSelectiveSyncGitHubFileSha &&
                        settings.hasPendingSelectiveSyncChanges
                    ) {
                        if (authHeader != null) {
                            return@withContext pushInternal(
                                passphrase = passphrase,
                                owner = owner,
                                repo = repo,
                                branch = branch,
                                filePath = filePath,
                                authHeader = authHeader,
                                tokenForSanitize = token,
                                knownRemoteSha = remoteSha
                            )
                        }
                        val msg = "نسخه فایل همگام‌سازی در مخزن GitHub بدون تغییر است."
                        preferences.recordSelectiveSync(
                            newFileSha = remoteSha,
                            message = msg
                        )
                        return@withContext SelectiveGitHubSyncResult.AlreadySynced(remoteSha, msg)
                    }

                    val pullRes = applyRemoteSelectiveContent(
                        encodedContent = remoteBody.content.orEmpty(),
                        remoteSha = remoteSha,
                        passphrase = passphrase,
                        preservePendingEdits = settings.hasPendingSelectiveSyncChanges
                    )

                    when (pullRes) {
                        is SelectiveGitHubSyncResult.Error,
                        is SelectiveGitHubSyncResult.Conflict,
                        is SelectiveGitHubSyncResult.AlreadySynced -> pullRes
                        is SelectiveGitHubSyncResult.Synced -> {
                            if (settings.hasPendingSelectiveSyncChanges && authHeader != null) {
                                pushInternal(
                                    passphrase = passphrase,
                                    owner = owner,
                                    repo = repo,
                                    branch = branch,
                                    filePath = filePath,
                                    authHeader = authHeader,
                                    tokenForSanitize = token,
                                    knownRemoteSha = remoteSha,
                                    overrideDirection = "همگام‌سازی دوطرفه انتخابی (دریافت + ارسال رمزنگاری‌شده)"
                                )
                            } else {
                                pullRes
                            }
                        }
                    }
                } catch (e: Exception) {
                    val errMsg = mapNetworkError(e, tokenForSanitize, passphrase)
                    preferences.recordSelectiveSync(message = errMsg)
                    SelectiveGitHubSyncResult.Error(errMsg)
                }
            }
        }
    }

    suspend fun pullFromGitHub(passphrase: String, customPath: String? = null): SelectiveGitHubSyncResult {
        return syncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    if (passphrase.isBlank()) {
                        return@withContext SelectiveGitHubSyncResult.Error("لطفاً رمز عبور همگام‌سازی را وارد کنید.")
                    }
                    customPath?.let { preferences.setSelectiveSyncGitHubFilePath(it) }

                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext SelectiveGitHubSyncResult.Error("نام مخزن GitHub نامعتبر است.")
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.selectiveSyncGitHubFilePath.trimStart('/')
                        .ifBlank { DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH }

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
                        preferences.recordSelectiveSync(message = errMsg)
                        return@withContext SelectiveGitHubSyncResult.Error(errMsg)
                    }

                    val body = resp.body()
                        ?: return@withContext SelectiveGitHubSyncResult.Error("فایل همگام‌سازی در مخزن خالی است.")
                    applyRemoteSelectiveContent(
                        encodedContent = body.content.orEmpty(),
                        remoteSha = body.sha.trim(),
                        passphrase = passphrase,
                        preservePendingEdits = true
                    )
                } catch (e: Exception) {
                    val errMsg = mapNetworkError(e, tokenForSanitize, passphrase)
                    preferences.recordSelectiveSync(message = errMsg)
                    SelectiveGitHubSyncResult.Error(errMsg)
                }
            }
        }
    }

    suspend fun pushToGitHub(passphrase: String, customPath: String? = null): SelectiveGitHubSyncResult {
        return syncMutex.withLock {
            withContext(Dispatchers.IO) {
                var tokenForSanitize: String? = null
                try {
                    BackupCrypto.validateCreationPassphrase(passphrase).onFailure {
                        return@withContext SelectiveGitHubSyncResult.Error(
                            it.localizedMessage ?: "رمز عبور همگام‌سازی معتبر نیست."
                        )
                    }
                    customPath?.let { preferences.setSelectiveSyncGitHubFilePath(it) }

                    val settings = preferences.settingsFlow.first()
                    val repoParts = parseRepoParts(settings.githubRepo)
                        ?: return@withContext SelectiveGitHubSyncResult.Error("نام مخزن GitHub نامعتبر است.")
                    val (owner, repo) = repoParts
                    val branch = settings.githubBranch.ifBlank { "main" }
                    val filePath = settings.selectiveSyncGitHubFilePath.trimStart('/')
                        .ifBlank { DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH }

                    val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                    val token = tokenDecryptor(encryptedToken).trim()
                    tokenForSanitize = token
                    if (token.isEmpty()) {
                        val msg = "توکن دسترسی GitHub (PAT) تنظیم نشده است."
                        preferences.recordSelectiveSync(message = msg)
                        return@withContext SelectiveGitHubSyncResult.Error(msg)
                    }
                    val authHeader = "Bearer $token"

                    val existingResp = gitHubSyncApi.getFileContent(
                        authHeader = authHeader,
                        owner = owner,
                        repo = repo,
                        path = filePath,
                        branch = branch
                    )
                    var remoteSha: String? = null
                    if (existingResp.isSuccessful) {
                        remoteSha = existingResp.body()?.sha?.takeIf { it.isNotBlank() }
                        if (remoteSha != null &&
                            settings.lastSelectiveSyncGitHubFileSha.isNotBlank() &&
                            remoteSha != settings.lastSelectiveSyncGitHubFileSha
                        ) {
                            val conflictMsg = "تداخل نسخه (عدم تطابق SHA) در فایل همگام‌سازی GitHub رخ داد. ابتدا «همگام‌سازی دوطرفه» یا «دریافت» را اجرا کنید."
                            preferences.recordSelectiveSync(message = conflictMsg)
                            return@withContext SelectiveGitHubSyncResult.Conflict(remoteSha, conflictMsg)
                        }
                    } else if (existingResp.code() != 404) {
                        val errMsg = mapHttpError(existingResp.code(), owner, repo, branch, filePath, forWrite = true)
                        preferences.recordSelectiveSync(message = errMsg)
                        return@withContext SelectiveGitHubSyncResult.Error(errMsg)
                    }

                    pushInternal(
                        passphrase = passphrase,
                        owner = owner,
                        repo = repo,
                        branch = branch,
                        filePath = filePath,
                        authHeader = authHeader,
                        tokenForSanitize = token,
                        knownRemoteSha = remoteSha
                    )
                } catch (e: Exception) {
                    val errMsg = mapNetworkError(e, tokenForSanitize, passphrase)
                    preferences.recordSelectiveSync(message = errMsg)
                    SelectiveGitHubSyncResult.Error(errMsg)
                }
            }
        }
    }

    private suspend fun applyRemoteSelectiveContent(
        encodedContent: String,
        remoteSha: String,
        passphrase: String,
        preservePendingEdits: Boolean
    ): SelectiveGitHubSyncResult {
        createPreSyncSnapshot("بکاپ خودکار پیش از دریافت همگام‌سازی GitHub")

        val cleanBase64 = encodedContent.replace("\n", "").replace("\r", "").trim()
        if (cleanBase64.isEmpty()) {
            val rolledBack = restoreLastSnapshot().isSuccess
            return SelectiveGitHubSyncResult.Error("محتوای فایل همگام‌سازی در GitHub خالی است.", rolledBack)
        }

        val decodedText = runCatching {
            String(Base64.decode(cleanBase64, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrElse {
            val rolledBack = restoreLastSnapshot().isSuccess
            return SelectiveGitHubSyncResult.Error("فرمت Base64 فایل دریافتی نامعتبر است.", rolledBack)
        }

        val envelope = runCatching {
            moshi.adapter(VaultEncryptedEnvelopeDto::class.java).fromJson(decodedText)
        }.getOrNull()

        val plainJson = if (envelope != null && envelope.ciphertextBase64.isNotBlank()) {
            BackupCrypto.decryptSelectiveSyncPayload(envelope, passphrase).getOrElse { err ->
                val rolledBack = restoreLastSnapshot().isSuccess
                return SelectiveGitHubSyncResult.Error(
                    messageFa = err.localizedMessage ?: "رمزگشایی فایل همگام‌سازی ناموفق بود.",
                    rolledBack = rolledBack
                )
            }
        } else {
            val rolledBack = restoreLastSnapshot().isSuccess
            return SelectiveGitHubSyncResult.Error(
                messageFa = "ساختار فایل رمزنگاری‌شده AES-256-GCM در مخزن معتبر نیست.",
                rolledBack = rolledBack
            )
        }

        val bundle = runCatching {
            moshi.adapter(SelectiveWorkspaceBundleDto::class.java).fromJson(plainJson)
        }.getOrElse {
            val rolledBack = restoreLastSnapshot().isSuccess
            return SelectiveGitHubSyncResult.Error(
                messageFa = "ساختار JSON داده‌های انتخابی نامعتبر است؛ بازگشت خودکار انجام شد.",
                rolledBack = rolledBack
            )
        } ?: run {
            val rolledBack = restoreLastSnapshot().isSuccess
            return SelectiveGitHubSyncResult.Error("بسته داده انتخابی پس از رمزگشایی خالی است.", rolledBack)
        }

        if (bundle.formatTag != "IT_TOOLKIT_SELECTIVE_WORKSPACE_SYNC" ||
            bundle.commands.any { it.id.isBlank() } ||
            bundle.categories.any { it.id.isBlank() } ||
            bundle.notes.any { it.id.isBlank() } ||
            bundle.contracts.any { it.id.isBlank() } ||
            bundle.checklists.any { it.id.isBlank() } ||
            bundle.parameterProfiles.any { it.id.isBlank() } ||
            bundle.directoryContacts.any { it.id.isBlank() } ||
            bundle.customReferenceEntries.any { it.id.isBlank() }
        ) {
            val rolledBack = restoreLastSnapshot().isSuccess
            return SelectiveGitHubSyncResult.Error(
                messageFa = "برخی رکوردهای همگام‌سازی فاقد شناسه معتبر هستند؛ وضعیت قبلی حفظ شد.",
                rolledBack = rolledBack
            )
        }

        return try {
            dao.mergeSelectiveWorkspaceSync(
                incomingCategories = bundle.categories.map {
                    CommandCategoryEntity(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
                },
                incomingCommands = bundle.commands.map {
                    CommandItemEntity(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
                },
                incomingFavoriteIds = bundle.favoriteCommandIds.toSet(),
                incomingChecklists = bundle.checklists.map {
                    ChecklistEntity(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt)
                },
                incomingChecklistSteps = bundle.checklistSteps.map {
                    ChecklistStepEntity(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
                },
                incomingNotes = bundle.notes.map {
                    NoteEntity(it.id, it.title, it.content, it.tag, it.linkedCategoryId, it.linkedCategoryTitleSnapshot, it.linkedCommandId, it.linkedCommandTitleSnapshot, it.isPinned, it.updatedAt, it.reminderAtMillis, it.isReminderActive, NoteRepeatInterval.normalize(it.repeatInterval), it.isCompleted, if (it.isCompleted) it.completedAtMillis else null, com.example.data.local.NoteFollowUpCodec.encode(com.example.data.local.NoteFollowUpCodec.decode(it.followUpsJson)))
                },
                incomingContracts = bundle.contracts.map {
                    ContractEntity(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt)
                },
                incomingParameterProfiles = bundle.parameterProfiles.map {
                    ParameterProfileEntity(it.id, it.name, it.commandId, it.valuesJson, it.notes, it.createdAt, it.updatedAt)
                },
                preserveNewerLocalEdits = preservePendingEdits,
                incomingDirectoryContacts = bundle.directoryContacts.map {
                    DirectoryContactEntity(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
                },
                incomingCustomReferenceEntries = bundle.customReferenceEntries.map {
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
                }
            )

            bundle.appSettings?.let { syncedSettings ->
                if (!preservePendingEdits) {
                    val themeMode = runCatching { ThemeMode.valueOf(syncedSettings.themeMode) }
                        .getOrDefault(ThemeMode.SYSTEM)
                    preferences.applySyncedNonSecretAppSettings(
                        themeMode = themeMode,
                        weeklyBackupReminderEnabled = syncedSettings.weeklyBackupReminderEnabled,
                        appBiometricLockEnabled = syncedSettings.appBiometricLockEnabled,
                        navigationDisplayMode = NavigationDisplayMode.fromStoredName(syncedSettings.navigationDisplayMode),
                        compactCardDensity = syncedSettings.compactCardDensity
                    )
                }
            }

            val count = bundle.commands.size + bundle.notes.size + bundle.contracts.size +
                bundle.checklists.size + bundle.parameterProfiles.size +
                bundle.directoryContacts.size + bundle.customReferenceEntries.size
            val msg = "همگام‌سازی از گیت‌هاب انجام شد ($count مورد شامل دستورات، یادداشت‌ها، قراردادها، چک‌لیست‌ها، ارتباط با پشتیبان‌ها و تنظیمات؛ بدون پسوردها و توپولوژی شبکه)."
            preferences.recordSelectiveSync(
                newFileSha = remoteSha,
                clearPendingChanges = !preservePendingEdits,
                message = msg
            )
            SelectiveGitHubSyncResult.Synced(
                directionFa = "دریافت و ادغام از GitHub (رمزنگاری‌شده)",
                sha = remoteSha,
                syncedItemsCount = count,
                messageFa = msg
            )
        } catch (e: Exception) {
            val rolledBack = restoreLastSnapshot().isSuccess
            SelectiveGitHubSyncResult.Error(
                messageFa = "خطا در ادغام داده‌ها و بازگشت خودکار: ${sanitizeMessage(e, null, passphrase)}",
                rolledBack = rolledBack
            )
        }
    }

    private suspend fun pushInternal(
        passphrase: String,
        owner: String,
        repo: String,
        branch: String,
        filePath: String,
        authHeader: String,
        tokenForSanitize: String,
        knownRemoteSha: String?,
        overrideDirection: String? = null
    ): SelectiveGitHubSyncResult {
        BackupCrypto.validateCreationPassphrase(passphrase).onFailure {
            return SelectiveGitHubSyncResult.Error(it.localizedMessage ?: "رمز عبور همگام‌سازی معتبر نیست.")
        }
        createPreSyncSnapshot("بکاپ خودکار پیش از ارسال انتخابی به GitHub")

        val categories = dao.getAllCategoriesOnce()
        val commands = dao.getAllCommandsOnce()
        val checklists = dao.getAllChecklistsOnce()
        val checklistSteps = dao.getAllChecklistStepsOnce()
        val notes = dao.getAllNotesOnce()
        val contracts = dao.getAllContractsOnce()
        val parameterProfiles = dao.getAllParameterProfilesOnce()
        val directoryContacts = dao.getAllDirectoryContactsOnce()
        val customReferences = dao.getAllCustomReferenceEntriesOnce()
        val currentSettings = preferences.settingsFlow.first()

        // Strictly exclude Password Manager (vault_entries), remote_profiles, ssh_known_hosts, topology_maps & images
        val bundle = SelectiveWorkspaceBundleDto(
            updatedAt = System.currentTimeMillis(),
            categories = categories.map {
                SelectiveSyncCategoryDto(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
            },
            commands = commands.map {
                SelectiveSyncCommandDto(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
            },
            favoriteCommandIds = commands.filter { it.isFavorite }.map { it.id },
            checklists = checklists.map {
                SelectiveSyncChecklistDto(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt)
            },
            checklistSteps = checklistSteps.map {
                SelectiveSyncChecklistStepDto(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
            },
            notes = notes.map {
                SelectiveSyncNoteDto(it.id, it.title, it.content, it.tag, it.linkedCategoryId, it.linkedCategoryTitleSnapshot, it.linkedCommandId, it.linkedCommandTitleSnapshot, it.isPinned, it.updatedAt, it.reminderAtMillis, it.isReminderActive, it.repeatInterval, it.isCompleted, it.completedAtMillis, it.followUpsJson)
            },
            contracts = contracts.map {
                SelectiveSyncContractDto(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt)
            },
            parameterProfiles = parameterProfiles.map {
                SelectiveSyncParameterProfileDto(it.id, it.name, it.commandId, it.valuesJson, it.notes, it.createdAt, it.updatedAt)
            },
            directoryContacts = directoryContacts.map {
                SelectiveSyncDirectoryContactDto(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
            },
            customReferenceEntries = customReferences.map {
                SelectiveSyncCustomReferenceEntryDto(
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
            appSettings = SelectiveSyncAppSettingsDto(
                themeMode = currentSettings.themeMode.name,
                weeklyBackupReminderEnabled = currentSettings.weeklyBackupReminderEnabled,
                appBiometricLockEnabled = currentSettings.appBiometricLockEnabled,
                navigationDisplayMode = currentSettings.navigationDisplayMode.name,
                compactCardDensity = currentSettings.compactCardDensity
            )
        )

        val plainJson = moshi.adapter(SelectiveWorkspaceBundleDto::class.java).toJson(bundle)
        val envelope = BackupCrypto.encryptSelectiveSyncPayload(plainJson, passphrase).getOrElse { err ->
            return SelectiveGitHubSyncResult.Error(err.localizedMessage ?: "خطا در رمزنگاری بسته همگام‌سازی.")
        }

        val envelopeJson = moshi.adapter(VaultEncryptedEnvelopeDto::class.java).indent("  ").toJson(envelope)
        val base64Content = Base64.encodeToString(envelopeJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        val putResp = gitHubSyncApi.putFileContent(
            authHeader = authHeader,
            owner = owner,
            repo = repo,
            path = filePath,
            body = GitHubPutContentRequestDto(
                message = "Encrypted workspace sync ($filePath)",
                content = base64Content,
                branch = branch,
                sha = knownRemoteSha
            )
        )

        val syncedCount = commands.size + notes.size + contracts.size + checklists.size +
            parameterProfiles.size + directoryContacts.size + customReferences.size
        return if (putResp.isSuccessful) {
            val newSha = putResp.body()?.content?.sha?.takeIf { it.isNotBlank() } ?: knownRemoteSha.orEmpty()
            val msg = "همگام‌سازی رمزنگاری‌شده با GitHub ارسال شد ($syncedCount مورد؛ بدون پسوردها و توپولوژی شبکه)."
            preferences.recordSelectiveSync(
                newFileSha = newSha,
                clearPendingChanges = true,
                message = msg
            )
            SelectiveGitHubSyncResult.Synced(
                directionFa = overrideDirection ?: "ارسال رمزنگاری‌شده به GitHub",
                sha = newSha,
                syncedItemsCount = syncedCount,
                messageFa = msg
            )
        } else if (putResp.code() == 409) {
            val conflictMsg = "تداخل نسخه (HTTP 409) در فایل همگام‌سازی رخ داد؛ ابتدا دریافت و ادغام کنید."
            preferences.recordSelectiveSync(message = conflictMsg)
            SelectiveGitHubSyncResult.Conflict(knownRemoteSha.orEmpty(), conflictMsg)
        } else {
            val errMsg = mapHttpError(putResp.code(), owner, repo, branch, filePath, forWrite = true)
            preferences.recordSelectiveSync(message = errMsg)
            SelectiveGitHubSyncResult.Error(sanitizeText(errMsg, tokenForSanitize, passphrase))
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
            401 -> "احراز هویت GitHub ناموفق بود (401). لطفاً دسترسی مخزن را بررسی کنید."
            403 -> if (forWrite) {
                "دسترسی نوشتن در مخزن «$owner/$repo» رد شد (403). مجوز Contents: Read & Write را بررسی کنید."
            } else {
                "دسترسی خواندن از مخزن «$owner/$repo» رد شد (403)."
            }
            404 -> "مسیر «$filePath» در مخزن «$owner/$repo» (شاخه $branch) یافت نشد (404)."
            409 -> "تداخل SHA (کد 409) در مخزن رخ داد؛ لطفاً ابتدا دریافت و ادغام انجام دهید."
            422 -> "پارامترهای مخزن یا مسیر فایل نامعتبر است (422)."
            else -> "خطای سرور GitHub (کد $code). داده‌های محلی بدون تغییر حفظ شدند."
        }
    }

    private fun mapNetworkError(e: Exception, token: String?, passphrase: String?): String {
        return when (e) {
            is JsonDataException, is JsonEncodingException ->
                "ساختار فایل JSON همگام‌سازی معتبر نیست."
            is UnknownHostException, is ConnectException ->
                "اتصال به اینترنت یا سرور GitHub برقرار نیست."
            is SocketTimeoutException ->
                "پاسخ سرور GitHub با تاخیر مواجه شد (Timeout)."
            is SSLException ->
                "خطا در برقراری ارتباط امن SSL با GitHub."
            is IOException ->
                "خطای شبکه هنگام ارتباط با GitHub."
            else ->
                "خطا در همگام‌سازی GitHub: ${sanitizeMessage(e, token, passphrase)}"
        }
    }

    private fun sanitizeMessage(t: Throwable, token: String?, passphrase: String?): String {
        val raw = t.localizedMessage ?: t.message ?: "خطای نامشخص"
        return sanitizeText(raw, token, passphrase)
    }

    private fun sanitizeText(raw: String, token: String?, passphrase: String?): String {
        var msg = raw
        if (!token.isNullOrBlank()) msg = msg.replace(token, "***")
        if (!passphrase.isNullOrBlank()) msg = msg.replace(passphrase, "***")
        msg = msg.replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer ***")
        msg = msg.replace(Regex("github_pat_[A-Za-z0-9_]+"), "github_pat_***")
        msg = msg.replace(Regex("gh[pousr]_[A-Za-z0-9_]+"), "gh_***")
        return msg.take(180)
    }
}

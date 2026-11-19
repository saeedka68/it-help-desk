package com.example.data

import android.util.Base64
import com.example.BuildConfig
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDao
import com.example.data.local.CommandItemEntity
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
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

sealed class OnlineUpdateResult {
    data class UpdateAvailable(
        val manifest: RemoteManifestDto,
        val hasNewCatalog: Boolean,
        val hasNewAppBinary: Boolean
    ) : OnlineUpdateResult()

    data class UpToDate(val currentVersion: String) : OnlineUpdateResult()
    data class Error(val messageFa: String) : OnlineUpdateResult()
}

sealed class GitHubPushResult {
    data class Success(val catalogVersion: String, val messageFa: String) : GitHubPushResult()
    data class Error(val messageFa: String) : GitHubPushResult()
}

class CommandRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences,
    private val updateApi: UpdateApi = UpdateApi.create(),
    private val moshi: Moshi = UpdateApi.createMoshi(),
    private val gitHubSyncApi: GitHubSyncApi = GitHubSyncApi.create(moshi)
) {
    private val gitHubPushMutex = Mutex()
    val categoriesFlow: Flow<List<CommandCategoryEntity>> = dao.observeCategories()
    val commandsFlow: Flow<List<CommandItemEntity>> = dao.observeAllCommands()
    val attachmentsFlow: Flow<List<AttachmentEntity>> = dao.observeAllAttachments()
    val settingsFlow: Flow<AppSettings> = preferences.settingsFlow

    suspend fun ensureSeeded() {
        withContext(Dispatchers.IO) {
            if (dao.getCategoryCount() == 0 && dao.getCommandCount() == 0) {
                dao.upsertCategories(SeedCatalog.categories)
                dao.upsertCommands(SeedCatalog.commands)
            }
        }
    }

    suspend fun toggleFavorite(commandId: String, current: Boolean) {
        withContext(Dispatchers.IO) {
            dao.setFavorite(commandId, !current)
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
        requiresAdmin: Boolean
    ): String {
        return withContext(Dispatchers.IO) {
            val existing = existingId?.let { dao.getCommandById(it) }
            val entity = if (existing != null) {
                existing.copy(
                    categoryId = categoryId,
                    titleFa = titleFa.trim(),
                    command = command.trim(),
                    descriptionFa = descriptionFa.trim(),
                    notesFa = notesFa.trim(),
                    requiresAdmin = requiresAdmin,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                val count = dao.getCommandCount()
                CommandItemEntity(
                    id = "custom_cmd_${UUID.randomUUID().toString().take(8)}",
                    categoryId = categoryId,
                    command = command.trim(),
                    titleFa = titleFa.trim(),
                    descriptionFa = descriptionFa.trim(),
                    notesFa = notesFa.trim(),
                    requiresAdmin = requiresAdmin,
                    isCustom = true,
                    sortOrder = 1000 + count,
                    updatedAt = System.currentTimeMillis()
                )
            }
            dao.upsertCommand(entity)
            entity.id
        }
    }

    suspend fun deleteCommand(commandId: String) {
        withContext(Dispatchers.IO) {
            val attached = dao.getAttachmentsForCommandOnce(commandId)
            attached.forEach { AttachmentStorage.deleteLocalFile(it.localPath) }
            dao.deleteAttachmentsForCommand(commandId)
            dao.deleteCommandById(commandId)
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
            entity.id
        }
    }

    suspend fun deleteCategory(categoryId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteCustomCategoryWithCommands(categoryId)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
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

    suspend fun pushCatalogToGitHub(changelogFa: String? = null): GitHubPushResult {
        return gitHubPushMutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val settings = preferences.settingsFlow.first()
                    val encryptedToken = preferences.encryptedGitHubTokenFlow.first()
                    val token = TokenCrypto.decrypt(encryptedToken).trim()
                    if (token.isEmpty()) {
                        val msg = "توکن دسترسی GitHub (PAT) تنظیم نشده است."
                        preferences.recordGitHubPush(message = msg)
                        return@withContext GitHubPushResult.Error(msg)
                    }

                    val parts = settings.githubRepo.trim('/').split('/')
                    if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                        val msg = "نام مخزن GitHub نامعتبر است (فرمت صحیح: owner/repo)."
                        preferences.recordGitHubPush(message = msg)
                        return@withContext GitHubPushResult.Error(msg)
                    }

                    val owner = parts[0]
                    val repo = parts[1]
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

                    var existingSha: String? = null
                    var remoteManifest: RemoteManifestDto? = null
                    if (existingResp.isSuccessful) {
                        val body = existingResp.body()
                        existingSha = body?.sha?.takeIf { it.isNotBlank() }
                        val encoded = body?.content.orEmpty().replace("\n", "").replace("\r", "")
                        if (encoded.isNotBlank()) {
                            runCatching {
                                val decodedJson = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                                moshi.adapter(RemoteManifestDto::class.java).fromJson(decodedJson)
                            }.onSuccess { parsed ->
                                remoteManifest = parsed
                            }
                        }
                    } else if (existingResp.code() == 401 || existingResp.code() == 403) {
                        val msg = "توکن GitHub نامعتبر است یا مجوز نوشتن (Contents: Read & Write) ندارد."
                        preferences.recordGitHubPush(message = msg)
                        return@withContext GitHubPushResult.Error(msg)
                    } else if (existingResp.code() != 404) {
                        val msg = "خطا در دریافت وضعیت فایل از GitHub (کد ${existingResp.code()})"
                        preferences.recordGitHubPush(message = msg)
                        return@withContext GitHubPushResult.Error(msg)
                    }

                    val categories = dao.getAllCategoriesOnce()
                    val commands = dao.getAllCommandsOnce()
                    val nextCatalogVersion = computeNextCatalogVersion(
                        localVersion = settings.catalogVersion,
                        remoteVersion = remoteManifest?.catalogVersion
                    )
                    val summaryChangelog = changelogFa?.takeIf { it.isNotBlank() }
                        ?: "به‌روزرسانی خودکار از It ToolKit (${commands.size} دستور در ${categories.size} دسته)"

                    val manifest = RemoteManifestDto(
                        catalogVersion = nextCatalogVersion,
                        minAppVersionCode = remoteManifest?.minAppVersionCode ?: 1,
                        latestAppVersionCode = remoteManifest?.latestAppVersionCode ?: BuildConfig.VERSION_CODE,
                        latestAppVersionName = remoteManifest?.latestAppVersionName ?: BuildConfig.VERSION_NAME,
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
                            message = "Sync $filePath v$nextCatalogVersion from It ToolKit",
                            content = base64Content,
                            branch = branch,
                            sha = existingSha
                        )
                    )

                    if (putResp.isSuccessful) {
                        val successMsg = "با موفقیت به گیت‌هاب پوش شد (نسخه $nextCatalogVersion • ${commands.size} دستور)"
                        preferences.recordGitHubPush(
                            newCatalogVersion = nextCatalogVersion,
                            message = successMsg
                        )
                        GitHubPushResult.Success(nextCatalogVersion, successMsg)
                    } else {
                        val errMsg = when (putResp.code()) {
                            401, 403 -> "دسترسی نوشتن در مخزن رد شد (کد ${putResp.code()}). توکن را بررسی کنید."
                            404 -> "مخزن «$owner/$repo» یا شاخه «$branch» یافت نشد."
                            409 -> "تداخل نسخه در GitHub رخ داد؛ لطفاً دوباره Push بزنید."
                            422 -> "خطای اعتبارسنجی GitHub (شاخه یا مسیر فایل را بررسی کنید)."
                            else -> "خطا در ارسال به GitHub (کد ${putResp.code()})"
                        }
                        preferences.recordGitHubPush(message = errMsg)
                        GitHubPushResult.Error(errMsg)
                    }
                } catch (e: Exception) {
                    val errMsg = "خطا در اتصال به GitHub: ${e.localizedMessage ?: "بررسی اینترنت"}"
                    preferences.recordGitHubPush(message = errMsg)
                    GitHubPushResult.Error(errMsg)
                }
            }
        }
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

    private fun compareDottedVersions(v1: String, v2: String): Int {
        val p1 = v1.split('.').map { it.toIntOrNull() ?: 0 }
        val p2 = v2.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(p1.size, p2.size)
        for (i in 0 until maxLen) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return v1.compareTo(v2)
    }

    suspend fun checkOnlineUpdate(manifestUrl: String, currentCatalogVersion: String): OnlineUpdateResult {
        val cleanUrl = manifestUrl.trim()
        if (cleanUrl.isBlank()) {
            return OnlineUpdateResult.Error("آدرس مخزن آپدیت آنلاین وارد نشده است. آدرس فایل JSON مانیفست را وارد کنید.")
        }
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return OnlineUpdateResult.Error("آدرس باید با https:// یا http:// شروع شود.")
        }

        return withContext(Dispatchers.IO) {
            try {
                val manifest = updateApi.fetchManifest(cleanUrl)
                val hasNewCatalog = manifest.catalogVersion.isNotBlank() &&
                    manifest.catalogVersion != currentCatalogVersion &&
                    (manifest.categories.isNotEmpty() || manifest.commands.isNotEmpty())
                val hasNewApp = manifest.latestAppVersionCode > BuildConfig.VERSION_CODE

                if (!hasNewCatalog && !hasNewApp) {
                    preferences.recordUpdateCheck(
                        message = "بررسی شد: نسخه فعلی به‌روز است (${currentCatalogVersion})"
                    )
                    OnlineUpdateResult.UpToDate(currentCatalogVersion)
                } else {
                    preferences.recordUpdateCheck(
                        message = "نسخه جدید یافت شد: کاتالوگ ${manifest.catalogVersion}"
                    )
                    OnlineUpdateResult.UpdateAvailable(
                        manifest = manifest,
                        hasNewCatalog = hasNewCatalog,
                        hasNewAppBinary = hasNewApp
                    )
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "خطا در برقراری ارتباط با سرور"
                preferences.recordUpdateCheck(message = "خطا در بررسی آپدیت")
                OnlineUpdateResult.Error("دریافت آپدیت ناموفق بود: $msg")
            }
        }
    }

    suspend fun applyRemoteManifest(manifest: RemoteManifestDto): Result<Int> {
        return withContext(Dispatchers.IO) {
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
                        requiresAdmin = dto.requiresAdmin,
                        isCustom = false,
                        sortOrder = dto.sortOrder,
                        updatedAt = System.currentTimeMillis()
                    )
                }
                dao.replaceNonCustomCatalog(categories, commands)
                preferences.recordUpdateCheck(
                    newCatalogVersion = manifest.catalogVersion,
                    message = "آپدیت کاتالوگ به نسخه ${manifest.catalogVersion} با موفقیت اعمال شد"
                )
                Result.success(commands.size)
            } catch (e: Exception) {
                Result.failure(e)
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
                        requiresAdmin = dto.requiresAdmin,
                        isFavorite = old?.isFavorite ?: false,
                        isCustom = old?.isCustom ?: true,
                        lastCopiedAt = old?.lastCopiedAt ?: 0L,
                        copyCount = old?.copyCount ?: 0,
                        sortOrder = dto.sortOrder,
                        updatedAt = System.currentTimeMillis()
                    )
                }

                dao.upsertCategories(catEntities)
                dao.upsertCommands(cmdEntities)
                Result.success(catEntities.size to cmdEntities.size)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun resetToDefaults() {
        withContext(Dispatchers.IO) {
            dao.resetToBundledDefaults(SeedCatalog.categories, SeedCatalog.commands)
            preferences.resetCatalogVersion()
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
                    command = "Clear-DnsClientCache",
                    titleFa = "پاک‌سازی کش DNS ویندوز",
                    descriptionFa = "خالی کردن حافظه موقت DNS برای دریافت رکوردهای جدید از سرور",
                    notesFa = "معادل ipconfig /flushdns در پاورشل",
                    requiresAdmin = false,
                    sortOrder = 1
                )
            )
        )
        return moshi.adapter(RemoteManifestDto::class.java).indent("  ").toJson(sample)
    }
}

package com.example.data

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
import com.example.data.remote.CatalogExportBundleDto
import com.example.data.remote.RemoteCategoryDto
import com.example.data.remote.RemoteCommandDto
import com.example.data.remote.RemoteManifestDto
import com.example.data.remote.UpdateApi
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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

class CommandRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences,
    private val updateApi: UpdateApi = UpdateApi.create(),
    private val moshi: Moshi = UpdateApi.createMoshi()
) {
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

package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.data.worker.ContractNotificationScheduler
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@JsonClass(generateAdapter = true)
data class BackupCategoryDto(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val iconKey: String,
    val accentHex: Long,
    val sortOrder: Int,
    val isCustom: Boolean = false,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupCommandDto(
    val id: String,
    val categoryId: String,
    val command: String,
    val titleFa: String,
    val descriptionFa: String,
    val notesFa: String = "",
    val shellType: String = "PowerShell",
    val requiresAdmin: Boolean = true,
    val isFavorite: Boolean = false,
    val isCustom: Boolean = false,
    val lastCopiedAt: Long = 0L,
    val copyCount: Int = 0,
    val sortOrder: Int = 0,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupAttachmentDto(
    val id: String,
    val commandId: String,
    val fileName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long,
    val isImage: Boolean,
    val captionFa: String = "",
    val createdAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupNoteDto(
    val id: String,
    val title: String,
    val content: String,
    val tag: String = "",
    val linkedCategoryId: String? = null,
    val linkedCategoryTitleSnapshot: String = "",
    val linkedCommandId: String? = null,
    val linkedCommandTitleSnapshot: String = "",
    val isPinned: Boolean = false,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupVaultEntryDto(
    val id: String,
    val title: String,
    val category: String = "",
    val host: String = "",
    val username: String = "",
    val encryptedPassword: String = "",
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupRemoteProfileDto(
    val id: String,
    val protocol: String,
    val title: String,
    val host: String,
    val port: Int,
    val username: String = "",
    val domain: String = "",
    val authType: String = "PASSWORD",
    val saveSecret: Boolean = false,
    val encryptedPassword: String = "",
    val encryptedPrivateKey: String = "",
    val encryptedKeyPassphrase: String = "",
    val rdpFullscreen: Boolean = true,
    val rdpWidth: Int = 1920,
    val rdpHeight: Int = 1080,
    val notes: String = "",
    val lastConnectedAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupKnownHostDto(
    val hostPortKey: String,
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
    val firstTrustedAt: Long = 0L,
    val lastVerifiedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupContractDto(
    val id: String,
    val title: String,
    val partyOrVendor: String = "",
    val category: String = "",
    val contractCode: String = "",
    val startDateMillis: Long,
    val endDateMillis: Long,
    val reminderDaysBefore: Int = 30,
    val autoNotify: Boolean = true,
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupTopologyMapDto(
    val id: String,
    val title: String,
    val category: String = "",
    val filePath: String,
    val fileType: String,
    val description: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val archiveFileName: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupChecklistDto(
    val id: String,
    val title: String,
    val category: String = "",
    val description: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupChecklistStepDto(
    val id: String,
    val checklistId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class BackupDirectoryContactDto(
    val id: String,
    val name: String,
    val roleOrCompany: String = "",
    val phone: String = "",
    val extensionOrEmail: String = "",
    val notes: String = "",
    val tag: String = "",
    val isPinned: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class FullBackupArchiveDto(
    val formatTag: String = FullBackupManager.FORMAT_TAG,
    val schemaVersion: Int = FullBackupManager.CURRENT_SCHEMA_VERSION,
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val appVersionCode: Int = BuildConfig.VERSION_CODE,
    val exportedAt: Long = System.currentTimeMillis(),
    val categories: List<BackupCategoryDto> = emptyList(),
    val commands: List<BackupCommandDto> = emptyList(),
    val attachments: List<BackupAttachmentDto> = emptyList(),
    val notes: List<BackupNoteDto> = emptyList(),
    val vaultEntries: List<BackupVaultEntryDto> = emptyList(),
    val remoteProfiles: List<BackupRemoteProfileDto> = emptyList(),
    val sshKnownHosts: List<BackupKnownHostDto> = emptyList(),
    val contracts: List<BackupContractDto> = emptyList(),
    val topologyMaps: List<BackupTopologyMapDto> = emptyList(),
    val checklists: List<BackupChecklistDto> = emptyList(),
    val checklistSteps: List<BackupChecklistStepDto> = emptyList(),
    val directoryContacts: List<BackupDirectoryContactDto> = emptyList()
)

data class BackupPreviewSummary(
    val sourceUri: Uri,
    val appVersionName: String,
    val appVersionCode: Int,
    val exportedAt: Long,
    val categoryCount: Int,
    val commandCount: Int,
    val noteCount: Int,
    val contractCount: Int,
    val topologyCount: Int,
    val topologyFileCount: Int,
    val checklistCount: Int,
    val contactCount: Int,
    val vaultCount: Int,
    val remoteProfileCount: Int
)

data class BackupExportSummary(
    val exportedAt: Long,
    val totalRecords: Int,
    val topologyFileCount: Int,
    val archiveBytesCount: Long
)

data class BackupRestoreSummary(
    val totalRecords: Int,
    val restoredTopologyFiles: Int,
    val missingTopologyFilesCount: Int
)

object FullBackupManager {
    const val FORMAT_TAG = "IT_TOOLKIT_FULL_BACKUP"
    const val CURRENT_SCHEMA_VERSION = 1
    private const val BACKUP_JSON_ENTRY = "backup_data.json"
    private const val TOPOLOGIES_ENTRY_PREFIX = "topologies/"
    private const val MAX_JSON_ENTRY_BYTES = 16L * 1024L * 1024L // 16 MB
    private const val MAX_TOTAL_RESTORE_BYTES = 200L * 1024L * 1024L // 200 MB safety ceiling

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(FullBackupArchiveDto::class.java)
    }

    suspend fun exportBackupToUri(
        context: Context,
        dao: CommandDao,
        outputUri: Uri
    ): Result<BackupExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = collectBackupPayload(context, dao)
            val jsonBytes = payloadAdapter.toJson(payload).toByteArray(Charsets.UTF_8)
            val topologiesDir = TopologyStorage.getTopologiesDir(context)
            val topologyFiles = topologiesDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()

            var writtenBytes = 0L
            context.contentResolver.openOutputStream(outputUri)?.use { rawOut ->
                val countingStream = object : OutputStream() {
                    override fun write(b: Int) {
                        rawOut.write(b)
                        writtenBytes++
                    }

                    override fun write(b: ByteArray, off: Int, len: Int) {
                        rawOut.write(b, off, len)
                        writtenBytes += len
                    }

                    override fun flush() {
                        rawOut.flush()
                    }
                }
                ZipOutputStream(countingStream).use { zipOut ->
                    zipOut.putNextEntry(ZipEntry(BACKUP_JSON_ENTRY))
                    zipOut.write(jsonBytes)
                    zipOut.closeEntry()

                    topologyFiles.forEach { file ->
                        val cleanName = sanitizeFileName(file.name)
                        if (cleanName.isNotBlank()) {
                            zipOut.putNextEntry(ZipEntry("$TOPOLOGIES_ENTRY_PREFIX$cleanName"))
                            file.inputStream().use { input ->
                                input.copyTo(zipOut, bufferSize = 16 * 1024)
                            }
                            zipOut.closeEntry()
                        }
                    }
                }
            } ?: error("امکان نوشتن در فایل بکاپ انتخاب‌شده وجود ندارد.")

            val totalRecords = payload.categories.size +
                payload.commands.size +
                payload.attachments.size +
                payload.notes.size +
                payload.vaultEntries.size +
                payload.remoteProfiles.size +
                payload.sshKnownHosts.size +
                payload.contracts.size +
                payload.topologyMaps.size +
                payload.checklists.size +
                payload.checklistSteps.size +
                payload.directoryContacts.size

            BackupExportSummary(
                exportedAt = payload.exportedAt,
                totalRecords = totalRecords,
                topologyFileCount = topologyFiles.size,
                archiveBytesCount = writtenBytes
            )
        }
    }

    suspend fun inspectBackupUri(
        context: Context,
        inputUri: Uri
    ): Result<BackupPreviewSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val (payload, topologyFileNames) = context.contentResolver.openInputStream(inputUri)?.use { stream ->
                readAndValidateArchive(stream = stream, stagingDir = null)
            } ?: error("دسترسی به فایل بکاپ انتخاب‌شده امکان‌پذیر نیست.")

            BackupPreviewSummary(
                sourceUri = inputUri,
                appVersionName = payload.appVersionName,
                appVersionCode = payload.appVersionCode,
                exportedAt = payload.exportedAt,
                categoryCount = payload.categories.size,
                commandCount = payload.commands.size,
                noteCount = payload.notes.size,
                contractCount = payload.contracts.size,
                topologyCount = payload.topologyMaps.size,
                topologyFileCount = topologyFileNames.size,
                checklistCount = payload.checklists.size,
                contactCount = payload.directoryContacts.size,
                vaultCount = payload.vaultEntries.size,
                remoteProfileCount = payload.remoteProfiles.size
            )
        }
    }

    suspend fun restoreBackupFromUri(
        context: Context,
        dao: CommandDao,
        inputUri: Uri
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "backup_restore_${UUID.randomUUID().toString().take(10)}").apply {
            mkdirs()
        }
        try {
            runCatching {
                val (payload, extractedFiles) = context.contentResolver.openInputStream(inputUri)?.use { stream ->
                    readAndValidateArchive(stream = stream, stagingDir = stagingDir)
                } ?: error("دسترسی به فایل بکاپ انتخاب‌شده امکان‌پذیر نیست.")

                val targetTopologiesDir = TopologyStorage.getTopologiesDir(context)
                // Clean old internal topology files only AFTER archive extraction & JSON validation passed
                targetTopologiesDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.isFile) oldFile.delete()
                }

                var restoredFilesCount = 0
                val restoredPathByName = mutableMapOf<String, String>()
                extractedFiles.forEach { fileName ->
                    val staged = File(stagingDir, fileName)
                    if (staged.exists() && staged.isFile) {
                        val dest = File(targetTopologiesDir, fileName)
                        staged.inputStream().use { input ->
                            dest.outputStream().use { out ->
                                input.copyTo(out, bufferSize = 16 * 1024)
                            }
                        }
                        restoredPathByName[fileName] = dest.absolutePath
                        restoredFilesCount++
                    }
                }

                var missingTopologyFilesCount = 0
                val mappedTopologies = payload.topologyMaps.map { dto ->
                    val candidateName = dto.archiveFileName.ifBlank {
                        File(dto.filePath).name
                    }.let(::sanitizeFileName)
                    val restoredPath = restoredPathByName[candidateName]
                    if (restoredPath == null && candidateName.isNotBlank()) {
                        missingTopologyFilesCount++
                    }
                    TopologyMapEntity(
                        id = dto.id,
                        title = dto.title,
                        category = dto.category,
                        filePath = restoredPath ?: File(targetTopologiesDir, candidateName).absolutePath,
                        fileType = dto.fileType,
                        description = dto.description,
                        createdAt = dto.createdAt,
                        updatedAt = dto.updatedAt
                    )
                }

                dao.restoreFullDatabaseBackup(
                    categories = payload.categories.map {
                        CommandCategoryEntity(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
                    },
                    commands = payload.commands.map {
                        CommandItemEntity(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
                    },
                    attachments = payload.attachments.map {
                        AttachmentEntity(it.id, it.commandId, it.fileName, it.mimeType, it.localPath, it.sizeBytes, it.isImage, it.captionFa, it.createdAt)
                    },
                    notes = payload.notes.map {
                        NoteEntity(it.id, it.title, it.content, it.tag, it.linkedCategoryId, it.linkedCategoryTitleSnapshot, it.linkedCommandId, it.linkedCommandTitleSnapshot, it.isPinned, it.updatedAt)
                    },
                    vaultEntries = payload.vaultEntries.map {
                        VaultEntryEntity(it.id, it.title, it.category, it.host, it.username, it.encryptedPassword, it.notes, it.createdAt, it.updatedAt)
                    },
                    remoteProfiles = payload.remoteProfiles.map {
                        RemoteProfileEntity(it.id, it.protocol, it.title, it.host, it.port, it.username, it.domain, it.authType, it.saveSecret, it.encryptedPassword, it.encryptedPrivateKey, it.encryptedKeyPassphrase, it.rdpFullscreen, it.rdpWidth, it.rdpHeight, it.notes, it.lastConnectedAt, it.updatedAt)
                    },
                    sshKnownHosts = payload.sshKnownHosts.map {
                        SshKnownHostEntity(it.hostPortKey, it.host, it.port, it.keyType, it.fingerprintSha256, it.publicKeyBase64, it.firstTrustedAt, it.lastVerifiedAt)
                    },
                    contracts = payload.contracts.map {
                        ContractEntity(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt)
                    },
                    topologyMaps = mappedTopologies,
                    checklists = payload.checklists.map {
                        ChecklistEntity(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt)
                    },
                    checklistSteps = payload.checklistSteps.map {
                        ChecklistStepEntity(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
                    },
                    directoryContacts = payload.directoryContacts.map {
                        DirectoryContactEntity(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
                    }
                )

                if (payload.contracts.isNotEmpty()) {
                    ContractNotificationScheduler.ensurePeriodicScheduled(context)
                    ContractNotificationScheduler.triggerImmediateCheck(context)
                }

                val totalRecords = payload.categories.size +
                    payload.commands.size +
                    payload.attachments.size +
                    payload.notes.size +
                    payload.vaultEntries.size +
                    payload.remoteProfiles.size +
                    payload.sshKnownHosts.size +
                    payload.contracts.size +
                    mappedTopologies.size +
                    payload.checklists.size +
                    payload.checklistSteps.size +
                    payload.directoryContacts.size

                BackupRestoreSummary(
                    totalRecords = totalRecords,
                    restoredTopologyFiles = restoredFilesCount,
                    missingTopologyFilesCount = missingTopologyFilesCount
                )
            }
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private suspend fun collectBackupPayload(context: Context, dao: CommandDao): FullBackupArchiveDto {
        return FullBackupArchiveDto(
            exportedAt = System.currentTimeMillis(),
            categories = dao.getAllCategoriesOnce().map {
                BackupCategoryDto(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
            },
            commands = dao.getAllCommandsOnce().map {
                BackupCommandDto(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
            },
            attachments = dao.getAllAttachmentsOnce().map {
                BackupAttachmentDto(it.id, it.commandId, it.fileName, it.mimeType, it.localPath, it.sizeBytes, it.isImage, it.captionFa, it.createdAt)
            },
            notes = dao.getAllNotesOnce().map {
                BackupNoteDto(it.id, it.title, it.content, it.tag, it.linkedCategoryId, it.linkedCategoryTitleSnapshot, it.linkedCommandId, it.linkedCommandTitleSnapshot, it.isPinned, it.updatedAt)
            },
            vaultEntries = dao.getAllVaultEntriesOnce().map {
                BackupVaultEntryDto(it.id, it.title, it.category, it.host, it.username, it.encryptedPassword, it.notes, it.createdAt, it.updatedAt)
            },
            remoteProfiles = dao.getAllRemoteProfilesOnce().map {
                BackupRemoteProfileDto(it.id, it.protocol, it.title, it.host, it.port, it.username, it.domain, it.authType, it.saveSecret, it.encryptedPassword, it.encryptedPrivateKey, it.encryptedKeyPassphrase, it.rdpFullscreen, it.rdpWidth, it.rdpHeight, it.notes, it.lastConnectedAt, it.updatedAt)
            },
            sshKnownHosts = dao.getAllKnownHostsOnce().map {
                BackupKnownHostDto(it.hostPortKey, it.host, it.port, it.keyType, it.fingerprintSha256, it.publicKeyBase64, it.firstTrustedAt, it.lastVerifiedAt)
            },
            contracts = dao.getAllContractsOnce().map {
                BackupContractDto(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt)
            },
            topologyMaps = dao.getAllTopologyMapsOnce().map {
                BackupTopologyMapDto(
                    id = it.id,
                    title = it.title,
                    category = it.category,
                    filePath = it.filePath,
                    fileType = it.fileType,
                    description = it.description,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    archiveFileName = sanitizeFileName(File(it.filePath).name)
                )
            },
            checklists = dao.getAllChecklistsOnce().map {
                BackupChecklistDto(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt)
            },
            checklistSteps = dao.getAllChecklistStepsOnce().map {
                BackupChecklistStepDto(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
            },
            directoryContacts = dao.getAllDirectoryContactsOnce().map {
                BackupDirectoryContactDto(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
            }
        )
    }

    internal fun readAndValidateArchive(
        stream: InputStream,
        stagingDir: File?
    ): Pair<FullBackupArchiveDto, List<String>> {
        val buffered = BufferedInputStream(stream, 16 * 1024)
        buffered.mark(4)
        val header = ByteArray(2)
        val readHeader = buffered.read(header)
        buffered.reset()
        if (readHeader < 2 || header[0] != 'P'.code.toByte() || header[1] != 'K'.code.toByte()) {
            error("فایل انتخاب‌شده یک آرشیو بکاپ معتبر (ZIP) نیست یا آسیب دیده است.")
        }

        var jsonText: String? = null
        val topologyFiles = mutableListOf<String>()
        var totalExtractedBytes = 0L

        ZipInputStream(buffered).use { zipIn ->
            val buf = ByteArray(16 * 1024)
            var entry = zipIn.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.replace('\\', '/')
                    if (name == BACKUP_JSON_ENTRY) {
                        val baos = ByteArrayOutputStream()
                        var entryBytes = 0L
                        while (true) {
                            val r = zipIn.read(buf)
                            if (r <= 0) break
                            entryBytes += r
                            totalExtractedBytes += r
                            if (entryBytes > MAX_JSON_ENTRY_BYTES || totalExtractedBytes > MAX_TOTAL_RESTORE_BYTES) {
                                error("حجم فایل بکاپ از سقف مجاز ایمنی بیشتر است.")
                            }
                            baos.write(buf, 0, r)
                        }
                        jsonText = baos.toString(Charsets.UTF_8.name())
                    } else if (name.startsWith(TOPOLOGIES_ENTRY_PREFIX)) {
                        val rawLeaf = name.removePrefix(TOPOLOGIES_ENTRY_PREFIX)
                        val cleanLeaf = sanitizeFileName(rawLeaf)
                        if (cleanLeaf.isNotBlank() && !rawLeaf.contains("..")) {
                            topologyFiles.add(cleanLeaf)
                            if (stagingDir != null) {
                                val outFile = File(stagingDir, cleanLeaf)
                                // Zip Slip canonical guard
                                if (!outFile.canonicalPath.startsWith(stagingDir.canonicalPath + File.separator)) {
                                    error("مسیر نامعتبر داخل آرشیو بکاپ شناسایی شد.")
                                }
                                outFile.outputStream().use { out ->
                                    while (true) {
                                        val r = zipIn.read(buf)
                                        if (r <= 0) break
                                        totalExtractedBytes += r
                                        if (totalExtractedBytes > MAX_TOTAL_RESTORE_BYTES) {
                                            error("حجم کل فایل‌های داخل بکاپ از سقف مجاز بیشتر است.")
                                        }
                                        out.write(buf, 0, r)
                                    }
                                }
                            } else {
                                // Validate readability without writing to disk during preview
                                while (true) {
                                    val r = zipIn.read(buf)
                                    if (r <= 0) break
                                    totalExtractedBytes += r
                                    if (totalExtractedBytes > MAX_TOTAL_RESTORE_BYTES) {
                                        error("حجم کل فایل‌های داخل بکاپ از سقف مجاز بیشتر است.")
                                    }
                                }
                            }
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }

        val rawJson = jsonText?.takeIf { it.isNotBlank() }
            ?: error("فایل بکاپ ناقص است (فایل اطلاعات backup_data.json یافت نشد).")

        val payload = runCatching { payloadAdapter.fromJson(rawJson) }.getOrNull()
            ?: error("ساختار JSON داخل فایل بکاپ نامعتبر یا خراب است.")

        if (payload.formatTag != FORMAT_TAG) {
            error("فرمت این فایل بکاپ با این نسخه از برنامه سازگار نیست.")
        }
        if (payload.schemaVersion <= 0 || payload.schemaVersion > CURRENT_SCHEMA_VERSION) {
            error("نسخه ساختار بکاپ (${payload.schemaVersion}) پشتیبانی نمی‌شود.")
        }
        if (payload.exportedAt <= 0L) {
            error("اطلاعات زمانی فایل بکاپ معتبر نیست.")
        }
        if (payload.commands.any { it.id.isBlank() } ||
            payload.categories.any { it.id.isBlank() } ||
            payload.checklists.any { it.id.isBlank() } ||
            payload.directoryContacts.any { it.id.isBlank() }
        ) {
            error("برخی رکوردهای داخل فایل بکاپ فاقد شناسه معتبر هستند.")
        }

        return payload to topologyFiles.distinct()
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base == "." || base == ".." || base.isBlank()) return ""
        return base.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_")
    }
}

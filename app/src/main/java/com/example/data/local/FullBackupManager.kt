package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.data.worker.BackupReminderScheduler
import com.example.data.worker.ContractNotificationScheduler
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupPassphraseRequiredException(
    message: String = "برای باز کردن و بررسی این فایل بکاپ رمزنگاری‌شده، رمز عبور را وارد کنید."
) : IllegalStateException(message)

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
    val createdAt: Long = 0L,
    val archiveFileName: String = ""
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
    val updatedAt: Long = 0L,
    val reminderAtMillis: Long? = null,
    val isReminderActive: Boolean = false,
    val repeatInterval: String = NoteRepeatInterval.NONE,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val followUpsJson: String = "[]"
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
    val updatedAt: Long = 0L,
    val portablePlainPassword: String? = null,
    val ipsJson: String = "[]",
    val credentialsMetaJson: String = "[]",
    val encryptedCredentialsJson: String = "",
    val portablePlainCredentialsJson: String? = null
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
    val updatedAt: Long = 0L,
    val portablePlainPassword: String? = null,
    val portablePlainPrivateKey: String? = null,
    val portablePlainKeyPassphrase: String? = null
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
    val updatedAt: Long = 0L,
    val attachmentsJson: String = "[]"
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
    val updatedAt: Long = 0L,
    val attachmentsJson: String = "[]"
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
data class BackupParameterProfileDto(
    val id: String,
    val name: String,
    val commandId: String = "",
    val valuesJson: String = "{}",
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val attachmentsJson: String = "[]"
)

@JsonClass(generateAdapter = true)
data class BackupCustomReferenceEntryDto(
    val id: String,
    val kind: String = CustomReferenceKind.PORT,
    val codeOrPort: String,
    val protocolOrSource: String = "",
    val titleFa: String,
    val descriptionFa: String = "",
    val noteFa: String = "",
    val isCustom: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupProjectDto(
    val id: String,
    val title: String,
    val description: String = "",
    val category: String = "",
    val status: String = ProjectStatus.ACTIVE,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupProjectTaskDto(
    val id: String,
    val projectId: String? = null,
    val title: String,
    val priority: String = TaskPriority.MEDIUM,
    val dueDateMillis: Long? = null,
    val status: String = TaskStatus.TODO,
    val notes: String = "",
    val subtasksJson: String = "[]",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * Non-secret application configuration persisted inside encrypted local backups.
 * Never stores GitHub PAT tokens or raw credentials.
 */
@JsonClass(generateAdapter = true)
data class BackupAppSettingsDto(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val catalogVersion: String = SeedCatalog.BUNDLED_VERSION,
    val remoteManifestUrl: String = DEFAULT_MANIFEST_URL,
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val githubBranch: String = DEFAULT_GITHUB_BRANCH,
    val githubFilePath: String = DEFAULT_GITHUB_FILE_PATH,
    val selectiveSyncGitHubFilePath: String = DEFAULT_SELECTIVE_SYNC_GITHUB_FILE_PATH,
    val vaultGitHubFilePath: String = DEFAULT_VAULT_GITHUB_FILE_PATH,
    val weeklyBackupReminderEnabled: Boolean = false,
    val appBiometricLockEnabled: Boolean = false,
    val navigationDisplayMode: String = NavigationDisplayMode.HOME_GRID.name,
    val compactCardDensity: Boolean = false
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
    val directoryContacts: List<BackupDirectoryContactDto> = emptyList(),
    val parameterProfiles: List<BackupParameterProfileDto> = emptyList(),
    val customReferenceEntries: List<BackupCustomReferenceEntryDto> = emptyList(),
    val projects: List<BackupProjectDto> = emptyList(),
    val projectTasks: List<BackupProjectTaskDto> = emptyList(),
    val appSettings: BackupAppSettingsDto? = null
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
    val remoteProfileCount: Int,
    val parameterProfileCount: Int = 0,
    val customReferenceCount: Int = 0,
    val projectCount: Int = 0,
    val projectTaskCount: Int = 0,
    val attachmentFileCount: Int = 0,
    val checklistAttachmentFileCount: Int = 0,
    val contractAttachmentFileCount: Int = 0,
    val includesAppSettings: Boolean = false,
    val isEncrypted: Boolean = false
)

data class BackupExportSummary(
    val exportedAt: Long,
    val totalRecords: Int,
    val topologyFileCount: Int,
    val archiveBytesCount: Long,
    val attachmentFileCount: Int = 0,
    val checklistAttachmentFileCount: Int = 0,
    val contractAttachmentFileCount: Int = 0,
    val isEncrypted: Boolean = false
)

data class BackupRestoreSummary(
    val totalRecords: Int,
    val restoredTopologyFiles: Int,
    val missingTopologyFilesCount: Int,
    val restoredAttachmentFiles: Int = 0,
    val missingAttachmentFilesCount: Int = 0,
    val restoredChecklistAttachmentFiles: Int = 0,
    val missingChecklistAttachmentFilesCount: Int = 0,
    val restoredContractAttachmentFiles: Int = 0,
    val missingContractAttachmentFilesCount: Int = 0,
    val isEncrypted: Boolean = false
)

data class BackupRestoreSelection(
    val commandsAndCatalog: Boolean = true,
    val notesAndFollowUps: Boolean = true,
    val contracts: Boolean = true,
    val checklists: Boolean = true,
    val contacts: Boolean = true,
    val passwordManager: Boolean = true,
    val topologies: Boolean = true,
    val remoteProfiles: Boolean = true,
    val customReferences: Boolean = true,
    val projectsAndTasks: Boolean = true,
    val appSettings: Boolean = true
) {
    val allSelected: Boolean
        get() = commandsAndCatalog &&
            notesAndFollowUps &&
            contracts &&
            checklists &&
            contacts &&
            passwordManager &&
            topologies &&
            remoteProfiles &&
            customReferences &&
            projectsAndTasks &&
            appSettings

    val hasAnySelected: Boolean
        get() = commandsAndCatalog ||
            notesAndFollowUps ||
            contracts ||
            checklists ||
            contacts ||
            passwordManager ||
            topologies ||
            remoteProfiles ||
            customReferences ||
            projectsAndTasks ||
            appSettings

    companion object {
        fun all(selected: Boolean = true): BackupRestoreSelection = BackupRestoreSelection(
            commandsAndCatalog = selected,
            notesAndFollowUps = selected,
            contracts = selected,
            checklists = selected,
            contacts = selected,
            passwordManager = selected,
            topologies = selected,
            remoteProfiles = selected,
            customReferences = selected,
            projectsAndTasks = selected,
            appSettings = selected
        )
    }
}

private data class LiveDatabaseSnapshot(
    val categories: List<CommandCategoryEntity>,
    val commands: List<CommandItemEntity>,
    val attachments: List<AttachmentEntity>,
    val notes: List<NoteEntity>,
    val vaultEntries: List<VaultEntryEntity>,
    val remoteProfiles: List<RemoteProfileEntity>,
    val sshKnownHosts: List<SshKnownHostEntity>,
    val contracts: List<ContractEntity>,
    val topologyMaps: List<TopologyMapEntity>,
    val checklists: List<ChecklistEntity>,
    val checklistSteps: List<ChecklistStepEntity>,
    val directoryContacts: List<DirectoryContactEntity>,
    val parameterProfiles: List<ParameterProfileEntity>,
    val customReferenceEntries: List<CustomReferenceEntryEntity>,
    val projects: List<ProjectEntity> = emptyList(),
    val projectTasks: List<ProjectTaskEntity> = emptyList(),
    val settings: AppSettings?
)

private data class ExtractedArchiveContent(
    val payload: FullBackupArchiveDto,
    val topologyFileNames: List<String>,
    val attachmentFileNames: List<String>,
    val checklistAttachmentFileNames: List<String> = emptyList(),
    val contractAttachmentFileNames: List<String> = emptyList()
)

object FullBackupManager {
    const val FORMAT_TAG = "IT_TOOLKIT_FULL_BACKUP"
    const val CURRENT_SCHEMA_VERSION = 2
    private const val BACKUP_JSON_ENTRY = "backup_data.json"
    private const val TOPOLOGIES_ENTRY_PREFIX = "topologies/"
    private const val ATTACHMENTS_ENTRY_PREFIX = "attachments/"
    private const val CHECKLIST_ATTACHMENTS_ENTRY_PREFIX = "checklist_attachments/"
    private const val CONTRACT_ATTACHMENTS_ENTRY_PREFIX = "contract_attachments/"
    private const val MAX_JSON_ENTRY_BYTES = 24L * 1024L * 1024L // 24 MB
    private const val MAX_TOTAL_RESTORE_BYTES = 200L * 1024L * 1024L // 200 MB safety ceiling

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(FullBackupArchiveDto::class.java)
    }

    /**
     * Exports a legacy unencrypted ZIP backup (retained for backwards API compatibility).
     * Never decrypts Keystore secrets into plaintext inside unencrypted archives.
     */
    suspend fun exportBackupToUri(
        context: Context,
        dao: CommandDao,
        outputUri: Uri,
        preferences: AppPreferences? = null
    ): Result<BackupExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = collectBackupPayload(
                dao = dao,
                preferences = preferences,
                includePortableSecrets = false
            )
            val topologiesDir = TopologyStorage.getTopologiesDir(context)
            val attachmentsDir = getAttachmentsDir(context)
            val checklistAttachmentsDir = ChecklistAttachmentStorage.getChecklistAttachmentsDir(context)
            val contractAttachmentsDir = ContractAttachmentStorage.getContractAttachmentsDir(context)
            val topologyFiles = topologiesDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            val attachmentFiles = attachmentsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            val checklistAttachmentFiles = checklistAttachmentsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            val contractAttachmentFiles = contractAttachmentsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()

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
                writeZipArchive(
                    outStream = countingStream,
                    payload = payload,
                    topologyFiles = topologyFiles,
                    attachmentFiles = attachmentFiles,
                    checklistAttachmentFiles = checklistAttachmentFiles,
                    contractAttachmentFiles = contractAttachmentFiles
                )
            } ?: error("امکان نوشتن در فایل بکاپ انتخاب‌شده وجود ندارد.")

            BackupExportSummary(
                exportedAt = payload.exportedAt,
                totalRecords = countPayloadRecords(payload),
                topologyFileCount = topologyFiles.size,
                archiveBytesCount = writtenBytes,
                attachmentFileCount = attachmentFiles.size,
                checklistAttachmentFileCount = checklistAttachmentFiles.size,
                contractAttachmentFileCount = contractAttachmentFiles.size,
                isEncrypted = false
            )
        }
    }

    /**
     * Exports a complete AES-256-GCM encrypted backup protected by a user passphrase
     * (PBKDF2WithHmacSHA256 + random salt + random IV per archive) covering all database
     * tables, safe settings, attachments, and topology files.
     */
    suspend fun exportEncryptedBackupToUri(
        context: Context,
        dao: CommandDao,
        preferences: AppPreferences? = null,
        outputUri: Uri,
        passphrase: String
    ): Result<BackupExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            BackupCrypto.validateCreationPassphrase(passphrase).getOrThrow()

            val payload = collectBackupPayload(
                dao = dao,
                preferences = preferences,
                includePortableSecrets = true
            )
            val topologiesDir = TopologyStorage.getTopologiesDir(context)
            val attachmentsDir = getAttachmentsDir(context)
            val checklistAttachmentsDir = ChecklistAttachmentStorage.getChecklistAttachmentsDir(context)
            val contractAttachmentsDir = ContractAttachmentStorage.getContractAttachmentsDir(context)
            val topologyFiles = topologiesDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            val attachmentFiles = attachmentsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            val checklistAttachmentFiles = checklistAttachmentsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            val contractAttachmentFiles = contractAttachmentsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()

            val zipBaos = ByteArrayOutputStream(64 * 1024)
            writeZipArchive(
                outStream = zipBaos,
                payload = payload,
                topologyFiles = topologyFiles,
                attachmentFiles = attachmentFiles,
                checklistAttachmentFiles = checklistAttachmentFiles,
                contractAttachmentFiles = contractAttachmentFiles
            )
            val plainZipBytes = zipBaos.toByteArray()

            val encryptedBytes = BackupCrypto.encryptLocalBackupArchive(
                plainZipBytes = plainZipBytes,
                passphrase = passphrase,
                exportedAt = payload.exportedAt
            ).getOrThrow()

            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                out.write(encryptedBytes)
                out.flush()
            } ?: error("امکان نوشتن در فایل بکاپ رمزنگاری‌شده وجود ندارد.")

            preferences?.recordLocalBackupExport(payload.exportedAt)

            BackupExportSummary(
                exportedAt = payload.exportedAt,
                totalRecords = countPayloadRecords(payload),
                topologyFileCount = topologyFiles.size,
                archiveBytesCount = encryptedBytes.size.toLong(),
                attachmentFileCount = attachmentFiles.size,
                checklistAttachmentFileCount = checklistAttachmentFiles.size,
                contractAttachmentFileCount = contractAttachmentFiles.size,
                isEncrypted = true
            )
        }
    }

    suspend fun detectBackupContainerKind(
        context: Context,
        inputUri: Uri
    ): Result<BackupContainerKind> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(inputUri)
                ?: error("دسترسی به فایل بکاپ انتخاب‌شده امکان‌پذیر نیست.")
            stream.use { input ->
                BackupCrypto.peekContainerKind(input)
            }
        }
    }

    suspend fun inspectBackupUri(
        context: Context,
        inputUri: Uri,
        passphrase: String? = null
    ): Result<BackupPreviewSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = readUriBytesBounded(context, inputUri)
            val containerKind = BackupCrypto.peekContainerKind(ByteArrayInputStream(rawBytes))

            val (extracted, isEncrypted) = when (containerKind) {
                BackupContainerKind.ENCRYPTED_V2 -> {
                    if (passphrase.isNullOrBlank()) {
                        throw BackupPassphraseRequiredException()
                    }
                    val decrypted = BackupCrypto.decryptLocalBackupArchive(rawBytes, passphrase).getOrThrow()
                    val parsed = ByteArrayInputStream(decrypted.zipBytes).use { zipStream ->
                        readAndValidateArchive(
                            stream = zipStream,
                            topologiesStagingDir = null,
                            attachmentsStagingDir = null
                        )
                    }
                    parsed to true
                }
                BackupContainerKind.LEGACY_ZIP -> {
                    val parsed = ByteArrayInputStream(rawBytes).use { zipStream ->
                        readAndValidateArchive(
                            stream = zipStream,
                            topologiesStagingDir = null,
                            attachmentsStagingDir = null
                        )
                    }
                    parsed to false
                }
                BackupContainerKind.UNKNOWN -> {
                    error("فایل انتخاب‌شده یک فایل بکاپ معتبر (رمزنگاری‌شده یا ZIP) نیست یا آسیب دیده است.")
                }
            }

            val payload = extracted.payload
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
                topologyFileCount = extracted.topologyFileNames.size,
                checklistCount = payload.checklists.size,
                contactCount = payload.directoryContacts.size,
                vaultCount = payload.vaultEntries.size,
                remoteProfileCount = payload.remoteProfiles.size,
                parameterProfileCount = payload.parameterProfiles.size,
                customReferenceCount = payload.customReferenceEntries.size,
                projectCount = payload.projects.size,
                projectTaskCount = payload.projectTasks.size,
                attachmentFileCount = extracted.attachmentFileNames.size,
                checklistAttachmentFileCount = extracted.checklistAttachmentFileNames.size,
                contractAttachmentFileCount = extracted.contractAttachmentFileNames.size,
                includesAppSettings = payload.appSettings != null,
                isEncrypted = isEncrypted
            )
        }
    }

    suspend fun restoreBackupFromUri(
        context: Context,
        dao: CommandDao,
        inputUri: Uri,
        passphrase: String? = null,
        preferences: AppPreferences? = null,
        selection: BackupRestoreSelection = BackupRestoreSelection()
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        val workId = UUID.randomUUID().toString().take(10)
        val stagingRoot = File(context.cacheDir, "backup_restore_$workId")
        val stagingTopologiesDir = File(stagingRoot, "topologies").apply { mkdirs() }
        val stagingAttachmentsDir = File(stagingRoot, "attachments").apply { mkdirs() }
        val stagingChecklistAttachmentsDir = File(stagingRoot, "checklist_attachments").apply { mkdirs() }
        val stagingContractAttachmentsDir = File(stagingRoot, "contract_attachments").apply { mkdirs() }
        val rollbackTopologiesDir = File(stagingRoot, "rollback_topologies").apply { mkdirs() }
        val rollbackAttachmentsDir = File(stagingRoot, "rollback_attachments").apply { mkdirs() }
        val rollbackChecklistAttachmentsDir = File(stagingRoot, "rollback_checklist_attachments").apply { mkdirs() }
        val rollbackContractAttachmentsDir = File(stagingRoot, "rollback_contract_attachments").apply { mkdirs() }

        var liveSnapshot: LiveDatabaseSnapshot? = null
        var liveMutated = false

        try {
            runCatching {
                if (!selection.hasAnySelected) {
                    error("لطفاً حداقل یک بخش را برای بازیابی انتخاب کنید.")
                }

                val rawBytes = readUriBytesBounded(context, inputUri)
                val containerKind = BackupCrypto.peekContainerKind(ByteArrayInputStream(rawBytes))

                val (extracted, isEncrypted) = when (containerKind) {
                    BackupContainerKind.ENCRYPTED_V2 -> {
                        if (passphrase.isNullOrBlank()) {
                            throw BackupPassphraseRequiredException()
                        }
                        val decrypted = BackupCrypto.decryptLocalBackupArchive(rawBytes, passphrase).getOrThrow()
                        val parsed = ByteArrayInputStream(decrypted.zipBytes).use { zipStream ->
                            readAndValidateArchive(
                                stream = zipStream,
                                topologiesStagingDir = if (selection.topologies) stagingTopologiesDir else null,
                                attachmentsStagingDir = if (selection.commandsAndCatalog) stagingAttachmentsDir else null,
                                checklistAttachmentsStagingDir = if (selection.checklists) stagingChecklistAttachmentsDir else null,
                                contractAttachmentsStagingDir = if (selection.contracts) stagingContractAttachmentsDir else null
                            )
                        }
                        parsed to true
                    }
                    BackupContainerKind.LEGACY_ZIP -> {
                        val parsed = ByteArrayInputStream(rawBytes).use { zipStream ->
                            readAndValidateArchive(
                                stream = zipStream,
                                topologiesStagingDir = if (selection.topologies) stagingTopologiesDir else null,
                                attachmentsStagingDir = if (selection.commandsAndCatalog) stagingAttachmentsDir else null,
                                checklistAttachmentsStagingDir = if (selection.checklists) stagingChecklistAttachmentsDir else null,
                                contractAttachmentsStagingDir = if (selection.contracts) stagingContractAttachmentsDir else null
                            )
                        }
                        parsed to false
                    }
                    BackupContainerKind.UNKNOWN -> {
                        error("فایل انتخاب‌شده یک آرشیو بکاپ معتبر نیست یا آسیب دیده است.")
                    }
                }

                val payload = extracted.payload

                // 1. Capture pre-restore rollback snapshot AFTER decryption + full validation succeeded
                val snapshot = captureLiveSnapshot(dao, preferences)
                liveSnapshot = snapshot
                val targetTopologiesDir = TopologyStorage.getTopologiesDir(context)
                val targetAttachmentsDir = getAttachmentsDir(context)
                val targetChecklistAttachmentsDir = ChecklistAttachmentStorage.getChecklistAttachmentsDir(context)
                val targetContractAttachmentsDir = ContractAttachmentStorage.getContractAttachmentsDir(context)
                if (selection.topologies) copyDirectoryFiles(targetTopologiesDir, rollbackTopologiesDir)
                if (selection.commandsAndCatalog) copyDirectoryFiles(targetAttachmentsDir, rollbackAttachmentsDir)
                if (selection.checklists) copyDirectoryFiles(targetChecklistAttachmentsDir, rollbackChecklistAttachmentsDir)
                if (selection.contracts) copyDirectoryFiles(targetContractAttachmentsDir, rollbackContractAttachmentsDir)

                liveMutated = true

                // 2. Replace topology & attachment internal files atomically ONLY for selected sections
                val restoredTopoPaths = if (selection.topologies) {
                    replaceDirectoryFiles(
                        stagingDir = stagingTopologiesDir,
                        fileNames = extracted.topologyFileNames,
                        targetDir = targetTopologiesDir
                    )
                } else {
                    emptyMap()
                }
                val restoredAttachmentPaths = if (selection.commandsAndCatalog) {
                    replaceDirectoryFiles(
                        stagingDir = stagingAttachmentsDir,
                        fileNames = extracted.attachmentFileNames,
                        targetDir = targetAttachmentsDir
                    )
                } else {
                    emptyMap()
                }
                val restoredChecklistAttachmentPaths = if (selection.checklists) {
                    replaceDirectoryFiles(
                        stagingDir = stagingChecklistAttachmentsDir,
                        fileNames = extracted.checklistAttachmentFileNames,
                        targetDir = targetChecklistAttachmentsDir
                    )
                } else {
                    emptyMap()
                }
                val restoredContractAttachmentPaths = if (selection.contracts) {
                    replaceDirectoryFiles(
                        stagingDir = stagingContractAttachmentsDir,
                        fileNames = extracted.contractAttachmentFileNames,
                        targetDir = targetContractAttachmentsDir
                    )
                } else {
                    emptyMap()
                }

                var missingTopologyFilesCount = 0
                val mappedTopologies = if (selection.topologies) {
                    payload.topologyMaps.map { dto ->
                        val candidateName = dto.archiveFileName.ifBlank {
                            File(dto.filePath).name
                        }.let(::sanitizeFileName)
                        val restoredPath = restoredTopoPaths[candidateName]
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
                } else {
                    snapshot.topologyMaps
                }

                var missingAttachmentFilesCount = 0
                val mappedAttachments = if (selection.commandsAndCatalog) {
                    payload.attachments.map { dto ->
                        val candidateName = dto.archiveFileName.ifBlank {
                            File(dto.localPath).name
                        }.let(::sanitizeFileName)
                        val restoredPath = restoredAttachmentPaths[candidateName]
                        if (restoredPath == null && candidateName.isNotBlank() && extracted.attachmentFileNames.isNotEmpty()) {
                            missingAttachmentFilesCount++
                        }
                        AttachmentEntity(
                            id = dto.id,
                            commandId = dto.commandId,
                            fileName = dto.fileName,
                            mimeType = dto.mimeType,
                            localPath = restoredPath ?: File(targetAttachmentsDir, candidateName).absolutePath,
                            sizeBytes = dto.sizeBytes,
                            isImage = dto.isImage,
                            captionFa = dto.captionFa,
                            createdAt = dto.createdAt
                        )
                    }
                } else {
                    snapshot.attachments
                }

                // 3. Re-encrypt portable vault & SSH/RDP secrets into this device's Keystore
                val mappedVaultEntries = if (selection.passwordManager) {
                    val seenVaultIds = mutableSetOf<String>()
                    payload.vaultEntries.map { dto ->
                        val reEncrypted = dto.portablePlainPassword?.let { plain ->
                            if (plain.isEmpty()) ""
                            else VaultCrypto.encryptLocal(plain).getOrDefault(dto.encryptedPassword)
                        } ?: dto.encryptedPassword
                        val reEncryptedMulti = dto.portablePlainCredentialsJson?.let { plainJson ->
                            if (plainJson.isBlank() || plainJson == "[]") ""
                            else VaultCrypto.encryptLocal(plainJson).getOrDefault(dto.encryptedCredentialsJson)
                        } ?: dto.encryptedCredentialsJson
                        val safeId = if (dto.id.isBlank() || !seenVaultIds.add(dto.id)) {
                            var candidate: String
                            do {
                                candidate = "vault_${UUID.randomUUID()}"
                            } while (!seenVaultIds.add(candidate))
                            candidate
                        } else {
                            dto.id
                        }
                        VaultEntryEntity(
                            id = safeId,
                            title = dto.title,
                            category = dto.category,
                            host = dto.host,
                            username = dto.username,
                            encryptedPassword = reEncrypted,
                            notes = dto.notes,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt,
                            ipsJson = dto.ipsJson,
                            credentialsMetaJson = dto.credentialsMetaJson,
                            encryptedCredentialsJson = reEncryptedMulti
                        )
                    }
                } else {
                    snapshot.vaultEntries
                }

                val mappedRemoteProfiles = if (selection.remoteProfiles) {
                    payload.remoteProfiles.map { dto ->
                        val reEncPassword = dto.portablePlainPassword?.let { plain ->
                            if (plain.isEmpty()) "" else VaultCrypto.encryptLocal(plain).getOrDefault(dto.encryptedPassword)
                        } ?: dto.encryptedPassword
                        val reEncPrivateKey = dto.portablePlainPrivateKey?.let { plain ->
                            if (plain.isEmpty()) "" else VaultCrypto.encryptLocal(plain).getOrDefault(dto.encryptedPrivateKey)
                        } ?: dto.encryptedPrivateKey
                        val reEncKeyPassphrase = dto.portablePlainKeyPassphrase?.let { plain ->
                            if (plain.isEmpty()) "" else VaultCrypto.encryptLocal(plain).getOrDefault(dto.encryptedKeyPassphrase)
                        } ?: dto.encryptedKeyPassphrase
                        RemoteProfileEntity(
                            id = dto.id,
                            protocol = dto.protocol,
                            title = dto.title,
                            host = dto.host,
                            port = dto.port,
                            username = dto.username,
                            domain = dto.domain,
                            authType = dto.authType,
                            saveSecret = dto.saveSecret,
                            encryptedPassword = reEncPassword,
                            encryptedPrivateKey = reEncPrivateKey,
                            encryptedKeyPassphrase = reEncKeyPassphrase,
                            rdpFullscreen = dto.rdpFullscreen,
                            rdpWidth = dto.rdpWidth,
                            rdpHeight = dto.rdpHeight,
                            notes = dto.notes,
                            lastConnectedAt = dto.lastConnectedAt,
                            updatedAt = dto.updatedAt
                        )
                    }
                } else {
                    snapshot.remoteProfiles
                }

                val categoriesToCommit = if (selection.commandsAndCatalog) {
                    payload.categories.map {
                        CommandCategoryEntity(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
                    }
                } else {
                    snapshot.categories
                }
                val commandsToCommit = if (selection.commandsAndCatalog) {
                    payload.commands.map {
                        CommandItemEntity(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
                    }
                } else {
                    snapshot.commands
                }
                val parameterProfilesToCommit = if (selection.commandsAndCatalog) {
                    payload.parameterProfiles.map {
                        ParameterProfileEntity(it.id, it.name, it.commandId, it.valuesJson, it.notes, it.createdAt, it.updatedAt)
                    }
                } else {
                    snapshot.parameterProfiles
                }
                val notesToCommit = if (selection.notesAndFollowUps) {
                    payload.notes.map {
                        NoteEntity(
                            id = it.id,
                            title = it.title,
                            content = it.content,
                            tag = it.tag,
                            linkedCategoryId = it.linkedCategoryId,
                            linkedCategoryTitleSnapshot = it.linkedCategoryTitleSnapshot,
                            linkedCommandId = it.linkedCommandId,
                            linkedCommandTitleSnapshot = it.linkedCommandTitleSnapshot,
                            isPinned = it.isPinned,
                            updatedAt = it.updatedAt,
                            reminderAtMillis = it.reminderAtMillis,
                            isReminderActive = it.isReminderActive,
                            repeatInterval = NoteRepeatInterval.normalize(it.repeatInterval),
                            isCompleted = it.isCompleted,
                            completedAtMillis = if (it.isCompleted) it.completedAtMillis else null,
                            followUpsJson = NoteFollowUpCodec.encode(NoteFollowUpCodec.decode(it.followUpsJson))
                        )
                    }
                } else {
                    snapshot.notes
                }
                val knownHostsToCommit = if (selection.remoteProfiles) {
                    payload.sshKnownHosts.map {
                        SshKnownHostEntity(it.hostPortKey, it.host, it.port, it.keyType, it.fingerprintSha256, it.publicKeyBase64, it.firstTrustedAt, it.lastVerifiedAt)
                    }
                } else {
                    snapshot.sshKnownHosts
                }
                val contractsToCommit = if (selection.contracts) {
                    payload.contracts.map { ctrDto ->
                        val decodedItems = ContractAttachmentCodec.decode(ctrDto.attachmentsJson)
                        val normalizedItems = decodedItems.map { item ->
                            val cleanLeaf = ContractAttachmentStorage.sanitizeLeafFileName(item.fileName)
                            item.copy(
                                fileName = cleanLeaf,
                                relativePath = "${ContractAttachmentStorage.DIR_NAME}/$cleanLeaf"
                            )
                        }
                        ContractEntity(
                            id = ctrDto.id,
                            title = ctrDto.title,
                            partyOrVendor = ctrDto.partyOrVendor,
                            category = ctrDto.category,
                            contractCode = ctrDto.contractCode,
                            startDateMillis = ctrDto.startDateMillis,
                            endDateMillis = ctrDto.endDateMillis,
                            reminderDaysBefore = ctrDto.reminderDaysBefore,
                            autoNotify = ctrDto.autoNotify,
                            notes = ctrDto.notes,
                            createdAt = ctrDto.createdAt,
                            updatedAt = ctrDto.updatedAt,
                            attachmentsJson = ContractAttachmentCodec.encode(normalizedItems)
                        )
                    }
                } else {
                    snapshot.contracts
                }
                val checklistsToCommit = if (selection.checklists) {
                    payload.checklists.map { chkDto ->
                        val decodedItems = ChecklistAttachmentCodec.decode(chkDto.attachmentsJson)
                        val normalizedItems = decodedItems.map { item ->
                            val cleanLeaf = ChecklistAttachmentStorage.sanitizeLeafFileName(item.fileName)
                            item.copy(
                                fileName = cleanLeaf,
                                relativePath = "${ChecklistAttachmentStorage.DIR_NAME}/$cleanLeaf"
                            )
                        }
                        ChecklistEntity(
                            id = chkDto.id,
                            title = chkDto.title,
                            category = chkDto.category,
                            description = chkDto.description,
                            createdAt = chkDto.createdAt,
                            updatedAt = chkDto.updatedAt,
                            attachmentsJson = ChecklistAttachmentCodec.encode(normalizedItems)
                        )
                    }
                } else {
                    snapshot.checklists
                }
                val checklistStepsToCommit = if (selection.checklists) {
                    payload.checklistSteps.map {
                        ChecklistStepEntity(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
                    }
                } else {
                    snapshot.checklistSteps
                }
                val contactsToCommit = if (selection.contacts) {
                    payload.directoryContacts.map {
                        DirectoryContactEntity(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
                    }
                } else {
                    snapshot.directoryContacts
                }
                val customReferencesToCommit = if (selection.customReferences) {
                    payload.customReferenceEntries.map {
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
                } else {
                    snapshot.customReferenceEntries
                }
                val projectsToCommit = if (selection.projectsAndTasks) {
                    payload.projects.map {
                        ProjectEntity(
                            id = it.id,
                            title = it.title,
                            description = it.description,
                            category = it.category,
                            status = ProjectStatus.normalize(it.status),
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt
                        )
                    }
                } else {
                    snapshot.projects
                }
                val projectTasksToCommit = if (selection.projectsAndTasks) {
                    payload.projectTasks.map {
                        ProjectTaskEntity(
                            id = it.id,
                            projectId = it.projectId?.takeIf { pid -> pid.isNotBlank() },
                            title = it.title,
                            priority = TaskPriority.normalize(it.priority),
                            dueDateMillis = it.dueDateMillis,
                            status = TaskStatus.normalize(it.status),
                            notes = it.notes,
                            subtasksJson = TaskSubtaskCodec.encode(TaskSubtaskCodec.decode(it.subtasksJson)),
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt
                        )
                    }
                } else {
                    snapshot.projectTasks
                }

                // 4. Commit all Room tables atomically inside a @Transaction
                dao.restoreFullDatabaseBackup(
                    categories = categoriesToCommit,
                    commands = commandsToCommit,
                    attachments = mappedAttachments,
                    notes = notesToCommit,
                    vaultEntries = mappedVaultEntries,
                    remoteProfiles = mappedRemoteProfiles,
                    sshKnownHosts = knownHostsToCommit,
                    contracts = contractsToCommit,
                    topologyMaps = mappedTopologies,
                    checklists = checklistsToCommit,
                    checklistSteps = checklistStepsToCommit,
                    directoryContacts = contactsToCommit,
                    parameterProfiles = parameterProfilesToCommit,
                    customReferenceEntries = customReferencesToCommit,
                    projects = projectsToCommit,
                    projectTasks = projectTasksToCommit
                )

                var missingChecklistAttachmentFilesCount = 0
                if (selection.checklists) {
                    payload.checklists.forEach { chkDto ->
                        ChecklistAttachmentCodec.decode(chkDto.attachmentsJson).forEach { item ->
                            val cleanLeaf = ChecklistAttachmentStorage.sanitizeLeafFileName(item.fileName)
                            if (cleanLeaf.isBlank() || restoredChecklistAttachmentPaths[cleanLeaf] == null) {
                                missingChecklistAttachmentFilesCount++
                            }
                        }
                    }
                }

                var missingContractAttachmentFilesCount = 0
                if (selection.contracts) {
                    payload.contracts.forEach { ctrDto ->
                        ContractAttachmentCodec.decode(ctrDto.attachmentsJson).forEach { item ->
                            val cleanLeaf = ContractAttachmentStorage.sanitizeLeafFileName(item.fileName)
                            if (cleanLeaf.isBlank() || restoredContractAttachmentPaths[cleanLeaf] == null) {
                                missingContractAttachmentFilesCount++
                            }
                        }
                    }
                }

                // 5. Restore safe settings ONLY if selected (never overwriting GitHub PAT token)
                val restoredSettings = payload.appSettings
                if (selection.appSettings && preferences != null && restoredSettings != null) {
                    val themeMode = runCatching { ThemeMode.valueOf(restoredSettings.themeMode) }
                        .getOrDefault(ThemeMode.SYSTEM)
                    preferences.applyRestoredSafeSettings(
                        themeMode = themeMode,
                        catalogVersion = restoredSettings.catalogVersion,
                        remoteManifestUrl = restoredSettings.remoteManifestUrl,
                        githubRepo = restoredSettings.githubRepo,
                        githubBranch = restoredSettings.githubBranch,
                        githubFilePath = restoredSettings.githubFilePath,
                        selectiveSyncFilePath = restoredSettings.selectiveSyncGitHubFilePath,
                        vaultGitHubFilePath = restoredSettings.vaultGitHubFilePath,
                        weeklyBackupReminderEnabled = restoredSettings.weeklyBackupReminderEnabled,
                        appBiometricLockEnabled = restoredSettings.appBiometricLockEnabled,
                        navigationDisplayMode = NavigationDisplayMode.fromStoredName(restoredSettings.navigationDisplayMode),
                        compactCardDensity = restoredSettings.compactCardDensity
                    )
                    if (restoredSettings.weeklyBackupReminderEnabled) {
                        BackupReminderScheduler.scheduleWeekly(context)
                    } else {
                        BackupReminderScheduler.cancelWeekly(context)
                    }
                }

                if (selection.contracts && payload.contracts.isNotEmpty()) {
                    ContractNotificationScheduler.ensurePeriodicScheduled(context)
                    ContractNotificationScheduler.triggerImmediateCheck(context)
                }

                val restoredRecordsCount =
                    (if (selection.commandsAndCatalog) payload.categories.size + payload.commands.size + payload.attachments.size + payload.parameterProfiles.size else 0) +
                        (if (selection.notesAndFollowUps) payload.notes.size else 0) +
                        (if (selection.passwordManager) payload.vaultEntries.size else 0) +
                        (if (selection.remoteProfiles) payload.remoteProfiles.size + payload.sshKnownHosts.size else 0) +
                        (if (selection.contracts) payload.contracts.size else 0) +
                        (if (selection.topologies) payload.topologyMaps.size else 0) +
                        (if (selection.checklists) payload.checklists.size + payload.checklistSteps.size else 0) +
                        (if (selection.contacts) payload.directoryContacts.size else 0) +
                        (if (selection.customReferences) payload.customReferenceEntries.size else 0) +
                        (if (selection.projectsAndTasks) payload.projects.size + payload.projectTasks.size else 0)

                BackupRestoreSummary(
                    totalRecords = restoredRecordsCount,
                    restoredTopologyFiles = restoredTopoPaths.size,
                    missingTopologyFilesCount = missingTopologyFilesCount,
                    restoredAttachmentFiles = restoredAttachmentPaths.size,
                    missingAttachmentFilesCount = missingAttachmentFilesCount,
                    restoredChecklistAttachmentFiles = restoredChecklistAttachmentPaths.size,
                    missingChecklistAttachmentFilesCount = missingChecklistAttachmentFilesCount,
                    restoredContractAttachmentFiles = restoredContractAttachmentPaths.size,
                    missingContractAttachmentFilesCount = missingContractAttachmentFilesCount,
                    isEncrypted = isEncrypted
                )
            }.recoverCatching { err ->
                if (liveMutated && liveSnapshot != null) {
                    rollbackLiveState(
                        context = context,
                        dao = dao,
                        preferences = preferences,
                        snapshot = liveSnapshot!!,
                        rollbackTopologiesDir = rollbackTopologiesDir,
                        rollbackAttachmentsDir = rollbackAttachmentsDir,
                        rollbackChecklistAttachmentsDir = rollbackChecklistAttachmentsDir,
                        rollbackContractAttachmentsDir = rollbackContractAttachmentsDir
                    )
                }
                throw err
            }
        } finally {
            runCatching { stagingRoot.deleteRecursively() }
        }
    }

    private fun writeZipArchive(
        outStream: OutputStream,
        payload: FullBackupArchiveDto,
        topologyFiles: List<File>,
        attachmentFiles: List<File>,
        checklistAttachmentFiles: List<File> = emptyList(),
        contractAttachmentFiles: List<File> = emptyList()
    ) {
        val jsonBytes = payloadAdapter.toJson(payload).toByteArray(Charsets.UTF_8)
        ZipOutputStream(outStream).use { zipOut ->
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

            attachmentFiles.forEach { file ->
                val cleanName = sanitizeFileName(file.name)
                if (cleanName.isNotBlank()) {
                    zipOut.putNextEntry(ZipEntry("$ATTACHMENTS_ENTRY_PREFIX$cleanName"))
                    file.inputStream().use { input ->
                        input.copyTo(zipOut, bufferSize = 16 * 1024)
                    }
                    zipOut.closeEntry()
                }
            }

            checklistAttachmentFiles.forEach { file ->
                val cleanName = ChecklistAttachmentStorage.sanitizeLeafFileName(file.name)
                if (cleanName.isNotBlank()) {
                    zipOut.putNextEntry(ZipEntry("$CHECKLIST_ATTACHMENTS_ENTRY_PREFIX$cleanName"))
                    file.inputStream().use { input ->
                        input.copyTo(zipOut, bufferSize = 16 * 1024)
                    }
                    zipOut.closeEntry()
                }
            }

            contractAttachmentFiles.forEach { file ->
                val cleanName = ContractAttachmentStorage.sanitizeLeafFileName(file.name)
                if (cleanName.isNotBlank()) {
                    zipOut.putNextEntry(ZipEntry("$CONTRACT_ATTACHMENTS_ENTRY_PREFIX$cleanName"))
                    file.inputStream().use { input ->
                        input.copyTo(zipOut, bufferSize = 16 * 1024)
                    }
                    zipOut.closeEntry()
                }
            }
        }
    }

    private suspend fun collectBackupPayload(
        dao: CommandDao,
        preferences: AppPreferences?,
        includePortableSecrets: Boolean
    ): FullBackupArchiveDto {
        val safeSettings = preferences?.settingsFlow?.first()?.let { s ->
            BackupAppSettingsDto(
                themeMode = s.themeMode.name,
                catalogVersion = s.catalogVersion,
                remoteManifestUrl = s.remoteManifestUrl,
                githubRepo = s.githubRepo,
                githubBranch = s.githubBranch,
                githubFilePath = s.githubFilePath,
                selectiveSyncGitHubFilePath = s.selectiveSyncGitHubFilePath,
                vaultGitHubFilePath = s.vaultGitHubFilePath,
                weeklyBackupReminderEnabled = s.weeklyBackupReminderEnabled,
                appBiometricLockEnabled = s.appBiometricLockEnabled,
                navigationDisplayMode = s.navigationDisplayMode.name,
                compactCardDensity = s.compactCardDensity
            )
        }

        return FullBackupArchiveDto(
            exportedAt = System.currentTimeMillis(),
            categories = dao.getAllCategoriesOnce().map {
                BackupCategoryDto(it.id, it.titleFa, it.subtitleFa, it.iconKey, it.accentHex, it.sortOrder, it.isCustom, it.updatedAt)
            },
            commands = dao.getAllCommandsOnce().map {
                BackupCommandDto(it.id, it.categoryId, it.command, it.titleFa, it.descriptionFa, it.notesFa, it.shellType, it.requiresAdmin, it.isFavorite, it.isCustom, it.lastCopiedAt, it.copyCount, it.sortOrder, it.updatedAt)
            },
            attachments = dao.getAllAttachmentsOnce().map {
                BackupAttachmentDto(
                    id = it.id,
                    commandId = it.commandId,
                    fileName = it.fileName,
                    mimeType = it.mimeType,
                    localPath = it.localPath,
                    sizeBytes = it.sizeBytes,
                    isImage = it.isImage,
                    captionFa = it.captionFa,
                    createdAt = it.createdAt,
                    archiveFileName = sanitizeFileName(File(it.localPath).name)
                )
            },
            notes = dao.getAllNotesOnce().map {
                BackupNoteDto(
                    id = it.id,
                    title = it.title,
                    content = it.content,
                    tag = it.tag,
                    linkedCategoryId = it.linkedCategoryId,
                    linkedCategoryTitleSnapshot = it.linkedCategoryTitleSnapshot,
                    linkedCommandId = it.linkedCommandId,
                    linkedCommandTitleSnapshot = it.linkedCommandTitleSnapshot,
                    isPinned = it.isPinned,
                    updatedAt = it.updatedAt,
                    reminderAtMillis = it.reminderAtMillis,
                    isReminderActive = it.isReminderActive,
                    repeatInterval = it.repeatInterval,
                    isCompleted = it.isCompleted,
                    completedAtMillis = it.completedAtMillis,
                    followUpsJson = it.followUpsJson
                )
            },
            vaultEntries = dao.getAllVaultEntriesOnce().map { entry ->
                val portablePlain = if (includePortableSecrets && entry.encryptedPassword.isNotBlank()) {
                    VaultCrypto.decryptLocal(entry.encryptedPassword).getOrNull()
                } else null
                val portableMultiPlain = if (includePortableSecrets && entry.encryptedCredentialsJson.isNotBlank()) {
                    VaultCrypto.decryptLocal(entry.encryptedCredentialsJson).getOrNull()
                } else null
                BackupVaultEntryDto(
                    id = entry.id,
                    title = entry.title,
                    category = entry.category,
                    host = entry.host,
                    username = entry.username,
                    encryptedPassword = if (portablePlain != null) "" else entry.encryptedPassword,
                    notes = entry.notes,
                    createdAt = entry.createdAt,
                    updatedAt = entry.updatedAt,
                    portablePlainPassword = portablePlain,
                    ipsJson = entry.ipsJson,
                    credentialsMetaJson = entry.credentialsMetaJson,
                    encryptedCredentialsJson = if (portableMultiPlain != null) "" else entry.encryptedCredentialsJson,
                    portablePlainCredentialsJson = portableMultiPlain
                )
            },
            remoteProfiles = dao.getAllRemoteProfilesOnce().map { profile ->
                val portablePass = if (includePortableSecrets && profile.encryptedPassword.isNotBlank()) {
                    VaultCrypto.decryptLocal(profile.encryptedPassword).getOrNull()
                } else null
                val portableKey = if (includePortableSecrets && profile.encryptedPrivateKey.isNotBlank()) {
                    VaultCrypto.decryptLocal(profile.encryptedPrivateKey).getOrNull()
                } else null
                val portableKeyPass = if (includePortableSecrets && profile.encryptedKeyPassphrase.isNotBlank()) {
                    VaultCrypto.decryptLocal(profile.encryptedKeyPassphrase).getOrNull()
                } else null

                BackupRemoteProfileDto(
                    id = profile.id,
                    protocol = profile.protocol,
                    title = profile.title,
                    host = profile.host,
                    port = profile.port,
                    username = profile.username,
                    domain = profile.domain,
                    authType = profile.authType,
                    saveSecret = profile.saveSecret,
                    encryptedPassword = if (portablePass != null) "" else profile.encryptedPassword,
                    encryptedPrivateKey = if (portableKey != null) "" else profile.encryptedPrivateKey,
                    encryptedKeyPassphrase = if (portableKeyPass != null) "" else profile.encryptedKeyPassphrase,
                    rdpFullscreen = profile.rdpFullscreen,
                    rdpWidth = profile.rdpWidth,
                    rdpHeight = profile.rdpHeight,
                    notes = profile.notes,
                    lastConnectedAt = profile.lastConnectedAt,
                    updatedAt = profile.updatedAt,
                    portablePlainPassword = portablePass,
                    portablePlainPrivateKey = portableKey,
                    portablePlainKeyPassphrase = portableKeyPass
                )
            },
            sshKnownHosts = dao.getAllKnownHostsOnce().map {
                BackupKnownHostDto(it.hostPortKey, it.host, it.port, it.keyType, it.fingerprintSha256, it.publicKeyBase64, it.firstTrustedAt, it.lastVerifiedAt)
            },
            contracts = dao.getAllContractsOnce().map {
                BackupContractDto(it.id, it.title, it.partyOrVendor, it.category, it.contractCode, it.startDateMillis, it.endDateMillis, it.reminderDaysBefore, it.autoNotify, it.notes, it.createdAt, it.updatedAt, it.attachmentsJson)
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
                BackupChecklistDto(it.id, it.title, it.category, it.description, it.createdAt, it.updatedAt, it.attachmentsJson)
            },
            checklistSteps = dao.getAllChecklistStepsOnce().map {
                BackupChecklistStepDto(it.id, it.checklistId, it.title, it.isCompleted, it.sortOrder)
            },
            directoryContacts = dao.getAllDirectoryContactsOnce().map {
                BackupDirectoryContactDto(it.id, it.name, it.roleOrCompany, it.phone, it.extensionOrEmail, it.notes, it.tag, it.isPinned, it.createdAt, it.updatedAt)
            },
            parameterProfiles = dao.getAllParameterProfilesOnce().map {
                BackupParameterProfileDto(it.id, it.name, it.commandId, it.valuesJson, it.notes, it.createdAt, it.updatedAt)
            },
            customReferenceEntries = dao.getAllCustomReferenceEntriesOnce().map {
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
            projects = dao.getAllProjectsSync().map {
                BackupProjectDto(
                    id = it.id,
                    title = it.title,
                    description = it.description,
                    category = it.category,
                    status = it.status,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            },
            projectTasks = dao.getAllProjectTasksSync().map {
                BackupProjectTaskDto(
                    id = it.id,
                    projectId = it.projectId,
                    title = it.title,
                    priority = it.priority,
                    dueDateMillis = it.dueDateMillis,
                    status = it.status,
                    notes = it.notes,
                    subtasksJson = it.subtasksJson,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            },
            appSettings = safeSettings
        )
    }

    private fun countPayloadRecords(payload: FullBackupArchiveDto): Int {
        return payload.categories.size +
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
            payload.directoryContacts.size +
            payload.parameterProfiles.size +
            payload.customReferenceEntries.size +
            payload.projects.size +
            payload.projectTasks.size
    }

    private suspend fun captureLiveSnapshot(
        dao: CommandDao,
        preferences: AppPreferences?
    ): LiveDatabaseSnapshot {
        return LiveDatabaseSnapshot(
            categories = dao.getAllCategoriesOnce(),
            commands = dao.getAllCommandsOnce(),
            attachments = dao.getAllAttachmentsOnce(),
            notes = dao.getAllNotesOnce(),
            vaultEntries = dao.getAllVaultEntriesOnce(),
            remoteProfiles = dao.getAllRemoteProfilesOnce(),
            sshKnownHosts = dao.getAllKnownHostsOnce(),
            contracts = dao.getAllContractsOnce(),
            topologyMaps = dao.getAllTopologyMapsOnce(),
            checklists = dao.getAllChecklistsOnce(),
            checklistSteps = dao.getAllChecklistStepsOnce(),
            directoryContacts = dao.getAllDirectoryContactsOnce(),
            parameterProfiles = dao.getAllParameterProfilesOnce(),
            customReferenceEntries = dao.getAllCustomReferenceEntriesOnce(),
            projects = dao.getAllProjectsSync(),
            projectTasks = dao.getAllProjectTasksSync(),
            settings = preferences?.settingsFlow?.first()
        )
    }

    private suspend fun rollbackLiveState(
        context: Context,
        dao: CommandDao,
        preferences: AppPreferences?,
        snapshot: LiveDatabaseSnapshot,
        rollbackTopologiesDir: File,
        rollbackAttachmentsDir: File,
        rollbackChecklistAttachmentsDir: File,
        rollbackContractAttachmentsDir: File
    ) {
        runCatching {
            val targetTopologiesDir = TopologyStorage.getTopologiesDir(context)
            val topoNames = rollbackTopologiesDir.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
            replaceDirectoryFiles(rollbackTopologiesDir, topoNames, targetTopologiesDir)

            val targetAttachmentsDir = getAttachmentsDir(context)
            val attNames = rollbackAttachmentsDir.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
            replaceDirectoryFiles(rollbackAttachmentsDir, attNames, targetAttachmentsDir)

            val targetChecklistAttachmentsDir = ChecklistAttachmentStorage.getChecklistAttachmentsDir(context)
            val chkAttNames = rollbackChecklistAttachmentsDir.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
            replaceDirectoryFiles(rollbackChecklistAttachmentsDir, chkAttNames, targetChecklistAttachmentsDir)

            val targetContractAttachmentsDir = ContractAttachmentStorage.getContractAttachmentsDir(context)
            val ctrAttNames = rollbackContractAttachmentsDir.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
            replaceDirectoryFiles(rollbackContractAttachmentsDir, ctrAttNames, targetContractAttachmentsDir)
        }
        runCatching {
            dao.restoreFullDatabaseBackup(
                categories = snapshot.categories,
                commands = snapshot.commands,
                attachments = snapshot.attachments,
                notes = snapshot.notes,
                vaultEntries = snapshot.vaultEntries,
                remoteProfiles = snapshot.remoteProfiles,
                sshKnownHosts = snapshot.sshKnownHosts,
                contracts = snapshot.contracts,
                topologyMaps = snapshot.topologyMaps,
                checklists = snapshot.checklists,
                checklistSteps = snapshot.checklistSteps,
                directoryContacts = snapshot.directoryContacts,
                parameterProfiles = snapshot.parameterProfiles,
                customReferenceEntries = snapshot.customReferenceEntries,
                projects = snapshot.projects,
                projectTasks = snapshot.projectTasks
            )
        }
        runCatching {
            val prev = snapshot.settings
            if (preferences != null && prev != null) {
                preferences.applyRestoredSafeSettings(
                    themeMode = prev.themeMode,
                    catalogVersion = prev.catalogVersion,
                    remoteManifestUrl = prev.remoteManifestUrl,
                    githubRepo = prev.githubRepo,
                    githubBranch = prev.githubBranch,
                    githubFilePath = prev.githubFilePath,
                    selectiveSyncFilePath = prev.selectiveSyncGitHubFilePath,
                    vaultGitHubFilePath = prev.vaultGitHubFilePath,
                    weeklyBackupReminderEnabled = prev.weeklyBackupReminderEnabled,
                    appBiometricLockEnabled = prev.appBiometricLockEnabled,
                    navigationDisplayMode = prev.navigationDisplayMode,
                    compactCardDensity = prev.compactCardDensity
                )
            }
        }
    }

    private fun copyDirectoryFiles(srcDir: File, destDir: File) {
        destDir.mkdirs()
        srcDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.inputStream().use { input ->
                    File(destDir, file.name).outputStream().use { out ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                }
            }
        }
    }

    private fun replaceDirectoryFiles(
        stagingDir: File,
        fileNames: List<String>,
        targetDir: File
    ): Map<String, String> {
        targetDir.mkdirs()
        targetDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile) oldFile.delete()
        }
        val restoredPaths = mutableMapOf<String, String>()
        fileNames.forEach { fileName ->
            val staged = File(stagingDir, fileName)
            if (staged.exists() && staged.isFile) {
                val dest = File(targetDir, fileName)
                staged.inputStream().use { input ->
                    dest.outputStream().use { out ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                }
                restoredPaths[fileName] = dest.absolutePath
            }
        }
        return restoredPaths
    }

    private fun getAttachmentsDir(context: Context): File {
        return File(context.filesDir, "attachments").apply { mkdirs() }
    }

    private fun readUriBytesBounded(context: Context, uri: Uri): ByteArray {
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("دسترسی به فایل بکاپ انتخاب‌شده امکان‌پذیر نیست.")
        return stream.use { input ->
            val buf = ByteArray(16 * 1024)
            val baos = ByteArrayOutputStream()
            var total = 0L
            val maxAllowed = MAX_TOTAL_RESTORE_BYTES + 2L * 1024L * 1024L
            while (true) {
                val r = input.read(buf)
                if (r <= 0) break
                total += r
                if (total > maxAllowed) {
                    error("حجم فایل بکاپ از سقف مجاز ایمنی (۲۰۰ مگابایت) بیشتر است.")
                }
                baos.write(buf, 0, r)
            }
            baos.toByteArray()
        }
    }

    private fun readAndValidateArchive(
        stream: InputStream,
        topologiesStagingDir: File?,
        attachmentsStagingDir: File?,
        checklistAttachmentsStagingDir: File? = null,
        contractAttachmentsStagingDir: File? = null
    ): ExtractedArchiveContent {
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
        val attachmentFiles = mutableListOf<String>()
        val checklistAttachmentFiles = mutableListOf<String>()
        val contractAttachmentFiles = mutableListOf<String>()
        var totalExtractedBytes = 0L

        ZipInputStream(buffered).use { zipIn ->
            val buf = ByteArray(16 * 1024)
            var entry = zipIn.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.replace('\\', '/')
                    when {
                        name == BACKUP_JSON_ENTRY -> {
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
                        }
                        name.startsWith(TOPOLOGIES_ENTRY_PREFIX) -> {
                            val rawLeaf = name.removePrefix(TOPOLOGIES_ENTRY_PREFIX)
                            val cleanLeaf = sanitizeFileName(rawLeaf)
                            if (cleanLeaf.isNotBlank() && !rawLeaf.contains("..")) {
                                topologyFiles.add(cleanLeaf)
                                totalExtractedBytes = extractOrMeasureZipEntry(
                                    zipIn = zipIn,
                                    buf = buf,
                                    stagingDir = topologiesStagingDir,
                                    cleanLeaf = cleanLeaf,
                                    currentTotalBytes = totalExtractedBytes
                                )
                            }
                        }
                        name.startsWith(ATTACHMENTS_ENTRY_PREFIX) -> {
                            val rawLeaf = name.removePrefix(ATTACHMENTS_ENTRY_PREFIX)
                            val cleanLeaf = sanitizeFileName(rawLeaf)
                            if (cleanLeaf.isNotBlank() && !rawLeaf.contains("..")) {
                                attachmentFiles.add(cleanLeaf)
                                totalExtractedBytes = extractOrMeasureZipEntry(
                                    zipIn = zipIn,
                                    buf = buf,
                                    stagingDir = attachmentsStagingDir,
                                    cleanLeaf = cleanLeaf,
                                    currentTotalBytes = totalExtractedBytes
                                )
                            }
                        }
                        name.startsWith(CHECKLIST_ATTACHMENTS_ENTRY_PREFIX) -> {
                            val rawLeaf = name.removePrefix(CHECKLIST_ATTACHMENTS_ENTRY_PREFIX)
                            val cleanLeaf = ChecklistAttachmentStorage.sanitizeLeafFileName(rawLeaf)
                            if (cleanLeaf.isNotBlank() && !rawLeaf.contains("..")) {
                                checklistAttachmentFiles.add(cleanLeaf)
                                totalExtractedBytes = extractOrMeasureZipEntry(
                                    zipIn = zipIn,
                                    buf = buf,
                                    stagingDir = checklistAttachmentsStagingDir,
                                    cleanLeaf = cleanLeaf,
                                    currentTotalBytes = totalExtractedBytes
                                )
                            }
                        }
                        name.startsWith(CONTRACT_ATTACHMENTS_ENTRY_PREFIX) -> {
                            val rawLeaf = name.removePrefix(CONTRACT_ATTACHMENTS_ENTRY_PREFIX)
                            val cleanLeaf = ContractAttachmentStorage.sanitizeLeafFileName(rawLeaf)
                            if (cleanLeaf.isNotBlank() && !rawLeaf.contains("..")) {
                                contractAttachmentFiles.add(cleanLeaf)
                                totalExtractedBytes = extractOrMeasureZipEntry(
                                    zipIn = zipIn,
                                    buf = buf,
                                    stagingDir = contractAttachmentsStagingDir,
                                    cleanLeaf = cleanLeaf,
                                    currentTotalBytes = totalExtractedBytes
                                )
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
            payload.contracts.any { it.id.isBlank() } ||
            payload.checklists.any { it.id.isBlank() } ||
            payload.directoryContacts.any { it.id.isBlank() } ||
            payload.parameterProfiles.any { it.id.isBlank() } ||
            payload.customReferenceEntries.any { it.id.isBlank() }
        ) {
            error("برخی رکوردهای داخل فایل بکاپ فاقد شناسه معتبر هستند.")
        }

        return ExtractedArchiveContent(
            payload = payload,
            topologyFileNames = topologyFiles.distinct(),
            attachmentFileNames = attachmentFiles.distinct(),
            checklistAttachmentFileNames = checklistAttachmentFiles.distinct(),
            contractAttachmentFileNames = contractAttachmentFiles.distinct()
        )
    }

    private fun extractOrMeasureZipEntry(
        zipIn: ZipInputStream,
        buf: ByteArray,
        stagingDir: File?,
        cleanLeaf: String,
        currentTotalBytes: Long
    ): Long {
        var total = currentTotalBytes
        if (stagingDir != null) {
            val outFile = File(stagingDir, cleanLeaf)
            if (!outFile.canonicalPath.startsWith(stagingDir.canonicalPath + File.separator)) {
                error("مسیر نامعتبر داخل آرشیو بکاپ شناسایی شد.")
            }
            outFile.outputStream().use { out ->
                while (true) {
                    val r = zipIn.read(buf)
                    if (r <= 0) break
                    total += r
                    if (total > MAX_TOTAL_RESTORE_BYTES) {
                        error("حجم کل فایل‌های داخل بکاپ از سقف مجاز بیشتر است.")
                    }
                    out.write(buf, 0, r)
                }
            }
        } else {
            while (true) {
                val r = zipIn.read(buf)
                if (r <= 0) break
                total += r
                if (total > MAX_TOTAL_RESTORE_BYTES) {
                    error("حجم کل فایل‌های داخل بکاپ از سقف مجاز بیشتر است.")
                }
            }
        }
        return total
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base == "." || base == ".." || base.isBlank()) return ""
        return base.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_")
    }
}

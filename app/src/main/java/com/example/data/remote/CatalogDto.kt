package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RemoteManifestDto(
    val catalogVersion: String = "1.0.0",
    val minAppVersionCode: Int = 1,
    val latestAppVersionCode: Int = 1,
    val latestAppVersionName: String = "1.0",
    val apkDownloadUrl: String? = null,
    val changelogFa: String = "",
    val categories: List<RemoteCategoryDto> = emptyList(),
    val commands: List<RemoteCommandDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteCategoryDto(
    val id: String,
    val titleFa: String,
    val subtitleFa: String = "",
    val iconKey: String = "custom",
    val accentHex: Long = 0xFF1565C0L,
    val sortOrder: Int = 100
)

@JsonClass(generateAdapter = true)
data class RemoteCommandDto(
    val id: String,
    val categoryId: String,
    val command: String,
    val titleFa: String,
    val descriptionFa: String,
    val notesFa: String = "",
    val shellType: String = "PowerShell",
    val requiresAdmin: Boolean = true,
    val sortOrder: Int = 100
)

@JsonClass(generateAdapter = true)
data class CatalogExportBundleDto(
    val formatVersion: Int = 1,
    val catalogVersion: String,
    val exportedAt: Long,
    val categories: List<RemoteCategoryDto>,
    val commands: List<RemoteCommandDto>
)

@JsonClass(generateAdapter = true)
data class GitHubContentFileDto(
    val name: String = "",
    val path: String = "",
    val sha: String = "",
    val content: String? = null,
    val encoding: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubPutContentRequestDto(
    val message: String,
    val content: String,
    val branch: String,
    val sha: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubPutContentResponseDto(
    val content: GitHubContentFileDto? = null
)

@JsonClass(generateAdapter = true)
data class VaultSyncCredentialPairDto(
    val username: String = "",
    val password: String = ""
)

@JsonClass(generateAdapter = true)
data class VaultSyncEntryDto(
    val id: String,
    val title: String,
    val category: String = "",
    val host: String = "",
    val username: String = "",
    val password: String = "",
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val ips: List<String> = emptyList(),
    val credentialPairs: List<VaultSyncCredentialPairDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VaultSyncPlainPayloadDto(
    val schemaVersion: Int = 1,
    val updatedAt: Long,
    val entries: List<VaultSyncEntryDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VaultEncryptedEnvelopeDto(
    val formatVersion: Int = 1,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val cipher: String = "AES-256-GCM",
    val iterations: Int = 120_000,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncCategoryDto(
    val id: String,
    val titleFa: String,
    val subtitleFa: String = "",
    val iconKey: String = "custom",
    val accentHex: Long = 0xFF1565C0L,
    val sortOrder: Int = 100,
    val isCustom: Boolean = false,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncCommandDto(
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
    val sortOrder: Int = 100,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncNoteDto(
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
    val repeatInterval: String = "NONE",
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val followUpsJson: String = "[]"
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncContractDto(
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
data class SelectiveSyncChecklistDto(
    val id: String,
    val title: String,
    val category: String = "",
    val description: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncChecklistStepDto(
    val id: String,
    val checklistId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncParameterProfileDto(
    val id: String,
    val name: String,
    val commandId: String = "",
    val valuesJson: String = "{}",
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SelectiveSyncDirectoryContactDto(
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
data class SelectiveSyncCustomReferenceEntryDto(
    val id: String,
    val kind: String = "PORT",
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
data class SelectiveSyncAppSettingsDto(
    val themeMode: String = "SYSTEM",
    val weeklyBackupReminderEnabled: Boolean = false,
    val appBiometricLockEnabled: Boolean = false,
    val navigationDisplayMode: String = "HOME_GRID",
    val compactCardDensity: Boolean = false
)

/**
 * Selective workspace payload for GitHub sync.
 * Syncs commands, categories, favorites, checklists, notes/follow-ups, contracts, parameter profiles,
 * support communications (directoryContacts), custom references, and non-secret app settings.
 * Deliberately excludes Password Manager credentials, remote SSH/RDP secrets, and Topology maps/images.
 */
@JsonClass(generateAdapter = true)
data class SelectiveWorkspaceBundleDto(
    val formatTag: String = "IT_TOOLKIT_SELECTIVE_WORKSPACE_SYNC",
    val schemaVersion: Int = 2,
    val updatedAt: Long = System.currentTimeMillis(),
    val categories: List<SelectiveSyncCategoryDto> = emptyList(),
    val commands: List<SelectiveSyncCommandDto> = emptyList(),
    val favoriteCommandIds: List<String> = emptyList(),
    val checklists: List<SelectiveSyncChecklistDto> = emptyList(),
    val checklistSteps: List<SelectiveSyncChecklistStepDto> = emptyList(),
    val notes: List<SelectiveSyncNoteDto> = emptyList(),
    val contracts: List<SelectiveSyncContractDto> = emptyList(),
    val parameterProfiles: List<SelectiveSyncParameterProfileDto> = emptyList(),
    val directoryContacts: List<SelectiveSyncDirectoryContactDto> = emptyList(),
    val customReferenceEntries: List<SelectiveSyncCustomReferenceEntryDto> = emptyList(),
    val appSettings: SelectiveSyncAppSettingsDto? = null
)



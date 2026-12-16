package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CommandCategoryEntity(
    @PrimaryKey val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val iconKey: String,
    val accentHex: Long,
    val sortOrder: Int,
    val isCustom: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "commands",
    indices = [Index(value = ["categoryId"])]
)
data class CommandItemEntity(
    @PrimaryKey val id: String,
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
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "attachments",
    indices = [Index(value = ["commandId"])]
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val commandId: String,
    val fileName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long,
    val isImage: Boolean,
    val captionFa: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val GENERAL_LIBRARY_ID = "__general__"
    }
}

object NoteRepeatInterval {
    const val NONE = "NONE"
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"

    val allOptions = listOf(NONE, DAILY, WEEKLY, MONTHLY)

    fun normalize(raw: String?): String = when (raw?.trim()?.uppercase()) {
        DAILY -> DAILY
        WEEKLY -> WEEKLY
        MONTHLY -> MONTHLY
        else -> NONE
    }

    fun labelFa(raw: String?): String = when (normalize(raw)) {
        DAILY -> "روزانه"
        WEEKLY -> "هفتگی"
        MONTHLY -> "ماهانه"
        else -> "بدون تکرار"
    }
}

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["linkedCategoryId"]),
        Index(value = ["linkedCommandId"]),
        Index(value = ["isPinned"])
    ]
)
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val tag: String = "",
    val linkedCategoryId: String? = null,
    val linkedCategoryTitleSnapshot: String = "",
    val linkedCommandId: String? = null,
    val linkedCommandTitleSnapshot: String = "",
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val reminderAtMillis: Long? = null,
    val isReminderActive: Boolean = false,
    val repeatInterval: String = NoteRepeatInterval.NONE,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val followUpsJson: String = "[]"
)

@Entity(
    tableName = "vault_entries",
    indices = [
        Index(value = ["category"]),
        Index(value = ["updatedAt"])
    ]
)
data class VaultEntryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String = "",
    val host: String = "",
    val username: String = "",
    val encryptedPassword: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val ipsJson: String = "[]",
    val credentialsMetaJson: String = "[]",
    val encryptedCredentialsJson: String = "",
    val attachmentsJson: String = "[]"
)

@Entity(
    tableName = "remote_profiles",
    indices = [
        Index(value = ["protocol"]),
        Index(value = ["updatedAt"])
    ]
)
data class RemoteProfileEntity(
    @PrimaryKey val id: String,
    val protocol: String, // "SSH" or "RDP"
    val title: String,
    val host: String,
    val port: Int,
    val username: String = "",
    val domain: String = "",
    val authType: String = "PASSWORD", // "PASSWORD" or "PRIVATE_KEY" or "NONE"
    val saveSecret: Boolean = false,
    val encryptedPassword: String = "",
    val encryptedPrivateKey: String = "",
    val encryptedKeyPassphrase: String = "",
    val rdpFullscreen: Boolean = true,
    val rdpWidth: Int = 1920,
    val rdpHeight: Int = 1080,
    val notes: String = "",
    val lastConnectedAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ssh_known_hosts",
    indices = [
        Index(value = ["host"])
    ]
)
data class SshKnownHostEntity(
    @PrimaryKey val hostPortKey: String,
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
    val firstTrustedAt: Long = System.currentTimeMillis(),
    val lastVerifiedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "contracts",
    indices = [
        Index(value = ["endDateMillis"]),
        Index(value = ["category"])
    ]
)
data class ContractEntity(
    @PrimaryKey val id: String,
    val title: String,
    val partyOrVendor: String = "",
    val category: String = "",
    val contractCode: String = "",
    val startDateMillis: Long,
    val endDateMillis: Long,
    val reminderDaysBefore: Int = 30,
    val autoNotify: Boolean = true,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val attachmentsJson: String = "[]"
)

@Entity(
    tableName = "topology_maps",
    indices = [
        Index(value = ["category"]),
        Index(value = ["updatedAt"])
    ]
)
data class TopologyMapEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String = "",
    val filePath: String,
    val fileType: String, // "IMAGE" or "PDF"
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val FILE_TYPE_IMAGE = "IMAGE"
        const val FILE_TYPE_PDF = "PDF"
    }
}

@Entity(
    tableName = "checklists",
    indices = [
        Index(value = ["category"]),
        Index(value = ["updatedAt"])
    ]
)
data class ChecklistEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String = "",
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val attachmentsJson: String = "[]"
)

@Entity(
    tableName = "checklist_steps",
    indices = [
        Index(value = ["checklistId"])
    ]
)
data class ChecklistStepEntity(
    @PrimaryKey val id: String,
    val checklistId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "directory_contacts",
    indices = [
        Index(value = ["tag"]),
        Index(value = ["updatedAt"])
    ]
)
data class DirectoryContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val roleOrCompany: String = "",
    val phone: String = "",
    val extensionOrEmail: String = "",
    val notes: String = "",
    val tag: String = "",
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "parameter_profiles",
    indices = [
        Index(value = ["commandId"]),
        Index(value = ["updatedAt"])
    ]
)
data class ParameterProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val commandId: String = "",
    val valuesJson: String = "{}",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

object CustomReferenceKind {
    const val PORT = "پورت"
    const val HTTP = "کد HTTP"
    const val ERROR = "کد خطا"

    val allOptions = listOf(PORT, HTTP, ERROR)

    fun normalize(raw: String?): String = when (raw?.trim()) {
        PORT, "PORT", "پورت‌ها" -> PORT
        HTTP, "HTTP", "کدهای HTTP" -> HTTP
        ERROR, "ERROR", "کدهای خطا" -> ERROR
        else -> PORT
    }
}

@Entity(
    tableName = "custom_reference_entries",
    indices = [
        Index(value = ["kind"]),
        Index(value = ["updatedAt"])
    ]
)
data class CustomReferenceEntryEntity(
    @PrimaryKey val id: String,
    val kind: String = CustomReferenceKind.PORT,
    val codeOrPort: String,
    val protocolOrSource: String = "",
    val titleFa: String,
    val descriptionFa: String = "",
    val noteFa: String = "",
    val isCustom: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "saved_target_devices",
    indices = [
        Index(value = ["linkedVaultEntryId"]),
        Index(value = ["updatedAt"])
    ]
)
data class SavedTargetDeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val hostOrIp: String,
    val note: String = "",
    val linkedVaultEntryId: String? = null,
    val linkedVaultTitleSnapshot: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "projects",
    indices = [
        Index(value = ["status"]),
        Index(value = ["updatedAt"])
    ]
)
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val category: String = "",
    val status: String = ProjectStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "project_tasks",
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["status"]),
        Index(value = ["dueDateMillis"]),
        Index(value = ["updatedAt"])
    ]
)
data class ProjectTaskEntity(
    @PrimaryKey val id: String,
    val projectId: String? = null,
    val title: String,
    val priority: String = TaskPriority.MEDIUM,
    val dueDateMillis: Long? = null,
    val status: String = TaskStatus.TODO,
    val notes: String = "",
    val subtasksJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)



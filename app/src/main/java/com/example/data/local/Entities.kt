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

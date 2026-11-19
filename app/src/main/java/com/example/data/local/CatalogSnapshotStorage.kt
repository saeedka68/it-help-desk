package com.example.data.local

import android.content.Context
import com.example.data.remote.UpdateApi
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.File

@JsonClass(generateAdapter = true)
data class SnapshotCategoryDto(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val iconKey: String,
    val accentHex: Long,
    val sortOrder: Int,
    val isCustom: Boolean,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class SnapshotCommandDto(
    val id: String,
    val categoryId: String,
    val command: String,
    val titleFa: String,
    val descriptionFa: String,
    val notesFa: String,
    val shellType: String = "PowerShell",
    val requiresAdmin: Boolean,
    val isFavorite: Boolean,
    val isCustom: Boolean,
    val lastCopiedAt: Long,
    val copyCount: Int,
    val sortOrder: Int,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class CatalogSnapshotDto(
    val formatVersion: Int = 1,
    val createdAt: Long,
    val reasonFa: String,
    val catalogVersion: String,
    val lastGitHubFileSha: String,
    val hasPendingLocalChanges: Boolean,
    val categories: List<SnapshotCategoryDto>,
    val commands: List<SnapshotCommandDto>
)

data class RestoredSnapshotData(
    val categories: List<CommandCategoryEntity>,
    val commands: List<CommandItemEntity>,
    val catalogVersion: String,
    val lastGitHubFileSha: String,
    val hasPendingLocalChanges: Boolean,
    val createdAt: Long,
    val reasonFa: String
)

class CatalogSnapshotStorage(
    context: Context,
    private val moshi: Moshi = UpdateApi.createMoshi()
) {
    private val snapshotFile = File(context.applicationContext.filesDir, "pre_sync_snapshot.json")
    private val tempFile = File(context.applicationContext.filesDir, "pre_sync_snapshot.json.tmp")

    fun saveSnapshot(
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>,
        catalogVersion: String,
        lastGitHubFileSha: String,
        hasPendingLocalChanges: Boolean,
        reasonFa: String
    ): Long {
        val now = System.currentTimeMillis()
        val dto = CatalogSnapshotDto(
            createdAt = now,
            reasonFa = reasonFa,
            catalogVersion = catalogVersion,
            lastGitHubFileSha = lastGitHubFileSha,
            hasPendingLocalChanges = hasPendingLocalChanges,
            categories = categories.map {
                SnapshotCategoryDto(
                    id = it.id,
                    titleFa = it.titleFa,
                    subtitleFa = it.subtitleFa,
                    iconKey = it.iconKey,
                    accentHex = it.accentHex,
                    sortOrder = it.sortOrder,
                    isCustom = it.isCustom,
                    updatedAt = it.updatedAt
                )
            },
            commands = commands.map {
                SnapshotCommandDto(
                    id = it.id,
                    categoryId = it.categoryId,
                    command = it.command,
                    titleFa = it.titleFa,
                    descriptionFa = it.descriptionFa,
                    notesFa = it.notesFa,
                    shellType = it.shellType,
                    requiresAdmin = it.requiresAdmin,
                    isFavorite = it.isFavorite,
                    isCustom = it.isCustom,
                    lastCopiedAt = it.lastCopiedAt,
                    copyCount = it.copyCount,
                    sortOrder = it.sortOrder,
                    updatedAt = it.updatedAt
                )
            }
        )
        val json = moshi.adapter(CatalogSnapshotDto::class.java).indent("  ").toJson(dto)
        snapshotFile.parentFile?.mkdirs()
        tempFile.writeText(json, Charsets.UTF_8)
        if (snapshotFile.exists()) {
            snapshotFile.delete()
        }
        if (!tempFile.renameTo(snapshotFile)) {
            snapshotFile.writeText(json, Charsets.UTF_8)
            tempFile.delete()
        }
        return now
    }

    fun loadSnapshot(): RestoredSnapshotData? {
        if (!snapshotFile.exists()) return null
        return runCatching {
            val raw = snapshotFile.readText(Charsets.UTF_8)
            val dto = moshi.adapter(CatalogSnapshotDto::class.java).fromJson(raw) ?: return null
            RestoredSnapshotData(
                categories = dto.categories.map {
                    CommandCategoryEntity(
                        id = it.id,
                        titleFa = it.titleFa,
                        subtitleFa = it.subtitleFa,
                        iconKey = it.iconKey,
                        accentHex = it.accentHex,
                        sortOrder = it.sortOrder,
                        isCustom = it.isCustom,
                        updatedAt = it.updatedAt
                    )
                },
                commands = dto.commands.map {
                    CommandItemEntity(
                        id = it.id,
                        categoryId = it.categoryId,
                        command = it.command,
                        titleFa = it.titleFa,
                        descriptionFa = it.descriptionFa,
                        notesFa = it.notesFa,
                        shellType = it.shellType,
                        requiresAdmin = it.requiresAdmin,
                        isFavorite = it.isFavorite,
                        isCustom = it.isCustom,
                        lastCopiedAt = it.lastCopiedAt,
                        copyCount = it.copyCount,
                        sortOrder = it.sortOrder,
                        updatedAt = it.updatedAt
                    )
                },
                catalogVersion = dto.catalogVersion,
                lastGitHubFileSha = dto.lastGitHubFileSha,
                hasPendingLocalChanges = dto.hasPendingLocalChanges,
                createdAt = dto.createdAt,
                reasonFa = dto.reasonFa
            )
        }.getOrNull()
    }

    fun hasSnapshot(): Boolean = snapshotFile.exists() && snapshotFile.length() > 0L
}

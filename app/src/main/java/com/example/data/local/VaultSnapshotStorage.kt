package com.example.data.local

import android.content.Context
import com.example.data.remote.UpdateApi
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.File

@JsonClass(generateAdapter = true)
data class VaultSnapshotEntryDto(
    val id: String,
    val title: String,
    val category: String,
    val host: String,
    val username: String,
    val encryptedPassword: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val ipsJson: String = "[]",
    val credentialsMetaJson: String = "[]",
    val encryptedCredentialsJson: String = ""
)

@JsonClass(generateAdapter = true)
data class VaultSnapshotDto(
    val formatVersion: Int = 1,
    val createdAt: Long,
    val reasonFa: String,
    val lastVaultGitHubFileSha: String,
    val hasPendingVaultChanges: Boolean,
    val entries: List<VaultSnapshotEntryDto>
)

data class RestoredVaultSnapshotData(
    val entries: List<VaultEntryEntity>,
    val lastVaultGitHubFileSha: String,
    val hasPendingVaultChanges: Boolean,
    val createdAt: Long,
    val reasonFa: String
)

class VaultSnapshotStorage(
    context: Context,
    private val moshi: Moshi = UpdateApi.createMoshi()
) {
    private val snapshotFile = File(context.applicationContext.filesDir, "vault_pre_sync_snapshot.json")
    private val tempFile = File(context.applicationContext.filesDir, "vault_pre_sync_snapshot.json.tmp")

    fun saveSnapshot(
        entries: List<VaultEntryEntity>,
        lastVaultGitHubFileSha: String,
        hasPendingVaultChanges: Boolean,
        reasonFa: String
    ): Long {
        val now = System.currentTimeMillis()
        val dto = VaultSnapshotDto(
            createdAt = now,
            reasonFa = reasonFa,
            lastVaultGitHubFileSha = lastVaultGitHubFileSha,
            hasPendingVaultChanges = hasPendingVaultChanges,
            entries = entries.map {
                VaultSnapshotEntryDto(
                    id = it.id,
                    title = it.title,
                    category = it.category,
                    host = it.host,
                    username = it.username,
                    encryptedPassword = it.encryptedPassword,
                    notes = it.notes,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    ipsJson = it.ipsJson,
                    credentialsMetaJson = it.credentialsMetaJson,
                    encryptedCredentialsJson = it.encryptedCredentialsJson
                )
            }
        )
        val json = moshi.adapter(VaultSnapshotDto::class.java).indent("  ").toJson(dto)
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

    fun loadSnapshot(): RestoredVaultSnapshotData? {
        if (!snapshotFile.exists()) return null
        return runCatching {
            val raw = snapshotFile.readText(Charsets.UTF_8)
            val dto = moshi.adapter(VaultSnapshotDto::class.java).fromJson(raw) ?: return null
            val seenIds = mutableSetOf<String>()
            RestoredVaultSnapshotData(
                entries = dto.entries.map {
                    val safeId = if (it.id.isBlank() || !seenIds.add(it.id)) {
                        var candidate: String
                        do {
                            candidate = "vault_${java.util.UUID.randomUUID()}"
                        } while (!seenIds.add(candidate))
                        candidate
                    } else {
                        it.id
                    }
                    VaultEntryEntity(
                        id = safeId,
                        title = it.title,
                        category = it.category,
                        host = it.host,
                        username = it.username,
                        encryptedPassword = it.encryptedPassword,
                        notes = it.notes,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                        ipsJson = it.ipsJson,
                        credentialsMetaJson = it.credentialsMetaJson,
                        encryptedCredentialsJson = it.encryptedCredentialsJson
                    )
                },
                lastVaultGitHubFileSha = dto.lastVaultGitHubFileSha,
                hasPendingVaultChanges = dto.hasPendingVaultChanges,
                createdAt = dto.createdAt,
                reasonFa = dto.reasonFa
            )
        }.getOrNull()
    }

    fun hasSnapshot(): Boolean = snapshotFile.exists() && snapshotFile.length() > 0L
}

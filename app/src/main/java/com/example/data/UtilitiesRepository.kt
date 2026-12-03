package com.example.data

import com.example.data.local.AppPreferences
import com.example.data.local.CommandDao
import com.example.data.local.CustomReferenceEntryEntity
import com.example.data.local.CustomReferenceKind
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class UtilitiesRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences? = null
) {
    val customReferenceEntriesFlow: Flow<List<CustomReferenceEntryEntity>> =
        dao.observeAllCustomReferenceEntries()

    suspend fun saveCustomEntry(
        existingId: String?,
        kind: String,
        codeOrPort: String,
        protocolOrSource: String,
        titleFa: String,
        descriptionFa: String,
        noteFa: String
    ): CustomReferenceEntryEntity {
        val cleanCode = codeOrPort.trim()
        val cleanTitle = titleFa.trim()
        require(cleanCode.isNotEmpty()) { "کد یا شماره پورت نمی‌تواند خالی باشد." }
        require(cleanTitle.isNotEmpty()) { "عنوان فارسی مورد نمی‌تواند خالی باشد." }

        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getCustomReferenceEntryById(it) }
        val entity = CustomReferenceEntryEntity(
            id = existing?.id ?: "custom_ref_${UUID.randomUUID()}",
            kind = CustomReferenceKind.normalize(kind),
            codeOrPort = cleanCode,
            protocolOrSource = protocolOrSource.trim(),
            titleFa = cleanTitle,
            descriptionFa = descriptionFa.trim(),
            noteFa = noteFa.trim(),
            isCustom = true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertCustomReferenceEntry(entity)
        preferences?.markSelectiveSyncChangesPending(true)
        return entity
    }

    suspend fun deleteCustomEntry(id: String) {
        dao.deleteCustomReferenceEntryById(id)
        preferences?.markSelectiveSyncChangesPending(true)
    }
}

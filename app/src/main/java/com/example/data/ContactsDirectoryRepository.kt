package com.example.data

import com.example.data.local.AppPreferences
import com.example.data.local.CommandDao
import com.example.data.local.DirectoryContactEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ContactsDirectoryRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences? = null
) {
    val allContactsFlow: Flow<List<DirectoryContactEntity>> = dao.observeAllDirectoryContacts()

    suspend fun saveContact(
        existingId: String?,
        name: String,
        roleOrCompany: String,
        phone: String,
        extensionOrEmail: String,
        notes: String,
        tag: String,
        isPinned: Boolean
    ): DirectoryContactEntity {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getDirectoryContactById(it) }
        val entity = DirectoryContactEntity(
            id = existingId ?: "cnt_${UUID.randomUUID().toString().take(12)}",
            name = name.trim(),
            roleOrCompany = roleOrCompany.trim(),
            phone = phone.trim(),
            extensionOrEmail = extensionOrEmail.trim(),
            notes = notes.trim(),
            tag = tag.trim(),
            isPinned = isPinned,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertDirectoryContact(entity)
        preferences?.markSelectiveSyncChangesPending(true)
        return entity
    }

    suspend fun setPinned(id: String, pinned: Boolean) {
        dao.setDirectoryContactPinned(id, pinned, System.currentTimeMillis())
        preferences?.markSelectiveSyncChangesPending(true)
    }

    suspend fun deleteContact(id: String) {
        dao.deleteDirectoryContactById(id)
        preferences?.markSelectiveSyncChangesPending(true)
    }
}

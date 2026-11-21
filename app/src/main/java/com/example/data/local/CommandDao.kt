package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CommandDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, titleFa ASC")
    fun observeCategories(): Flow<List<CommandCategoryEntity>>

    @Query("SELECT * FROM commands ORDER BY sortOrder ASC, titleFa ASC")
    fun observeAllCommands(): Flow<List<CommandItemEntity>>

    @Query("SELECT * FROM commands WHERE categoryId = :categoryId ORDER BY sortOrder ASC, titleFa ASC")
    fun observeCommandsForCategory(categoryId: String): Flow<List<CommandItemEntity>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCategoryCount(): Int

    @Query("SELECT COUNT(*) FROM commands")
    suspend fun getCommandCount(): Int

    @Query("SELECT * FROM categories")
    suspend fun getAllCategoriesOnce(): List<CommandCategoryEntity>

    @Query("SELECT * FROM commands")
    suspend fun getAllCommandsOnce(): List<CommandItemEntity>

    @Query("SELECT * FROM commands WHERE id = :id LIMIT 1")
    suspend fun getCommandById(id: String): CommandItemEntity?

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: String): CommandCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CommandCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCommands(commands: List<CommandItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CommandCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCommand(command: CommandItemEntity)

    @Update
    suspend fun updateCommand(command: CommandItemEntity)

    @Query("UPDATE commands SET isFavorite = :isFavorite WHERE id = :commandId")
    suspend fun setFavorite(commandId: String, isFavorite: Boolean)

    @Query("UPDATE commands SET lastCopiedAt = :timestamp, copyCount = copyCount + 1 WHERE id = :commandId")
    suspend fun markCopied(commandId: String, timestamp: Long)

    @Query("DELETE FROM commands WHERE id = :commandId")
    suspend fun deleteCommandById(commandId: String)

    @Query("DELETE FROM categories WHERE id = :categoryId")
    suspend fun deleteCategoryById(categoryId: String)

    @Query("DELETE FROM commands WHERE categoryId = :categoryId")
    suspend fun deleteCommandsInCategory(categoryId: String)

    @Transaction
    suspend fun deleteCustomCategoryWithCommands(categoryId: String) {
        deleteCommandsInCategory(categoryId)
        deleteCategoryById(categoryId)
    }

    @Transaction
    suspend fun replaceNonCustomCatalog(
        newCategories: List<CommandCategoryEntity>,
        newCommands: List<CommandItemEntity>
    ) {
        val existingCommands = getAllCommandsOnce().associateBy { it.id }
        val existingCategories = getAllCategoriesOnce().associateBy { it.id }

        val mergedCategories = newCategories.map { incoming ->
            val old = existingCategories[incoming.id]
            if (old != null && old.isCustom) old else incoming
        }

        val mergedCommands = newCommands.map { incoming ->
            val old = existingCommands[incoming.id]
            if (old != null) {
                incoming.copy(
                    isFavorite = old.isFavorite,
                    lastCopiedAt = old.lastCopiedAt,
                    copyCount = old.copyCount,
                    isCustom = old.isCustom
                )
            } else {
                incoming
            }
        }

        upsertCategories(mergedCategories)
        upsertCommands(mergedCommands)
    }

    /**
     * Safely merges incoming remote catalog items with local custom items and user metadata.
     * Local custom categories/commands and favorite/usage counters are always preserved.
     * For non-custom IDs present on both sides, if a local item was edited more recently while offline,
     * the newer local edit is preserved only when [preserveNewerLocalEdits] is true.
     */
    @Transaction
    suspend fun mergeRemoteCatalog(
        newCategories: List<CommandCategoryEntity>,
        newCommands: List<CommandItemEntity>,
        preserveNewerLocalEdits: Boolean
    ): Pair<Int, Int> {
        val existingCategories = getAllCategoriesOnce().associateBy { it.id }
        val existingCommands = getAllCommandsOnce().associateBy { it.id }

        val mergedCategories = newCategories.map { incoming ->
            val old = existingCategories[incoming.id]
            when {
                old == null -> incoming
                old.isCustom -> old
                preserveNewerLocalEdits && old.updatedAt > incoming.updatedAt -> old
                else -> incoming
            }
        }

        val mergedCommands = newCommands.map { incoming ->
            val old = existingCommands[incoming.id]
            when {
                old == null -> incoming
                old.isCustom -> old.copy(
                    isFavorite = old.isFavorite,
                    lastCopiedAt = old.lastCopiedAt,
                    copyCount = old.copyCount
                )
                preserveNewerLocalEdits && old.updatedAt > incoming.updatedAt -> old
                else -> incoming.copy(
                    isFavorite = old.isFavorite,
                    lastCopiedAt = old.lastCopiedAt,
                    copyCount = old.copyCount,
                    isCustom = old.isCustom
                )
            }
        }

        if (mergedCategories.isNotEmpty()) {
            upsertCategories(mergedCategories)
        }
        if (mergedCommands.isNotEmpty()) {
            upsertCommands(mergedCommands)
        }
        return mergedCategories.size to mergedCommands.size
    }

    @Transaction
    suspend fun restoreFromSnapshot(
        snapshotCategories: List<CommandCategoryEntity>,
        snapshotCommands: List<CommandItemEntity>
    ) {
        deleteAllCommands()
        deleteAllCategories()
        upsertCategories(snapshotCategories)
        upsertCommands(snapshotCommands)
    }

    @Transaction
    suspend fun resetToBundledDefaults(
        seedCategories: List<CommandCategoryEntity>,
        seedCommands: List<CommandItemEntity>
    ) {
        deleteAllCommands()
        deleteAllCategories()
        upsertCategories(seedCategories)
        upsertCommands(seedCommands)
    }

    @Query("DELETE FROM commands")
    suspend fun deleteAllCommands()

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    // Attachments
    @Query("SELECT * FROM attachments ORDER BY createdAt DESC")
    fun observeAllAttachments(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE commandId = :commandId ORDER BY createdAt DESC")
    suspend fun getAttachmentsForCommandOnce(commandId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE id = :id LIMIT 1")
    suspend fun getAttachmentById(id: String): AttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttachment(attachment: AttachmentEntity)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteAttachmentById(id: String)

    @Query("DELETE FROM attachments WHERE commandId = :commandId")
    suspend fun deleteAttachmentsForCommand(commandId: String)

    // Notes
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllNotesOnce(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("UPDATE notes SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun setNotePinned(noteId: String, isPinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: String)

    // Credential Vault
    @Query("SELECT * FROM vault_entries ORDER BY updatedAt DESC, title ASC")
    fun observeAllVaultEntries(): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries ORDER BY updatedAt DESC, title ASC")
    suspend fun getAllVaultEntriesOnce(): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries WHERE id = :id LIMIT 1")
    suspend fun getVaultEntryById(id: String): VaultEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaultEntry(entry: VaultEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaultEntries(entries: List<VaultEntryEntity>)

    @Query("DELETE FROM vault_entries WHERE id = :entryId")
    suspend fun deleteVaultEntryById(entryId: String)

    @Query("DELETE FROM vault_entries")
    suspend fun deleteAllVaultEntries()

    @Transaction
    suspend fun replaceAllVaultEntries(entries: List<VaultEntryEntity>) {
        deleteAllVaultEntries()
        if (entries.isNotEmpty()) {
            upsertVaultEntries(entries)
        }
    }

    // Remote Desktop & SSH Profiles
    @Query("SELECT * FROM remote_profiles ORDER BY lastConnectedAt DESC, updatedAt DESC, title ASC")
    fun observeAllRemoteProfiles(): Flow<List<RemoteProfileEntity>>

    @Query("SELECT * FROM remote_profiles WHERE id = :id LIMIT 1")
    suspend fun getRemoteProfileById(id: String): RemoteProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteProfile(profile: RemoteProfileEntity)

    @Query("DELETE FROM remote_profiles WHERE id = :id")
    suspend fun deleteRemoteProfileById(id: String)

    @Query("UPDATE remote_profiles SET lastConnectedAt = :timestamp, updatedAt = :timestamp WHERE id = :id")
    suspend fun markRemoteProfileConnected(id: String, timestamp: Long)

    // SSH Known Hosts (TOFU / Host Key Verification)
    @Query("SELECT * FROM ssh_known_hosts ORDER BY lastVerifiedAt DESC")
    fun observeAllKnownHosts(): Flow<List<SshKnownHostEntity>>

    @Query("SELECT * FROM ssh_known_hosts WHERE hostPortKey = :hostPortKey LIMIT 1")
    suspend fun getKnownHost(hostPortKey: String): SshKnownHostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnownHost(host: SshKnownHostEntity)

    @Query("DELETE FROM ssh_known_hosts WHERE hostPortKey = :hostPortKey")
    suspend fun deleteKnownHost(hostPortKey: String)

    @Query("DELETE FROM ssh_known_hosts")
    suspend fun deleteAllKnownHosts()

    // Contracts & Renewals (Default priority order: nearest expiration first)
    @Query("SELECT * FROM contracts ORDER BY endDateMillis ASC, updatedAt DESC, title ASC")
    fun observeAllContracts(): Flow<List<ContractEntity>>

    @Query("SELECT * FROM contracts ORDER BY endDateMillis ASC, updatedAt DESC, title ASC")
    suspend fun getAllContractsOnce(): List<ContractEntity>

    @Query("SELECT * FROM contracts WHERE id = :id LIMIT 1")
    suspend fun getContractById(id: String): ContractEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContract(contract: ContractEntity)

    @Query("DELETE FROM contracts WHERE id = :id")
    suspend fun deleteContractById(id: String)

    // Network Topology Maps
    @Query("SELECT * FROM topology_maps ORDER BY updatedAt DESC, title ASC")
    fun observeAllTopologyMaps(): Flow<List<TopologyMapEntity>>

    @Query("SELECT * FROM topology_maps ORDER BY updatedAt DESC, title ASC")
    suspend fun getAllTopologyMapsOnce(): List<TopologyMapEntity>

    @Query("SELECT * FROM topology_maps WHERE id = :id LIMIT 1")
    suspend fun getTopologyMapById(id: String): TopologyMapEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopologyMap(topology: TopologyMapEntity)

    @Query("DELETE FROM topology_maps WHERE id = :id")
    suspend fun deleteTopologyMapById(id: String)
}


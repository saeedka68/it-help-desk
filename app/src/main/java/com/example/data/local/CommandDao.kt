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

    // Interactive Checklists & Runbooks
    @Query("SELECT * FROM checklists ORDER BY updatedAt DESC, title ASC")
    fun observeAllChecklists(): Flow<List<ChecklistEntity>>

    @Query("SELECT * FROM checklist_steps ORDER BY sortOrder ASC, id ASC")
    fun observeAllChecklistSteps(): Flow<List<ChecklistStepEntity>>

    @Query("SELECT * FROM checklists ORDER BY updatedAt DESC, title ASC")
    suspend fun getAllChecklistsOnce(): List<ChecklistEntity>

    @Query("SELECT * FROM checklist_steps ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllChecklistStepsOnce(): List<ChecklistStepEntity>

    @Query("SELECT * FROM checklists WHERE id = :id LIMIT 1")
    suspend fun getChecklistById(id: String): ChecklistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChecklist(checklist: ChecklistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChecklists(checklists: List<ChecklistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChecklistSteps(steps: List<ChecklistStepEntity>)

    @Query("UPDATE checklist_steps SET isCompleted = :isCompleted WHERE id = :stepId")
    suspend fun setChecklistStepCompleted(stepId: String, isCompleted: Boolean)

    @Query("UPDATE checklist_steps SET isCompleted = 0 WHERE checklistId = :checklistId")
    suspend fun markAllStepsIncomplete(checklistId: String)

    @Query("UPDATE checklists SET updatedAt = :updatedAt WHERE id = :checklistId")
    suspend fun touchChecklistUpdatedAt(checklistId: String, updatedAt: Long)

    @Transaction
    suspend fun resetChecklistSteps(checklistId: String, updatedAt: Long) {
        markAllStepsIncomplete(checklistId)
        touchChecklistUpdatedAt(checklistId, updatedAt)
    }

    @Query("DELETE FROM checklist_steps WHERE checklistId = :checklistId")
    suspend fun deleteStepsForChecklist(checklistId: String)

    @Query("DELETE FROM checklists WHERE id = :checklistId")
    suspend fun deleteChecklistById(checklistId: String)

    @Transaction
    suspend fun saveChecklistWithSteps(checklist: ChecklistEntity, steps: List<ChecklistStepEntity>) {
        upsertChecklist(checklist)
        deleteStepsForChecklist(checklist.id)
        if (steps.isNotEmpty()) {
            upsertChecklistSteps(steps)
        }
    }

    @Transaction
    suspend fun deleteChecklistWithSteps(checklistId: String) {
        deleteStepsForChecklist(checklistId)
        deleteChecklistById(checklistId)
    }

    // Contacts & Escalation Directory
    @Query("SELECT * FROM directory_contacts ORDER BY isPinned DESC, updatedAt DESC, name ASC")
    fun observeAllDirectoryContacts(): Flow<List<DirectoryContactEntity>>

    @Query("SELECT * FROM directory_contacts ORDER BY isPinned DESC, updatedAt DESC, name ASC")
    suspend fun getAllDirectoryContactsOnce(): List<DirectoryContactEntity>

    @Query("SELECT * FROM directory_contacts WHERE id = :id LIMIT 1")
    suspend fun getDirectoryContactById(id: String): DirectoryContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDirectoryContact(contact: DirectoryContactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDirectoryContacts(contacts: List<DirectoryContactEntity>)

    @Query("UPDATE directory_contacts SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setDirectoryContactPinned(id: String, isPinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM directory_contacts WHERE id = :id")
    suspend fun deleteDirectoryContactById(id: String)

    // Full Local Backup & Restore Support
    @Query("SELECT * FROM attachments")
    suspend fun getAllAttachmentsOnce(): List<AttachmentEntity>

    @Query("SELECT * FROM remote_profiles")
    suspend fun getAllRemoteProfilesOnce(): List<RemoteProfileEntity>

    @Query("SELECT * FROM ssh_known_hosts")
    suspend fun getAllKnownHostsOnce(): List<SshKnownHostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttachments(attachments: List<AttachmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteProfiles(profiles: List<RemoteProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnownHosts(hosts: List<SshKnownHostEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContracts(contracts: List<ContractEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopologyMaps(maps: List<TopologyMapEntity>)

    @Query("DELETE FROM attachments")
    suspend fun deleteAllAttachments()

    @Query("DELETE FROM notes")
    suspend fun deleteAllNotes()

    @Query("DELETE FROM remote_profiles")
    suspend fun deleteAllRemoteProfiles()

    @Query("DELETE FROM contracts")
    suspend fun deleteAllContracts()

    @Query("DELETE FROM topology_maps")
    suspend fun deleteAllTopologyMaps()

    @Query("DELETE FROM checklist_steps")
    suspend fun deleteAllChecklistSteps()

    @Query("DELETE FROM checklists")
    suspend fun deleteAllChecklists()

    @Query("DELETE FROM directory_contacts")
    suspend fun deleteAllDirectoryContacts()

    @Transaction
    suspend fun restoreFullDatabaseBackup(
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>,
        attachments: List<AttachmentEntity>,
        notes: List<NoteEntity>,
        vaultEntries: List<VaultEntryEntity>,
        remoteProfiles: List<RemoteProfileEntity>,
        sshKnownHosts: List<SshKnownHostEntity>,
        contracts: List<ContractEntity>,
        topologyMaps: List<TopologyMapEntity>,
        checklists: List<ChecklistEntity>,
        checklistSteps: List<ChecklistStepEntity>,
        directoryContacts: List<DirectoryContactEntity>
    ) {
        deleteAllCommands()
        deleteAllCategories()
        deleteAllAttachments()
        deleteAllNotes()
        deleteAllVaultEntries()
        deleteAllRemoteProfiles()
        deleteAllKnownHosts()
        deleteAllContracts()
        deleteAllTopologyMaps()
        deleteAllChecklistSteps()
        deleteAllChecklists()
        deleteAllDirectoryContacts()

        if (categories.isNotEmpty()) upsertCategories(categories)
        if (commands.isNotEmpty()) upsertCommands(commands)
        if (attachments.isNotEmpty()) upsertAttachments(attachments)
        if (notes.isNotEmpty()) upsertNotes(notes)
        if (vaultEntries.isNotEmpty()) upsertVaultEntries(vaultEntries)
        if (remoteProfiles.isNotEmpty()) upsertRemoteProfiles(remoteProfiles)
        if (sshKnownHosts.isNotEmpty()) upsertKnownHosts(sshKnownHosts)
        if (contracts.isNotEmpty()) upsertContracts(contracts)
        if (topologyMaps.isNotEmpty()) upsertTopologyMaps(topologyMaps)
        if (checklists.isNotEmpty()) upsertChecklists(checklists)
        if (checklistSteps.isNotEmpty()) upsertChecklistSteps(checklistSteps)
        if (directoryContacts.isNotEmpty()) upsertDirectoryContacts(directoryContacts)
    }
}


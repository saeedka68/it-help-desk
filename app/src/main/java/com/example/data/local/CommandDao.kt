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

    @Query("UPDATE commands SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :commandId")
    suspend fun setFavorite(
        commandId: String,
        isFavorite: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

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

    @Query("UPDATE notes SET isCompleted = :isCompleted, completedAtMillis = :completedAtMillis, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun setNoteCompletion(
        noteId: String,
        isCompleted: Boolean,
        completedAtMillis: Long?,
        updatedAt: Long
    )

    @Query("SELECT * FROM notes WHERE reminderAtMillis IS NOT NULL AND isReminderActive = 1 ORDER BY reminderAtMillis ASC")
    suspend fun getActiveReminderNotesOnce(): List<NoteEntity>

    @Query("UPDATE notes SET reminderAtMillis = :reminderAtMillis, isReminderActive = :isReminderActive, repeatInterval = :repeatInterval, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun updateNoteReminder(
        noteId: String,
        reminderAtMillis: Long?,
        isReminderActive: Boolean,
        repeatInterval: String,
        updatedAt: Long
    )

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

    @Query("DELETE FROM vault_entries WHERE id IN (:ids)")
    suspend fun deleteVaultEntriesByIds(ids: List<String>)

    @Transaction
    suspend fun deleteVaultEntriesByIdsChunked(ids: List<String>) {
        ids.filter { it.isNotBlank() }.distinct().chunked(500).forEach { chunk ->
            deleteVaultEntriesByIds(chunk)
        }
    }

    @Query("DELETE FROM vault_entries")
    suspend fun deleteAllVaultEntries()

    @Transaction
    suspend fun replaceAllVaultEntries(entries: List<VaultEntryEntity>) {
        deleteAllVaultEntries()
        if (entries.isNotEmpty()) {
            upsertVaultEntries(entries)
        }
    }

    @Transaction
    suspend fun mergeVaultEntriesTransaction(
        mergedEntry: VaultEntryEntity,
        sourceIdsToDelete: List<String>
    ) {
        val idsToRemove = sourceIdsToDelete
            .filter { it.isNotBlank() && it != mergedEntry.id }
            .distinct()
        if (idsToRemove.isNotEmpty()) {
            deleteVaultEntriesByIdsChunked(idsToRemove)
        }
        upsertVaultEntry(mergedEntry)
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

    // Parameter Profiles
    @Query("SELECT * FROM parameter_profiles ORDER BY updatedAt DESC, name ASC")
    fun observeAllParameterProfiles(): Flow<List<ParameterProfileEntity>>

    @Query("SELECT * FROM parameter_profiles ORDER BY updatedAt DESC, name ASC")
    suspend fun getAllParameterProfilesOnce(): List<ParameterProfileEntity>

    @Query("SELECT * FROM parameter_profiles WHERE id = :id LIMIT 1")
    suspend fun getParameterProfileById(id: String): ParameterProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParameterProfile(profile: ParameterProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParameterProfiles(profiles: List<ParameterProfileEntity>)

    @Query("DELETE FROM parameter_profiles WHERE id = :id")
    suspend fun deleteParameterProfileById(id: String)

    @Query("DELETE FROM parameter_profiles")
    suspend fun deleteAllParameterProfiles()

    // Custom Ports & Error Reference Entries
    @Query("SELECT * FROM custom_reference_entries ORDER BY updatedAt DESC, codeOrPort ASC")
    fun observeAllCustomReferenceEntries(): Flow<List<CustomReferenceEntryEntity>>

    @Query("SELECT * FROM custom_reference_entries ORDER BY updatedAt DESC, codeOrPort ASC")
    suspend fun getAllCustomReferenceEntriesOnce(): List<CustomReferenceEntryEntity>

    @Query("SELECT * FROM custom_reference_entries WHERE id = :id LIMIT 1")
    suspend fun getCustomReferenceEntryById(id: String): CustomReferenceEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomReferenceEntry(entry: CustomReferenceEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomReferenceEntries(entries: List<CustomReferenceEntryEntity>)

    @Query("DELETE FROM custom_reference_entries WHERE id = :id")
    suspend fun deleteCustomReferenceEntryById(id: String)

    @Query("DELETE FROM custom_reference_entries")
    suspend fun deleteAllCustomReferenceEntries()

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
        directoryContacts: List<DirectoryContactEntity>,
        parameterProfiles: List<ParameterProfileEntity> = emptyList(),
        customReferenceEntries: List<CustomReferenceEntryEntity> = emptyList(),
        projects: List<ProjectEntity> = emptyList(),
        projectTasks: List<ProjectTaskEntity> = emptyList()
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
        deleteAllParameterProfiles()
        deleteAllCustomReferenceEntries()
        deleteAllProjectTasks()
        deleteAllProjects()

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
        if (parameterProfiles.isNotEmpty()) upsertParameterProfiles(parameterProfiles)
        if (customReferenceEntries.isNotEmpty()) upsertCustomReferenceEntries(customReferenceEntries)
        if (projects.isNotEmpty()) upsertProjects(projects)
        if (projectTasks.isNotEmpty()) upsertProjectTasks(projectTasks)
    }

    /**
     * Merges selective workspace entities (categories, commands, favorites, playbooks, notes,
     * contracts, parameter profiles, directoryContacts, customReferenceEntries) without ever
     * reading, modifying, or deleting Password Manager vault, remote profiles, known hosts,
     * attachments, or topology data.
     */
    @Transaction
    suspend fun mergeSelectiveWorkspaceSync(
        incomingCategories: List<CommandCategoryEntity>,
        incomingCommands: List<CommandItemEntity>,
        incomingFavoriteIds: Set<String>,
        incomingChecklists: List<ChecklistEntity>,
        incomingChecklistSteps: List<ChecklistStepEntity>,
        incomingNotes: List<NoteEntity>,
        incomingContracts: List<ContractEntity>,
        incomingParameterProfiles: List<ParameterProfileEntity>,
        preserveNewerLocalEdits: Boolean,
        incomingDirectoryContacts: List<DirectoryContactEntity> = emptyList(),
        incomingCustomReferenceEntries: List<CustomReferenceEntryEntity> = emptyList()
    ) {
        // 1. Categories
        val existingCats = getAllCategoriesOnce().associateBy { it.id }
        val mergedCats = incomingCategories.map { inc ->
            val local = existingCats[inc.id]
            when {
                local == null -> inc
                preserveNewerLocalEdits && local.updatedAt > inc.updatedAt -> local
                else -> inc
            }
        }
        if (mergedCats.isNotEmpty()) upsertCategories(mergedCats)

        // 2. Commands & Favorites
        val existingCmds = getAllCommandsOnce().associateBy { it.id }
        val mergedCmds = incomingCommands.map { inc ->
            val local = existingCmds[inc.id]
            val incomingFav = inc.isFavorite || inc.id in incomingFavoriteIds
            when {
                local == null -> inc.copy(isFavorite = incomingFav)
                preserveNewerLocalEdits && local.updatedAt > inc.updatedAt -> local.copy(
                    copyCount = maxOf(local.copyCount, inc.copyCount),
                    lastCopiedAt = maxOf(local.lastCopiedAt, inc.lastCopiedAt)
                )
                else -> inc.copy(
                    isFavorite = incomingFav || (preserveNewerLocalEdits && local.isFavorite),
                    copyCount = maxOf(local.copyCount, inc.copyCount),
                    lastCopiedAt = maxOf(local.lastCopiedAt, inc.lastCopiedAt)
                )
            }
        }
        if (mergedCmds.isNotEmpty()) upsertCommands(mergedCmds)

        // Apply incoming favorite IDs onto existing commands not overwritten above
        if (incomingFavoriteIds.isNotEmpty()) {
            val updatedIds = mergedCmds.map { it.id }.toSet()
            val extraFavUpdates = existingCmds.values
                .filter { it.id !in updatedIds && it.id in incomingFavoriteIds && !it.isFavorite }
                .map { it.copy(isFavorite = true) }
            if (extraFavUpdates.isNotEmpty()) upsertCommands(extraFavUpdates)
        }

        // 3. Playbooks (Checklists + Steps)
        val existingChecklists = getAllChecklistsOnce().associateBy { it.id }
        val stepsByChecklist = incomingChecklistSteps.groupBy { it.checklistId }
        for (incChk in incomingChecklists) {
            val localChk = existingChecklists[incChk.id]
            val useLocal = localChk != null && preserveNewerLocalEdits && localChk.updatedAt > incChk.updatedAt
            if (!useLocal) {
                val incSteps = stepsByChecklist[incChk.id].orEmpty()
                val preservedAttachments = if (incChk.attachmentsJson.isBlank() || incChk.attachmentsJson.trim() == "[]") {
                    localChk?.attachmentsJson ?: "[]"
                } else {
                    incChk.attachmentsJson
                }
                saveChecklistWithSteps(incChk.copy(attachmentsJson = preservedAttachments), incSteps)
            }
        }

        // 4. Notes
        val existingNotes = getAllNotesOnce().associateBy { it.id }
        val mergedNotes = incomingNotes.map { inc ->
            val local = existingNotes[inc.id]
            if (local != null && preserveNewerLocalEdits && local.updatedAt > inc.updatedAt) local else inc
        }
        if (mergedNotes.isNotEmpty()) upsertNotes(mergedNotes)

        // 5. Contracts
        val existingContracts = getAllContractsOnce().associateBy { it.id }
        val mergedContracts = incomingContracts.map { inc ->
            val local = existingContracts[inc.id]
            if (local != null && preserveNewerLocalEdits && local.updatedAt > inc.updatedAt) {
                local
            } else {
                val preservedAttachments = if (inc.attachmentsJson.isBlank() || inc.attachmentsJson.trim() == "[]") {
                    local?.attachmentsJson ?: "[]"
                } else {
                    inc.attachmentsJson
                }
                inc.copy(attachmentsJson = preservedAttachments)
            }
        }
        if (mergedContracts.isNotEmpty()) upsertContracts(mergedContracts)

        // 6. Parameter Profiles
        val existingProfiles = getAllParameterProfilesOnce().associateBy { it.id }
        val mergedProfiles = incomingParameterProfiles.map { inc ->
            val local = existingProfiles[inc.id]
            if (local != null && preserveNewerLocalEdits && local.updatedAt > inc.updatedAt) local else inc
        }
        if (mergedProfiles.isNotEmpty()) upsertParameterProfiles(mergedProfiles)

        // 7. Support Communications (Directory Contacts)
        val existingContacts = getAllDirectoryContactsOnce().associateBy { it.id }
        val mergedContacts = incomingDirectoryContacts.map { inc ->
            val local = existingContacts[inc.id]
            if (local != null && preserveNewerLocalEdits && local.updatedAt > inc.updatedAt) local else inc
        }
        if (mergedContacts.isNotEmpty()) upsertDirectoryContacts(mergedContacts)

        // 8. Custom Port & Error References
        val existingCustomRefs = getAllCustomReferenceEntriesOnce().associateBy { it.id }
        val mergedCustomRefs = incomingCustomReferenceEntries.map { inc ->
            val local = existingCustomRefs[inc.id]
            if (local != null && preserveNewerLocalEdits && local.updatedAt > inc.updatedAt) local else inc
        }
        if (mergedCustomRefs.isNotEmpty()) upsertCustomReferenceEntries(mergedCustomRefs)
    }

    /**
     * Restores ONLY the selective sync tables from a pre-sync snapshot without touching
     * Password Manager (vault/remote/known_hosts), topology_maps, or attachments.
     */
    @Transaction
    suspend fun restoreSelectiveWorkspaceSnapshot(
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>,
        checklists: List<ChecklistEntity>,
        checklistSteps: List<ChecklistStepEntity>,
        notes: List<NoteEntity>,
        contracts: List<ContractEntity>,
        parameterProfiles: List<ParameterProfileEntity>,
        directoryContacts: List<DirectoryContactEntity> = emptyList(),
        customReferenceEntries: List<CustomReferenceEntryEntity> = emptyList()
    ) {
        deleteAllCommands()
        deleteAllCategories()
        deleteAllChecklistSteps()
        deleteAllChecklists()
        deleteAllNotes()
        deleteAllContracts()
        deleteAllParameterProfiles()
        deleteAllDirectoryContacts()
        deleteAllCustomReferenceEntries()

        if (categories.isNotEmpty()) upsertCategories(categories)
        if (commands.isNotEmpty()) upsertCommands(commands)
        if (checklists.isNotEmpty()) upsertChecklists(checklists)
        if (checklistSteps.isNotEmpty()) upsertChecklistSteps(checklistSteps)
        if (notes.isNotEmpty()) upsertNotes(notes)
        if (contracts.isNotEmpty()) upsertContracts(contracts)
        if (parameterProfiles.isNotEmpty()) upsertParameterProfiles(parameterProfiles)
        if (directoryContacts.isNotEmpty()) upsertDirectoryContacts(directoryContacts)
        if (customReferenceEntries.isNotEmpty()) upsertCustomReferenceEntries(customReferenceEntries)
    }

    // Saved Target Devices (IP Tools)
    @Query("SELECT * FROM saved_target_devices ORDER BY updatedAt DESC, name ASC")
    fun observeAllSavedTargetDevices(): Flow<List<SavedTargetDeviceEntity>>

    @Query("SELECT * FROM saved_target_devices ORDER BY updatedAt DESC, name ASC")
    suspend fun getAllSavedTargetDevicesOnce(): List<SavedTargetDeviceEntity>

    @Query("SELECT * FROM saved_target_devices WHERE id = :id LIMIT 1")
    suspend fun getSavedTargetDeviceById(id: String): SavedTargetDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedTargetDevice(device: SavedTargetDeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedTargetDevices(devices: List<SavedTargetDeviceEntity>)

    @Query("DELETE FROM saved_target_devices WHERE id = :id")
    suspend fun deleteSavedTargetDeviceById(id: String)

    // Projects & Tasks (100% Offline Module)
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, title ASC")
    fun getAllProjectsFlow(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, title ASC")
    suspend fun getAllProjectsSync(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectByIdSync(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjects(projects: List<ProjectEntity>)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("DELETE FROM projects")
    suspend fun deleteAllProjects()

    @Query("SELECT * FROM project_tasks ORDER BY updatedAt DESC, title ASC")
    fun getAllProjectTasksFlow(): Flow<List<ProjectTaskEntity>>

    @Query("SELECT * FROM project_tasks ORDER BY updatedAt DESC, title ASC")
    suspend fun getAllProjectTasksSync(): List<ProjectTaskEntity>

    @Query("SELECT * FROM project_tasks WHERE id = :id LIMIT 1")
    suspend fun getProjectTaskByIdSync(id: String): ProjectTaskEntity?

    @Query("UPDATE project_tasks SET projectId = NULL, updatedAt = :updatedAt WHERE projectId = :projectId")
    suspend fun unlinkTasksFromProject(projectId: String, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjectTask(task: ProjectTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjectTasks(tasks: List<ProjectTaskEntity>)

    @Query("DELETE FROM project_tasks WHERE id = :id")
    suspend fun deleteProjectTaskById(id: String)

    @Query("DELETE FROM project_tasks")
    suspend fun deleteAllProjectTasks()

    @Transaction
    suspend fun deleteProjectUnlinkingTasks(projectId: String, updatedAt: Long) {
        unlinkTasksFromProject(projectId, updatedAt)
        deleteProjectById(projectId)
    }
}



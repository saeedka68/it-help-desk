package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.VaultRepository
import com.example.data.VaultSyncResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.CsvImportMetaSummary
import com.example.data.local.CsvVaultParser
import com.example.data.local.DuplicateGroup
import com.example.data.local.JsonVaultParseResult
import com.example.data.local.JsonVaultParser
import com.example.data.local.MappedCsvVaultRow
import com.example.data.local.ParsedCsvTable
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultImportPreparedRow
import com.example.data.local.VaultJsonImportSummary
import com.example.data.local.VaultPhotoAttachment
import com.example.data.local.VaultPhotoAttachmentCodec
import com.example.data.local.VaultPhotoStorage
import com.example.data.local.VaultSnapshotStorage
import com.example.data.local.WorkspaceCsvJsonExchange
import com.example.data.local.WorkspaceImportApplySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface VaultSyncUiState {
    data object Idle : VaultSyncUiState
    data object Syncing : VaultSyncUiState
    data class Success(val messageFa: String) : VaultSyncUiState
    data class Conflict(val remoteSha: String, val messageFa: String) : VaultSyncUiState
    data class Error(val messageFa: String, val rolledBack: Boolean = false) : VaultSyncUiState
}

data class VaultEditorSession(
    val editingEntry: VaultEntryEntity? = null,
    val initialIps: List<String> = listOf(""),
    val initialCredentialPairs: List<VaultCredentialPair> = listOf(VaultCredentialPair()),
    val initialPlainPassword: String = "",
    val initialAttachments: List<VaultPhotoAttachment> = emptyList(),
    val currentAttachments: List<VaultPhotoAttachment> = initialAttachments,
    val stagedNewAttachmentIds: Set<String> = emptySet(),
    val isPickingPhoto: Boolean = false
)

data class VaultUiState(
    val isUnlocked: Boolean = false,
    val authErrorMessage: String? = null,
    val needsDeviceLockSetup: Boolean = false,
    val entries: List<VaultEntryEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "",
    val revealedPasswords: Map<String, String> = emptyMap(),
    val revealedPairPasswords: Map<String, Map<Int, String>> = emptyMap(),
    val clipboardClearRemainingSec: Int = 0,
    val clipboardCopiedTitle: String = "",
    val settings: AppSettings = AppSettings(),
    val hasVaultSnapshot: Boolean = false,
    val syncState: VaultSyncUiState = VaultSyncUiState.Idle,
    val pendingCsvTable: ParsedCsvTable? = null,
    val pendingJsonImport: JsonVaultParseResult? = null,
    val lastJsonImportSummary: VaultJsonImportSummary? = null,
    val lastCsvImportSummary: WorkspaceImportApplySummary? = null,
    val editorSession: VaultEditorSession? = null,
    val isMultiSelectMode: Boolean = false,
    val selectedEntryIds: Set<String> = emptySet(),
    val duplicateGroups: List<DuplicateGroup> = emptyList()
) {
    val availableCategories: List<String>
        get() = entries
            .mapNotNull { it.category.trim().takeIf { c -> c.isNotEmpty() } }
            .distinct()
            .sorted()

    val filteredEntries: List<VaultEntryEntity>
        get() {
            val tokens = searchQuery.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }

            return entries.filter { entry ->
                val matchesCat = selectedCategory.isBlank() ||
                    entry.category.equals(selectedCategory, ignoreCase = true)

                val matchesQuery = if (tokens.isEmpty()) {
                    true
                } else {
                    val allIps = VaultEntryCodec.extractIps(entry)
                    val allUsers = VaultEntryCodec.extractCredentialMetas(entry).map { it.username }
                    val searchable = buildString {
                        append(entry.title).append(' ')
                        append(entry.host).append(' ')
                        allIps.forEach { append(it).append(' ') }
                        append(entry.username).append(' ')
                        allUsers.forEach { append(it).append(' ') }
                        append(entry.category).append(' ')
                        append(entry.notes)
                    }
                    tokens.all { token -> searchable.contains(token, ignoreCase = true) }
                }
                matchesCat && matchesQuery
            }
        }
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = AppPreferences(application)
    private val repository: VaultRepository

    private val isUnlocked = MutableStateFlow(false)
    private val authErrorMessage = MutableStateFlow<String?>(null)
    private val needsDeviceLockSetup = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow("")
    private val revealedPasswords = MutableStateFlow<Map<String, String>>(emptyMap())
    private val revealedPairPasswords = MutableStateFlow<Map<String, Map<Int, String>>>(emptyMap())
    private val clipboardClearRemainingSec = MutableStateFlow(0)
    private val clipboardCopiedTitle = MutableStateFlow("")
    private val syncState = MutableStateFlow<VaultSyncUiState>(VaultSyncUiState.Idle)
    private val pendingCsvTable = MutableStateFlow<ParsedCsvTable?>(null)
    private val pendingJsonImport = MutableStateFlow<JsonVaultParseResult?>(null)
    private val lastJsonImportSummary = MutableStateFlow<VaultJsonImportSummary?>(null)
    private val lastCsvImportSummary = MutableStateFlow<WorkspaceImportApplySummary?>(null)
    private val editorSession = MutableStateFlow<VaultEditorSession?>(null)
    private val isMultiSelectMode = MutableStateFlow(false)
    private val selectedEntryIds = MutableStateFlow<Set<String>>(emptySet())

    private var clipboardClearJob: Job? = null
    private var lastCopiedSecretValue: String? = null
    internal var awaitingExternalPicker: Boolean = false

    init {
        val db = AppDatabase.getInstance(application)
        val snapshotStorage = VaultSnapshotStorage(application)
        repository = VaultRepository(
            dao = db.commandDao(),
            preferences = preferences,
            snapshotStorage = snapshotStorage
        )
        viewModelScope.launch {
            repository.repairBlankVaultIdsIfNeeded()
        }
    }

    val uiState: StateFlow<VaultUiState> = combine(
        isUnlocked,
        authErrorMessage,
        needsDeviceLockSetup,
        repository.vaultEntriesFlow,
        searchQuery,
        selectedCategory,
        revealedPasswords,
        revealedPairPasswords,
        clipboardClearRemainingSec,
        clipboardCopiedTitle,
        preferences.settingsFlow,
        syncState,
        pendingCsvTable,
        editorSession,
        pendingJsonImport,
        lastJsonImportSummary,
        isMultiSelectMode,
        selectedEntryIds
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val entries = values[3] as List<VaultEntryEntity>
        @Suppress("UNCHECKED_CAST")
        val revealed = values[6] as Map<String, String>
        @Suppress("UNCHECKED_CAST")
        val revealedPairs = values[7] as Map<String, Map<Int, String>>
        val settings = values[10] as AppSettings
        val validIds = entries.asSequence().map { it.id }.filter { it.isNotBlank() }.toSet()
        @Suppress("UNCHECKED_CAST")
        val prunedSelection = (values[17] as Set<String>).intersect(validIds)
        val activeMultiSelect = (values[16] as Boolean) && entries.isNotEmpty()
        val duplicateGroups = VaultEntryCodec.detectDuplicateGroups(entries)

        VaultUiState(
            isUnlocked = values[0] as Boolean,
            authErrorMessage = values[1] as String?,
            needsDeviceLockSetup = values[2] as Boolean,
            entries = entries,
            searchQuery = values[4] as String,
            selectedCategory = values[5] as String,
            revealedPasswords = revealed,
            revealedPairPasswords = revealedPairs,
            clipboardClearRemainingSec = values[8] as Int,
            clipboardCopiedTitle = values[9] as String,
            settings = settings,
            hasVaultSnapshot = repository.hasVaultSnapshot() || settings.lastVaultSnapshotAt > 0L,
            syncState = values[11] as VaultSyncUiState,
            pendingCsvTable = values[12] as ParsedCsvTable?,
            editorSession = values[13] as VaultEditorSession?,
            pendingJsonImport = values[14] as JsonVaultParseResult?,
            lastJsonImportSummary = values[15] as VaultJsonImportSummary?,
            isMultiSelectMode = activeMultiSelect,
            selectedEntryIds = prunedSelection,
            duplicateGroups = duplicateGroups
        )
    }.combine(lastCsvImportSummary) { state, csvSummary ->
        state.copy(lastCsvImportSummary = csvSummary)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultUiState()
    )

    fun openNewVaultEditor() {
        cleanUpUnsavedStagedPhotos(editorSession.value)
        editorSession.value = VaultEditorSession(
            editingEntry = null,
            initialIps = listOf(""),
            initialCredentialPairs = listOf(VaultCredentialPair()),
            initialPlainPassword = "",
            initialAttachments = emptyList(),
            currentAttachments = emptyList(),
            stagedNewAttachmentIds = emptySet(),
            isPickingPhoto = false
        )
    }

    fun openEditVaultEditor(entry: VaultEntryEntity, plainPassword: String) {
        cleanUpUnsavedStagedPhotos(editorSession.value)
        val ips = VaultEntryCodec.extractIps(entry).ifEmpty { listOf("") }
        val pairs = listOf(VaultCredentialPair(username = entry.username, password = plainPassword))
        val initPhotos = VaultPhotoAttachmentCodec.extractAttachments(entry)
        editorSession.value = VaultEditorSession(
            editingEntry = entry,
            initialIps = ips,
            initialCredentialPairs = pairs,
            initialPlainPassword = plainPassword,
            initialAttachments = initPhotos,
            currentAttachments = initPhotos,
            stagedNewAttachmentIds = emptySet(),
            isPickingPhoto = false
        )
    }

    fun openEditVaultEditor(
        entry: VaultEntryEntity,
        ips: List<String>,
        credentialPairs: List<VaultCredentialPair>
    ) {
        cleanUpUnsavedStagedPhotos(editorSession.value)
        val initPhotos = VaultPhotoAttachmentCodec.extractAttachments(entry)
        editorSession.value = VaultEditorSession(
            editingEntry = entry,
            initialIps = ips.ifEmpty { listOf("") },
            initialCredentialPairs = credentialPairs.ifEmpty { listOf(VaultCredentialPair()) },
            initialPlainPassword = credentialPairs.firstOrNull()?.password.orEmpty(),
            initialAttachments = initPhotos,
            currentAttachments = initPhotos,
            stagedNewAttachmentIds = emptySet(),
            isPickingPhoto = false
        )
    }

    fun closeVaultEditor() {
        cleanUpUnsavedStagedPhotos(editorSession.value)
        editorSession.value = null
    }

    fun importVaultPhotoFromUri(
        uri: Uri,
        replacePhotoId: String? = null,
        onResult: (Result<VaultPhotoAttachment>) -> Unit
    ) {
        stageImportedVaultAttachment(
            replacePhotoId = replacePhotoId,
            onResult = onResult
        ) {
            VaultPhotoStorage.copyUriToInternalStorage(getApplication(), uri)
        }
    }

    fun importVaultCameraFile(
        tempFile: java.io.File,
        replacePhotoId: String? = null,
        onResult: (Result<VaultPhotoAttachment>) -> Unit
    ) {
        stageImportedVaultAttachment(
            replacePhotoId = replacePhotoId,
            onResult = onResult
        ) {
            VaultPhotoStorage.importCapturedCameraFile(getApplication(), tempFile)
        }
    }

    private fun stageImportedVaultAttachment(
        replacePhotoId: String?,
        onResult: (Result<VaultPhotoAttachment>) -> Unit,
        importer: suspend () -> Result<VaultPhotoAttachment>
    ) {
        val currentSession = editorSession.value ?: run {
            onResult(Result.failure(IllegalStateException("فرم ویرایش حساب باز نیست.")))
            return
        }
        if (currentSession.isPickingPhoto) return

        editorSession.value = currentSession.copy(isPickingPhoto = true)
        viewModelScope.launch {
            val copyRes = importer()
            val latestSession = editorSession.value
            if (latestSession == null) {
                copyRes.onSuccess { added ->
                    withContext(Dispatchers.IO) {
                        VaultPhotoStorage.deletePhotoFile(getApplication(), added)
                    }
                }
                onResult(Result.failure(IllegalStateException("فرم قبل از تکمیل انتخاب فایل بسته شد.")))
                return@launch
            }

            copyRes.onSuccess { newPhoto ->
                val updatedList = if (replacePhotoId != null) {
                    val oldIdx = latestSession.currentAttachments.indexOfFirst { it.id == replacePhotoId }
                    if (oldIdx >= 0) {
                        val oldPhoto = latestSession.currentAttachments[oldIdx]
                        if (replacePhotoId in latestSession.stagedNewAttachmentIds) {
                            withContext(Dispatchers.IO) {
                                VaultPhotoStorage.deletePhotoFile(getApplication(), oldPhoto)
                            }
                        }
                        latestSession.currentAttachments.toMutableList().apply {
                            this[oldIdx] = newPhoto
                        }
                    } else {
                        latestSession.currentAttachments + newPhoto
                    }
                } else {
                    latestSession.currentAttachments + newPhoto
                }

                val updatedStaged = (
                    if (replacePhotoId != null) latestSession.stagedNewAttachmentIds - replacePhotoId
                    else latestSession.stagedNewAttachmentIds
                ) + newPhoto.id

                editorSession.value = latestSession.copy(
                    currentAttachments = updatedList,
                    stagedNewAttachmentIds = updatedStaged,
                    isPickingPhoto = false
                )
            }.onFailure {
                editorSession.value = latestSession.copy(isPickingPhoto = false)
            }
            onResult(copyRes)
        }
    }

    fun removeEditorPhoto(photoId: String) {
        val currentSession = editorSession.value ?: return
        val target = currentSession.currentAttachments.find { it.id == photoId } ?: return
        val remaining = currentSession.currentAttachments.filterNot { it.id == photoId }
        val updatedStaged = if (photoId in currentSession.stagedNewAttachmentIds) {
            viewModelScope.launch(Dispatchers.IO) {
                VaultPhotoStorage.deletePhotoFile(getApplication(), target)
            }
            currentSession.stagedNewAttachmentIds - photoId
        } else {
            currentSession.stagedNewAttachmentIds
        }
        editorSession.value = currentSession.copy(
            currentAttachments = remaining,
            stagedNewAttachmentIds = updatedStaged
        )
    }

    private fun cleanUpUnsavedStagedPhotos(session: VaultEditorSession?) {
        if (session == null || session.stagedNewAttachmentIds.isEmpty()) return
        val toDelete = session.currentAttachments.filter { it.id in session.stagedNewAttachmentIds }
        if (toDelete.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            VaultPhotoStorage.deletePhotoFiles(getApplication(), toDelete)
        }
    }

    fun onUnlockSucceeded() {
        authErrorMessage.value = null
        needsDeviceLockSetup.value = false
        isUnlocked.value = true
    }

    fun onAuthError(messageFa: String, needsSetup: Boolean) {
        authErrorMessage.value = messageFa
        needsDeviceLockSetup.value = needsSetup
    }

    fun lockVault() {
        cleanUpUnsavedStagedPhotos(editorSession.value)
        isUnlocked.value = false
        revealedPasswords.value = emptyMap()
        revealedPairPasswords.value = emptyMap()
        pendingCsvTable.value = null
        pendingJsonImport.value = null
        lastJsonImportSummary.value = null
        lastCsvImportSummary.value = null
        editorSession.value = null
        isMultiSelectMode.value = false
        selectedEntryIds.value = emptySet()
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectCategory(category: String) {
        selectedCategory.value = if (selectedCategory.value.equals(category, ignoreCase = true)) "" else category
    }

    fun togglePasswordReveal(entry: VaultEntryEntity, onError: (String) -> Unit) {
        togglePairPasswordReveal(entry, 0, onError)
    }

    fun togglePairPasswordReveal(entry: VaultEntryEntity, pairIndex: Int, onError: (String) -> Unit) {
        val currentMap = revealedPairPasswords.value[entry.id].orEmpty()
        if (currentMap.containsKey(pairIndex)) {
            val updatedEntryMap = currentMap - pairIndex
            revealedPairPasswords.value = if (updatedEntryMap.isEmpty()) {
                revealedPairPasswords.value - entry.id
            } else {
                revealedPairPasswords.value + (entry.id to updatedEntryMap)
            }
            if (pairIndex == 0) {
                revealedPasswords.value = revealedPasswords.value - entry.id
            }
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.decryptEntryCredentialPairs(entry)
            }
            res.onSuccess { pairs ->
                val plain = pairs.getOrNull(pairIndex)?.password
                if (plain == null) {
                    onError("رمز عبور مورد نظر یافت نشد.")
                    return@onSuccess
                }
                val updatedEntryMap = revealedPairPasswords.value[entry.id].orEmpty() + (pairIndex to plain)
                revealedPairPasswords.value = revealedPairPasswords.value + (entry.id to updatedEntryMap)
                if (pairIndex == 0) {
                    revealedPasswords.value = revealedPasswords.value + (entry.id to plain)
                }
            }.onFailure { err ->
                onError(err.localizedMessage ?: "خطا در رمزگشایی رمز عبور.")
            }
        }
    }

    fun decryptForEdit(entry: VaultEntryEntity, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.decryptEntryPassword(entry)
            }
            onResult(res)
        }
    }

    fun decryptForEditWithCredentials(
        entry: VaultEntryEntity,
        onResult: (Result<Pair<List<String>, List<VaultCredentialPair>>>) -> Unit
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.decryptEntryCredentialPairs(entry).map { pairs ->
                    val ips = VaultEntryCodec.extractIps(entry)
                    ips to pairs
                }
            }
            onResult(res)
        }
    }

    fun copyIp(entryTitle: String, ipValue: String, onMessage: (String) -> Unit) {
        val cleanIp = ipValue.trim()
        if (cleanIp.isEmpty()) {
            onMessage("آدرس IP ثبت نشده است.")
            return
        }
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Vault IP", cleanIp))
        onMessage("آدرس IP «$entryTitle» کپی شد.")
    }

    fun copyUsername(entry: VaultEntryEntity, onMessage: (String) -> Unit) {
        copyPairUsername(entry.title, entry.username, onMessage)
    }

    fun copyPairUsername(entryTitle: String, username: String, onMessage: (String) -> Unit) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty()) {
            onMessage("نام کاربری برای این ردیف ثبت نشده است.")
            return
        }
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Vault Username", cleanUser))
        onMessage("نام کاربری «$entryTitle» کپی شد.")
    }

    fun copyPasswordWithAutoClear(entry: VaultEntryEntity, onError: (String) -> Unit) {
        copyPairPasswordWithAutoClear(entry, 0, onError)
    }

    fun copyPairPasswordWithAutoClear(entry: VaultEntryEntity, pairIndex: Int, onError: (String) -> Unit) {
        viewModelScope.launch {
            val pairs = withContext(Dispatchers.IO) {
                repository.decryptEntryCredentialPairs(entry)
            }.getOrElse { err ->
                onError(err.localizedMessage ?: "خطا در رمزگشایی رمز عبور.")
                return@launch
            }

            val plain = pairs.getOrNull(pairIndex)?.password.orEmpty()
            if (plain.isEmpty()) {
                onError("رمز عبوری برای این ردیف ثبت نشده است.")
                return@launch
            }

            val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Vault Secret", plain).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    description.extras = PersistableBundle().apply {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                }
            }
            clipboard.setPrimaryClip(clip)
            lastCopiedSecretValue = plain
            clipboardCopiedTitle.value = entry.title
            startClipboardAutoClearCountdown()
        }
    }

    private fun startClipboardAutoClearCountdown() {
        clipboardClearJob?.cancel()
        clipboardClearJob = viewModelScope.launch {
            for (sec in 30 downTo 1) {
                clipboardClearRemainingSec.value = sec
                delay(1000L)
            }
            clearSensitiveClipboardNow()
        }
    }

    fun clearSensitiveClipboardNow() {
        clipboardClearJob?.cancel()
        clipboardClearJob = null
        clipboardClearRemainingSec.value = 0
        clipboardCopiedTitle.value = ""

        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val currentText = runCatching {
            clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        }.getOrNull()

        val expected = lastCopiedSecretValue
        lastCopiedSecretValue = null

        if (expected == null || currentText == null || currentText == expected) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    clipboard.clearPrimaryClip()
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
    }

    fun saveVaultEntry(
        existingId: String?,
        title: String,
        category: String,
        host: String,
        username: String,
        plainPassword: String,
        notes: String,
        onResult: (Result<String>) -> Unit
    ) {
        val ips = listOfNotNull(host.trim().takeIf { it.isNotEmpty() })
        val pairs = if (username.trim().isNotEmpty() || plainPassword.isNotEmpty()) {
            listOf(VaultCredentialPair(username = username.trim(), password = plainPassword))
        } else {
            emptyList()
        }
        saveVaultEntry(
            existingId = existingId,
            title = title,
            category = category,
            ips = ips,
            credentialPairs = pairs,
            notes = notes,
            onResult = onResult
        )
    }

    fun saveVaultEntry(
        existingId: String?,
        title: String,
        category: String,
        ips: List<String>,
        credentialPairs: List<VaultCredentialPair>,
        notes: String,
        attachments: List<VaultPhotoAttachment>? = editorSession.value?.currentAttachments,
        onResult: (Result<String>) -> Unit
    ) {
        val sessionSnapshot = editorSession.value
        val encodedAttachmentsJson = attachments?.let { VaultPhotoAttachmentCodec.encode(it) }
        viewModelScope.launch {
            val res = repository.saveVaultEntry(
                existingId = existingId,
                title = title,
                category = category,
                ips = ips,
                credentialPairs = credentialPairs,
                notes = notes,
                attachmentsJson = encodedAttachmentsJson
            )
            if (res.isSuccess) {
                val finalIds = attachments.orEmpty().map { it.id }.toSet()
                val removedInitialPhotos = sessionSnapshot?.initialAttachments
                    .orEmpty()
                    .filter { it.id !in finalIds }
                if (removedInitialPhotos.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        VaultPhotoStorage.deletePhotoFiles(getApplication(), removedInitialPhotos)
                    }
                }
                editorSession.value?.let { latest ->
                    editorSession.value = latest.copy(
                        initialAttachments = attachments ?: latest.currentAttachments,
                        stagedNewAttachmentIds = emptySet()
                    )
                }
            }
            if (existingId != null) {
                revealedPasswords.value = revealedPasswords.value - existingId
                revealedPairPasswords.value = revealedPairPasswords.value - existingId
            }
            onResult(res)
        }
    }

    fun deletePhotoFromSavedEntry(
        entry: VaultEntryEntity,
        photoId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val currentPhotos = VaultPhotoAttachmentCodec.extractAttachments(entry)
        val removed = currentPhotos.find { it.id == photoId }
        val updatedPhotos = currentPhotos.filterNot { it.id == photoId }
        val encoded = VaultPhotoAttachmentCodec.encode(updatedPhotos)
        viewModelScope.launch {
            val res = repository.updateEntryAttachments(entry.id, encoded)
            if (res.isSuccess && removed != null) {
                withContext(Dispatchers.IO) {
                    VaultPhotoStorage.deletePhotoFile(getApplication(), removed)
                }
            }
            onResult(res)
        }
    }

    fun deleteVaultEntry(entryId: String) {
        val photosToDelete = uiState.value.entries
            .find { it.id == entryId }
            ?.let { VaultPhotoAttachmentCodec.extractAttachments(it) }
            .orEmpty()
        viewModelScope.launch {
            repository.deleteVaultEntry(entryId)
            if (photosToDelete.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    VaultPhotoStorage.deletePhotoFiles(getApplication(), photosToDelete)
                }
            }
            revealedPasswords.value = revealedPasswords.value - entryId
            revealedPairPasswords.value = revealedPairPasswords.value - entryId
            selectedEntryIds.value = selectedEntryIds.value - entryId
        }
    }

    fun toggleMultiSelectMode(enable: Boolean) {
        isMultiSelectMode.value = enable
        if (!enable) {
            selectedEntryIds.value = emptySet()
        }
    }

    fun startMultiSelectWithEntry(entryId: String) {
        if (entryId.isBlank()) return
        isMultiSelectMode.value = true
        selectedEntryIds.value = selectedEntryIds.value + entryId
    }

    fun cancelMultiSelectMode() {
        isMultiSelectMode.value = false
        selectedEntryIds.value = emptySet()
    }

    fun toggleSelectEntry(entryId: String) {
        if (entryId.isBlank()) return
        val current = selectedEntryIds.value
        selectedEntryIds.value = if (current.contains(entryId)) current - entryId else current + entryId
    }

    fun selectDuplicateGroupForMerge(entryIds: List<String>) {
        val currentState = uiState.value
        val validIds = currentState.entries
            .asSequence()
            .map { it.id }
            .filter { it.isNotBlank() }
            .toSet()
        val matched = entryIds.filter { it in validIds }.toSet()
        if (matched.size < 2) return

        val visibleIds = currentState.filteredEntries.map { it.id }.toSet()
        if (!matched.all { it in visibleIds }) {
            searchQuery.value = ""
            selectedCategory.value = ""
        }
        isMultiSelectMode.value = true
        selectedEntryIds.value = matched
    }

    fun selectAllVisibleEntries() {
        selectedEntryIds.value = uiState.value.filteredEntries
            .mapNotNull { it.id.takeIf(String::isNotBlank) }
            .toSet()
    }

    fun selectAllFilteredEntries(entries: List<VaultEntryEntity>) {
        selectedEntryIds.value = entries.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
    }

    fun clearSelectedEntries() {
        selectedEntryIds.value = emptySet()
    }

    fun deleteSelectedEntries(onResult: (Result<Int>) -> Unit) {
        val ids = selectedEntryIds.value.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) {
            onResult(Result.success(0))
            return
        }
        val photosToDelete = uiState.value.entries
            .filter { it.id in ids }
            .flatMap { VaultPhotoAttachmentCodec.extractAttachments(it) }
        viewModelScope.launch {
            val res = repository.deleteVaultEntries(ids)
            res.onSuccess {
                if (photosToDelete.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        VaultPhotoStorage.deletePhotoFiles(getApplication(), photosToDelete)
                    }
                }
                revealedPasswords.value = revealedPasswords.value.filterKeys { it !in ids }
                revealedPairPasswords.value = revealedPairPasswords.value.filterKeys { it !in ids }
                selectedEntryIds.value = emptySet()
                isMultiSelectMode.value = false
            }
            onResult(res)
        }
    }

    fun deleteAllEntries(onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val res = repository.deleteAllVaultEntries()
            res.onSuccess {
                withContext(Dispatchers.IO) {
                    VaultPhotoStorage.deleteAllVaultPhotoFiles(getApplication())
                }
                revealedPasswords.value = emptyMap()
                revealedPairPasswords.value = emptyMap()
                selectedEntryIds.value = emptySet()
                isMultiSelectMode.value = false
            }
            onResult(res)
        }
    }

    fun mergeSelectedEntries(
        primaryEntryId: String,
        mergedTitle: String,
        mergedCategory: String? = null,
        onResult: (Result<String>) -> Unit
    ) {
        val selectedSet = selectedEntryIds.value.filter { it.isNotBlank() }.toSet()
        if (selectedSet.size < 2) {
            onResult(Result.failure(IllegalArgumentException("برای ادغام حداقل ۲ مورد باید انتخاب شود.")))
            return
        }
        val orderedIds = uiState.value.entries
            .map { it.id }
            .filter { it in selectedSet }
            .ifEmpty { selectedSet.toList() }

        viewModelScope.launch {
            val res = repository.mergeVaultEntries(
                sourceIds = orderedIds,
                primaryEntryId = primaryEntryId,
                mergedTitle = mergedTitle,
                mergedCategory = mergedCategory
            )
            res.onSuccess {
                revealedPasswords.value = revealedPasswords.value.filterKeys { it !in selectedSet }
                revealedPairPasswords.value = revealedPairPasswords.value.filterKeys { it !in selectedSet }
                selectedEntryIds.value = emptySet()
                isMultiSelectMode.value = false
            }
            onResult(res)
        }
    }

    fun parseCsvFromUri(uri: Uri, onError: (String) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        CsvVaultParser.parseStream(stream).getOrThrow()
                    } ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
                }
            }
            res.onSuccess { table ->
                pendingCsvTable.value = table
            }.onFailure { err ->
                onError(err.localizedMessage ?: "خطا در پردازش فایل CSV.")
            }
        }
    }

    fun dismissCsvImport() {
        pendingCsvTable.value = null
    }

    fun importMappedCsvRows(rows: List<MappedCsvVaultRow>, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val res = repository.importCsvRows(rows)
            if (res.isSuccess) {
                pendingCsvTable.value = null
            }
            onResult(res)
        }
    }

    fun parseJsonFromUri(uri: Uri, onError: (String) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        JsonVaultParser.parseStream(stream).getOrThrow()
                    } ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
                }
            }
            res.onSuccess { parsed ->
                pendingJsonImport.value = parsed
            }.onFailure { err ->
                onError(err.localizedMessage ?: "خطا در پردازش فایل JSON.")
            }
        }
    }

    fun dismissJsonImport() {
        pendingJsonImport.value = null
    }

    fun confirmJsonImport(onResult: (Result<VaultJsonImportSummary>) -> Unit) {
        val pending = pendingJsonImport.value ?: return
        viewModelScope.launch {
            val res = repository.importJsonItems(pending)
            res.onSuccess { summary ->
                pendingJsonImport.value = null
                lastJsonImportSummary.value = summary
            }
            onResult(res)
        }
    }

    fun importJsonFromText(rawJsonText: String, onResult: (Result<VaultJsonImportSummary>) -> Unit) {
        if (rawJsonText.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("متن JSON خالی است؛ لطفاً آرایه حساب‌ها را وارد کنید.")))
            return
        }
        viewModelScope.launch {
            val parsedResult = withContext(Dispatchers.IO) {
                JsonVaultParser.parseText(rawJsonText)
            }
            val parsed = parsedResult.getOrElse { err ->
                onResult(Result.failure(IllegalArgumentException(err.localizedMessage ?: "ساختار JSON معتبر نیست.")))
                return@launch
            }
            if (parsed.items.isEmpty()) {
                val msg = if (parsed.skippedCount > 0) {
                    "هیچ حساب معتبری در متن JSON یافت نشد (${parsed.skippedCount} مورد خالی یا نامعتبر نادیده گرفته شد)."
                } else {
                    "هیچ حسابی در متن JSON یافت نشد."
                }
                onResult(Result.failure(IllegalArgumentException(msg)))
                return@launch
            }
            val importRes = repository.importJsonItems(parsed)
            importRes.onSuccess { summary ->
                pendingJsonImport.value = null
                lastJsonImportSummary.value = summary
            }
            onResult(importRes)
        }
    }

    fun dismissJsonImportSummary() {
        lastJsonImportSummary.value = null
    }

    fun copyJsonTemplate(includeSample: Boolean = false, onMessage: (String) -> Unit) {
        val text = if (includeSample) JsonVaultParser.SAMPLE_TEMPLATE_JSON else JsonVaultParser.EMPTY_TEMPLATE_JSON
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Vault JSON Template", text))
        onMessage(if (includeSample) "نمونه JSON با داده مثال کپی شد." else "قالب خالی JSON در کلیپ‌بورد کپی شد.")
    }

    fun exportJsonTemplateToUri(uri: Uri, includeSample: Boolean = false, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val content = if (includeSample) {
                        JsonVaultParser.SAMPLE_TEMPLATE_JSON
                    } else {
                        JsonVaultParser.EMPTY_TEMPLATE_JSON
                    }
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("امکان ذخیره فایل قالب در مسیر انتخاب‌شده وجود ندارد.")
                    "فایل قالب JSON با موفقیت ذخیره شد."
                }
            }
            onResult(res)
        }
    }

    fun dismissCsvImportSummary() {
        lastCsvImportSummary.value = null
    }

    fun importPreparedCsvRows(
        rows: List<VaultImportPreparedRow>,
        parserSkippedReasons: List<String> = emptyList(),
        parserMeta: CsvImportMetaSummary? = null,
        onResult: (Result<WorkspaceImportApplySummary>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.applyPreparedVaultImport(rows)
            val extraReasons = parserMeta?.reasons ?: parserSkippedReasons
            val extraSkippedCount = parserMeta?.skippedRowsCount ?: parserSkippedReasons.size
            val extraPartialCount = parserMeta?.partialRowsCount ?: 0
            val extraMergedDevicesCount = parserMeta?.mergedDevicesCount ?: 0
            val enriched = res.map { summary ->
                if (extraReasons.isEmpty() && extraSkippedCount == 0 && extraPartialCount == 0 && extraMergedDevicesCount == 0) {
                    summary
                } else {
                    summary.copy(
                        skippedCount = summary.skippedCount + extraSkippedCount,
                        skippedReasons = extraReasons + summary.skippedReasons,
                        partialRowsCount = summary.partialRowsCount + extraPartialCount,
                        mergedDevicesCount = summary.mergedDevicesCount + extraMergedDevicesCount
                    )
                }
            }
            if (enriched.isSuccess) {
                pendingCsvTable.value = null
                lastCsvImportSummary.value = enriched.getOrThrow()
            }
            onResult(enriched)
        }
    }

    fun importPreparedJsonItems(
        rows: List<VaultImportPreparedRow>,
        onResult: (Result<WorkspaceImportApplySummary>) -> Unit
    ) {
        val pending = pendingJsonImport.value
        viewModelScope.launch {
            val res = repository.applyPreparedVaultImport(rows)
            if (res.isSuccess) {
                pendingJsonImport.value = null
                if (pending != null) {
                    val summary = res.getOrThrow()
                    lastJsonImportSummary.value = VaultJsonImportSummary(
                        importedCount = summary.insertedCount + summary.replacedCount + summary.mergedCount,
                        skippedCount = pending.skippedCount + summary.skippedCount,
                        nonSensitiveDetails = pending.nonSensitiveErrors,
                        emptyPasswordCount = pending.emptyPasswordCount
                    )
                }
            }
            onResult(res)
        }
    }

    fun parseEncryptedVaultFromUri(
        uri: Uri,
        passphrase: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("امکان خواندن فایل رمزنگاری‌شده وجود ندارد.")
                    val parsed = WorkspaceCsvJsonExchange.decryptVaultEncryptedExport(raw, passphrase).getOrThrow()
                    pendingJsonImport.value = parsed
                }
            }
            onResult(res)
        }
    }

    fun exportVaultPlainCsvToUri(uri: Uri, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val entries = uiState.value.entries
            if (entries.isEmpty()) {
                onResult(Result.failure(IllegalStateException("خزانه خالی است و حسابی برای خروجی وجود ندارد.")))
                return@launch
            }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val csv = WorkspaceCsvJsonExchange.buildVaultPlainCsv(entries) { entry ->
                        repository.decryptEntryCredentialPairs(entry)
                    }.getOrThrow()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("امکان ذخیره فایل در مسیر انتخاب‌شده وجود ندارد.")
                    "خروجی CSV خزانه (${entries.size} حساب) با موفقیت ذخیره شد."
                }
            }
            onResult(res)
        }
    }

    fun exportVaultPlainJsonToUri(uri: Uri, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val entries = uiState.value.entries
            if (entries.isEmpty()) {
                onResult(Result.failure(IllegalStateException("خزانه خالی است و حسابی برای خروجی وجود ندارد.")))
                return@launch
            }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val json = WorkspaceCsvJsonExchange.buildVaultPlainJson(entries) { entry ->
                        repository.decryptEntryCredentialPairs(entry)
                    }.getOrThrow()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("امکان ذخیره فایل در مسیر انتخاب‌شده وجود ندارد.")
                    "خروجی JSON خزانه (${entries.size} حساب) با موفقیت ذخیره شد."
                }
            }
            onResult(res)
        }
    }

    fun exportVaultEncryptedToUri(uri: Uri, passphrase: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val entries = uiState.value.entries
            if (entries.isEmpty()) {
                onResult(Result.failure(IllegalStateException("خزانه خالی است و حسابی برای خروجی وجود ندارد.")))
                return@launch
            }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val encJson = WorkspaceCsvJsonExchange.buildVaultEncryptedExport(
                        entries = entries,
                        decryptPairs = { entry -> repository.decryptEntryCredentialPairs(entry) },
                        passphrase = passphrase
                    ).getOrThrow()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encJson.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("امکان ذخیره فایل در مسیر انتخاب‌شده وجود ندارد.")
                    "خروجی رمزنگاری‌شده خزانه (${entries.size} حساب) با موفقیت ذخیره شد."
                }
            }
            onResult(res)
        }
    }

    fun twoWaySyncWithGitHub(masterPassword: String, customPath: String) {
        viewModelScope.launch {
            syncState.value = VaultSyncUiState.Syncing
            when (val res = repository.twoWaySyncWithGitHub(masterPassword, customPath)) {
                is VaultSyncResult.AlreadySynced ->
                    syncState.value = VaultSyncUiState.Success(res.messageFa)
                is VaultSyncResult.Synced ->
                    syncState.value = VaultSyncUiState.Success(res.messageFa)
                is VaultSyncResult.Conflict ->
                    syncState.value = VaultSyncUiState.Conflict(res.remoteSha, res.messageFa)
                is VaultSyncResult.Error ->
                    syncState.value = VaultSyncUiState.Error(res.messageFa, res.rolledBack)
            }
        }
    }

    fun pullFromGitHub(masterPassword: String, customPath: String) {
        viewModelScope.launch {
            syncState.value = VaultSyncUiState.Syncing
            when (val res = repository.pullVaultFromGitHub(masterPassword, customPath)) {
                is VaultSyncResult.Synced ->
                    syncState.value = VaultSyncUiState.Success(res.messageFa)
                is VaultSyncResult.AlreadySynced ->
                    syncState.value = VaultSyncUiState.Success(res.messageFa)
                is VaultSyncResult.Conflict ->
                    syncState.value = VaultSyncUiState.Conflict(res.remoteSha, res.messageFa)
                is VaultSyncResult.Error ->
                    syncState.value = VaultSyncUiState.Error(res.messageFa, res.rolledBack)
            }
        }
    }

    fun pushToGitHub(masterPassword: String, customPath: String) {
        viewModelScope.launch {
            syncState.value = VaultSyncUiState.Syncing
            when (val res = repository.pushVaultToGitHub(masterPassword, customPath)) {
                is VaultSyncResult.Synced ->
                    syncState.value = VaultSyncUiState.Success(res.messageFa)
                is VaultSyncResult.AlreadySynced ->
                    syncState.value = VaultSyncUiState.Success(res.messageFa)
                is VaultSyncResult.Conflict ->
                    syncState.value = VaultSyncUiState.Conflict(res.remoteSha, res.messageFa)
                is VaultSyncResult.Error ->
                    syncState.value = VaultSyncUiState.Error(res.messageFa, res.rolledBack)
            }
        }
    }

    fun restoreLastVaultSnapshot(onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.restoreLastVaultSnapshot()
            res.onSuccess { msg ->
                revealedPasswords.value = emptyMap()
                syncState.value = VaultSyncUiState.Success(msg)
            }.onFailure { err ->
                syncState.value = VaultSyncUiState.Error(
                    err.localizedMessage ?: "خطا در بازیابی بکاپ خزانه."
                )
            }
            onResult(res)
        }
    }

    fun clearSyncState() {
        syncState.value = VaultSyncUiState.Idle
    }
}

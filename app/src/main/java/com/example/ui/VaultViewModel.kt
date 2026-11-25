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
import com.example.data.local.CsvVaultParser
import com.example.data.local.JsonVaultParseResult
import com.example.data.local.JsonVaultParser
import com.example.data.local.MappedCsvVaultRow
import com.example.data.local.ParsedCsvTable
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultJsonImportSummary
import com.example.data.local.VaultSnapshotStorage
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
    val initialPlainPassword: String = ""
)

data class VaultUiState(
    val isUnlocked: Boolean = false,
    val authErrorMessage: String? = null,
    val needsDeviceLockSetup: Boolean = false,
    val entries: List<VaultEntryEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "",
    val revealedPasswords: Map<String, String> = emptyMap(),
    val clipboardClearRemainingSec: Int = 0,
    val clipboardCopiedTitle: String = "",
    val settings: AppSettings = AppSettings(),
    val hasVaultSnapshot: Boolean = false,
    val syncState: VaultSyncUiState = VaultSyncUiState.Idle,
    val pendingCsvTable: ParsedCsvTable? = null,
    val pendingJsonImport: JsonVaultParseResult? = null,
    val lastJsonImportSummary: VaultJsonImportSummary? = null,
    val editorSession: VaultEditorSession? = null,
    val isMultiSelectMode: Boolean = false,
    val selectedEntryIds: Set<String> = emptySet()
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
                    val searchable = buildString {
                        append(entry.title).append(' ')
                        append(entry.host).append(' ')
                        append(entry.username).append(' ')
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
    private val clipboardClearRemainingSec = MutableStateFlow(0)
    private val clipboardCopiedTitle = MutableStateFlow("")
    private val syncState = MutableStateFlow<VaultSyncUiState>(VaultSyncUiState.Idle)
    private val pendingCsvTable = MutableStateFlow<ParsedCsvTable?>(null)
    private val pendingJsonImport = MutableStateFlow<JsonVaultParseResult?>(null)
    private val lastJsonImportSummary = MutableStateFlow<VaultJsonImportSummary?>(null)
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
        val settings = values[9] as AppSettings
        val validIds = entries.asSequence().map { it.id }.filter { it.isNotBlank() }.toSet()
        @Suppress("UNCHECKED_CAST")
        val prunedSelection = (values[16] as Set<String>).intersect(validIds)
        val activeMultiSelect = (values[15] as Boolean) && entries.isNotEmpty()

        VaultUiState(
            isUnlocked = values[0] as Boolean,
            authErrorMessage = values[1] as String?,
            needsDeviceLockSetup = values[2] as Boolean,
            entries = entries,
            searchQuery = values[4] as String,
            selectedCategory = values[5] as String,
            revealedPasswords = revealed,
            clipboardClearRemainingSec = values[7] as Int,
            clipboardCopiedTitle = values[8] as String,
            settings = settings,
            hasVaultSnapshot = repository.hasVaultSnapshot() || settings.lastVaultSnapshotAt > 0L,
            syncState = values[10] as VaultSyncUiState,
            pendingCsvTable = values[11] as ParsedCsvTable?,
            editorSession = values[12] as VaultEditorSession?,
            pendingJsonImport = values[13] as JsonVaultParseResult?,
            lastJsonImportSummary = values[14] as VaultJsonImportSummary?,
            isMultiSelectMode = activeMultiSelect,
            selectedEntryIds = prunedSelection
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultUiState()
    )

    fun openNewVaultEditor() {
        editorSession.value = VaultEditorSession(editingEntry = null, initialPlainPassword = "")
    }

    fun openEditVaultEditor(entry: VaultEntryEntity, plainPassword: String) {
        editorSession.value = VaultEditorSession(editingEntry = entry, initialPlainPassword = plainPassword)
    }

    fun closeVaultEditor() {
        editorSession.value = null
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
        isUnlocked.value = false
        revealedPasswords.value = emptyMap()
        pendingCsvTable.value = null
        pendingJsonImport.value = null
        lastJsonImportSummary.value = null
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
        if (revealedPasswords.value.containsKey(entry.id)) {
            revealedPasswords.value = revealedPasswords.value - entry.id
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.decryptEntryPassword(entry)
            }
            res.onSuccess { plain ->
                revealedPasswords.value = revealedPasswords.value + (entry.id to plain)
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

    fun copyUsername(entry: VaultEntryEntity, onMessage: (String) -> Unit) {
        if (entry.username.isBlank()) {
            onMessage("نام کاربری برای این حساب ثبت نشده است.")
            return
        }
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Vault Username", entry.username))
        onMessage("نام کاربری «${entry.title}» کپی شد.")
    }

    fun copyPasswordWithAutoClear(entry: VaultEntryEntity, onError: (String) -> Unit) {
        viewModelScope.launch {
            val plain = withContext(Dispatchers.IO) {
                repository.decryptEntryPassword(entry)
            }.getOrElse { err ->
                onError(err.localizedMessage ?: "خطا در رمزگشایی رمز عبور.")
                return@launch
            }

            if (plain.isEmpty()) {
                onError("رمز عبوری برای این حساب ثبت نشده است.")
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
        viewModelScope.launch {
            val res = repository.saveVaultEntry(
                existingId = existingId,
                title = title,
                category = category,
                host = host,
                username = username,
                plainPassword = plainPassword,
                notes = notes
            )
            if (existingId != null && revealedPasswords.value.containsKey(existingId)) {
                revealedPasswords.value = revealedPasswords.value - existingId
            }
            onResult(res)
        }
    }

    fun deleteVaultEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteVaultEntry(entryId)
            revealedPasswords.value = revealedPasswords.value - entryId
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
        viewModelScope.launch {
            val res = repository.deleteVaultEntries(ids)
            res.onSuccess {
                revealedPasswords.value = revealedPasswords.value.filterKeys { it !in ids }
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
                revealedPasswords.value = emptyMap()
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

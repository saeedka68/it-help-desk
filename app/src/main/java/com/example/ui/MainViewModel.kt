package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommandRepository
import com.example.data.GitHubPullResult
import com.example.data.GitHubPushResult
import com.example.data.GitHubTwoWaySyncResult
import com.example.data.OnlineUpdateResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.SavedAttachmentFile
import com.example.data.remote.RemoteManifestDto
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeFilter {
    ALL_CATEGORIES,
    FAVORITES,
    RECENT,
    CUSTOM
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpdateAvailable(
        val manifest: RemoteManifestDto,
        val hasNewCatalog: Boolean,
        val hasNewAppBinary: Boolean
    ) : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Applied(val messageFa: String) : UpdateUiState
    data class Error(val messageFa: String) : UpdateUiState
}

sealed interface GitHubPushUiState {
    data object Idle : GitHubPushUiState
    data object Pushing : GitHubPushUiState
    data class Success(val messageFa: String) : GitHubPushUiState
    data class Conflict(val remoteSha: String, val messageFa: String) : GitHubPushUiState
    data class Error(val messageFa: String) : GitHubPushUiState
}

data class CategoryWithCount(
    val category: CommandCategoryEntity,
    val commandCount: Int
)

data class MainUiState(
    val isLoading: Boolean = true,
    val categories: List<CategoryWithCount> = emptyList(),
    val allCategoriesRaw: List<CommandCategoryEntity> = emptyList(),
    val allCommands: List<CommandItemEntity> = emptyList(),
    val allAttachments: List<AttachmentEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: HomeFilter = HomeFilter.ALL_CATEGORIES,
    val settings: AppSettings = AppSettings(),
    val hasPreSyncSnapshot: Boolean = false
) {
    val attachmentsByCommandId: Map<String, List<AttachmentEntity>>
        get() = allAttachments.groupBy { it.commandId }
    val searchResults: List<CommandItemEntity>
        get() {
            val rawQuery = searchQuery.trim()
            if (rawQuery.isEmpty()) return emptyList()
            val tokens = rawQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val categoryById = allCategoriesRaw.associateBy { it.id }

            val baseList = when (selectedFilter) {
                HomeFilter.ALL_CATEGORIES -> allCommands
                HomeFilter.FAVORITES -> favoriteCommands
                HomeFilter.RECENT -> recentCommands
                HomeFilter.CUSTOM -> customCommands
            }

            return baseList.filter { cmd ->
                val cat = categoryById[cmd.categoryId]
                val searchableText = buildString {
                    append(cmd.titleFa).append(' ')
                    append(cmd.command).append(' ')
                    append(cmd.descriptionFa).append(' ')
                    append(cmd.notesFa).append(' ')
                    append(cmd.shellType).append(' ')
                    if (cat != null) {
                        append(cat.titleFa).append(' ').append(cat.subtitleFa)
                    }
                }
                tokens.all { token -> searchableText.contains(token, ignoreCase = true) }
            }
        }

    val favoriteCommands: List<CommandItemEntity>
        get() = allCommands.filter { it.isFavorite }

    val recentCommands: List<CommandItemEntity>
        get() = allCommands.filter { it.lastCopiedAt > 0L }.sortedByDescending { it.lastCopiedAt }

    val customCommands: List<CommandItemEntity>
        get() = allCommands.filter { it.isCustom }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: CommandRepository

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(HomeFilter.ALL_CATEGORIES)
    private val _isSeeded = MutableStateFlow(false)

    private val _updateUiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private val _gitHubPushUiState = MutableStateFlow<GitHubPushUiState>(GitHubPushUiState.Idle)
    val gitHubPushUiState: StateFlow<GitHubPushUiState> = _gitHubPushUiState.asStateFlow()

    private val _launchUpdatePrompt = MutableStateFlow<OnlineUpdateResult.UpdateAvailable?>(null)
    val launchUpdatePrompt: StateFlow<OnlineUpdateResult.UpdateAvailable?> = _launchUpdatePrompt.asStateFlow()

    private var launchCheckAttempted = false
    private var launchUpdateDismissed = false
    private var autoPushJob: Job? = null

    init {
        val db = AppDatabase.getInstance(application)
        val prefs = AppPreferences(application)
        val snapshotStorage = CatalogSnapshotStorage(application)
        repository = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            snapshotStorage = snapshotStorage
        )

        viewModelScope.launch {
            repository.ensureSeeded()
            _isSeeded.value = true
            runSilentLaunchUpdateCheck()
        }
    }

    private suspend fun runSilentLaunchUpdateCheck() {
        if (launchCheckAttempted || launchUpdateDismissed) return
        launchCheckAttempted = true
        val currentSettings = repository.settingsFlow.first()
        val savedUrl = currentSettings.remoteManifestUrl.trim()
        if (savedUrl.isBlank()) return

        when (val res = repository.checkOnlineUpdate(savedUrl, currentSettings.catalogVersion)) {
            is OnlineUpdateResult.UpdateAvailable -> {
                if (!launchUpdateDismissed) {
                    _launchUpdatePrompt.value = res
                }
            }
            is OnlineUpdateResult.UpToDate,
            is OnlineUpdateResult.Error -> Unit
        }
    }

    val uiState: StateFlow<MainUiState> = combine(
        repository.categoriesFlow,
        repository.commandsFlow,
        repository.attachmentsFlow,
        repository.settingsFlow,
        searchQuery,
        selectedFilter,
        _isSeeded
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val cats = values[0] as List<CommandCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val cmds = values[1] as List<CommandItemEntity>
        @Suppress("UNCHECKED_CAST")
        val attachments = values[2] as List<AttachmentEntity>
        val settings = values[3] as AppSettings
        val query = values[4] as String
        val filter = values[5] as HomeFilter
        val seeded = values[6] as Boolean

        val countByCategory = cmds.groupingBy { it.categoryId }.eachCount()
        val catsWithCount = cats.map { cat ->
            CategoryWithCount(
                category = cat,
                commandCount = countByCategory[cat.id] ?: 0
            )
        }

        MainUiState(
            isLoading = !seeded,
            categories = catsWithCount,
            allCategoriesRaw = cats,
            allCommands = cmds,
            allAttachments = attachments,
            searchQuery = query,
            selectedFilter = filter,
            settings = settings,
            hasPreSyncSnapshot = repository.hasPreSyncSnapshot() || settings.lastSnapshotAt > 0L
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectFilter(filter: HomeFilter) {
        selectedFilter.value = filter
    }

    fun toggleFavorite(command: CommandItemEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(command.id, command.isFavorite)
        }
    }

    fun markCopied(commandId: String) {
        viewModelScope.launch {
            repository.markCommandCopied(commandId)
        }
    }

    fun saveCommand(
        existingId: String?,
        categoryId: String,
        titleFa: String,
        command: String,
        descriptionFa: String,
        notesFa: String,
        requiresAdmin: Boolean,
        shellType: String = "PowerShell",
        pendingAttachments: List<SavedAttachmentFile> = emptyList(),
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val savedId = repository.saveCommand(
                existingId = existingId,
                categoryId = categoryId,
                titleFa = titleFa,
                command = command,
                descriptionFa = descriptionFa,
                notesFa = notesFa,
                requiresAdmin = requiresAdmin,
                shellType = shellType
            )
            pendingAttachments.forEach { file ->
                repository.saveAttachment(savedId, file)
            }
            scheduleAutoPushIfEnabled("افزودن/ویرایش دستور «$titleFa»")
            onDone()
        }
    }

    fun attachUriToCommand(
        commandId: String,
        uri: Uri,
        forceIsImage: Boolean,
        captionFa: String = "",
        onResult: (Result<SavedAttachmentFile>) -> Unit
    ) {
        viewModelScope.launch {
            val copyResult = AttachmentStorage.copyUriToInternalStorage(
                context = getApplication(),
                sourceUri = uri,
                forceIsImage = forceIsImage
            )
            copyResult.onSuccess { savedFile ->
                repository.saveAttachment(commandId, savedFile, captionFa)
            }
            onResult(copyResult)
        }
    }

    fun deleteAttachment(attachmentId: String) {
        viewModelScope.launch {
            repository.deleteAttachment(attachmentId)
        }
    }

    fun deleteCommand(commandId: String) {
        viewModelScope.launch {
            repository.deleteCommand(commandId)
            scheduleAutoPushIfEnabled("حذف یک دستور از کاتالوگ")
        }
    }

    fun saveCategory(
        existingId: String?,
        titleFa: String,
        subtitleFa: String,
        iconKey: String,
        accentHex: Long,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val id = repository.saveCategory(
                existingId = existingId,
                titleFa = titleFa,
                subtitleFa = subtitleFa,
                iconKey = iconKey,
                accentHex = accentHex
            )
            scheduleAutoPushIfEnabled("افزودن/ویرایش دسته‌بندی «$titleFa»")
            onCreated(id)
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
            scheduleAutoPushIfEnabled("حذف دسته‌بندی سفارشی")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun saveManifestUrl(url: String) {
        viewModelScope.launch {
            repository.saveManifestUrl(url)
        }
    }

    fun saveGitHubSyncConfig(
        repo: String,
        branch: String,
        filePath: String,
        plainToken: String?,
        autoPushEnabled: Boolean,
        pushImmediately: Boolean = false
    ) {
        viewModelScope.launch {
            repository.saveGitHubSyncConfig(
                repo = repo,
                branch = branch,
                filePath = filePath,
                plainToken = plainToken,
                autoPushEnabled = autoPushEnabled
            )
            if (pushImmediately) {
                executeGitHubPush(changelogFa = null)
            }
        }
    }

    fun toggleGitHubAutoPush(enabled: Boolean) {
        viewModelScope.launch {
            repository.setGitHubAutoPushEnabled(enabled)
        }
    }

    fun clearGitHubToken() {
        viewModelScope.launch {
            repository.clearGitHubToken()
            _gitHubPushUiState.value = GitHubPushUiState.Idle
        }
    }

    fun pushToGitHubNow() {
        autoPushJob?.cancel()
        viewModelScope.launch {
            executeGitHubPush(changelogFa = null)
        }
    }

    fun pullFromGitHubNow(forceApply: Boolean = false) {
        autoPushJob?.cancel()
        viewModelScope.launch {
            _gitHubPushUiState.value = GitHubPushUiState.Pushing
            when (val res = repository.pullFromGitHub(forceApply = forceApply)) {
                is GitHubPullResult.AlreadyUpToDate -> {
                    val msg = if (res.hasPendingLocalChanges) {
                        "فایل مخزن بدون تغییر است (SHA برابر)؛ تغییرات محلی شما آماده ارسال هستند."
                    } else {
                        "تغییر جدیدی در مخزن گیت‌هاب وجود ندارد (SHA برابر است)."
                    }
                    _gitHubPushUiState.value = GitHubPushUiState.Success(msg)
                }
                is GitHubPullResult.Updated -> {
                    _gitHubPushUiState.value = GitHubPushUiState.Success(
                        "نسخه ${res.catalogVersion} از GitHub دریافت و ادغام شد (${res.commandsCount} دستور)."
                    )
                }
                is GitHubPullResult.Error -> {
                    _gitHubPushUiState.value = GitHubPushUiState.Error(res.messageFa)
                }
            }
        }
    }

    fun twoWaySyncWithGitHub() {
        autoPushJob?.cancel()
        viewModelScope.launch {
            _gitHubPushUiState.value = GitHubPushUiState.Pushing
            when (val res = repository.twoWaySyncWithGitHub()) {
                is GitHubTwoWaySyncResult.AlreadySynced -> {
                    _gitHubPushUiState.value = GitHubPushUiState.Success(res.messageFa)
                }
                is GitHubTwoWaySyncResult.Synced -> {
                    _gitHubPushUiState.value = GitHubPushUiState.Success(res.messageFa)
                }
                is GitHubTwoWaySyncResult.Conflict -> {
                    _gitHubPushUiState.value = GitHubPushUiState.Conflict(
                        remoteSha = res.remoteSha,
                        messageFa = res.messageFa
                    )
                }
                is GitHubTwoWaySyncResult.Error -> {
                    _gitHubPushUiState.value = GitHubPushUiState.Error(res.messageFa)
                }
            }
        }
    }

    fun restoreLastSnapshot(onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.restoreLastSnapshot()
            res.onSuccess { msg ->
                _gitHubPushUiState.value = GitHubPushUiState.Success(msg)
            }.onFailure { err ->
                _gitHubPushUiState.value = GitHubPushUiState.Error(
                    err.localizedMessage ?: "خطا در بازیابی آخرین بکاپ"
                )
            }
            onResult(res)
        }
    }

    fun clearGitHubPushState() {
        _gitHubPushUiState.value = GitHubPushUiState.Idle
    }

    private fun scheduleAutoPushIfEnabled(reasonFa: String) {
        autoPushJob?.cancel()
        autoPushJob = viewModelScope.launch {
            delay(900L)
            val currentSettings = repository.settingsFlow.first()
            if (currentSettings.githubAutoPushEnabled && currentSettings.hasGitHubToken) {
                executeGitHubPush(changelogFa = reasonFa)
            }
        }
    }

    private suspend fun executeGitHubPush(changelogFa: String?) {
        _gitHubPushUiState.value = GitHubPushUiState.Pushing
        when (val result = repository.pushCatalogToGitHub(changelogFa)) {
            is GitHubPushResult.Success -> {
                _gitHubPushUiState.value = GitHubPushUiState.Success(result.messageFa)
            }
            is GitHubPushResult.Conflict -> {
                _gitHubPushUiState.value = GitHubPushUiState.Conflict(
                    remoteSha = result.remoteSha,
                    messageFa = result.messageFa
                )
            }
            is GitHubPushResult.Error -> {
                _gitHubPushUiState.value = GitHubPushUiState.Error(result.messageFa)
            }
        }
    }

    fun checkOnlineUpdates(manifestUrl: String) {
        viewModelScope.launch {
            repository.saveManifestUrl(manifestUrl)
            _updateUiState.value = UpdateUiState.Checking
            val currentVersion = uiState.value.settings.catalogVersion
            when (val res = repository.checkOnlineUpdate(manifestUrl, currentVersion)) {
                is OnlineUpdateResult.UpdateAvailable -> {
                    _updateUiState.value = UpdateUiState.UpdateAvailable(
                        manifest = res.manifest,
                        hasNewCatalog = res.hasNewCatalog,
                        hasNewAppBinary = res.hasNewAppBinary
                    )
                }
                is OnlineUpdateResult.UpToDate -> {
                    _updateUiState.value = UpdateUiState.UpToDate(res.currentVersion)
                }
                is OnlineUpdateResult.Error -> {
                    _updateUiState.value = UpdateUiState.Error(res.messageFa)
                }
            }
        }
    }

    fun applyManifestUpdate(manifest: RemoteManifestDto) {
        viewModelScope.launch {
            val result = repository.applyRemoteManifest(manifest)
            result.onSuccess { count ->
                launchUpdateDismissed = true
                _launchUpdatePrompt.value = null
                _updateUiState.value = UpdateUiState.Applied(
                    "به‌روزرسانی به نسخه ${manifest.catalogVersion} با موفقیت انجام شد ($count دستور همگام‌سازی شد)."
                )
            }.onFailure { err ->
                _updateUiState.value = UpdateUiState.Error(
                    err.localizedMessage ?: "خطا در ذخیره‌سازی به‌روزرسانی"
                )
            }
        }
    }

    fun applyLaunchCatalogUpdate(
        manifest: RemoteManifestDto,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.applyRemoteManifest(manifest)
            result.onSuccess { count ->
                launchUpdateDismissed = true
                _launchUpdatePrompt.value = null
                onSuccess("دستورات به نسخه ${manifest.catalogVersion} به‌روزرسانی شد ($count دستور).")
            }.onFailure { err ->
                onError(err.localizedMessage ?: "خطا در به‌روزرسانی دستورات")
            }
        }
    }

    fun dismissLaunchUpdateDialog() {
        launchUpdateDismissed = true
        _launchUpdatePrompt.value = null
    }

    fun clearUpdateState() {
        _updateUiState.value = UpdateUiState.Idle
    }

    fun exportCatalogJson(onlyCustom: Boolean, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val json = repository.exportCatalogJson(
                catalogVersion = uiState.value.settings.catalogVersion,
                onlyCustom = onlyCustom
            )
            onResult(json)
        }
    }

    fun importCatalogJson(rawJson: String, onResult: (Result<Pair<Int, Int>>) -> Unit) {
        viewModelScope.launch {
            val res = repository.importCatalogJson(rawJson)
            if (res.isSuccess) {
                scheduleAutoPushIfEnabled("ورود دستورات جدید از فایل JSON")
            }
            onResult(res)
        }
    }

    fun resetToDefaults(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.resetToDefaults()
            _updateUiState.value = UpdateUiState.Idle
            onDone()
        }
    }

    fun getSampleManifestTemplate(): String = repository.buildSampleManifestTemplate()
}

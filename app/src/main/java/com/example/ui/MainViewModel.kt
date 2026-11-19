package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommandRepository
import com.example.data.OnlineUpdateResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.SavedAttachmentFile
import com.example.data.remote.RemoteManifestDto
import com.example.ui.theme.ThemeMode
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
    val settings: AppSettings = AppSettings()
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

    // Update found by the automatic check at app launch (null = nothing to show).
    private val _autoUpdatePrompt = MutableStateFlow<UpdateUiState.UpdateAvailable?>(null)
    val autoUpdatePrompt: StateFlow<UpdateUiState.UpdateAvailable?> = _autoUpdatePrompt.asStateFlow()

    init {
        val db = AppDatabase.getInstance(application)
        val prefs = AppPreferences(application)
        repository = CommandRepository(db.commandDao(), prefs)

        viewModelScope.launch {
            repository.ensureSeeded()
            _isSeeded.value = true
            autoCheckForUpdates()
        }
    }

    /**
     * Runs once per app launch. If a manifest URL was saved earlier, checks it silently
     * (no loading UI, errors ignored) and exposes the result through [autoUpdatePrompt].
     */
    private suspend fun autoCheckForUpdates() {
        val settings = repository.settingsFlow.first()
        val url = settings.remoteManifestUrl
        if (url.isBlank()) return
        val result = runCatching {
            repository.checkOnlineUpdate(url, settings.catalogVersion)
        }.getOrNull()
        if (result is OnlineUpdateResult.UpdateAvailable) {
            _autoUpdatePrompt.value = UpdateUiState.UpdateAvailable(
                manifest = result.manifest,
                hasNewCatalog = result.hasNewCatalog,
                hasNewAppBinary = result.hasNewAppBinary
            )
        }
    }

    fun dismissAutoUpdatePrompt() {
        _autoUpdatePrompt.value = null
    }

    fun applyAutoUpdatePrompt(manifest: RemoteManifestDto) {
        _autoUpdatePrompt.value = null
        applyManifestUpdate(manifest)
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
            settings = settings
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
                requiresAdmin = requiresAdmin
            )
            pendingAttachments.forEach { file ->
                repository.saveAttachment(savedId, file)
            }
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
            onCreated(id)
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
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

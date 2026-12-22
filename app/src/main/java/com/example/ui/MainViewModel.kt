package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.BulkImportVaultDevicesResult
import com.example.data.CommandRepository
import com.example.data.OnlineUpdateResult
import com.example.data.SavedTargetDeviceDisplay
import com.example.data.SavedTargetDeviceRepository
import com.example.data.SelectiveGitHubSyncRepository
import com.example.data.SelectiveGitHubSyncResult
import com.example.data.VaultDeviceLinkOption
import com.example.data.local.AppChangelogEntryDto
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.BackupContainerKind
import com.example.data.local.BackupCrypto
import com.example.data.local.BackupPreviewSummary
import com.example.data.local.BackupRestoreSelection
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.ChangelogRepository
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDraftDto
import com.example.data.local.CommandItemEntity
import com.example.data.local.DraftStorage
import com.example.data.local.FullBackupManager
import com.example.data.local.NavigationDisplayMode
import com.example.data.local.NoteDraftDto
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.ParameterProfileEntity
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.SavedAttachmentFile
import com.example.data.local.SavedTargetDeviceEntity
import com.example.data.local.SelectiveSyncSnapshotStorage
import com.example.data.reminder.NoteReminderScheduler
import com.example.data.worker.AppUpdateNotifier
import com.example.data.worker.AppUpdateScheduler
import com.example.data.worker.AutoBackupAndSyncScheduler
import com.example.data.worker.BackupReminderScheduler
import com.example.data.worker.PeriodicGitHubSyncWorker
import com.example.data.worker.PeriodicLocalBackupWorker
import com.example.data.network.BlacklistCheckResult
import com.example.data.network.DeviceIpInfo
import com.example.data.network.DevicePingResult
import com.example.data.network.DevicePingState
import com.example.data.network.DnsLookupResult
import com.example.data.network.DnsRecordType
import com.example.data.network.IpToolsEngine
import com.example.data.network.PingLogLine
import com.example.data.network.PingSummary
import com.example.data.network.SubnetCalculationResult
import com.example.data.network.TcpPortScanEntry
import com.example.data.network.TcpPortScanResult
import com.example.data.network.TracerouteHop
import com.example.data.network.WhoisLookupResult
import com.example.data.remote.RemoteManifestDto
import com.example.ui.theme.ThemeMode
import com.example.widget.ITToolkitWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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

sealed interface SelectiveSyncUiState {
    data object Idle : SelectiveSyncUiState
    data object Syncing : SelectiveSyncUiState
    data class Success(val messageFa: String) : SelectiveSyncUiState
    data class Conflict(val remoteSha: String, val messageFa: String) : SelectiveSyncUiState
    data class Error(val messageFa: String, val rolledBack: Boolean = false) : SelectiveSyncUiState
}

sealed interface FullBackupUiState {
    data object Idle : FullBackupUiState
    data class Working(val messageFa: String) : FullBackupUiState
    data class PassphraseRequiredForRestore(
        val sourceUri: Uri,
        val errorFa: String? = null
    ) : FullBackupUiState
    data class PreviewReady(
        val summary: BackupPreviewSummary,
        val passphraseUsed: String? = null
    ) : FullBackupUiState
    data class Success(val messageFa: String) : FullBackupUiState
    data class Error(val messageFa: String) : FullBackupUiState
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
    val allNotes: List<NoteEntity> = emptyList(),
    val allParameterProfiles: List<ParameterProfileEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: HomeFilter = HomeFilter.ALL_CATEGORIES,
    val noteSearchQuery: String = "",
    val selectedNoteTagFilter: String = "",
    val selectedNotePinnedOnly: Boolean = false,
    val selectedNoteLinkedOnly: Boolean = false,
    val highlightedCommandId: String? = null,
    val settings: AppSettings = AppSettings(),
    val hasPreSyncSnapshot: Boolean = false,
    val hasSelectiveSyncSnapshot: Boolean = false
) {
    val attachmentsByCommandId: Map<String, List<AttachmentEntity>>
        get() = allAttachments.groupBy { it.commandId }

    val availableNoteTags: List<String>
        get() = allNotes.mapNotNull { it.tag.trim().takeIf { tag -> tag.isNotEmpty() } }
            .distinct()

    val filteredNotes: List<NoteEntity>
        get() {
            val categoryById = allCategoriesRaw.associateBy { it.id }
            val commandById = allCommands.associateBy { it.id }
            val tokens = noteSearchQuery.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }

            return allNotes.filter { note ->
                val matchesTag = selectedNoteTagFilter.isBlank() ||
                    note.tag.equals(selectedNoteTagFilter, ignoreCase = true)
                val matchesPinned = !selectedNotePinnedOnly || note.isPinned
                val hasLink = !note.linkedCategoryId.isNullOrBlank() || !note.linkedCommandId.isNullOrBlank()
                val matchesLinked = !selectedNoteLinkedOnly || hasLink

                val matchesQuery = if (tokens.isEmpty()) {
                    true
                } else {
                    val linkedCatTitle = note.linkedCategoryId?.let { categoryById[it]?.titleFa }
                        ?: note.linkedCategoryTitleSnapshot
                    val linkedCmdTitle = note.linkedCommandId?.let { commandById[it]?.titleFa }
                        ?: note.linkedCommandTitleSnapshot
                    val followUpsSearchText = NoteFollowUpCodec.decode(note.followUpsJson)
                        .joinToString(" ") { "${it.status} ${it.summary} ${it.dateLabelFa}" }
                    val searchable = buildString {
                        append(note.title).append(' ')
                        append(note.content).append(' ')
                        append(note.tag).append(' ')
                        append(linkedCatTitle).append(' ')
                        append(linkedCmdTitle).append(' ')
                        append(followUpsSearchText)
                    }
                    tokens.all { token -> searchable.contains(token, ignoreCase = true) }
                }

                matchesTag && matchesPinned && matchesLinked && matchesQuery
            }
        }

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

enum class IpToolTab(val labelFa: String) {
    PING("Ping"),
    DNS("DNS"),
    TRACEROUTE("Traceroute"),
    PORT_SCAN("اسکن پورت"),
    CALCULATOR("محاسبه IP"),
    WHOIS("WHOIS"),
    BLACKLIST("Blacklist")
}

data class IpToolsUiState(
    val selectedTool: IpToolTab = IpToolTab.PING,
    val deviceIpInfo: DeviceIpInfo = DeviceIpInfo(),
    // Ping
    val pingHost: String = "8.8.8.8",
    val pingCount: String = "4",
    val pingTimeoutSec: String = "2",
    val pingRunning: Boolean = false,
    val pingLines: List<PingLogLine> = emptyList(),
    val pingSummary: PingSummary? = null,
    val pingError: String? = null,
    val pingStoppedManually: Boolean = false,
    // DNS Lookup
    val dnsQuery: String = "google.com",
    val dnsRecordType: DnsRecordType = DnsRecordType.A,
    val dnsRunning: Boolean = false,
    val dnsResult: DnsLookupResult? = null,
    val dnsError: String? = null,
    // Traceroute
    val tracerouteTarget: String = "1.1.1.1",
    val tracerouteMaxHops: String = "20",
    val tracerouteRunning: Boolean = false,
    val tracerouteResolvedIp: String? = null,
    val tracerouteHops: List<TracerouteHop> = emptyList(),
    val tracerouteStatusNote: String? = null,
    val tracerouteError: String? = null,
    // TCP Port Scanner
    val portScanHost: String = "127.0.0.1",
    val portScanPortsInput: String = IpToolsEngine.COMMON_IT_PORTS.joinToString(", "),
    val portScanTimeoutMs: Int = 800,
    val portScanRunning: Boolean = false,
    val portScanTotalRequested: Int = 0,
    val portScanLiveEntries: List<TcpPortScanEntry> = emptyList(),
    val portScanResult: TcpPortScanResult? = null,
    val portScanError: String? = null,
    val portScanStoppedManually: Boolean = false,
    // IP Calculator
    val calcIpOrCidr: String = "192.168.1.10/24",
    val calcMaskInput: String = "",
    val calcResult: SubnetCalculationResult? = null,
    val calcError: String? = null,
    // WHOIS Lookup
    val whoisQuery: String = "github.com",
    val whoisRunning: Boolean = false,
    val whoisResult: WhoisLookupResult? = null,
    val whoisError: String? = null,
    // IP Blacklist / Reputation Check
    val blacklistIp: String = "8.8.8.8",
    val blacklistRunning: Boolean = false,
    val blacklistResult: BlacklistCheckResult? = null,
    val blacklistError: String? = null,
    // Saved Target Devices & Safe Password Manager Link Options
    val savedDevices: List<SavedTargetDeviceDisplay> = emptyList(),
    val vaultLinkOptions: List<VaultDeviceLinkOption> = emptyList(),
    val selectedSavedDeviceId: String? = null,
    // Bulk Ping state for Saved Target Devices
    val bulkPingRunning: Boolean = false,
    val bulkPingResults: Map<String, DevicePingResult> = emptyMap(),
    val bulkPingCheckedIds: Set<String> = emptySet(),
    val bulkPingTotalTargets: Int = 0,
    val bulkPingCompletedTargets: Int = 0,
    val bulkPingLastCheckedAt: Long? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).commandDao()
    private val repository: CommandRepository
    private val savedTargetDeviceRepository = SavedTargetDeviceRepository(dao)

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(HomeFilter.ALL_CATEGORIES)
    private val noteSearchQuery = MutableStateFlow("")
    private val selectedNoteTagFilter = MutableStateFlow("")
    private val selectedNotePinnedOnly = MutableStateFlow(false)
    private val selectedNoteLinkedOnly = MutableStateFlow(false)
    private val highlightedCommandId = MutableStateFlow<String?>(null)
    private val _isSeeded = MutableStateFlow(false)

    private val _ipToolsState = MutableStateFlow(IpToolsUiState())
    val ipToolsState: StateFlow<IpToolsUiState> = combine(
        _ipToolsState,
        savedTargetDeviceRepository.savedDevicesFlow,
        savedTargetDeviceRepository.vaultEntriesFlow
    ) { baseState, devices, vaultEntries ->
        val safeVaultOptions = SavedTargetDeviceRepository.toSafeVaultOptions(vaultEntries)
        val resolvedDevices = SavedTargetDeviceRepository.resolveDisplays(devices, safeVaultOptions)
        val validDeviceIds = resolvedDevices.asSequence().map { it.device.id }.toSet()
        val activeSelectedId = baseState.selectedSavedDeviceId?.takeIf { it in validDeviceIds }
        val activeCheckedIds = baseState.bulkPingCheckedIds.filterTo(mutableSetOf()) { it in validDeviceIds }
        val activePingResults = baseState.bulkPingResults.filterKeys { it in validDeviceIds }
        baseState.copy(
            savedDevices = resolvedDevices,
            vaultLinkOptions = safeVaultOptions,
            selectedSavedDeviceId = activeSelectedId,
            bulkPingCheckedIds = activeCheckedIds,
            bulkPingResults = activePingResults
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = IpToolsUiState()
    )

    private val _updateUiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private val _launchUpdatePrompt = MutableStateFlow<OnlineUpdateResult.UpdateAvailable?>(null)
    val launchUpdatePrompt: StateFlow<OnlineUpdateResult.UpdateAvailable?> = _launchUpdatePrompt.asStateFlow()

    private val _allChangelogEntries = MutableStateFlow<List<AppChangelogEntryDto>>(emptyList())
    val allChangelogEntries: StateFlow<List<AppChangelogEntryDto>> = _allChangelogEntries.asStateFlow()

    private val _whatsNewEntry = MutableStateFlow<AppChangelogEntryDto?>(null)
    val whatsNewEntry: StateFlow<AppChangelogEntryDto?> = _whatsNewEntry.asStateFlow()

    private val _selectiveSyncUiState = MutableStateFlow<SelectiveSyncUiState>(SelectiveSyncUiState.Idle)
    val selectiveSyncUiState: StateFlow<SelectiveSyncUiState> = _selectiveSyncUiState.asStateFlow()

    private val _fullBackupUiState = MutableStateFlow<FullBackupUiState>(FullBackupUiState.Idle)
    val fullBackupUiState: StateFlow<FullBackupUiState> = _fullBackupUiState.asStateFlow()

    private val preferences = AppPreferences(application)
    private val selectiveSyncRepository = SelectiveGitHubSyncRepository(
        dao = dao,
        preferences = preferences,
        snapshotStorage = SelectiveSyncSnapshotStorage(application)
    )
    private val draftStorage = DraftStorage(application)

    @Volatile
    var awaitingExternalPicker: Boolean = false

    private val _noteEditorState = MutableStateFlow<NoteEditorFormState?>(null)
    val noteEditorState: StateFlow<NoteEditorFormState?> = _noteEditorState.asStateFlow()

    private val _commandEditorState = MutableStateFlow<CommandEditorFormState?>(null)
    val commandEditorState: StateFlow<CommandEditorFormState?> = _commandEditorState.asStateFlow()

    private val _noteDrafts = MutableStateFlow<Map<String, NoteDraftDto>>(emptyMap())
    val noteDrafts: StateFlow<Map<String, NoteDraftDto>> = _noteDrafts.asStateFlow()

    private val _commandDrafts = MutableStateFlow<Map<String, CommandDraftDto>>(emptyMap())
    val commandDrafts: StateFlow<Map<String, CommandDraftDto>> = _commandDrafts.asStateFlow()

    private val _noteDraftSavedAt = MutableStateFlow<Long?>(null)
    val noteDraftSavedAt: StateFlow<Long?> = _noteDraftSavedAt.asStateFlow()

    private val _commandDraftSavedAt = MutableStateFlow<Long?>(null)
    val commandDraftSavedAt: StateFlow<Long?> = _commandDraftSavedAt.asStateFlow()

    private var whatsNewCheckAttempted = false
    private var launchCheckAttempted = false
    private var launchUpdateDismissed = false
    private var noteDraftSaveJob: Job? = null
    private var commandDraftSaveJob: Job? = null
    private var noteSaveInProgress = false
    private var commandSaveInProgress = false
    private var deviceIpJob: Job? = null
    private var pingJob: Job? = null
    private var bulkPingJob: Job? = null
    private var dnsJob: Job? = null
    private var tracerouteJob: Job? = null
    private var portScanJob: Job? = null
    private var whoisJob: Job? = null
    private var blacklistJob: Job? = null

    init {
        val snapshotStorage = CatalogSnapshotStorage(application)
        repository = CommandRepository(
            dao = dao,
            preferences = preferences,
            snapshotStorage = snapshotStorage
        )

        val loadedChangelog = ChangelogRepository.loadChangelogEntries(application)
        _allChangelogEntries.value = loadedChangelog

        val initialDrafts = draftStorage.loadBundle()
        _noteDrafts.value = initialDrafts.noteDrafts
        _commandDrafts.value = initialDrafts.commandDrafts

        viewModelScope.launch {
            checkAndShowWhatsNewIfUpdated(loadedChangelog)
            repository.ensureSeeded()
            _isSeeded.value = true
            NoteReminderScheduler.rescheduleAllActive(getApplication(), dao)
            AutoBackupAndSyncScheduler.rescheduleFromPreferences(getApplication())
            AppUpdateScheduler.ensurePeriodicScheduled(getApplication())
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            runSilentLaunchUpdateCheck()
        }
    }

    private suspend fun checkAndShowWhatsNewIfUpdated(entries: List<AppChangelogEntryDto>) {
        if (whatsNewCheckAttempted) return
        whatsNewCheckAttempted = true
        val currentSettings = repository.settingsFlow.first()
        val lastSeenCode = currentSettings.lastSeenAppVersionCode
        val lastSeenVersion = currentSettings.lastSeenChangelogVersion
        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME
        if (ChangelogRepository.shouldShowChangelogPrompt(
                lastSeenVersionCode = lastSeenCode,
                lastSeenChangelogVersion = lastSeenVersion,
                currentVersionCode = currentCode,
                currentVersionName = currentName
            )
        ) {
            _whatsNewEntry.value = ChangelogRepository.resolveEntryForVersion(
                entries = entries,
                versionCode = currentCode,
                versionName = currentName
            )
        } else if (lastSeenCode >= currentCode && lastSeenVersion.isBlank() && currentCode > 0) {
            preferences.markAppVersionChangelogSeen(currentCode, currentName)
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
                AppUpdateNotifier.notifyIfUpdateAvailable(
                    context = getApplication(),
                    preferences = preferences,
                    result = res,
                    currentSettings = currentSettings,
                    forceNotify = false
                )
                if (_updateUiState.value is UpdateUiState.Idle) {
                    _updateUiState.value = UpdateUiState.UpdateAvailable(
                        manifest = res.manifest,
                        hasNewCatalog = res.hasNewCatalog,
                        hasNewAppBinary = res.hasNewAppBinary
                    )
                }
                val filteredPrompt = ChangelogRepository.filterLaunchUpdatePrompt(
                    result = res,
                    settings = currentSettings,
                    currentAppVersionCode = BuildConfig.VERSION_CODE
                )
                if (!launchUpdateDismissed && filteredPrompt != null) {
                    _launchUpdatePrompt.value = filteredPrompt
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
        repository.notesFlow,
        repository.settingsFlow,
        searchQuery,
        selectedFilter,
        noteSearchQuery,
        selectedNoteTagFilter,
        selectedNotePinnedOnly,
        selectedNoteLinkedOnly,
        highlightedCommandId,
        _isSeeded,
        repository.parameterProfilesFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val cats = values[0] as List<CommandCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val cmds = values[1] as List<CommandItemEntity>
        @Suppress("UNCHECKED_CAST")
        val attachments = values[2] as List<AttachmentEntity>
        @Suppress("UNCHECKED_CAST")
        val notes = values[3] as List<NoteEntity>
        val settings = values[4] as AppSettings
        val query = values[5] as String
        val filter = values[6] as HomeFilter
        val noteQuery = values[7] as String
        val noteTag = values[8] as String
        val notePinnedOnly = values[9] as Boolean
        val noteLinkedOnly = values[10] as Boolean
        val highlightedCmd = values[11] as String?
        val seeded = values[12] as Boolean
        @Suppress("UNCHECKED_CAST")
        val parameterProfiles = values[13] as List<ParameterProfileEntity>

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
            allNotes = notes,
            allParameterProfiles = parameterProfiles,
            searchQuery = query,
            selectedFilter = filter,
            noteSearchQuery = noteQuery,
            selectedNoteTagFilter = noteTag,
            selectedNotePinnedOnly = notePinnedOnly,
            selectedNoteLinkedOnly = noteLinkedOnly,
            highlightedCommandId = highlightedCmd,
            settings = settings,
            hasPreSyncSnapshot = repository.hasPreSyncSnapshot() || settings.lastSnapshotAt > 0L,
            hasSelectiveSyncSnapshot = selectiveSyncRepository.hasSnapshot() || settings.lastSelectiveSyncSnapshotAt > 0L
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

    fun updateNoteSearchQuery(query: String) {
        noteSearchQuery.value = query
    }

    fun selectNoteTagFilter(tag: String) {
        selectedNoteTagFilter.value = if (selectedNoteTagFilter.value.equals(tag, ignoreCase = true)) "" else tag
    }

    fun toggleNotePinnedFilter() {
        selectedNotePinnedOnly.value = !selectedNotePinnedOnly.value
    }

    fun toggleNoteLinkedFilter() {
        selectedNoteLinkedOnly.value = !selectedNoteLinkedOnly.value
    }

    fun clearNoteFilters() {
        noteSearchQuery.value = ""
        selectedNoteTagFilter.value = ""
        selectedNotePinnedOnly.value = false
        selectedNoteLinkedOnly.value = false
    }

    fun setHighlightedCommand(commandId: String?) {
        highlightedCommandId.value = commandId
    }

    fun saveNote(
        existingId: String?,
        title: String,
        content: String,
        tag: String,
        linkedCategoryId: String?,
        linkedCategoryTitleSnapshot: String,
        linkedCommandId: String?,
        linkedCommandTitleSnapshot: String,
        isPinned: Boolean,
        reminderAtMillis: Long? = null,
        isReminderActive: Boolean = false,
        repeatInterval: String = NoteRepeatInterval.NONE,
        isCompleted: Boolean = false,
        completedAtMillis: Long? = null,
        followUpsJson: String = "[]",
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val savedId = repository.saveNote(
                existingId = existingId,
                title = title,
                content = content,
                tag = tag,
                linkedCategoryId = linkedCategoryId,
                linkedCategoryTitleSnapshot = linkedCategoryTitleSnapshot,
                linkedCommandId = linkedCommandId,
                linkedCommandTitleSnapshot = linkedCommandTitleSnapshot,
                isPinned = isPinned,
                reminderAtMillis = reminderAtMillis,
                isReminderActive = isReminderActive,
                repeatInterval = repeatInterval,
                isCompleted = isCompleted,
                completedAtMillis = completedAtMillis,
                followUpsJson = followUpsJson
            )
            repository.getNoteById(savedId)?.let { savedNote ->
                NoteReminderScheduler.syncForNote(getApplication(), savedNote)
            }
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            onDone()
        }
    }

    fun toggleNotePinned(note: NoteEntity) {
        viewModelScope.launch {
            repository.toggleNotePinned(note.id, note.isPinned)
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
        }
    }

    fun toggleNoteCompleted(note: NoteEntity) {
        viewModelScope.launch {
            val newCompleted = !note.isCompleted
            val updated = repository.setNoteCompleted(
                note = note,
                isCompleted = newCompleted,
                completedAtMillis = if (newCompleted) System.currentTimeMillis() else null
            )
            if (updated != null) {
                NoteReminderScheduler.syncForNote(getApplication(), updated)
            }
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            NoteReminderScheduler.cancel(getApplication(), noteId)
            repository.deleteNote(noteId)
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
        }
    }

    fun toggleNoteReminderActive(
        note: NoteEntity,
        enabled: Boolean,
        onRequiresReschedulePast: (NoteEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            val currentAt = note.reminderAtMillis
            if (!enabled) {
                NoteReminderScheduler.cancel(getApplication(), note.id)
                repository.updateNoteReminder(
                    noteId = note.id,
                    reminderAtMillis = currentAt,
                    isReminderActive = false,
                    repeatInterval = note.repeatInterval
                )
                return@launch
            }
            if (currentAt == null || currentAt <= 0L) {
                onRequiresReschedulePast(note)
                return@launch
            }
            val now = System.currentTimeMillis()
            val normalizedRepeat = NoteRepeatInterval.normalize(note.repeatInterval)
            val targetAt = when {
                currentAt > now -> currentAt
                normalizedRepeat != NoteRepeatInterval.NONE -> {
                    PersianCalendarUtils.computeNextReminderOccurrence(
                        currentTriggerMillis = currentAt,
                        repeatInterval = normalizedRepeat,
                        nowMillis = now
                    )
                }
                else -> null
            }
            if (targetAt == null) {
                onRequiresReschedulePast(note)
                return@launch
            }
            val updated = repository.updateNoteReminder(
                noteId = note.id,
                reminderAtMillis = targetAt,
                isReminderActive = true,
                repeatInterval = normalizedRepeat
            )
            if (updated != null) {
                NoteReminderScheduler.syncForNote(getApplication(), updated, nowMillis = now)
            }
        }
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
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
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
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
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
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            onCreated(id)
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setNavigationDisplayMode(mode: NavigationDisplayMode) {
        viewModelScope.launch {
            repository.setNavigationDisplayMode(mode)
        }
    }

    fun setCompactCardDensity(compact: Boolean) {
        viewModelScope.launch {
            repository.setCompactCardDensity(compact)
        }
    }

    fun saveManifestUrl(url: String) {
        viewModelScope.launch {
            repository.saveManifestUrl(url)
        }
    }

    fun restoreLastSnapshot(onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.restoreLastSnapshot()
            if (res.isSuccess) {
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }
            onResult(res)
        }
    }

    fun checkOnlineUpdates(manifestUrl: String) {
        viewModelScope.launch {
            repository.saveManifestUrl(manifestUrl)
            _updateUiState.value = UpdateUiState.Checking
            val currentSettings = repository.settingsFlow.first()
            val currentVersion = currentSettings.catalogVersion
            when (val res = repository.checkOnlineUpdate(manifestUrl, currentVersion)) {
                is OnlineUpdateResult.UpdateAvailable -> {
                    _updateUiState.value = UpdateUiState.UpdateAvailable(
                        manifest = res.manifest,
                        hasNewCatalog = res.hasNewCatalog,
                        hasNewAppBinary = res.hasNewAppBinary
                    )
                    AppUpdateNotifier.notifyIfUpdateAvailable(
                        context = getApplication(),
                        preferences = preferences,
                        result = res,
                        currentSettings = currentSettings,
                        forceNotify = true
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

    fun notifyPendingUpdateIfAvailable() {
        val current = _updateUiState.value as? UpdateUiState.UpdateAvailable ?: return
        viewModelScope.launch {
            val currentSettings = repository.settingsFlow.first()
            AppUpdateNotifier.notifyIfUpdateAvailable(
                context = getApplication(),
                preferences = preferences,
                result = OnlineUpdateResult.UpdateAvailable(
                    manifest = current.manifest,
                    hasNewCatalog = current.hasNewCatalog,
                    hasNewAppBinary = current.hasNewAppBinary
                ),
                currentSettings = currentSettings,
                forceNotify = true
            )
        }
    }

    fun applyManifestUpdate(manifest: RemoteManifestDto) {
        viewModelScope.launch {
            val result = repository.applyRemoteManifest(manifest)
            result.onSuccess { count ->
                val currentPrompt = _launchUpdatePrompt.value
                launchUpdateDismissed = true
                _launchUpdatePrompt.value = null
                if (currentPrompt != null) {
                    preferences.markUpdatePromptDismissed(
                        updateVersionKey = currentPrompt.versionKey(),
                        appVersionCode = if (currentPrompt.hasNewAppBinary) manifest.latestAppVersionCode else 0
                    )
                }
                _updateUiState.value = UpdateUiState.Applied(
                    "به‌روزرسانی به نسخه ${manifest.catalogVersion} با موفقیت انجام شد ($count دستور همگام‌سازی شد)."
                )
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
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
                val currentPrompt = _launchUpdatePrompt.value
                launchUpdateDismissed = true
                _launchUpdatePrompt.value = null
                if (currentPrompt != null) {
                    preferences.markUpdatePromptDismissed(
                        updateVersionKey = currentPrompt.versionKey(),
                        appVersionCode = if (currentPrompt.hasNewAppBinary) manifest.latestAppVersionCode else 0
                    )
                }
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                onSuccess("دستورات به نسخه ${manifest.catalogVersion} به‌روزرسانی شد ($count دستور).")
            }.onFailure { err ->
                onError(err.localizedMessage ?: "خطا در به‌روزرسانی دستورات")
            }
        }
    }

    fun dismissLaunchUpdateDialog() {
        val currentPrompt = _launchUpdatePrompt.value
        val dismissedKey = currentPrompt?.versionKey()
        val dismissedAppCode = if (currentPrompt?.hasNewAppBinary == true) {
            currentPrompt.manifest.latestAppVersionCode
        } else {
            0
        }
        launchUpdateDismissed = true
        _launchUpdatePrompt.value = null
        if (!dismissedKey.isNullOrBlank() || dismissedAppCode > 0) {
            viewModelScope.launch {
                preferences.markUpdatePromptDismissed(
                    updateVersionKey = dismissedKey.orEmpty(),
                    appVersionCode = dismissedAppCode
                )
            }
        }
    }

    fun dismissWhatsNewDialog() {
        _whatsNewEntry.value = null
        viewModelScope.launch {
            preferences.markAppVersionChangelogSeen(
                versionCode = BuildConfig.VERSION_CODE,
                versionName = BuildConfig.VERSION_NAME
            )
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
            if (res.isSuccess) {
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }
            onResult(res)
        }
    }

    fun resetToDefaults(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.resetToDefaults()
            _updateUiState.value = UpdateUiState.Idle
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            onDone()
        }
    }

    fun getSampleManifestTemplate(): String = repository.buildSampleManifestTemplate()

    // region IP Tools
    fun selectIpToolTab(tab: IpToolTab) {
        val selectedId = _ipToolsState.value.selectedSavedDeviceId
        val selectedDevice = selectedId?.let { id ->
            ipToolsState.value.savedDevices.find { it.device.id == id }
        }
        _ipToolsState.update { cur ->
            val withHost = if (selectedDevice != null && selectedDevice.effectiveHostOrIp.isNotBlank()) {
                applyTargetHostAcrossIpTools(
                    state = cur,
                    host = selectedDevice.effectiveHostOrIp,
                    selectedDeviceId = selectedDevice.device.id
                )
            } else {
                cur
            }
            withHost.copy(selectedTool = tab)
        }
    }

    private fun applyTargetHostAcrossIpTools(
        state: IpToolsUiState,
        host: String,
        selectedDeviceId: String?
    ): IpToolsUiState {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) return state.copy(selectedSavedDeviceId = selectedDeviceId)
        val isIp = IpToolsEngine.isValidIpAddress(cleanHost)
        return state.copy(
            selectedSavedDeviceId = selectedDeviceId,
            pingHost = cleanHost,
            pingError = null,
            dnsQuery = cleanHost,
            dnsError = null,
            tracerouteTarget = cleanHost,
            tracerouteError = null,
            portScanHost = cleanHost,
            portScanError = null,
            whoisQuery = cleanHost,
            whoisError = null,
            blacklistIp = if (isIp) cleanHost else state.blacklistIp,
            blacklistError = if (isIp) null else state.blacklistError
        )
    }

    fun selectSavedTargetDevice(display: SavedTargetDeviceDisplay) {
        val cleanHost = display.effectiveHostOrIp.trim()
        if (cleanHost.isEmpty()) return
        _ipToolsState.update { cur ->
            applyTargetHostAcrossIpTools(
                state = cur,
                host = cleanHost,
                selectedDeviceId = display.device.id
            )
        }
    }

    fun saveTargetDevice(
        existingId: String?,
        name: String,
        hostOrIp: String,
        note: String,
        linkedVaultEntryId: String?,
        linkedVaultTitleSnapshot: String,
        selectAfterSave: Boolean = true,
        onDone: (Result<SavedTargetDeviceEntity>) -> Unit = {}
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            onDone(Result.failure(IllegalArgumentException("نام دستگاه نمی‌تواند خالی باشد.")))
            return
        }
        val cleanHost = SavedTargetDeviceRepository.extractCleanHostCandidate(hostOrIp)
        if (!IpToolsEngine.isValidHostOrIp(cleanHost)) {
            onDone(
                Result.failure(
                    IllegalArgumentException("آدرس Host یا IP معتبر وارد کنید (مثلاً 192.168.1.1 یا server.local).")
                )
            )
            return
        }
        viewModelScope.launch {
            val res = runCatching {
                savedTargetDeviceRepository.saveDevice(
                    existingId = existingId,
                    name = cleanName,
                    hostOrIp = cleanHost,
                    note = note,
                    linkedVaultEntryId = linkedVaultEntryId,
                    linkedVaultTitleSnapshot = linkedVaultTitleSnapshot
                )
            }
            res.onSuccess { saved ->
                if (selectAfterSave || _ipToolsState.value.selectedSavedDeviceId == saved.id) {
                    _ipToolsState.update { cur ->
                        applyTargetHostAcrossIpTools(
                            state = cur,
                            host = saved.hostOrIp,
                            selectedDeviceId = saved.id
                        )
                    }
                }
            }
            onDone(res)
        }
    }

    fun deleteTargetDevice(deviceId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            savedTargetDeviceRepository.deleteDevice(deviceId)
            _ipToolsState.update { cur ->
                cur.copy(
                    selectedSavedDeviceId = cur.selectedSavedDeviceId?.takeIf { it != deviceId },
                    bulkPingCheckedIds = cur.bulkPingCheckedIds - deviceId,
                    bulkPingResults = cur.bulkPingResults - deviceId
                )
            }
            onDone()
        }
    }

    fun bulkImportSavedDevicesFromVault(
        options: List<VaultDeviceLinkOption>,
        onDone: (Result<BulkImportVaultDevicesResult>) -> Unit = {}
    ) {
        if (options.isEmpty()) {
            onDone(Result.success(BulkImportVaultDevicesResult()))
            return
        }
        viewModelScope.launch {
            val res = runCatching {
                savedTargetDeviceRepository.bulkImportFromVaultOptions(options)
            }
            onDone(res)
        }
    }

    fun toggleSavedDevicePingSelection(deviceId: String) {
        _ipToolsState.update { cur ->
            val updated = if (deviceId in cur.bulkPingCheckedIds) {
                cur.bulkPingCheckedIds - deviceId
            } else {
                cur.bulkPingCheckedIds + deviceId
            }
            cur.copy(bulkPingCheckedIds = updated)
        }
    }

    fun selectAllSavedDevicesForPing(deviceIds: List<String>) {
        if (deviceIds.isEmpty()) return
        _ipToolsState.update { cur ->
            cur.copy(bulkPingCheckedIds = cur.bulkPingCheckedIds + deviceIds)
        }
    }

    fun clearSavedDevicePingSelection() {
        _ipToolsState.update { cur ->
            if (cur.bulkPingCheckedIds.isEmpty()) cur else cur.copy(bulkPingCheckedIds = emptySet())
        }
    }

    fun startBulkPing(targetIds: List<String>? = null) {
        val currentState = ipToolsState.value
        val devices = currentState.savedDevices
        if (devices.isEmpty()) return

        val filterSet: Set<String>? = when {
            !targetIds.isNullOrEmpty() -> targetIds.toSet()
            currentState.bulkPingCheckedIds.isNotEmpty() -> currentState.bulkPingCheckedIds
            else -> null
        }

        val targets = devices
            .asSequence()
            .filter { filterSet == null || it.device.id in filterSet }
            .map { it.device.id to it.effectiveHostOrIp.trim() }
            .filter { (_, host) -> host.isNotEmpty() }
            .toList()

        if (targets.isEmpty()) return

        bulkPingJob?.cancel()
        val targetIdSet = targets.map { it.first }.toSet()
        _ipToolsState.update { cur ->
            val seededResults = cur.bulkPingResults.toMutableMap()
            targets.forEach { (id, host) ->
                seededResults[id] = DevicePingResult(
                    deviceId = id,
                    hostOrIp = host,
                    state = DevicePingState.CHECKING
                )
            }
            cur.copy(
                bulkPingRunning = true,
                bulkPingResults = seededResults,
                bulkPingTotalTargets = targets.size,
                bulkPingCompletedTargets = 0
            )
        }

        bulkPingJob = viewModelScope.launch {
            try {
                IpToolsEngine.runBulkPing(
                    targets = targets,
                    timeoutSec = 2,
                    maxConcurrency = 6,
                    onDeviceUpdate = { result ->
                        _ipToolsState.update { cur ->
                            val updatedResults = cur.bulkPingResults + (result.deviceId to result)
                            val completed = targetIdSet.count { id ->
                                val st = updatedResults[id]?.state
                                st == DevicePingState.REACHABLE || st == DevicePingState.UNREACHABLE
                            }
                            cur.copy(
                                bulkPingResults = updatedResults,
                                bulkPingCompletedTargets = completed
                            )
                        }
                    }
                )
                val finishedAt = System.currentTimeMillis()
                _ipToolsState.update { cur ->
                    cur.copy(
                        bulkPingRunning = false,
                        bulkPingCompletedTargets = targets.size,
                        bulkPingLastCheckedAt = finishedAt
                    )
                }
            } catch (cancel: CancellationException) {
                resetCheckingBulkPingEntries()
                throw cancel
            } catch (_: Throwable) {
                resetCheckingBulkPingEntries()
            } finally {
                bulkPingJob = null
            }
        }
    }

    fun pingSingleSavedDevice(deviceId: String) {
        val display = ipToolsState.value.savedDevices.find { it.device.id == deviceId } ?: return
        val host = display.effectiveHostOrIp.trim()
        if (host.isEmpty()) return

        _ipToolsState.update { cur ->
            cur.copy(
                bulkPingResults = cur.bulkPingResults + (
                    deviceId to DevicePingResult(
                        deviceId = deviceId,
                        hostOrIp = host,
                        state = DevicePingState.CHECKING
                    )
                )
            )
        }

        viewModelScope.launch {
            try {
                val result = IpToolsEngine.runQuickReachabilityPing(
                    deviceId = deviceId,
                    host = host,
                    timeoutSec = 2
                )
                _ipToolsState.update { cur ->
                    cur.copy(
                        bulkPingResults = cur.bulkPingResults + (deviceId to result),
                        bulkPingLastCheckedAt = result.checkedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Throwable) {
                val now = System.currentTimeMillis()
                _ipToolsState.update { cur ->
                    cur.copy(
                        bulkPingResults = cur.bulkPingResults + (
                            deviceId to DevicePingResult(
                                deviceId = deviceId,
                                hostOrIp = host,
                                state = DevicePingState.UNREACHABLE,
                                checkedAt = now,
                                errorMessage = err.localizedMessage ?: "خطا در پینگ"
                            )
                        ),
                        bulkPingLastCheckedAt = now
                    )
                }
            }
        }
    }

    fun stopBulkPing() {
        bulkPingJob?.cancel()
        bulkPingJob = null
        resetCheckingBulkPingEntries()
    }

    private fun resetCheckingBulkPingEntries() {
        _ipToolsState.update { cur ->
            val cleaned = cur.bulkPingResults.mapValues { (_, res) ->
                if (res.state == DevicePingState.CHECKING) {
                    res.copy(state = DevicePingState.IDLE)
                } else {
                    res
                }
            }
            cur.copy(
                bulkPingRunning = false,
                bulkPingResults = cleaned
            )
        }
    }

    fun syncSavedTargetDeviceFromVault(
        deviceId: String,
        preferredIp: String? = null,
        onResult: (Result<SavedTargetDeviceEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val updated = savedTargetDeviceRepository.syncHostFromLinkedVault(
                deviceId = deviceId,
                preferredIp = preferredIp
            )
            if (updated == null) {
                onResult(
                    Result.failure(
                        IllegalStateException("ورودی مرتبط در Password Manager یافت نشد یا فاقد IP معتبر است.")
                    )
                )
            } else {
                if (_ipToolsState.value.selectedSavedDeviceId == updated.id) {
                    _ipToolsState.update { cur ->
                        applyTargetHostAcrossIpTools(
                            state = cur,
                            host = updated.hostOrIp,
                            selectedDeviceId = updated.id
                        )
                    }
                }
                onResult(Result.success(updated))
            }
        }
    }

    fun loadDeviceIpIfNeeded() {
        val current = _ipToolsState.value.deviceIpInfo
        if (current.lastUpdatedAt == 0L && !current.isLoading) {
            refreshDeviceIpInfo()
        }
    }

    fun refreshDeviceIpInfo() {
        deviceIpJob?.cancel()
        deviceIpJob = viewModelScope.launch {
            _ipToolsState.update {
                it.copy(deviceIpInfo = it.deviceIpInfo.copy(isLoading = true, statusNote = null))
            }
            val info = runCatching {
                IpToolsEngine.fetchDeviceIpInfo(getApplication())
            }.getOrElse { err ->
                DeviceIpInfo(
                    isLoading = false,
                    isOnline = false,
                    transportLabel = "خطا در بررسی شبکه",
                    publicIpError = err.localizedMessage ?: "بررسی وضعیت شبکه ناموفق بود",
                    lastUpdatedAt = System.currentTimeMillis()
                )
            }
            _ipToolsState.update { it.copy(deviceIpInfo = info) }
        }
    }

    fun updatePingHost(value: String) {
        _ipToolsState.update { it.copy(pingHost = value, pingError = null, selectedSavedDeviceId = null) }
    }

    fun updatePingCount(value: String) {
        if (value.all { it.isDigit() } && value.length <= 2) {
            _ipToolsState.update { it.copy(pingCount = value, pingError = null) }
        }
    }

    fun updatePingTimeoutSec(value: String) {
        if (value.all { it.isDigit() } && value.length <= 2) {
            _ipToolsState.update { it.copy(pingTimeoutSec = value, pingError = null) }
        }
    }

    fun startPing() {
        val state = _ipToolsState.value
        val host = state.pingHost.trim()
        if (!IpToolsEngine.isValidHostOrIp(host)) {
            _ipToolsState.update {
                it.copy(pingError = "آدرس Host یا IP معتبر وارد کنید (مثلاً 8.8.8.8 یا google.com).")
            }
            return
        }
        val count = state.pingCount.toIntOrNull()
        if (count == null || count !in 1..20) {
            _ipToolsState.update { it.copy(pingError = "تعداد بسته Ping باید بین 1 تا 20 باشد.") }
            return
        }
        val timeout = state.pingTimeoutSec.toIntOrNull()
        if (timeout == null || timeout !in 1..15) {
            _ipToolsState.update { it.copy(pingError = "Timeout باید بین 1 تا 15 ثانیه باشد.") }
            return
        }

        pingJob?.cancel()
        _ipToolsState.update {
            it.copy(
                pingRunning = true,
                pingLines = emptyList(),
                pingSummary = null,
                pingError = null,
                pingStoppedManually = false
            )
        }
        pingJob = viewModelScope.launch {
            try {
                val res = IpToolsEngine.runPing(
                    host = host,
                    count = count,
                    timeoutSec = timeout,
                    onLine = { line ->
                        _ipToolsState.update { cur ->
                            cur.copy(pingLines = cur.pingLines + line)
                        }
                    }
                )
                res.onSuccess { summary ->
                    _ipToolsState.update { it.copy(pingRunning = false, pingSummary = summary) }
                }.onFailure { err ->
                    _ipToolsState.update {
                        it.copy(
                            pingRunning = false,
                            pingError = err.localizedMessage ?: "اجرای Ping ناموفق بود."
                        )
                    }
                }
            } catch (_: CancellationException) {
                _ipToolsState.update { it.copy(pingRunning = false) }
            }
        }
    }

    fun stopPing() {
        pingJob?.cancel()
        pingJob = null
        _ipToolsState.update { it.copy(pingRunning = false, pingStoppedManually = true) }
    }

    fun clearPingResult() {
        _ipToolsState.update {
            it.copy(
                pingLines = emptyList(),
                pingSummary = null,
                pingError = null,
                pingStoppedManually = false
            )
        }
    }

    fun updateDnsQuery(value: String) {
        _ipToolsState.update { it.copy(dnsQuery = value, dnsError = null, selectedSavedDeviceId = null) }
    }

    fun selectDnsRecordType(type: DnsRecordType) {
        _ipToolsState.update { it.copy(dnsRecordType = type, dnsError = null) }
    }

    fun startDnsLookup() {
        val state = _ipToolsState.value
        val query = state.dnsQuery.trim()
        if (!IpToolsEngine.isValidHostOrIp(query)) {
            _ipToolsState.update {
                it.copy(dnsError = "نام دامنه یا آدرس IP معتبر وارد کنید (مثلاً github.com یا 8.8.8.8).")
            }
            return
        }

        dnsJob?.cancel()
        _ipToolsState.update {
            it.copy(dnsRunning = true, dnsResult = null, dnsError = null)
        }
        dnsJob = viewModelScope.launch {
            try {
                val res = IpToolsEngine.runDnsLookup(query, state.dnsRecordType)
                res.onSuccess { lookup ->
                    _ipToolsState.update { it.copy(dnsRunning = false, dnsResult = lookup) }
                }.onFailure { err ->
                    _ipToolsState.update {
                        it.copy(
                            dnsRunning = false,
                            dnsError = err.localizedMessage ?: "استعلام DNS ناموفق بود."
                        )
                    }
                }
            } catch (_: CancellationException) {
                _ipToolsState.update { it.copy(dnsRunning = false) }
            }
        }
    }

    fun stopDnsLookup() {
        dnsJob?.cancel()
        dnsJob = null
        _ipToolsState.update { it.copy(dnsRunning = false) }
    }

    fun clearDnsResult() {
        _ipToolsState.update { it.copy(dnsResult = null, dnsError = null) }
    }

    fun updateTracerouteTarget(value: String) {
        _ipToolsState.update { it.copy(tracerouteTarget = value, tracerouteError = null, selectedSavedDeviceId = null) }
    }

    fun updateTracerouteMaxHops(value: String) {
        if (value.all { it.isDigit() } && value.length <= 2) {
            _ipToolsState.update { it.copy(tracerouteMaxHops = value, tracerouteError = null) }
        }
    }

    fun startTraceroute() {
        val state = _ipToolsState.value
        val target = state.tracerouteTarget.trim()
        if (!IpToolsEngine.isValidHostOrIp(target)) {
            _ipToolsState.update {
                it.copy(tracerouteError = "آدرس مقصد یا IP معتبر وارد کنید (مثلاً 1.1.1.1 یا cloudflare.com).")
            }
            return
        }
        val maxHops = state.tracerouteMaxHops.toIntOrNull()
        if (maxHops == null || maxHops !in 1..30) {
            _ipToolsState.update {
                it.copy(tracerouteError = "حداکثر Hop باید عددی بین 1 تا 30 باشد.")
            }
            return
        }

        tracerouteJob?.cancel()
        _ipToolsState.update {
            it.copy(
                tracerouteRunning = true,
                tracerouteResolvedIp = null,
                tracerouteHops = emptyList(),
                tracerouteStatusNote = null,
                tracerouteError = null
            )
        }

        tracerouteJob = viewModelScope.launch {
            try {
                val res = IpToolsEngine.runTraceroute(
                    target = target,
                    maxHops = maxHops,
                    onResolvedTarget = { ip ->
                        _ipToolsState.update { it.copy(tracerouteResolvedIp = ip) }
                    },
                    onHop = { hop ->
                        _ipToolsState.update { cur ->
                            cur.copy(tracerouteHops = cur.tracerouteHops + hop)
                        }
                    }
                )
                res.onSuccess { hops ->
                    val reached = hops.any { it.isDestinationReached }
                    _ipToolsState.update {
                        it.copy(
                            tracerouteRunning = false,
                            tracerouteStatusNote = if (reached) {
                                "مسیر با موفقیت در ${hops.size} گام به مقصد رسید."
                            } else {
                                "بررسی تا حداکثر $maxHops گام انجام شد."
                            }
                        )
                    }
                }.onFailure { err ->
                    _ipToolsState.update {
                        it.copy(
                            tracerouteRunning = false,
                            tracerouteError = err.localizedMessage ?: "خطا در اجرای Traceroute"
                        )
                    }
                }
            } catch (_: CancellationException) {
                _ipToolsState.update {
                    it.copy(
                        tracerouteRunning = false,
                        tracerouteStatusNote = "Traceroute توسط کاربر متوقف شد."
                    )
                }
            }
        }
    }

    fun stopTraceroute() {
        tracerouteJob?.cancel()
        tracerouteJob = null
        _ipToolsState.update {
            it.copy(
                tracerouteRunning = false,
                tracerouteStatusNote = "Traceroute توسط کاربر متوقف شد."
            )
        }
    }

    fun clearTracerouteResult() {
        _ipToolsState.update {
            it.copy(
                tracerouteResolvedIp = null,
                tracerouteHops = emptyList(),
                tracerouteStatusNote = null,
                tracerouteError = null
            )
        }
    }

    fun updateCalcIpOrCidr(value: String) {
        _ipToolsState.update { it.copy(calcIpOrCidr = value, calcError = null) }
    }

    fun updateCalcMaskInput(value: String) {
        _ipToolsState.update { it.copy(calcMaskInput = value, calcError = null) }
    }

    fun calculateSubnet() {
        val state = _ipToolsState.value
        val res = IpToolsEngine.calculateSubnet(state.calcIpOrCidr, state.calcMaskInput)
        res.onSuccess { calc ->
            _ipToolsState.update { it.copy(calcResult = calc, calcError = null) }
        }.onFailure { err ->
            _ipToolsState.update {
                it.copy(
                    calcResult = null,
                    calcError = err.localizedMessage ?: "ورودی IP یا Subnet Mask نامعتبر است."
                )
            }
        }
    }

    fun clearCalcResult() {
        _ipToolsState.update { it.copy(calcResult = null, calcError = null) }
    }

    // WHOIS Lookup
    fun updateWhoisQuery(value: String) {
        _ipToolsState.update { it.copy(whoisQuery = value, whoisError = null) }
    }

    fun startWhoisLookup() {
        val raw = _ipToolsState.value.whoisQuery.trim()
        val normalized = IpToolsEngine.normalizeDomainOrIpInput(raw)
        if (!IpToolsEngine.isValidHostOrIp(normalized)) {
            _ipToolsState.update {
                it.copy(whoisError = "نام دامنه یا آدرس IP معتبر وارد کنید (مثال: github.com یا 8.8.8.8).")
            }
            return
        }

        whoisJob?.cancel()
        _ipToolsState.update {
            it.copy(whoisRunning = true, whoisResult = null, whoisError = null)
        }
        whoisJob = viewModelScope.launch {
            try {
                val res = IpToolsEngine.runWhoisLookup(raw)
                res.onSuccess { whois ->
                    _ipToolsState.update { it.copy(whoisRunning = false, whoisResult = whois) }
                }.onFailure { err ->
                    _ipToolsState.update {
                        it.copy(
                            whoisRunning = false,
                            whoisError = IpToolsEngine.sanitizeNetworkErrorMessage(err.localizedMessage ?: err.message)
                        )
                    }
                }
            } catch (_: CancellationException) {
                _ipToolsState.update { it.copy(whoisRunning = false) }
            }
        }
    }

    fun stopWhoisLookup() {
        whoisJob?.cancel()
        whoisJob = null
        _ipToolsState.update { it.copy(whoisRunning = false) }
    }

    fun clearWhoisResult() {
        _ipToolsState.update { it.copy(whoisResult = null, whoisError = null) }
    }

    // IP Blacklist / Reputation Check
    fun updateBlacklistIp(value: String) {
        _ipToolsState.update { it.copy(blacklistIp = value, blacklistError = null) }
    }

    fun startBlacklistCheck() {
        val rawIp = _ipToolsState.value.blacklistIp.trim()
        if (!IpToolsEngine.isValidIpAddress(rawIp)) {
            _ipToolsState.update {
                it.copy(blacklistError = "یک آدرس IPv4 یا IPv6 معتبر وارد کنید (مثال: 8.8.8.8 یا 1.1.1.1).")
            }
            return
        }

        blacklistJob?.cancel()
        _ipToolsState.update {
            it.copy(blacklistRunning = true, blacklistResult = null, blacklistError = null)
        }
        blacklistJob = viewModelScope.launch {
            try {
                val res = IpToolsEngine.runIpBlacklistCheck(rawIp)
                res.onSuccess { check ->
                    _ipToolsState.update { it.copy(blacklistRunning = false, blacklistResult = check) }
                }.onFailure { err ->
                    _ipToolsState.update {
                        it.copy(
                            blacklistRunning = false,
                            blacklistError = IpToolsEngine.sanitizeNetworkErrorMessage(err.localizedMessage ?: err.message)
                        )
                    }
                }
            } catch (_: CancellationException) {
                _ipToolsState.update { it.copy(blacklistRunning = false) }
            }
        }
    }

    fun stopBlacklistCheck() {
        blacklistJob?.cancel()
        blacklistJob = null
        _ipToolsState.update { it.copy(blacklistRunning = false) }
    }

    fun clearBlacklistResult() {
        _ipToolsState.update { it.copy(blacklistResult = null, blacklistError = null) }
    }

    // Quick TCP Port Scanner
    fun updatePortScanHost(value: String) {
        _ipToolsState.update { it.copy(portScanHost = value, portScanError = null, selectedSavedDeviceId = null) }
    }

    fun updatePortScanPorts(value: String) {
        _ipToolsState.update { it.copy(portScanPortsInput = value, portScanError = null) }
    }

    fun updatePortScanTimeoutMs(timeoutMs: Int) {
        _ipToolsState.update { it.copy(portScanTimeoutMs = timeoutMs.coerceIn(200, 5000)) }
    }

    fun applyCommonPortsPreset() {
        _ipToolsState.update {
            it.copy(
                portScanPortsInput = IpToolsEngine.COMMON_IT_PORTS.joinToString(", "),
                portScanError = null
            )
        }
    }

    fun startPortScan() {
        val state = _ipToolsState.value
        val host = state.portScanHost.trim()
        if (!IpToolsEngine.isValidHostOrIp(host)) {
            _ipToolsState.update {
                it.copy(portScanError = "آدرس IP یا Hostname معتبر وارد کنید (مثلاً 192.168.1.1 یا server.local).")
            }
            return
        }
        val parsedPorts = IpToolsEngine.parsePortSpec(state.portScanPortsInput)
        val ports = parsedPorts.getOrElse { err ->
            _ipToolsState.update {
                it.copy(portScanError = err.localizedMessage ?: "فرمت پورت‌های واردشده معتبر نیست.")
            }
            return
        }

        portScanJob?.cancel()
        _ipToolsState.update {
            it.copy(
                portScanRunning = true,
                portScanTotalRequested = ports.size,
                portScanLiveEntries = emptyList(),
                portScanResult = null,
                portScanError = null,
                portScanStoppedManually = false
            )
        }

        portScanJob = viewModelScope.launch {
            try {
                val res = IpToolsEngine.scanTcpPorts(
                    host = host,
                    ports = ports,
                    timeoutMs = state.portScanTimeoutMs,
                    onPortScanned = { entry ->
                        _ipToolsState.update { cur ->
                            cur.copy(
                                portScanLiveEntries = (cur.portScanLiveEntries + entry).sortedBy { it.port }
                            )
                        }
                    }
                )
                res.onSuccess { scanResult ->
                    _ipToolsState.update {
                        it.copy(
                            portScanRunning = false,
                            portScanResult = scanResult,
                            portScanStoppedManually = false
                        )
                    }
                }.onFailure { err ->
                    _ipToolsState.update {
                        it.copy(
                            portScanRunning = false,
                            portScanError = err.localizedMessage ?: "اجرای اسکن پورت ناموفق بود."
                        )
                    }
                }
            } catch (_: CancellationException) {
                _ipToolsState.update { cur ->
                    val partialResult = if (cur.portScanLiveEntries.isNotEmpty()) {
                        TcpPortScanResult(
                            targetHost = host,
                            resolvedIp = host,
                            totalRequested = cur.portScanTotalRequested,
                            entries = cur.portScanLiveEntries.sortedBy { it.port },
                            wasCancelled = true
                        )
                    } else {
                        null
                    }
                    cur.copy(
                        portScanRunning = false,
                        portScanResult = partialResult,
                        portScanStoppedManually = true
                    )
                }
            }
        }
    }

    fun stopPortScan() {
        portScanJob?.cancel()
        portScanJob = null
        _ipToolsState.update { cur ->
            val partialResult = if (cur.portScanLiveEntries.isNotEmpty()) {
                TcpPortScanResult(
                    targetHost = cur.portScanHost.trim(),
                    resolvedIp = cur.portScanHost.trim(),
                    totalRequested = cur.portScanTotalRequested,
                    entries = cur.portScanLiveEntries.sortedBy { it.port },
                    wasCancelled = true
                )
            } else {
                cur.portScanResult
            }
            cur.copy(
                portScanRunning = false,
                portScanResult = partialResult,
                portScanStoppedManually = true
            )
        }
    }

    fun clearPortScanResult() {
        _ipToolsState.update {
            it.copy(
                portScanTotalRequested = 0,
                portScanLiveEntries = emptyList(),
                portScanResult = null,
                portScanError = null,
                portScanStoppedManually = false
            )
        }
    }
    // endregion

    // region Parameter Profiles
    fun saveParameterProfile(
        existingId: String?,
        name: String,
        commandId: String,
        valuesJson: String,
        notes: String = "",
        onResult: (Result<ParameterProfileEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = runCatching {
                val cleanName = name.trim()
                require(cleanName.isNotEmpty()) { "لطفاً نام پروفایل پارامتر را وارد کنید." }
                repository.saveParameterProfile(
                    existingId = existingId,
                    name = cleanName,
                    commandId = commandId,
                    valuesJson = valuesJson,
                    notes = notes
                )
            }
            onResult(res)
        }
    }

    fun deleteParameterProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteParameterProfile(profileId)
        }
    }
    // endregion

    // region Selective Encrypted GitHub Sync (excludes Vault Passwords & Topology)
    fun setSelectiveSyncFilePath(filePath: String) {
        viewModelScope.launch {
            preferences.setSelectiveSyncGitHubFilePath(filePath)
        }
    }

    fun twoWaySelectiveSync(passphrase: String, filePath: String) {
        viewModelScope.launch {
            _selectiveSyncUiState.value = SelectiveSyncUiState.Syncing
            when (val res = selectiveSyncRepository.twoWaySync(passphrase = passphrase, customPath = filePath)) {
                is SelectiveGitHubSyncResult.AlreadySynced -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Success(res.messageFa)
                    ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                }
                is SelectiveGitHubSyncResult.Synced -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Success(res.messageFa)
                    ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                }
                is SelectiveGitHubSyncResult.Conflict -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Conflict(res.remoteSha, res.messageFa)
                }
                is SelectiveGitHubSyncResult.Error -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Error(res.messageFa, res.rolledBack)
                }
            }
        }
    }

    fun pullSelectiveSync(passphrase: String, filePath: String) {
        viewModelScope.launch {
            _selectiveSyncUiState.value = SelectiveSyncUiState.Syncing
            when (val res = selectiveSyncRepository.pullFromGitHub(passphrase = passphrase, customPath = filePath)) {
                is SelectiveGitHubSyncResult.AlreadySynced -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Success(res.messageFa)
                    ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                }
                is SelectiveGitHubSyncResult.Synced -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Success(res.messageFa)
                    ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                }
                is SelectiveGitHubSyncResult.Conflict -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Conflict(res.remoteSha, res.messageFa)
                }
                is SelectiveGitHubSyncResult.Error -> {
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Error(res.messageFa, res.rolledBack)
                }
            }
        }
    }

    fun restoreLastSelectiveSnapshot(onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val res = selectiveSyncRepository.restoreLastSnapshot()
            res.onSuccess { msg ->
                _selectiveSyncUiState.value = SelectiveSyncUiState.Success(msg)
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }.onFailure { err ->
                _selectiveSyncUiState.value = SelectiveSyncUiState.Error(
                    err.localizedMessage ?: "خطا در بازیابی اسنپ‌شات انتخابی"
                )
            }
            onResult(res)
        }
    }

    fun clearSelectiveSyncState() {
        _selectiveSyncUiState.value = SelectiveSyncUiState.Idle
    }

    fun saveAutoGitHubSyncConfig(
        enabled: Boolean?,
        intervalHours: Long?,
        plainPassphrase: String?,
        onDone: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (plainPassphrase != null && plainPassphrase.isNotBlank()) {
                val check = BackupCrypto.validateCreationPassphrase(plainPassphrase)
                if (check.isFailure) {
                    val err = check.exceptionOrNull()?.localizedMessage
                        ?: "رمز عبور همگام‌سازی باید حداقل ۶ کاراکتر شامل حروف و عدد باشد."
                    _selectiveSyncUiState.value = SelectiveSyncUiState.Error(err)
                    onDone(err)
                    return@launch
                }
            }
            preferences.setAutoGitHubSyncConfig(
                enabled = enabled,
                intervalHours = intervalHours,
                plainPassphrase = plainPassphrase
            )
            val updated = preferences.settingsFlow.first()
            if (updated.autoGitHubSyncEnabled && updated.hasAutoGitHubSyncPassphrase) {
                AutoBackupAndSyncScheduler.scheduleGitHubSync(getApplication(), updated.autoGitHubSyncIntervalHours)
                onDone("همگام‌سازی خودکار GitHub (${AppPreferences.formatAutoIntervalFa(updated.autoGitHubSyncIntervalHours)}) فعال شد.")
            } else {
                AutoBackupAndSyncScheduler.cancelGitHubSync(getApplication())
                onDone(
                    if (updated.autoGitHubSyncEnabled && !updated.hasAutoGitHubSyncPassphrase) {
                        "برای اجرای پس‌زمینه، رمز عبور همگام‌سازی پس‌زمینه را وارد و ذخیره کنید."
                    } else {
                        "تنظیمات همگام‌سازی خودکار GitHub ذخیره شد."
                    }
                )
            }
        }
    }

    fun clearAutoGitHubSyncPassphrase(onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            preferences.clearAutoGitHubSyncPassphrase()
            AutoBackupAndSyncScheduler.cancelGitHubSync(getApplication())
            onDone("رمز پس‌زمینه همگام‌سازی پاک شد و همگام‌سازی خودکار غیرفعال گردید.")
        }
    }

    fun runAutoGitHubSyncNow() {
        viewModelScope.launch {
            _selectiveSyncUiState.value = SelectiveSyncUiState.Syncing
            val res = PeriodicGitHubSyncWorker.runSyncNow(
                context = getApplication(),
                forceWhenDisabled = true
            )
            res.onSuccess { msg ->
                _selectiveSyncUiState.value = SelectiveSyncUiState.Success(msg)
            }.onFailure { err ->
                _selectiveSyncUiState.value = SelectiveSyncUiState.Error(
                    err.localizedMessage ?: "خطا در اجرای همگام‌سازی خودکار GitHub"
                )
            }
        }
    }
    // endregion

    // region Security, Biometric App Lock & Weekly Backup Reminder
    fun setWeeklyBackupReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setWeeklyBackupReminderEnabled(enabled)
            if (enabled) {
                BackupReminderScheduler.scheduleWeekly(getApplication())
            } else {
                BackupReminderScheduler.cancelWeekly(getApplication())
            }
        }
    }

    fun setAppBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAppBiometricLockEnabled(enabled)
        }
    }

    fun saveAutoLocalBackupConfig(
        enabled: Boolean?,
        intervalHours: Long?,
        plainPassphrase: String?,
        onDone: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (plainPassphrase != null && plainPassphrase.isNotBlank()) {
                val check = BackupCrypto.validateCreationPassphrase(plainPassphrase)
                if (check.isFailure) {
                    val err = check.exceptionOrNull()?.localizedMessage
                        ?: "رمز عبور بکاپ باید حداقل ۶ کاراکتر شامل حروف و عدد باشد."
                    _fullBackupUiState.value = FullBackupUiState.Error(err)
                    onDone(err)
                    return@launch
                }
            }
            preferences.setAutoLocalBackupConfig(
                enabled = enabled,
                intervalHours = intervalHours,
                plainPassphrase = plainPassphrase
            )
            val updated = preferences.settingsFlow.first()
            if (updated.autoLocalBackupEnabled && updated.hasAutoLocalBackupPassphrase) {
                AutoBackupAndSyncScheduler.scheduleLocalBackup(getApplication(), updated.autoLocalBackupIntervalHours)
                onDone("بکاپ خودکار محلی (${AppPreferences.formatAutoIntervalFa(updated.autoLocalBackupIntervalHours)}) فعال شد.")
            } else {
                AutoBackupAndSyncScheduler.cancelLocalBackup(getApplication())
                onDone(
                    if (updated.autoLocalBackupEnabled && !updated.hasAutoLocalBackupPassphrase) {
                        "برای بکاپ خودکار پس‌زمینه، رمز عبور بکاپ خودکار را ذخیره کنید."
                    } else {
                        "تنظیمات بکاپ خودکار محلی ذخیره شد."
                    }
                )
            }
        }
    }

    fun setAutoLocalBackupTargetFolder(uri: Uri?, displayLabel: String) {
        viewModelScope.launch {
            preferences.setAutoLocalBackupConfig(
                targetUri = uri?.toString().orEmpty(),
                targetLabel = displayLabel
            )
        }
    }

    fun clearAutoLocalBackupTargetFolder() {
        viewModelScope.launch {
            preferences.setAutoLocalBackupConfig(
                targetUri = "",
                targetLabel = ""
            )
        }
    }

    fun clearAutoLocalBackupPassphrase(onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            preferences.clearAutoLocalBackupPassphrase()
            AutoBackupAndSyncScheduler.cancelLocalBackup(getApplication())
            onDone("رمز پس‌زمینه بکاپ پاک شد و بکاپ خودکار محلی غیرفعال گردید.")
        }
    }

    fun runAutoLocalBackupNow() {
        viewModelScope.launch {
            _fullBackupUiState.value = FullBackupUiState.Working("در حال اجرای بکاپ خودکار رمزنگاری‌شده...")
            val res = PeriodicLocalBackupWorker.runBackupNow(
                context = getApplication(),
                forceWhenDisabled = true
            )
            res.onSuccess { msg ->
                _fullBackupUiState.value = FullBackupUiState.Success(msg)
            }.onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.Error(
                    err.localizedMessage ?: "خطا در اجرای بکاپ خودکار محلی"
                )
            }
        }
    }
    // endregion

    // region Full Encrypted Local Backup & Restore
    fun exportEncryptedFullBackupToUri(outputUri: Uri, passphrase: String) {
        viewModelScope.launch {
            BackupCrypto.validateCreationPassphrase(passphrase).onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.Error(
                    err.localizedMessage ?: "رمز عبور انتخابی معتبر نیست."
                )
                return@launch
            }
            _fullBackupUiState.value = FullBackupUiState.Working(
                "در حال رمزنگاری (AES-256-GCM) تمام جداول، تنظیمات و فایل‌های توپولوژی..."
            )
            val res = FullBackupManager.exportEncryptedBackupToUri(
                context = getApplication(),
                dao = dao,
                preferences = preferences,
                outputUri = outputUri,
                passphrase = passphrase
            )
            res.onSuccess { summary ->
                val sizeKb = (summary.archiveBytesCount / 1024L).coerceAtLeast(1L)
                _fullBackupUiState.value = FullBackupUiState.Success(
                    "بکاپ کامل رمزنگاری‌شده با موفقیت ذخیره شد (${summary.totalRecords} رکورد، ${summary.topologyFileCount} فایل نقشه، ${summary.checklistAttachmentFileCount} ضمیمه چک‌لیست، ${summary.contractAttachmentFileCount} ضمیمه قرارداد، حدود $sizeKb کیلوبایت)."
                )
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }.onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.Error(
                    err.localizedMessage ?: "خطا در ایجاد فایل بکاپ رمزنگاری‌شده"
                )
            }
        }
    }

    fun exportFullBackupToUri(outputUri: Uri) {
        viewModelScope.launch {
            _fullBackupUiState.value = FullBackupUiState.Working("در حال جمع‌آوری تمام جداول و فایل‌های توپولوژی...")
            val res = FullBackupManager.exportBackupToUri(
                context = getApplication(),
                dao = dao,
                outputUri = outputUri,
                preferences = preferences
            )
            res.onSuccess { summary ->
                val sizeKb = (summary.archiveBytesCount / 1024L).coerceAtLeast(1L)
                _fullBackupUiState.value = FullBackupUiState.Success(
                    "بکاپ کامل با موفقیت ذخیره شد (${summary.totalRecords} رکورد، ${summary.topologyFileCount} فایل نقشه، ${summary.checklistAttachmentFileCount} ضمیمه چک‌لیست، ${summary.contractAttachmentFileCount} ضمیمه قرارداد، حدود $sizeKb کیلوبایت)."
                )
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }.onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.Error(
                    err.localizedMessage ?: "خطا در ایجاد فایل بکاپ کامل"
                )
            }
        }
    }

    fun inspectBackupArchive(inputUri: Uri) {
        viewModelScope.launch {
            _fullBackupUiState.value = FullBackupUiState.Working("در حال بررسی ساختار فایل بکاپ...")
            val kindRes = FullBackupManager.detectBackupContainerKind(getApplication(), inputUri)
            kindRes.onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.Error(
                    err.localizedMessage ?: "فایل بکاپ انتخاب‌شده قابل خواندن نیست."
                )
                return@launch
            }
            when (kindRes.getOrThrow()) {
                BackupContainerKind.ENCRYPTED_V2 -> {
                    _fullBackupUiState.value = FullBackupUiState.PassphraseRequiredForRestore(sourceUri = inputUri)
                }
                BackupContainerKind.LEGACY_ZIP -> {
                    val res = FullBackupManager.inspectBackupUri(
                        context = getApplication(),
                        inputUri = inputUri
                    )
                    res.onSuccess { summary ->
                        _fullBackupUiState.value = FullBackupUiState.PreviewReady(
                            summary = summary,
                            passphraseUsed = null
                        )
                    }.onFailure { err ->
                        _fullBackupUiState.value = FullBackupUiState.Error(
                            err.localizedMessage ?: "فایل بکاپ انتخاب‌شده نامعتبر یا آسیب‌دیده است."
                        )
                    }
                }
                BackupContainerKind.UNKNOWN -> {
                    _fullBackupUiState.value = FullBackupUiState.Error(
                        "فرمت فایل انتخاب‌شده معتبر نیست. تنها فایل‌های بکاپ IT Toolkit (.itbak یا ZIP) پشتیبانی می‌شوند."
                    )
                }
            }
        }
    }

    fun unlockAndInspectEncryptedBackup(inputUri: Uri, passphrase: String) {
        viewModelScope.launch {
            if (passphrase.isBlank()) {
                _fullBackupUiState.value = FullBackupUiState.PassphraseRequiredForRestore(
                    sourceUri = inputUri,
                    errorFa = "لطفاً رمز عبور فایل بکاپ را وارد کنید."
                )
                return@launch
            }
            _fullBackupUiState.value = FullBackupUiState.Working("در حال رمزگشایی و اعتبارسنجی فایل بکاپ...")
            val res = FullBackupManager.inspectBackupUri(
                context = getApplication(),
                inputUri = inputUri,
                passphrase = passphrase
            )
            res.onSuccess { summary ->
                _fullBackupUiState.value = FullBackupUiState.PreviewReady(
                    summary = summary,
                    passphraseUsed = passphrase
                )
            }.onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.PassphraseRequiredForRestore(
                    sourceUri = inputUri,
                    errorFa = err.localizedMessage ?: "رمز عبور اشتباه است یا فایل بکاپ آسیب دیده است."
                )
            }
        }
    }

    fun confirmRestoreFullBackup(
        selection: BackupRestoreSelection = BackupRestoreSelection()
    ) {
        val current = _fullBackupUiState.value as? FullBackupUiState.PreviewReady ?: return
        val sourceUri = current.summary.sourceUri
        val passphrase = current.passphraseUsed
        viewModelScope.launch {
            _fullBackupUiState.value = FullBackupUiState.Working("در حال بازیابی امن بخش‌های انتخاب‌شده...")
            val res = FullBackupManager.restoreBackupFromUri(
                context = getApplication(),
                dao = dao,
                inputUri = sourceUri,
                preferences = preferences,
                passphrase = passphrase,
                selection = selection
            )
            res.onSuccess { summary ->
                val missingTopo = if (selection.topologies && summary.missingTopologyFilesCount > 0) {
                    " (${summary.missingTopologyFilesCount} فایل نقشه در آرشیو یافت نشد)"
                } else ""
                val missingChkAtt = if (selection.checklists && summary.missingChecklistAttachmentFilesCount > 0) {
                    " (${summary.missingChecklistAttachmentFilesCount} ضمیمه چک‌لیست یافت نشد)"
                } else ""
                val missingCtrAtt = if (selection.contracts && summary.missingContractAttachmentFilesCount > 0) {
                    " (${summary.missingContractAttachmentFilesCount} ضمیمه قرارداد یافت نشد)"
                } else ""
                val modeLabel = if (selection.allSelected) "بازیابی کامل" else "بازیابی انتخابی"
                _fullBackupUiState.value = FullBackupUiState.Success(
                    "$modeLabel با موفقیت انجام شد: ${summary.totalRecords} رکورد، ${summary.restoredTopologyFiles} فایل توپولوژی، ${summary.restoredChecklistAttachmentFiles} ضمیمه چک‌لیست و ${summary.restoredContractAttachmentFiles} ضمیمه قرارداد بازگردانی شدند.$missingTopo$missingChkAtt$missingCtrAtt"
                )
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }.onFailure { err ->
                _fullBackupUiState.value = FullBackupUiState.Error(
                    err.localizedMessage ?: "بازیابی بکاپ ناموفق بود؛ داده‌های قبلی به حالت امن قبلی بازگردانده شدند."
                )
            }
        }
    }

    fun dismissBackupPreview() {
        val current = _fullBackupUiState.value
        if (current is FullBackupUiState.PreviewReady || current is FullBackupUiState.PassphraseRequiredForRestore) {
            _fullBackupUiState.value = FullBackupUiState.Idle
        }
    }

    fun clearFullBackupState() {
        _fullBackupUiState.value = FullBackupUiState.Idle
    }
    // endregion

    // region Note & Command Editor State + Auto-Draft Lifecycle
    fun openNewNoteEditor(categoryId: String? = null, commandId: String? = null) {
        val targetKey = DraftStorage.KEY_NEW
        val existingDraft = _noteDrafts.value[targetKey] ?: draftStorage.getNoteDraft(targetKey)
        _noteDraftSavedAt.value = null
        _noteEditorState.value = NoteEditorFormState.fromNote(
            editingNote = null,
            initialLinkedCategoryId = categoryId,
            initialLinkedCommandId = commandId,
            recoveryDraft = existingDraft
        )
    }

    fun openEditNoteEditor(note: NoteEntity) {
        val targetKey = DraftStorage.editKey(note.id)
        val existingDraft = _noteDrafts.value[targetKey] ?: draftStorage.getNoteDraft(targetKey)
        _noteDraftSavedAt.value = null
        _noteEditorState.value = NoteEditorFormState.fromNote(
            editingNote = note,
            recoveryDraft = existingDraft
        )
    }

    fun openNoteEditorFromDraft(draft: NoteDraftDto, existingNotes: List<NoteEntity>) {
        val note = draft.editingNoteId?.let { id -> existingNotes.find { it.id == id } }
        val base = NoteEditorFormState.fromNote(
            editingNote = note,
            recoveryDraft = null
        )
        _noteDraftSavedAt.value = draft.updatedAt.takeIf { it > 0L }
        _noteEditorState.value = base.withRestoredDraft(draft)
    }

    fun restoreLatestNoteDraftIfEditorMissing(): Boolean {
        if (_noteEditorState.value != null) return true
        val latest = _noteDrafts.value.values.maxByOrNull { it.updatedAt }
            ?: draftStorage.getLatestNoteDraft()
            ?: return false
        openNoteEditorFromDraft(latest, uiState.value.allNotes)
        return true
    }

    fun restoreNoteRecoveryDraft() {
        val current = _noteEditorState.value ?: return
        val draft = current.availableRecoveryDraft ?: return
        _noteEditorState.value = current.withRestoredDraft(draft)
        _noteDraftSavedAt.value = draft.updatedAt.takeIf { it > 0L }
    }

    fun dismissNoteRecoveryDraft() {
        val current = _noteEditorState.value ?: return
        val targetKey = current.targetKey
        _noteEditorState.value = current.copy(availableRecoveryDraft = null)
        viewModelScope.launch(Dispatchers.IO) {
            val bundle = draftStorage.clearNoteDraft(targetKey)
            _noteDrafts.value = bundle.noteDrafts
        }
    }

    fun dismissSavedNoteDraft(targetKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val bundle = draftStorage.clearNoteDraft(targetKey)
            _noteDrafts.value = bundle.noteDrafts
        }
    }

    fun updateNoteEditorForm(transform: (NoteEditorFormState) -> NoteEditorFormState) {
        val current = _noteEditorState.value ?: return
        val updated = transform(current)
        _noteEditorState.value = updated
        scheduleNoteAutoDraftSave(updated)
    }

    private fun scheduleNoteAutoDraftSave(form: NoteEditorFormState) {
        noteDraftSaveJob?.cancel()
        if (!form.hasUnsavedChanges) return
        noteDraftSaveJob = viewModelScope.launch {
            delay(400L)
            persistNoteDraftNow(form)
        }
    }

    private suspend fun persistNoteDraftNow(form: NoteEditorFormState) {
        if (!form.hasUnsavedChanges) return
        val now = System.currentTimeMillis()
        val draft = form.toDraftDto(now)
        val bundle = withContext(NonCancellable + Dispatchers.IO) {
            draftStorage.saveNoteDraft(draft)
        }
        _noteDrafts.value = bundle.noteDrafts
        _noteDraftSavedAt.value = now
    }

    fun saveActiveNote(
        linkedCategoryTitleSnapshot: String,
        linkedCommandTitleSnapshot: String,
        onDone: (isNew: Boolean) -> Unit
    ) {
        if (noteSaveInProgress) return
        val form = _noteEditorState.value ?: return
        noteSaveInProgress = true
        noteDraftSaveJob?.cancel()
        val isNew = form.editingNoteId == null
        val targetKey = form.targetKey
        viewModelScope.launch {
            try {
                val savedId = repository.saveNote(
                    existingId = form.editingNoteId,
                    title = form.title,
                    content = form.content,
                    tag = form.resolvedTag,
                    linkedCategoryId = form.linkedCategoryId,
                    linkedCategoryTitleSnapshot = linkedCategoryTitleSnapshot,
                    linkedCommandId = form.linkedCommandId,
                    linkedCommandTitleSnapshot = linkedCommandTitleSnapshot,
                    isPinned = form.isPinned,
                    reminderAtMillis = form.reminderAtMillis,
                    isReminderActive = form.isReminderActive,
                    repeatInterval = form.repeatInterval,
                    isCompleted = form.isCompleted,
                    completedAtMillis = form.completedAtMillis,
                    followUpsJson = form.followUpsJson
                )
                repository.getNoteById(savedId)?.let { savedNote ->
                    NoteReminderScheduler.syncForNote(getApplication(), savedNote)
                }
                val bundle = withContext(Dispatchers.IO) {
                    draftStorage.clearNoteDraft(targetKey)
                }
                _noteDrafts.value = bundle.noteDrafts
                _noteDraftSavedAt.value = null
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                onDone(isNew)
                _noteEditorState.value = null
            } finally {
                noteSaveInProgress = false
            }
        }
    }

    fun discardAndCloseNoteEditor() {
        val form = _noteEditorState.value
        noteDraftSaveJob?.cancel()
        _noteDraftSavedAt.value = null
        _noteEditorState.value = null
        if (form != null) {
            viewModelScope.launch(NonCancellable + Dispatchers.IO) {
                val bundle = draftStorage.clearNoteDraft(form.targetKey)
                _noteDrafts.value = bundle.noteDrafts
            }
        }
    }

    fun closeNoteEditorWithoutChanges() {
        noteDraftSaveJob?.cancel()
        _noteDraftSavedAt.value = null
        _noteEditorState.value = null
    }

    fun openNewCommandEditor(categoryId: String = "", prefilledCommand: String = "") {
        val targetKey = DraftStorage.KEY_NEW
        val normalizedPrefill = com.example.ui.components.normalizeSelectedCommandText(prefilledCommand)
        val existingDraft = if (normalizedPrefill.isNotBlank()) {
            null
        } else {
            _commandDrafts.value[targetKey] ?: draftStorage.getCommandDraft(targetKey)
        }
        val categories = uiState.value.allCategoriesRaw
        _commandDraftSavedAt.value = null
        _commandEditorState.value = CommandEditorFormState.fromCommand(
            editingCommand = null,
            initialCategoryId = categoryId,
            categories = categories,
            recoveryDraft = existingDraft,
            prefilledCommand = normalizedPrefill
        )
    }

    fun openEditCommandEditor(cmd: CommandItemEntity) {
        val targetKey = DraftStorage.editKey(cmd.id)
        val existingDraft = _commandDrafts.value[targetKey] ?: draftStorage.getCommandDraft(targetKey)
        val categories = uiState.value.allCategoriesRaw
        _commandDraftSavedAt.value = null
        _commandEditorState.value = CommandEditorFormState.fromCommand(
            editingCommand = cmd,
            initialCategoryId = cmd.categoryId,
            categories = categories,
            recoveryDraft = existingDraft
        )
    }

    fun openCommandEditorFromDraft(
        draft: CommandDraftDto,
        existingCommands: List<CommandItemEntity>,
        categories: List<CommandCategoryEntity>
    ) {
        val cmd = draft.editingCommandId?.let { id -> existingCommands.find { it.id == id } }
        val base = CommandEditorFormState.fromCommand(
            editingCommand = cmd,
            initialCategoryId = draft.selectedCategoryId,
            categories = categories,
            recoveryDraft = null
        )
        _commandDraftSavedAt.value = draft.updatedAt.takeIf { it > 0L }
        _commandEditorState.value = base.withRestoredDraft(draft, categories)
    }

    fun restoreLatestCommandDraftIfEditorMissing(): Boolean {
        if (_commandEditorState.value != null) return true
        val latest = _commandDrafts.value.values.maxByOrNull { it.updatedAt }
            ?: draftStorage.getLatestCommandDraft()
            ?: return false
        openCommandEditorFromDraft(latest, uiState.value.allCommands, uiState.value.allCategoriesRaw)
        return true
    }

    fun restoreCommandRecoveryDraft() {
        val current = _commandEditorState.value ?: return
        val draft = current.availableRecoveryDraft ?: return
        _commandEditorState.value = current.withRestoredDraft(draft, uiState.value.allCategoriesRaw)
        _commandDraftSavedAt.value = draft.updatedAt.takeIf { it > 0L }
    }

    fun dismissCommandRecoveryDraft() {
        val current = _commandEditorState.value ?: return
        val targetKey = current.targetKey
        _commandEditorState.value = current.copy(availableRecoveryDraft = null)
        viewModelScope.launch(Dispatchers.IO) {
            val bundle = draftStorage.clearCommandDraft(targetKey, deletePendingAttachmentFiles = true)
            _commandDrafts.value = bundle.commandDrafts
        }
    }

    fun dismissSavedCommandDraft(targetKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val bundle = draftStorage.clearCommandDraft(targetKey, deletePendingAttachmentFiles = true)
            _commandDrafts.value = bundle.commandDrafts
        }
    }

    fun updateCommandEditorForm(transform: (CommandEditorFormState) -> CommandEditorFormState) {
        val current = _commandEditorState.value ?: return
        val updated = transform(current)
        _commandEditorState.value = updated
        scheduleCommandAutoDraftSave(updated)
    }

    fun addPendingCommandAttachment(file: SavedAttachmentFile) {
        updateCommandEditorForm { it.copy(pendingFiles = it.pendingFiles + file) }
    }

    fun removeCommandAttachmentInEditor(attachmentId: String) {
        val current = _commandEditorState.value ?: return
        val pendingMatch = current.pendingFiles.find { it.id == attachmentId }
        if (pendingMatch != null) {
            AttachmentStorage.deleteLocalFile(pendingMatch.localPath)
            updateCommandEditorForm { state ->
                state.copy(pendingFiles = state.pendingFiles.filterNot { it.id == attachmentId })
            }
        } else {
            updateCommandEditorForm { state ->
                state.copy(pendingDeleteAttachmentIds = state.pendingDeleteAttachmentIds + attachmentId)
            }
        }
    }

    private fun scheduleCommandAutoDraftSave(form: CommandEditorFormState) {
        commandDraftSaveJob?.cancel()
        if (!form.hasUnsavedChanges) return
        commandDraftSaveJob = viewModelScope.launch {
            delay(400L)
            persistCommandDraftNow(form)
        }
    }

    private suspend fun persistCommandDraftNow(form: CommandEditorFormState) {
        if (!form.hasUnsavedChanges) return
        val now = System.currentTimeMillis()
        val draft = form.toDraftDto(now)
        val bundle = withContext(NonCancellable + Dispatchers.IO) {
            draftStorage.saveCommandDraft(draft)
        }
        _commandDrafts.value = bundle.commandDrafts
        _commandDraftSavedAt.value = now
    }

    fun saveActiveCommand(
        categoryId: String,
        finalShell: String,
        onDone: (isNew: Boolean) -> Unit
    ) {
        if (commandSaveInProgress) return
        val form = _commandEditorState.value ?: return
        commandSaveInProgress = true
        commandDraftSaveJob?.cancel()
        val isNew = form.editingCommandId == null
        val targetKey = form.targetKey
        val deleteIds = form.pendingDeleteAttachmentIds.toList()
        val pendingFiles = form.pendingFiles.toList()
        viewModelScope.launch {
            try {
                val savedId = repository.saveCommand(
                    existingId = form.editingCommandId,
                    categoryId = categoryId,
                    titleFa = form.titleFa,
                    command = form.command,
                    descriptionFa = form.descriptionFa,
                    notesFa = form.notesFa,
                    requiresAdmin = form.requiresAdmin,
                    shellType = finalShell
                )
                pendingFiles.forEach { file ->
                    repository.saveAttachment(savedId, file)
                }
                deleteIds.forEach { attId ->
                    repository.deleteAttachment(attId)
                }
                val bundle = withContext(NonCancellable + Dispatchers.IO) {
                    draftStorage.clearCommandDraft(targetKey, deletePendingAttachmentFiles = false)
                }
                _commandDrafts.value = bundle.commandDrafts
                _commandDraftSavedAt.value = null
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                onDone(isNew)
                _commandEditorState.value = null
            } finally {
                commandSaveInProgress = false
            }
        }
    }

    fun discardAndCloseCommandEditor() {
        val form = _commandEditorState.value
        commandDraftSaveJob?.cancel()
        _commandDraftSavedAt.value = null
        _commandEditorState.value = null
        if (form != null) {
            form.pendingFiles.forEach { AttachmentStorage.deleteLocalFile(it.localPath) }
            viewModelScope.launch(NonCancellable + Dispatchers.IO) {
                val bundle = draftStorage.clearCommandDraft(form.targetKey, deletePendingAttachmentFiles = true)
                _commandDrafts.value = bundle.commandDrafts
            }
        }
    }

    fun closeCommandEditorWithoutChanges() {
        commandDraftSaveJob?.cancel()
        _commandDraftSavedAt.value = null
        _commandEditorState.value = null
    }

    fun flushPendingDraftsNow() {
        val noteForm = _noteEditorState.value
        val commandForm = _commandEditorState.value
        noteDraftSaveJob?.cancel()
        commandDraftSaveJob?.cancel()
        if (noteForm == null && commandForm == null) return
        viewModelScope.launch(NonCancellable + Dispatchers.IO) {
            if (noteForm != null && noteForm.hasUnsavedChanges) {
                val now = System.currentTimeMillis()
                val bundle = draftStorage.saveNoteDraft(noteForm.toDraftDto(now))
                _noteDrafts.value = bundle.noteDrafts
                _noteDraftSavedAt.value = now
            }
            if (commandForm != null && commandForm.hasUnsavedChanges) {
                val now = System.currentTimeMillis()
                val bundle = draftStorage.saveCommandDraft(commandForm.toDraftDto(now))
                _commandDrafts.value = bundle.commandDrafts
                _commandDraftSavedAt.value = now
            }
        }
    }

    override fun onCleared() {
        bulkPingJob?.cancel()
        super.onCleared()
    }
    // endregion
}

package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ContractRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.ContractAttachmentCodec
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.ContractAttachmentStorage
import com.example.data.local.ContractEntity
import com.example.data.local.PersianCalendarUtils
import com.example.data.worker.ContractNotificationScheduler
import com.example.widget.ITToolkitWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class ContractUrgencyLevel(val labelFa: String) {
    EXPIRED("منقضی‌شده"),
    CRITICAL_RED("بحرانی (کمتر از ۷ روز)"),
    WARNING_ORANGE("نزدیک به سررسید"),
    CAUTION_YELLOW("در آستانه بررسی"),
    SAFE_GREEN("زمان باقیمانده مناسب")
}

enum class ContractFilterChip(val labelFa: String) {
    ALL("همه"),
    URGENT("منقضی و نزدیک"),
    CAUTION("متوسط"),
    SAFE("زمان زیاد")
}

data class ContractDisplayItem(
    val contract: ContractEntity,
    val remainingDays: Int,
    val urgency: ContractUrgencyLevel,
    val startJalaliNumeric: String,
    val endJalaliNumeric: String,
    val endJalaliReadable: String,
    val remainingLabelFa: String,
    val progressSafetyFraction: Float, // 0f = expired/critical (red), 1f = 365+ days left (green)
    val attachments: List<ContractAttachmentItem> = ContractAttachmentCodec.decode(contract.attachmentsJson)
)

data class ContractSummaryCounters(
    val totalCount: Int = 0,
    val expiredCount: Int = 0,
    val expiringSoonCount: Int = 0,
    val cautionCount: Int = 0,
    val safeCount: Int = 0
)

data class ContractEditorFormState(
    val editingContractId: String? = null,
    val title: String = "",
    val partyOrVendor: String = "",
    val category: String = "",
    val contractCode: String = "",
    val startDateMillis: Long,
    val endDateMillis: Long,
    val reminderDaysBefore: Int = 30,
    val reminderDaysText: String = reminderDaysBefore.toString(),
    val autoNotify: Boolean = true,
    val notes: String = "",
    val attachments: List<ContractAttachmentItem> = emptyList(),
    val initialTitle: String = "",
    val initialPartyOrVendor: String = "",
    val initialCategory: String = "",
    val initialContractCode: String = "",
    val initialStartDateMillis: Long,
    val initialEndDateMillis: Long,
    val initialReminderDaysBefore: Int = 30,
    val initialAutoNotify: Boolean = true,
    val initialNotes: String = "",
    val initialAttachments: List<ContractAttachmentItem> = emptyList()
) {
    val isEditing: Boolean get() = editingContractId != null

    val hasUnsavedChanges: Boolean
        get() = if (isEditing) {
            title != initialTitle ||
                partyOrVendor != initialPartyOrVendor ||
                category != initialCategory ||
                contractCode != initialContractCode ||
                startDateMillis != initialStartDateMillis ||
                endDateMillis != initialEndDateMillis ||
                reminderDaysText != initialReminderDaysBefore.toString() ||
                autoNotify != initialAutoNotify ||
                notes != initialNotes ||
                attachments != initialAttachments
        } else {
            title.isNotBlank() ||
                partyOrVendor.isNotBlank() ||
                category.isNotBlank() ||
                contractCode.isNotBlank() ||
                notes.isNotBlank() ||
                attachments.isNotEmpty() ||
                startDateMillis != initialStartDateMillis ||
                endDateMillis != initialEndDateMillis ||
                reminderDaysText != initialReminderDaysBefore.toString() ||
                !autoNotify
        }

    companion object {
        fun fromContract(
            contract: ContractEntity?,
            nowMillis: Long = System.currentTimeMillis()
        ): ContractEditorFormState {
            val defaultStart = PersianCalendarUtils.todayStartOfDayMillis(nowMillis)
            val defaultEnd = PersianCalendarUtils.addOneJalaliYearToMillis(defaultStart)
            return if (contract == null) {
                ContractEditorFormState(
                    startDateMillis = defaultStart,
                    endDateMillis = defaultEnd,
                    initialStartDateMillis = defaultStart,
                    initialEndDateMillis = defaultEnd
                )
            } else {
                val decodedAttachments = ContractAttachmentCodec.decode(contract.attachmentsJson)
                ContractEditorFormState(
                    editingContractId = contract.id,
                    title = contract.title,
                    partyOrVendor = contract.partyOrVendor,
                    category = contract.category,
                    contractCode = contract.contractCode,
                    startDateMillis = contract.startDateMillis,
                    endDateMillis = contract.endDateMillis,
                    reminderDaysBefore = contract.reminderDaysBefore,
                    reminderDaysText = contract.reminderDaysBefore.toString(),
                    autoNotify = contract.autoNotify,
                    notes = contract.notes,
                    attachments = decodedAttachments,
                    initialTitle = contract.title,
                    initialPartyOrVendor = contract.partyOrVendor,
                    initialCategory = contract.category,
                    initialContractCode = contract.contractCode,
                    initialStartDateMillis = contract.startDateMillis,
                    initialEndDateMillis = contract.endDateMillis,
                    initialReminderDaysBefore = contract.reminderDaysBefore,
                    initialAutoNotify = contract.autoNotify,
                    initialNotes = contract.notes,
                    initialAttachments = decodedAttachments
                )
            }
        }
    }
}

data class ContractFormValidation(
    val titleError: String? = null,
    val dateError: String? = null,
    val reminderError: String? = null
) {
    val firstError: String? get() = titleError ?: dateError ?: reminderError
    val isValid: Boolean get() = firstError == null
}

data class ContractsUiState(
    val allItemsSorted: List<ContractDisplayItem> = emptyList(),
    val visibleItems: List<ContractDisplayItem> = emptyList(),
    val summary: ContractSummaryCounters = ContractSummaryCounters(),
    val availableCategories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedFilterChip: ContractFilterChip = ContractFilterChip.ALL,
    val selectedCategoryFilter: String = "",
    val editorForm: ContractEditorFormState? = null,
    val isPickingAttachment: Boolean = false,
    val isSaving: Boolean = false,
    val isLoading: Boolean = true
)

object ContractPriorityEngine {
    val presetCategories = listOf(
        "پشتیبانی شبکه و سرور",
        "دامنه و هاستینگ",
        "لایسنس نرم‌افزار",
        "اینترنت و ارتباطات",
        "گارانتی سخت‌افزار",
        "سایر قراردادها"
    )

    fun urgencyForRemainingDays(remainingDays: Int): ContractUrgencyLevel = when {
        remainingDays < 0 -> ContractUrgencyLevel.EXPIRED
        remainingDays <= 7 -> ContractUrgencyLevel.CRITICAL_RED
        remainingDays <= 30 -> ContractUrgencyLevel.WARNING_ORANGE
        remainingDays <= 90 -> ContractUrgencyLevel.CAUTION_YELLOW
        else -> ContractUrgencyLevel.SAFE_GREEN
    }

    fun toSortedDisplayItems(
        contracts: List<ContractEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ContractDisplayItem> {
        return contracts
            .map { entity ->
                val remaining = PersianCalendarUtils.daysUntil(entity.endDateMillis, nowMillis)
                val urgency = urgencyForRemainingDays(remaining)
                val progress = (remaining.coerceIn(0, 365) / 365f)
                ContractDisplayItem(
                    contract = entity,
                    remainingDays = remaining,
                    urgency = urgency,
                    startJalaliNumeric = PersianCalendarUtils.formatJalaliNumeric(entity.startDateMillis),
                    endJalaliNumeric = PersianCalendarUtils.formatJalaliNumeric(entity.endDateMillis),
                    endJalaliReadable = PersianCalendarUtils.formatJalaliReadable(entity.endDateMillis),
                    remainingLabelFa = PersianCalendarUtils.formatRemainingDaysFa(remaining),
                    progressSafetyFraction = progress,
                    attachments = ContractAttachmentCodec.decode(entity.attachmentsJson)
                )
            }
            // Default priority sorting: least remaining time (expired & nearest expiration) at top.
            .sortedWith(
                compareBy<ContractDisplayItem> { it.remainingDays }
                    .thenBy { it.contract.endDateMillis }
                    .thenByDescending { it.contract.updatedAt }
                    .thenBy { it.contract.title }
            )
    }

    fun computeSummary(items: List<ContractDisplayItem>): ContractSummaryCounters {
        return ContractSummaryCounters(
            totalCount = items.size,
            expiredCount = items.count { it.remainingDays < 0 },
            expiringSoonCount = items.count { it.remainingDays in 0..30 },
            cautionCount = items.count { it.remainingDays in 31..90 },
            safeCount = items.count { it.remainingDays > 90 }
        )
    }

    fun validateForm(form: ContractEditorFormState): ContractFormValidation {
        val titleError = if (form.title.trim().isEmpty()) {
            "عنوان قرارداد نمی‌تواند خالی باشد. لطفاً عنوان را وارد کنید."
        } else {
            null
        }
        val dateError = if (PersianCalendarUtils.daysUntil(form.endDateMillis, form.startDateMillis) < 0) {
            "تاریخ اتمام قرارداد نمی‌تواند قبل از تاریخ شروع باشد."
        } else {
            null
        }
        val reminderError = if (form.autoNotify) {
            val parsed = form.reminderDaysText.trim().toIntOrNull()
            when {
                parsed == null -> "تعداد روز یادآوری را به‌صورت عدد معتبر وارد کنید."
                parsed !in 0..365 -> "تعداد روز یادآوری باید بین ۰ تا ۳۶۵ روز باشد."
                else -> null
            }
        } else {
            null
        }
        return ContractFormValidation(
            titleError = titleError,
            dateError = dateError,
            reminderError = reminderError
        )
    }
}

class ContractViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AppPreferences(application)
    private val repository = ContractRepository(
        AppDatabase.getInstance(application).commandDao(),
        preferences,
        application
    )

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedFilterFlow = MutableStateFlow(ContractFilterChip.ALL)
    private val selectedCategoryFlow = MutableStateFlow("")
    private val editorFormFlow = MutableStateFlow<ContractEditorFormState?>(null)
    private val isPickingAttachmentFlow = MutableStateFlow(false)
    private val isSavingFlow = MutableStateFlow(false)
    private val refreshTickFlow = MutableStateFlow(System.currentTimeMillis())

    init {
        ContractNotificationScheduler.ensurePeriodicScheduled(application)
    }

    val uiState: StateFlow<ContractsUiState> = combine(
        repository.observeAllContracts(),
        searchQueryFlow,
        selectedFilterFlow,
        selectedCategoryFlow,
        editorFormFlow,
        isPickingAttachmentFlow,
        isSavingFlow,
        refreshTickFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val rawContracts = values[0] as List<ContractEntity>
        val query = (values[1] as String).trim()
        val filterChip = values[2] as ContractFilterChip
        val categoryFilter = values[3] as String
        val editor = values[4] as ContractEditorFormState?
        val pickingAttachment = values[5] as Boolean
        val saving = values[6] as Boolean
        val nowMillis = values[7] as Long

        val sortedAll = ContractPriorityEngine.toSortedDisplayItems(rawContracts, nowMillis)
        val summary = ContractPriorityEngine.computeSummary(sortedAll)
        val categories = sortedAll
            .map { it.contract.category.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val filtered = sortedAll.filter { item ->
            val matchesFilter = when (filterChip) {
                ContractFilterChip.ALL -> true
                ContractFilterChip.URGENT -> item.remainingDays <= 30
                ContractFilterChip.CAUTION -> item.remainingDays in 31..90
                ContractFilterChip.SAFE -> item.remainingDays > 90
            }
            val matchesCategory = categoryFilter.isBlank() ||
                item.contract.category.equals(categoryFilter, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                item.contract.title.contains(query, ignoreCase = true) ||
                item.contract.partyOrVendor.contains(query, ignoreCase = true) ||
                item.contract.category.contains(query, ignoreCase = true) ||
                item.contract.contractCode.contains(query, ignoreCase = true) ||
                item.endJalaliNumeric.contains(query, ignoreCase = true) ||
                item.contract.notes.contains(query, ignoreCase = true) ||
                item.attachments.any { it.displayName.contains(query, ignoreCase = true) }
            matchesFilter && matchesCategory && matchesQuery
        }

        ContractsUiState(
            allItemsSorted = sortedAll,
            visibleItems = filtered,
            summary = summary,
            availableCategories = categories,
            searchQuery = values[1] as String,
            selectedFilterChip = filterChip,
            selectedCategoryFilter = categoryFilter,
            editorForm = editor,
            isPickingAttachment = pickingAttachment,
            isSaving = saving,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ContractsUiState()
    )

    fun refreshNow() {
        refreshTickFlow.value = System.currentTimeMillis()
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectFilterChip(chip: ContractFilterChip) {
        selectedFilterFlow.value = chip
    }

    fun selectCategoryFilter(category: String) {
        selectedCategoryFlow.value = if (selectedCategoryFlow.value == category) "" else category
    }

    fun clearFiltersForDeepLink() {
        searchQueryFlow.value = ""
        selectedFilterFlow.value = ContractFilterChip.ALL
        selectedCategoryFlow.value = ""
    }

    fun openNewContractEditor() {
        editorFormFlow.value = ContractEditorFormState.fromContract(null, System.currentTimeMillis())
    }

    fun openEditContractEditor(contract: ContractEntity) {
        editorFormFlow.value = ContractEditorFormState.fromContract(contract, System.currentTimeMillis())
    }

    fun updateEditorForm(transform: (ContractEditorFormState) -> ContractEditorFormState) {
        editorFormFlow.update { current -> current?.let(transform) }
    }

    fun closeEditor() {
        editorFormFlow.value = null
    }

    fun discardAndCloseEditor() {
        val current = editorFormFlow.value
        editorFormFlow.value = null
        if (current != null) {
            val initialIds = current.initialAttachments.map { it.id }.toSet()
            val stagedUnsaved = current.attachments.filter { it.id !in initialIds }
            if (stagedUnsaved.isNotEmpty()) {
                ContractAttachmentStorage.deleteAttachmentFiles(getApplication(), stagedUnsaved)
            }
        }
    }

    fun importAttachmentsFromUris(
        uris: List<Uri>,
        onComplete: (addedCount: Int, errorMessage: String?) -> Unit = { _, _ -> }
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isPickingAttachmentFlow.value = true
            val copied = mutableListOf<ContractAttachmentItem>()
            var firstError: String? = null
            try {
                for (uri in uris) {
                    val res = ContractAttachmentStorage.copyUriToInternalStorage(getApplication(), uri)
                    res.onSuccess { copied.add(it) }
                        .onFailure { err ->
                            if (firstError == null) {
                                firstError = err.localizedMessage ?: "خطا در کپی فایل انتخاب‌شده"
                            }
                        }
                }
                if (copied.isNotEmpty()) {
                    var attachedToForm = false
                    editorFormFlow.update { current ->
                        if (current != null) {
                            attachedToForm = true
                            current.copy(attachments = current.attachments + copied)
                        } else {
                            null
                        }
                    }
                    if (!attachedToForm) {
                        ContractAttachmentStorage.deleteAttachmentFiles(getApplication(), copied)
                    }
                }
            } finally {
                isPickingAttachmentFlow.value = false
            }
            onComplete(copied.size, firstError)
        }
    }

    fun importCapturedCameraFile(
        tempFile: File,
        onComplete: (Result<ContractAttachmentItem>) -> Unit = {}
    ) {
        viewModelScope.launch {
            isPickingAttachmentFlow.value = true
            try {
                val res = ContractAttachmentStorage.importCapturedCameraFile(getApplication(), tempFile)
                res.onSuccess { item ->
                    var attachedToForm = false
                    editorFormFlow.update { current ->
                        if (current != null) {
                            attachedToForm = true
                            current.copy(attachments = current.attachments + item)
                        } else {
                            null
                        }
                    }
                    if (!attachedToForm) {
                        ContractAttachmentStorage.deleteAttachmentFile(getApplication(), item)
                    }
                }
                onComplete(res)
            } finally {
                isPickingAttachmentFlow.value = false
            }
        }
    }

    fun removeEditorAttachment(attachmentId: String) {
        var removedItem: ContractAttachmentItem? = null
        var shouldDeleteImmediately = false
        editorFormFlow.update { current ->
            if (current == null) return@update null
            val target = current.attachments.firstOrNull { it.id == attachmentId } ?: return@update current
            removedItem = target
            shouldDeleteImmediately = current.initialAttachments.none { it.id == target.id }
            current.copy(attachments = current.attachments.filterNot { it.id == attachmentId })
        }
        val toDelete = removedItem
        if (toDelete != null && shouldDeleteImmediately) {
            ContractAttachmentStorage.deleteAttachmentFile(getApplication(), toDelete)
        }
    }

    fun removeAttachmentFromSavedContract(
        contractId: String,
        attachmentId: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val updated = repository.removeAttachmentFromContract(
                contractId = contractId,
                attachmentId = attachmentId,
                nowMillis = now
            )
            if (updated != null) {
                refreshTickFlow.value = now
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }
            onComplete(updated != null)
        }
    }

    fun saveActiveContract(onResult: (Result<Boolean>) -> Unit) {
        if (isSavingFlow.value) return
        val form = editorFormFlow.value ?: return
        val validation = ContractPriorityEngine.validateForm(form)
        validation.firstError?.let { msg ->
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        val cleanTitle = form.title.trim()
        val reminderDays = if (form.autoNotify) {
            form.reminderDaysText.trim().toIntOrNull()?.coerceIn(0, 365) ?: 30
        } else {
            form.reminderDaysBefore.coerceIn(0, 365)
        }
        isSavingFlow.value = true
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val existing = form.editingContractId?.let { repository.getContractById(it) }
                val encodedAttachments = ContractAttachmentCodec.encode(form.attachments)
                val entity = ContractEntity(
                    id = existing?.id ?: "contract_${UUID.randomUUID()}",
                    title = cleanTitle,
                    partyOrVendor = form.partyOrVendor.trim(),
                    category = form.category.trim(),
                    contractCode = form.contractCode.trim(),
                    startDateMillis = form.startDateMillis,
                    endDateMillis = form.endDateMillis,
                    reminderDaysBefore = reminderDays,
                    autoNotify = form.autoNotify,
                    notes = form.notes.trim(),
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    attachmentsJson = encodedAttachments
                )
                repository.upsertContract(entity)
                preferences.markSelectiveSyncChangesPending(true)
                refreshTickFlow.value = now
                editorFormFlow.value = null
                ContractNotificationScheduler.triggerImmediateCheck(getApplication())
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                onResult(Result.success(existing == null))
            } catch (t: Throwable) {
                onResult(
                    Result.failure(
                        IllegalStateException(
                            "خطا در ذخیره‌سازی قرارداد در دیتابیس. لطفاً دوباره تلاش کنید.",
                            t
                        )
                    )
                )
            } finally {
                isSavingFlow.value = false
            }
        }
    }

    fun renewContractOneYear(
        contractId: String,
        onComplete: (ContractEntity?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val updated = repository.renewContractOneYear(contractId, now)
            refreshTickFlow.value = now
            if (updated != null) {
                preferences.markSelectiveSyncChangesPending(true)
                ContractNotificationScheduler.triggerImmediateCheck(getApplication())
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }
            onComplete(updated)
        }
    }

    fun deleteContract(contractId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteContract(contractId)
            preferences.markSelectiveSyncChangesPending(true)
            refreshTickFlow.value = System.currentTimeMillis()
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            onComplete()
        }
    }
}

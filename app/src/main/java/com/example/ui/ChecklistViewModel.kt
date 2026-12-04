package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChecklistRepository
import com.example.data.ChecklistWithSteps
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.ChecklistAttachmentCodec
import com.example.data.local.ChecklistAttachmentItem
import com.example.data.local.ChecklistAttachmentStorage
import com.example.widget.ITToolkitWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EditableChecklistStep(
    val id: String?,
    val title: String,
    val isCompleted: Boolean
)

data class ChecklistEditorFormState(
    val editingId: String? = null,
    val title: String = "",
    val category: String = "عیب‌یابی شبکه",
    val description: String = "",
    val steps: List<EditableChecklistStep> = listOf(EditableChecklistStep(null, "", false)),
    val attachments: List<ChecklistAttachmentItem> = emptyList(),
    val initialTitle: String = "",
    val initialCategory: String = "عیب‌یابی شبکه",
    val initialDescription: String = "",
    val initialSteps: List<EditableChecklistStep> = listOf(EditableChecklistStep(null, "", false)),
    val initialAttachments: List<ChecklistAttachmentItem> = emptyList(),
    val validationError: String? = null
) {
    val isEditing: Boolean get() = editingId != null

    val hasUnsavedChanges: Boolean
        get() = title != initialTitle ||
            category != initialCategory ||
            description != initialDescription ||
            steps != initialSteps ||
            attachments != initialAttachments

    companion object {
        val DEFAULT_CATEGORIES = listOf(
            "عیب‌یابی شبکه",
            "راه‌اندازی سرور",
            "پذیرش همکار جدید",
            "امنیت و بکاپ",
            "نگهداری دوره‌ای",
            "سایر"
        )

        fun createNew(): ChecklistEditorFormState {
            val starterSteps = listOf(EditableChecklistStep(null, "", false))
            return ChecklistEditorFormState(
                steps = starterSteps,
                initialSteps = starterSteps
            )
        }

        fun fromChecklist(item: ChecklistWithSteps): ChecklistEditorFormState {
            val mappedSteps = if (item.steps.isEmpty()) {
                listOf(EditableChecklistStep(null, "", false))
            } else {
                item.steps.map { EditableChecklistStep(it.id, it.title, it.isCompleted) }
            }
            val decodedAttachments = item.attachments
            return ChecklistEditorFormState(
                editingId = item.checklist.id,
                title = item.checklist.title,
                category = item.checklist.category.ifBlank { "عیب‌یابی شبکه" },
                description = item.checklist.description,
                steps = mappedSteps,
                attachments = decodedAttachments,
                initialTitle = item.checklist.title,
                initialCategory = item.checklist.category.ifBlank { "عیب‌یابی شبکه" },
                initialDescription = item.checklist.description,
                initialSteps = mappedSteps,
                initialAttachments = decodedAttachments
            )
        }
    }
}

data class ChecklistsUiState(
    val items: List<ChecklistWithSteps> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "همه",
    val editorForm: ChecklistEditorFormState? = null,
    val isPickingAttachment: Boolean = false,
    val isSaving: Boolean = false
) {
    val availableCategories: List<String>
        get() = buildList {
            add("همه")
            val fromDb = items.map { it.checklist.category.trim() }.filter { it.isNotEmpty() }
            addAll((ChecklistEditorFormState.DEFAULT_CATEGORIES + fromDb).distinct())
        }

    val filteredItems: List<ChecklistWithSteps>
        get() {
            val tokens = searchQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return items.filter { item ->
                val matchesCat = selectedCategory == "همه" ||
                    item.checklist.category.equals(selectedCategory, ignoreCase = true)
                val matchesQuery = if (tokens.isEmpty()) {
                    true
                } else {
                    val searchable = buildString {
                        append(item.checklist.title).append(' ')
                        append(item.checklist.category).append(' ')
                        append(item.checklist.description).append(' ')
                        item.steps.forEach { append(it.title).append(' ') }
                        item.attachments.forEach { append(it.displayName).append(' ') }
                    }
                    tokens.all { t -> searchable.contains(t, ignoreCase = true) }
                }
                matchesCat && matchesQuery
            }
        }
}

class ChecklistViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).commandDao()
    private val preferences = AppPreferences(application)
    private val repository = ChecklistRepository(dao, preferences, application)

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow("همه")
    private val _editorForm = MutableStateFlow<ChecklistEditorFormState?>(null)
    private val _isPickingAttachment = MutableStateFlow(false)
    private val _isSaving = MutableStateFlow(false)

    val uiState: StateFlow<ChecklistsUiState> = combine(
        repository.allChecklistsFlow,
        repository.allStepsFlow,
        _searchQuery,
        _selectedCategory,
        _editorForm,
        _isPickingAttachment,
        _isSaving
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val checklists = values[0] as List<com.example.data.local.ChecklistEntity>
        @Suppress("UNCHECKED_CAST")
        val steps = values[1] as List<com.example.data.local.ChecklistStepEntity>
        val query = values[2] as String
        val category = values[3] as String
        val editor = values[4] as ChecklistEditorFormState?
        val pickingAttachment = values[5] as Boolean
        val saving = values[6] as Boolean

        val stepsByChecklist = steps.groupBy { it.checklistId }
        val combined = checklists.map { chk ->
            ChecklistWithSteps(
                checklist = chk,
                steps = stepsByChecklist[chk.id].orEmpty().sortedBy { it.sortOrder },
                attachments = ChecklistAttachmentCodec.decode(chk.attachmentsJson)
            )
        }

        ChecklistsUiState(
            items = combined,
            searchQuery = query,
            selectedCategory = category,
            editorForm = editor,
            isPickingAttachment = pickingAttachment,
            isSaving = saving
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChecklistsUiState()
    )

    init {
        viewModelScope.launch {
            val settings = preferences.settingsFlow.first()
            if (!settings.checklistsStarterSeeded) {
                repository.seedStarterRunbooksIfEmpty()
                preferences.markChecklistsStarterSeeded()
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun openNewChecklistEditor() {
        _editorForm.value = ChecklistEditorFormState.createNew()
    }

    fun openEditChecklistEditor(item: ChecklistWithSteps) {
        _editorForm.value = ChecklistEditorFormState.fromChecklist(item)
    }

    fun updateEditorForm(transform: (ChecklistEditorFormState) -> ChecklistEditorFormState) {
        val current = _editorForm.value ?: return
        _editorForm.value = transform(current).copy(validationError = null)
    }

    fun importAttachmentsFromUris(
        uris: List<Uri>,
        onError: (String) -> Unit
    ) {
        if (uris.isEmpty() || _editorForm.value == null || _isPickingAttachment.value) return
        _isPickingAttachment.value = true
        viewModelScope.launch {
            try {
                val copiedItems = mutableListOf<ChecklistAttachmentItem>()
                var firstError: String? = null
                uris.forEach { uri ->
                    ChecklistAttachmentStorage.copyUriToInternalStorage(getApplication(), uri)
                        .onSuccess { copied -> copiedItems.add(copied) }
                        .onFailure { err ->
                            if (firstError == null) {
                                firstError = err.localizedMessage ?: "خطا در افزودن فایل ضمیمه."
                            }
                        }
                }
                val current = _editorForm.value
                if (current == null) {
                    ChecklistAttachmentStorage.deleteAttachmentFiles(getApplication(), copiedItems)
                } else if (copiedItems.isNotEmpty()) {
                    _editorForm.value = current.copy(
                        attachments = current.attachments + copiedItems,
                        validationError = null
                    )
                }
                firstError?.let(onError)
            } finally {
                _isPickingAttachment.value = false
            }
        }
    }

    fun removeEditorAttachment(attachmentId: String) {
        val current = _editorForm.value ?: return
        val target = current.attachments.find { it.id == attachmentId } ?: return
        _editorForm.value = current.copy(
            attachments = current.attachments.filterNot { it.id == attachmentId },
            validationError = null
        )
        val isUnsavedNewFile = current.initialAttachments.none { it.id == attachmentId }
        if (isUnsavedNewFile) {
            ChecklistAttachmentStorage.deleteAttachmentFile(getApplication(), target)
        }
    }

    fun discardAndCloseEditor() {
        val current = _editorForm.value
        _editorForm.value = null
        _isSaving.value = false
        if (current != null) {
            val initialIds = current.initialAttachments.map { it.id }.toSet()
            val unsavedStaged = current.attachments.filter { it.id !in initialIds }
            ChecklistAttachmentStorage.deleteAttachmentFiles(getApplication(), unsavedStaged)
        }
    }

    fun closeEditor() {
        _editorForm.value = null
        _isSaving.value = false
    }

    fun saveActiveChecklist(onResult: (Result<Boolean>) -> Unit) {
        val form = _editorForm.value ?: return
        val cleanTitle = form.title.trim()
        val nonBlankSteps = form.steps.filter { it.title.isNotBlank() }

        when {
            cleanTitle.isEmpty() -> {
                _editorForm.value = form.copy(validationError = "عنوان چک‌لیست نمی‌تواند خالی باشد.")
                return
            }
            nonBlankSteps.isEmpty() -> {
                _editorForm.value = form.copy(validationError = "حداقل یک مرحله غیرخالی برای چک‌لیست وارد کنید.")
                return
            }
        }

        val isNew = !form.isEditing
        _isSaving.value = true
        viewModelScope.launch {
            val res = runCatching {
                repository.saveChecklistWithSteps(
                    existingId = form.editingId,
                    title = cleanTitle,
                    category = form.category.ifBlank { "عمومی" },
                    description = form.description,
                    stepItems = nonBlankSteps.map { it.id to (it.title to it.isCompleted) },
                    attachments = form.attachments
                )
            }
            _isSaving.value = false
            res.onSuccess {
                preferences.markSelectiveSyncChangesPending(true)
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                _editorForm.value = null
                onResult(Result.success(isNew))
            }.onFailure { err ->
                _editorForm.value = form.copy(
                    validationError = err.localizedMessage ?: "خطا در ذخیره چک‌لیست"
                )
                onResult(Result.failure(err))
            }
        }
    }

    fun toggleStep(stepId: String, isCompleted: Boolean) {
        viewModelScope.launch {
            repository.toggleStepCompleted(stepId, isCompleted)
            preferences.markSelectiveSyncChangesPending(true)
        }
    }

    fun resetChecklistSteps(checklistId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resetSteps(checklistId)
            preferences.markSelectiveSyncChangesPending(true)
            onDone()
        }
    }

    fun deleteChecklist(checklistId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteChecklist(checklistId)
            preferences.markSelectiveSyncChangesPending(true)
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            onDone()
        }
    }
}

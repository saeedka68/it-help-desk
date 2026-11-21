package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TopologyRepository
import com.example.data.local.AppDatabase
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class TopologyTypeFilter(val labelFa: String) {
    ALL("همه"),
    IMAGE("تصویر"),
    PDF("PDF")
}

data class TopologyEditorFormState(
    val editingId: String? = null,
    val title: String = "",
    val category: String = "",
    val description: String = "",
    val filePath: String = "",
    val fileType: String = "",
    val pickedFileName: String = "",
    val pickedFileSizeBytes: Long = 0L,
    val newlyCopiedTempPaths: List<String> = emptyList(),
    val initialTitle: String = "",
    val initialCategory: String = "",
    val initialDescription: String = "",
    val initialFilePath: String = "",
    val initialFileType: String = ""
) {
    val isEditing: Boolean get() = editingId != null

    val hasUnsavedChanges: Boolean
        get() = if (isEditing) {
            title != initialTitle ||
                category != initialCategory ||
                description != initialDescription ||
                filePath != initialFilePath ||
                fileType != initialFileType
        } else {
            title.isNotBlank() ||
                category.isNotBlank() ||
                description.isNotBlank() ||
                filePath.isNotBlank()
        }

    companion object {
        fun fromEntity(map: TopologyMapEntity?): TopologyEditorFormState {
            return if (map == null) {
                TopologyEditorFormState()
            } else {
                val file = File(map.filePath)
                TopologyEditorFormState(
                    editingId = map.id,
                    title = map.title,
                    category = map.category,
                    description = map.description,
                    filePath = map.filePath,
                    fileType = map.fileType,
                    pickedFileName = file.name.substringAfter('_', file.name),
                    pickedFileSizeBytes = if (file.exists()) file.length() else 0L,
                    initialTitle = map.title,
                    initialCategory = map.category,
                    initialDescription = map.description,
                    initialFilePath = map.filePath,
                    initialFileType = map.fileType
                )
            }
        }
    }
}

data class TopologyFormValidation(
    val titleError: String? = null,
    val fileError: String? = null
) {
    val firstError: String? get() = titleError ?: fileError
    val isValid: Boolean get() = firstError == null
}

data class TopologyUiState(
    val allMaps: List<TopologyMapEntity> = emptyList(),
    val visibleMaps: List<TopologyMapEntity> = emptyList(),
    val availableCategories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryFilter: String = "",
    val selectedTypeFilter: TopologyTypeFilter = TopologyTypeFilter.ALL,
    val editorForm: TopologyEditorFormState? = null,
    val isPickingFile: Boolean = false,
    val isSaving: Boolean = false,
    val isLoading: Boolean = true
)

object TopologyValidator {
    val presetCategories = listOf(
        "توپولوژی فیزیکی",
        "توپولوژی منطقی/VLAN",
        "ارتباط شعب",
        "دیتاسنتر",
        "امنیت و فایروال",
        "سایر"
    )

    fun validateForm(form: TopologyEditorFormState): TopologyFormValidation {
        val titleError = if (form.title.trim().isEmpty()) {
            "عنوان نقشه توپولوژی نمی‌تواند خالی باشد."
        } else {
            null
        }
        val fileError = if (form.filePath.isBlank() || form.fileType.isBlank()) {
            "لطفاً یک فایل تصویری (PNG، JPG، WEBP) یا PDF برای نقشه انتخاب کنید."
        } else {
            null
        }
        return TopologyFormValidation(
            titleError = titleError,
            fileError = fileError
        )
    }
}

class TopologyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TopologyRepository(
        AppDatabase.getInstance(application).commandDao()
    )

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow("")
    private val selectedTypeFlow = MutableStateFlow(TopologyTypeFilter.ALL)
    private val editorFormFlow = MutableStateFlow<TopologyEditorFormState?>(null)
    private val isPickingFileFlow = MutableStateFlow(false)
    private val isSavingFlow = MutableStateFlow(false)

    val uiState: StateFlow<TopologyUiState> = combine(
        repository.observeAllTopologyMaps(),
        searchQueryFlow,
        selectedCategoryFlow,
        selectedTypeFlow,
        editorFormFlow,
        isPickingFileFlow,
        isSavingFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val maps = values[0] as List<TopologyMapEntity>
        val rawQuery = values[1] as String
        val query = rawQuery.trim()
        val catFilter = values[2] as String
        val typeFilter = values[3] as TopologyTypeFilter
        val editor = values[4] as TopologyEditorFormState?
        val picking = values[5] as Boolean
        val saving = values[6] as Boolean

        val categories = maps
            .map { it.category.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val filtered = maps.filter { item ->
            val matchesType = when (typeFilter) {
                TopologyTypeFilter.ALL -> true
                TopologyTypeFilter.IMAGE -> item.fileType.equals(TopologyMapEntity.FILE_TYPE_IMAGE, ignoreCase = true)
                TopologyTypeFilter.PDF -> item.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true)
            }
            val matchesCategory = catFilter.isBlank() ||
                item.category.equals(catFilter, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.category.contains(query, ignoreCase = true) ||
                item.description.contains(query, ignoreCase = true)
            matchesType && matchesCategory && matchesQuery
        }

        TopologyUiState(
            allMaps = maps,
            visibleMaps = filtered,
            availableCategories = categories,
            searchQuery = rawQuery,
            selectedCategoryFilter = catFilter,
            selectedTypeFilter = typeFilter,
            editorForm = editor,
            isPickingFile = picking,
            isSaving = saving,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TopologyUiState()
    )

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectCategoryFilter(category: String) {
        selectedCategoryFlow.value = if (selectedCategoryFlow.value == category) "" else category
    }

    fun selectTypeFilter(typeFilter: TopologyTypeFilter) {
        selectedTypeFlow.value = typeFilter
    }

    fun openNewTopologyEditor() {
        editorFormFlow.value = TopologyEditorFormState.fromEntity(null)
    }

    fun openEditTopologyEditor(map: TopologyMapEntity) {
        editorFormFlow.value = TopologyEditorFormState.fromEntity(map)
    }

    fun updateEditorForm(transform: (TopologyEditorFormState) -> TopologyEditorFormState) {
        editorFormFlow.update { current -> current?.let(transform) }
    }

    fun attachPickedDocumentUri(
        uri: Uri,
        onError: (String) -> Unit
    ) {
        if (editorFormFlow.value == null || isPickingFileFlow.value) return
        isPickingFileFlow.value = true
        viewModelScope.launch {
            try {
                val res = TopologyStorage.copyUriToInternalStorage(getApplication(), uri)
                res.onSuccess { copied ->
                    val current = editorFormFlow.value
                    if (current == null) {
                        TopologyStorage.deleteFileSafely(copied.filePath)
                    } else {
                        val suggestedTitle = if (current.title.isBlank()) {
                            copied.fileName.substringBeforeLast('.').replace('_', ' ').trim()
                        } else {
                            current.title
                        }
                        editorFormFlow.value = current.copy(
                            title = suggestedTitle,
                            filePath = copied.filePath,
                            fileType = copied.fileType,
                            pickedFileName = copied.fileName,
                            pickedFileSizeBytes = copied.sizeBytes,
                            newlyCopiedTempPaths = current.newlyCopiedTempPaths + copied.filePath
                        )
                    }
                }.onFailure { err ->
                    onError(err.localizedMessage ?: "خطا در خواندن یا کپی فایل انتخاب‌شده.")
                }
            } finally {
                isPickingFileFlow.value = false
            }
        }
    }

    fun closeEditorAndDiscardUnsavedTempFiles() {
        val current = editorFormFlow.value
        editorFormFlow.value = null
        if (current != null) {
            current.newlyCopiedTempPaths.forEach { tempPath ->
                if (tempPath != current.initialFilePath) {
                    TopologyStorage.deleteFileSafely(tempPath)
                }
            }
        }
    }

    fun saveActiveTopology(onResult: (Result<TopologyMapEntity>) -> Unit) {
        if (isSavingFlow.value || isPickingFileFlow.value) return
        val form = editorFormFlow.value ?: return
        val validation = TopologyValidator.validateForm(form)
        validation.firstError?.let { err ->
            onResult(Result.failure(IllegalArgumentException(err)))
            return
        }

        isSavingFlow.value = true
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val existing = form.editingId?.let { repository.getTopologyMapById(it) }
                val finalFilePath = form.filePath
                val entity = TopologyMapEntity(
                    id = existing?.id ?: "topo_${UUID.randomUUID()}",
                    title = form.title.trim(),
                    category = form.category.trim(),
                    filePath = finalFilePath,
                    fileType = form.fileType,
                    description = form.description.trim(),
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now
                )
                repository.upsertTopologyMap(entity)

                // Clean up replaced previous file or unused intermediate picked files
                if (existing != null && existing.filePath != finalFilePath) {
                    TopologyStorage.deleteFileSafely(existing.filePath)
                }
                form.newlyCopiedTempPaths.forEach { tempPath ->
                    if (tempPath != finalFilePath && tempPath != existing?.filePath) {
                        TopologyStorage.deleteFileSafely(tempPath)
                    }
                }

                editorFormFlow.value = null
                onResult(Result.success(entity))
            } catch (t: Throwable) {
                onResult(
                    Result.failure(
                        IllegalStateException(
                            "خطا در ذخیره‌سازی نقشه توپولوژی. لطفاً دوباره تلاش کنید.",
                            t
                        )
                    )
                )
            } finally {
                isSavingFlow.value = false
            }
        }
    }

    fun deleteTopology(
        topologyId: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.deleteTopologyMapAndFile(topologyId)
            onComplete()
        }
    }
}

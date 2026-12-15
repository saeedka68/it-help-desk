package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProjectTaskRepository
import com.example.data.local.AppDatabase
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectProgressSummary
import com.example.data.local.ProjectStatus
import com.example.data.local.ProjectTaskCalculator
import com.example.data.local.ProjectTaskEntity
import com.example.data.local.TaskMonitoringStats
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import com.example.data.local.TaskSubtaskCodec
import com.example.data.local.TaskSubtaskItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class TaskStatusFilter(val labelFa: String) {
    ALL("همه"),
    TODAY("امروز"),
    OVERDUE("معوق"),
    TODO("برای انجام"),
    IN_PROGRESS("در حال انجام"),
    DONE("تکمیل‌شده")
}

data class ProjectWithProgress(
    val project: ProjectEntity,
    val progress: ProjectProgressSummary
)

data class TaskDisplayItem(
    val task: ProjectTaskEntity,
    val projectTitle: String?,
    val subtasks: List<TaskSubtaskItem>,
    val isToday: Boolean,
    val isOverdue: Boolean,
    val dueDateLabel: String?
)

data class ProjectEditorFormState(
    val editingId: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = "زیرساخت",
    val status: String = ProjectStatus.ACTIVE,
    val validationError: String? = null
) {
    val isEditing: Boolean get() = editingId != null

    companion object {
        val DEFAULT_CATEGORIES = listOf(
            "زیرساخت",
            "شبکه",
            "امنیت",
            "نرم‌افزار",
            "پشتیبانی",
            "شخصی"
        )

        fun createNew(): ProjectEditorFormState = ProjectEditorFormState()

        fun fromEntity(project: ProjectEntity): ProjectEditorFormState = ProjectEditorFormState(
            editingId = project.id,
            title = project.title,
            description = project.description,
            category = project.category.ifBlank { "زیرساخت" },
            status = ProjectStatus.normalize(project.status)
        )
    }
}

data class TaskEditorFormState(
    val editingId: String? = null,
    val projectId: String? = null,
    val title: String = "",
    val priority: String = TaskPriority.MEDIUM,
    val dueDateMillis: Long? = null,
    val status: String = TaskStatus.TODO,
    val notes: String = "",
    val subtasks: List<TaskSubtaskItem> = emptyList(),
    val validationError: String? = null
) {
    val isEditing: Boolean get() = editingId != null

    companion object {
        fun createNew(preselectedProjectId: String? = null): TaskEditorFormState = TaskEditorFormState(
            projectId = preselectedProjectId
        )

        fun fromEntity(task: ProjectTaskEntity): TaskEditorFormState = TaskEditorFormState(
            editingId = task.id,
            projectId = task.projectId,
            title = task.title,
            priority = TaskPriority.normalize(task.priority),
            dueDateMillis = task.dueDateMillis,
            status = TaskStatus.normalize(task.status),
            notes = task.notes,
            subtasks = TaskSubtaskCodec.decode(task.subtasksJson)
        )
    }
}

data class ProjectsTasksUiState(
    val projects: List<ProjectWithProgress> = emptyList(),
    val allTasks: List<ProjectTaskEntity> = emptyList(),
    val filteredTasks: List<TaskDisplayItem> = emptyList(),
    val monitoringStats: TaskMonitoringStats = TaskMonitoringStats(),
    val dashboardActiveTasks: List<ProjectTaskEntity> = emptyList(),
    val projectNamesById: Map<String, String> = emptyMap(),
    val searchQuery: String = "",
    val selectedStatusFilter: TaskStatusFilter = TaskStatusFilter.ALL,
    val selectedPriorityFilter: String? = null,
    val selectedProjectIdFilter: String? = null,
    val projectEditorForm: ProjectEditorFormState? = null,
    val taskEditorForm: TaskEditorFormState? = null,
    val isSaving: Boolean = false,
    val isLoading: Boolean = true
) {
    companion object {
        const val UNASSIGNED_PROJECT_FILTER = "__unassigned__"
    }
}

class ProjectsTasksViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).commandDao()
    private val repository = ProjectTaskRepository(dao)

    private val _searchQuery = MutableStateFlow("")
    private val _statusFilter = MutableStateFlow(TaskStatusFilter.ALL)
    private val _priorityFilter = MutableStateFlow<String?>(null)
    private val _projectFilter = MutableStateFlow<String?>(null)
    private val _projectEditorForm = MutableStateFlow<ProjectEditorFormState?>(null)
    private val _taskEditorForm = MutableStateFlow<TaskEditorFormState?>(null)
    private val _isSaving = MutableStateFlow(false)

    private val filterStateFlow = combine(
        _searchQuery,
        _statusFilter,
        _priorityFilter,
        _projectFilter
    ) { query, statusFilter, priorityFilter, projectFilter ->
        FilterParams(query, statusFilter, priorityFilter, projectFilter)
    }

    private val editorStateFlow = combine(
        _projectEditorForm,
        _taskEditorForm,
        _isSaving
    ) { projectForm, taskForm, saving ->
        EditorParams(projectForm, taskForm, saving)
    }

    val uiState: StateFlow<ProjectsTasksUiState> = combine(
        repository.allProjectsFlow,
        repository.allTasksFlow,
        filterStateFlow,
        editorStateFlow
    ) { projects, tasks, filters, editors ->
        val now = System.currentTimeMillis()
        val tasksByProjectId = tasks.groupBy { it.projectId }
        val projectNamesById = projects.associate { it.id to it.title }

        val projectWithProgress = projects.map { project ->
            val projectTasks = tasksByProjectId[project.id].orEmpty()
            ProjectWithProgress(
                project = project,
                progress = ProjectTaskCalculator.computeProjectProgress(projectTasks, nowMillis = now)
            )
        }

        val stats = ProjectTaskCalculator.computeMonitoringStats(tasks, nowMillis = now)
        val dashboardActive = ProjectTaskCalculator.selectDashboardActiveTasks(tasks, limit = 3, nowMillis = now)

        val validProjectFilter = when (val pf = filters.projectFilter) {
            null -> null
            ProjectsTasksUiState.UNASSIGNED_PROJECT_FILTER -> pf
            else -> if (projectNamesById.containsKey(pf)) pf else null
        }

        val tokens = filters.query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val sortedTasks = ProjectTaskCalculator.sortTasksForDisplay(tasks, nowMillis = now)

        val filteredDisplayTasks = sortedTasks.mapNotNull { task ->
            val normStatus = TaskStatus.normalize(task.status)
            val normPriority = TaskPriority.normalize(task.priority)
            val isToday = normStatus != TaskStatus.DONE && ProjectTaskCalculator.isTaskDueToday(task, nowMillis = now)
            val isOverdue = ProjectTaskCalculator.isTaskOverdue(task, nowMillis = now)

            val matchesStatus = when (filters.statusFilter) {
                TaskStatusFilter.ALL -> true
                TaskStatusFilter.TODAY -> isToday
                TaskStatusFilter.OVERDUE -> isOverdue
                TaskStatusFilter.TODO -> normStatus == TaskStatus.TODO
                TaskStatusFilter.IN_PROGRESS -> normStatus == TaskStatus.IN_PROGRESS
                TaskStatusFilter.DONE -> normStatus == TaskStatus.DONE
            }
            if (!matchesStatus) return@mapNotNull null

            val matchesPriority = filters.priorityFilter == null || normPriority == filters.priorityFilter
            if (!matchesPriority) return@mapNotNull null

            val matchesProject = when (validProjectFilter) {
                null -> true
                ProjectsTasksUiState.UNASSIGNED_PROJECT_FILTER -> task.projectId.isNullOrBlank()
                else -> task.projectId == validProjectFilter
            }
            if (!matchesProject) return@mapNotNull null

            val subtasks = TaskSubtaskCodec.decode(task.subtasksJson)
            val projectTitle = task.projectId?.let { projectNamesById[it] }

            if (tokens.isNotEmpty()) {
                val searchable = buildString {
                    append(task.title).append(' ')
                    append(task.notes).append(' ')
                    if (projectTitle != null) append(projectTitle).append(' ')
                    subtasks.forEach { append(it.title).append(' ') }
                }
                if (!tokens.all { token -> searchable.contains(token, ignoreCase = true) }) {
                    return@mapNotNull null
                }
            }

            TaskDisplayItem(
                task = task,
                projectTitle = projectTitle,
                subtasks = subtasks,
                isToday = isToday,
                isOverdue = isOverdue,
                dueDateLabel = ProjectTaskCalculator.formatDueDateStatusFa(
                    dueDateMillis = task.dueDateMillis,
                    status = normStatus,
                    nowMillis = now
                )
            )
        }

        ProjectsTasksUiState(
            projects = projectWithProgress,
            allTasks = tasks,
            filteredTasks = filteredDisplayTasks,
            monitoringStats = stats,
            dashboardActiveTasks = dashboardActive,
            projectNamesById = projectNamesById,
            searchQuery = filters.query,
            selectedStatusFilter = filters.statusFilter,
            selectedPriorityFilter = filters.priorityFilter,
            selectedProjectIdFilter = validProjectFilter,
            projectEditorForm = editors.projectForm,
            taskEditorForm = editors.taskForm,
            isSaving = editors.isSaving,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProjectsTasksUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectStatusFilter(filter: TaskStatusFilter) {
        _statusFilter.value = filter
    }

    fun selectPriorityFilter(priority: String?) {
        _priorityFilter.value = priority?.let { TaskPriority.normalize(it) }
    }

    fun selectProjectFilter(projectId: String?) {
        _projectFilter.value = if (_projectFilter.value == projectId) null else projectId
    }

    fun clearAllFiltersForDeepLink() {
        _searchQuery.value = ""
        _statusFilter.value = TaskStatusFilter.ALL
        _priorityFilter.value = null
        _projectFilter.value = null
    }

    fun openNewProjectEditor() {
        _projectEditorForm.value = ProjectEditorFormState.createNew()
    }

    fun openEditProjectEditor(project: ProjectEntity) {
        _projectEditorForm.value = ProjectEditorFormState.fromEntity(project)
    }

    fun updateProjectEditorForm(transform: (ProjectEditorFormState) -> ProjectEditorFormState) {
        val current = _projectEditorForm.value ?: return
        _projectEditorForm.value = transform(current).copy(validationError = null)
    }

    fun closeProjectEditor() {
        _projectEditorForm.value = null
        _isSaving.value = false
    }

    fun saveProject(onResult: (Result<Boolean>) -> Unit) {
        val form = _projectEditorForm.value ?: return
        val cleanTitle = form.title.trim()
        if (cleanTitle.isEmpty()) {
            _projectEditorForm.value = form.copy(validationError = "عنوان پروژه نمی‌تواند خالی باشد.")
            return
        }
        val isNew = !form.isEditing
        _isSaving.value = true
        viewModelScope.launch {
            val res = runCatching {
                repository.saveProject(
                    existingId = form.editingId,
                    title = cleanTitle,
                    description = form.description,
                    category = form.category.ifBlank { "عمومی" },
                    status = form.status
                )
            }
            _isSaving.value = false
            res.onSuccess {
                _projectEditorForm.value = null
                onResult(Result.success(isNew))
            }.onFailure { err ->
                _projectEditorForm.value = form.copy(
                    validationError = err.localizedMessage ?: "خطا در ذخیره پروژه"
                )
                onResult(Result.failure(err))
            }
        }
    }

    fun deleteProject(projectId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteProjectUnlinkingTasks(projectId)
            if (_projectFilter.value == projectId) {
                _projectFilter.value = null
            }
            onDone()
        }
    }

    fun openNewTaskEditor(preselectedProjectId: String? = null) {
        val validProjectId = preselectedProjectId
            ?.takeIf { it != ProjectsTasksUiState.UNASSIGNED_PROJECT_FILTER }
        _taskEditorForm.value = TaskEditorFormState.createNew(validProjectId)
    }

    fun openEditTaskEditor(task: ProjectTaskEntity) {
        _taskEditorForm.value = TaskEditorFormState.fromEntity(task)
    }

    fun updateTaskEditorForm(transform: (TaskEditorFormState) -> TaskEditorFormState) {
        val current = _taskEditorForm.value ?: return
        _taskEditorForm.value = transform(current).copy(validationError = null)
    }

    fun addSubtaskDraft(title: String) {
        val form = _taskEditorForm.value ?: return
        val clean = title.trim()
        if (clean.isEmpty()) return
        val next = form.subtasks + TaskSubtaskItem(
            id = UUID.randomUUID().toString(),
            title = clean,
            isCompleted = false,
            sortOrder = form.subtasks.size
        )
        _taskEditorForm.value = form.copy(subtasks = next, validationError = null)
    }

    fun toggleDraftSubtask(subtaskId: String) {
        val form = _taskEditorForm.value ?: return
        _taskEditorForm.value = form.copy(
            subtasks = form.subtasks.map { if (it.id == subtaskId) it.copy(isCompleted = !it.isCompleted) else it },
            validationError = null
        )
    }

    fun removeDraftSubtask(subtaskId: String) {
        val form = _taskEditorForm.value ?: return
        _taskEditorForm.value = form.copy(
            subtasks = form.subtasks.filterNot { it.id == subtaskId },
            validationError = null
        )
    }

    fun closeTaskEditor() {
        _taskEditorForm.value = null
        _isSaving.value = false
    }

    fun saveTask(onResult: (Result<Boolean>) -> Unit) {
        val form = _taskEditorForm.value ?: return
        val cleanTitle = form.title.trim()
        if (cleanTitle.isEmpty()) {
            _taskEditorForm.value = form.copy(validationError = "عنوان وظیفه نمی‌تواند خالی باشد.")
            return
        }
        val isNew = !form.isEditing
        _isSaving.value = true
        viewModelScope.launch {
            val res = runCatching {
                repository.saveTask(
                    existingId = form.editingId,
                    projectId = form.projectId,
                    title = cleanTitle,
                    priority = form.priority,
                    dueDateMillis = form.dueDateMillis,
                    status = form.status,
                    notes = form.notes,
                    subtasks = form.subtasks
                )
            }
            _isSaving.value = false
            res.onSuccess {
                _taskEditorForm.value = null
                onResult(Result.success(isNew))
            }.onFailure { err ->
                _taskEditorForm.value = form.copy(
                    validationError = err.localizedMessage ?: "خطا در ذخیره وظیفه"
                )
                onResult(Result.failure(err))
            }
        }
    }

    fun cycleTaskStatus(task: ProjectTaskEntity) {
        viewModelScope.launch {
            repository.updateTaskStatus(task.id, TaskStatus.nextStatus(task.status))
        }
    }

    fun setTaskStatus(taskId: String, status: String) {
        viewModelScope.launch {
            repository.updateTaskStatus(taskId, status)
        }
    }

    fun toggleSubtask(taskId: String, subtaskId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleSubtask(taskId, subtaskId, completed)
        }
    }

    fun deleteTask(taskId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            onDone()
        }
    }

    private data class FilterParams(
        val query: String,
        val statusFilter: TaskStatusFilter,
        val priorityFilter: String?,
        val projectFilter: String?
    )

    private data class EditorParams(
        val projectForm: ProjectEditorFormState?,
        val taskForm: TaskEditorFormState?,
        val isSaving: Boolean
    )
}

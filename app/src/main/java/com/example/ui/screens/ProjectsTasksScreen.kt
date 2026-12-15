package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectStatus
import com.example.data.local.ProjectTaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import com.example.ui.ProjectWithProgress
import com.example.ui.ProjectsTasksUiState
import com.example.ui.TaskDisplayItem
import com.example.ui.TaskStatusFilter
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsTasksScreen(
    uiState: ProjectsTasksUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectStatusFilter: (TaskStatusFilter) -> Unit,
    onSelectPriorityFilter: (String?) -> Unit,
    onSelectProjectFilter: (String?) -> Unit,
    onAddProject: () -> Unit,
    onEditProject: (ProjectEntity) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit,
    onAddTask: (preselectedProjectId: String?) -> Unit,
    onEditTask: (ProjectTaskEntity) -> Unit,
    onCycleTaskStatus: (ProjectTaskEntity) -> Unit,
    onToggleSubtask: (taskId: String, subtaskId: String, completed: Boolean) -> Unit,
    onDeleteTask: (ProjectTaskEntity) -> Unit,
    modifier: Modifier = Modifier,
    focusedTaskId: String? = null,
    focusedProjectId: String? = null,
    focusedTick: Int = 0
) {
    val listState = rememberLazyListState()
    val projectsRowState = rememberLazyListState()
    var activeHighlightTaskId by remember { mutableStateOf<String?>(null) }
    var activeHighlightProjectId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var pendingDeleteTask by remember { mutableStateOf<ProjectTaskEntity?>(null) }

    LaunchedEffect(focusedTaskId, focusedProjectId, focusedTick, uiState.filteredTasks, uiState.projects) {
        val taskId = focusedTaskId?.takeIf { it.isNotBlank() }
        val projectId = focusedProjectId?.takeIf { it.isNotBlank() }
        if (taskId != null) {
            val idx = uiState.filteredTasks.indexOfFirst { it.task.id == taskId }
            if (idx >= 0) {
                listState.animateScrollToItem(4 + idx)
                activeHighlightTaskId = taskId
                delay(2500L)
                if (activeHighlightTaskId == taskId) {
                    activeHighlightTaskId = null
                }
            }
        } else if (projectId != null) {
            val prjIdx = uiState.projects.indexOfFirst { it.project.id == projectId }
            if (prjIdx >= 0) {
                listState.animateScrollToItem(2)
                projectsRowState.animateScrollToItem(prjIdx)
                activeHighlightProjectId = projectId
                delay(2500L)
                if (activeHighlightProjectId == projectId) {
                    activeHighlightProjectId = null
                }
            }
        }
    }

    pendingDeleteProject?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteProject = null },
            title = { Text("حذف پروژه") },
            text = {
                Text(
                    "پروژه «${target.title}» حذف شود؟ وظایف متصل به این پروژه حذف نمی‌شوند و به صورت وظیفه مستقل باقی می‌مانند."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteProject = null
                        onDeleteProject(target)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("حذف پروژه")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProject = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    pendingDeleteTask?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            title = { Text("حذف وظیفه") },
            text = { Text("آیا از حذف وظیفه «${target.title}» مطمئن هستید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTask = null
                        onDeleteTask(target)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("projects_tasks_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "_monitoring_header") {
            TaskMonitoringSummaryCard(
                uiState = uiState,
                onSelectStatusFilter = onSelectStatusFilter
            )
        }

        item(key = "_projects_section_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "پروژه‌ها (${PersianCalendarUtils.toPersianDigits(uiState.projects.size.toString())})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                FilledTonalButton(
                    onClick = onAddProject,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("projects_add_project_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("پروژه جدید", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        item(key = "_projects_carousel") {
            if (uiState.projects.isEmpty()) {
                OutlinedCard(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "هنوز پروژه‌ای ثبت نشده است",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "می‌توانید پروژه بسازید یا مستقیماً وظایف روزانه خود را مدیریت کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    state = projectsRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("projects_cards_row"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = uiState.projects,
                        key = { "prj_${it.project.id}" }
                    ) { item ->
                        ProjectProgressCard(
                            item = item,
                            isSelected = uiState.selectedProjectIdFilter == item.project.id,
                            isFocused = item.project.id == activeHighlightProjectId,
                            onSelect = { onSelectProjectFilter(item.project.id) },
                            onAddTaskToProject = { onAddTask(item.project.id) },
                            onEdit = { onEditProject(item.project) },
                            onDelete = { pendingDeleteProject = item.project }
                        )
                    }
                }
            }
        }

        item(key = "_tasks_search_and_filters") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "وظایف (${PersianCalendarUtils.toPersianDigits(uiState.filteredTasks.size.toString())})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (uiState.selectedProjectIdFilter != null) {
                        TextButton(
                            onClick = { onSelectProjectFilter(uiState.selectedProjectIdFilter) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("نمایش همه پروژه‌ها", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("جستجو در وظایف، یادداشت‌ها و زیرکارها...") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = "جستجو")
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "پاک کردن جستجو")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("projects_tasks_search_input")
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(TaskStatusFilter.entries, key = { it.name }) { filter ->
                        FilterChip(
                            selected = uiState.selectedStatusFilter == filter,
                            onClick = { onSelectStatusFilter(filter) },
                            label = { Text(filter.labelFa, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("tasks_status_filter_${filter.name.lowercase()}")
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "prio_all") {
                        FilterChip(
                            selected = uiState.selectedPriorityFilter == null,
                            onClick = { onSelectPriorityFilter(null) },
                            label = { Text("همه اولویت‌ها", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                    items(TaskPriority.allOptions, key = { it }) { priority ->
                        FilterChip(
                            selected = uiState.selectedPriorityFilter == priority,
                            onClick = {
                                val next = if (uiState.selectedPriorityFilter == priority) null else priority
                                onSelectPriorityFilter(next)
                            },
                            label = {
                                Text(
                                    text = "اولویت ${TaskPriority.labelFa(priority)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                    item(key = "unassigned_only") {
                        FilterChip(
                            selected = uiState.selectedProjectIdFilter == ProjectsTasksUiState.UNASSIGNED_PROJECT_FILTER,
                            onClick = { onSelectProjectFilter(ProjectsTasksUiState.UNASSIGNED_PROJECT_FILTER) },
                            label = { Text("فقط وظایف مستقل", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        }

        if (uiState.filteredTasks.isEmpty()) {
            item(key = "_empty_tasks") {
                OutlinedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("projects_tasks_empty_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AssignmentTurnedIn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (uiState.allTasks.isEmpty()) "هنوز وظیفه‌ای ثبت نشده است" else "وظیفه‌ای با این فیلتر پیدا نشد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "از دکمه «وظیفه جدید» برای ثبت کارهای روزانه یا وظایف پروژه استفاده کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { onAddTask(uiState.selectedProjectIdFilter) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ثبت وظیفه جدید")
                        }
                    }
                }
            }
        } else {
            items(
                items = uiState.filteredTasks,
                key = { "task_${it.task.id}" }
            ) { displayItem ->
                TaskControlCard(
                    item = displayItem,
                    isFocused = displayItem.task.id == activeHighlightTaskId,
                    onCycleStatus = { onCycleTaskStatus(displayItem.task) },
                    onEdit = { onEditTask(displayItem.task) },
                    onDelete = { pendingDeleteTask = displayItem.task },
                    onToggleSubtask = { subtaskId, checked ->
                        onToggleSubtask(displayItem.task.id, subtaskId, checked)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskMonitoringSummaryCard(
    uiState: ProjectsTasksUiState,
    onSelectStatusFilter: (TaskStatusFilter) -> Unit
) {
    val stats = uiState.monitoringStats
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("projects_monitoring_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "پایش آفلاین پروژه‌ها و وظایف",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${PersianCalendarUtils.toPersianDigits(stats.totalCount.toString())} وظیفه",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MonitoringMetricTile(
                    label = "امروز",
                    count = stats.todayCount,
                    selected = uiState.selectedStatusFilter == TaskStatusFilter.TODAY,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        onSelectStatusFilter(
                            if (uiState.selectedStatusFilter == TaskStatusFilter.TODAY) TaskStatusFilter.ALL
                            else TaskStatusFilter.TODAY
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                MonitoringMetricTile(
                    label = "معوق",
                    count = stats.overdueCount,
                    selected = uiState.selectedStatusFilter == TaskStatusFilter.OVERDUE,
                    accentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        onSelectStatusFilter(
                            if (uiState.selectedStatusFilter == TaskStatusFilter.OVERDUE) TaskStatusFilter.ALL
                            else TaskStatusFilter.OVERDUE
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                MonitoringMetricTile(
                    label = "در حال انجام",
                    count = stats.inProgressCount,
                    selected = uiState.selectedStatusFilter == TaskStatusFilter.IN_PROGRESS,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    onClick = {
                        onSelectStatusFilter(
                            if (uiState.selectedStatusFilter == TaskStatusFilter.IN_PROGRESS) TaskStatusFilter.ALL
                            else TaskStatusFilter.IN_PROGRESS
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                MonitoringMetricTile(
                    label = "تکمیل‌شده",
                    count = stats.completedCount,
                    selected = uiState.selectedStatusFilter == TaskStatusFilter.DONE,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = {
                        onSelectStatusFilter(
                            if (uiState.selectedStatusFilter == TaskStatusFilter.DONE) TaskStatusFilter.ALL
                            else TaskStatusFilter.DONE
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MonitoringMetricTile(
    label: String,
    count: Int,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.2.dp else 0.8.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = PersianCalendarUtils.toPersianDigits(count.toString()),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProjectProgressCard(
    item: ProjectWithProgress,
    isSelected: Boolean,
    isFocused: Boolean = false,
    onSelect: () -> Unit,
    onAddTaskToProject: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val project = item.project
    val progress = item.progress
    ElevatedCard(
        onClick = onSelect,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isSelected || isFocused) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        modifier = Modifier
            .width(268.dp)
            .testTag("project_card_${project.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = ProjectStatus.labelFa(project.status),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (project.category.isNotBlank()) {
                    Text(
                        text = project.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = project.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${PersianCalendarUtils.toPersianDigits(progress.completedTasks.toString())} از ${PersianCalendarUtils.toPersianDigits(progress.totalTasks.toString())} • ${PersianCalendarUtils.toPersianDigits(progress.progressPercent.toString())}٪",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onAddTaskToProject,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "افزودن وظیفه به پروژه",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش پروژه",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف پروژه",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskControlCard(
    item: TaskDisplayItem,
    isFocused: Boolean = false,
    onCycleStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleSubtask: (subtaskId: String, completed: Boolean) -> Unit
) {
    val task = item.task
    val normStatus = TaskStatus.normalize(task.status)
    val normPriority = TaskPriority.normalize(task.priority)
    val isDone = normStatus == TaskStatus.DONE
    var subtasksExpanded by rememberSaveable(task.id) { mutableStateOf(item.subtasks.isNotEmpty() && !isDone) }

    val statusIcon = when (normStatus) {
        TaskStatus.DONE -> Icons.Rounded.CheckCircle
        TaskStatus.IN_PROGRESS -> Icons.Rounded.PlayCircleOutline
        else -> Icons.Rounded.RadioButtonUnchecked
    }
    val statusTint = when (normStatus) {
        TaskStatus.DONE -> MaterialTheme.colorScheme.secondary
        TaskStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val (priorityBg, priorityFg) = when (normPriority) {
        TaskPriority.URGENT -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        TaskPriority.HIGH -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        border = if (isFocused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else if (item.isOverdue) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("task_card_${task.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onCycleStatus,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("task_cycle_status_${task.id}")
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = "تغییر وضعیت وظیفه (${TaskStatus.labelFa(normStatus)})",
                        tint = statusTint
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        fontWeight = FontWeight.Bold,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = TaskStatus.labelFa(normStatus),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusTint,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = priorityBg
                        ) {
                            Text(
                                text = "اولویت: ${TaskPriority.labelFa(normPriority)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = priorityFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        item.projectTitle?.let { prjTitle ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = prjTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        item.dueDateLabel?.let { dueText ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = when {
                                    item.isOverdue -> MaterialTheme.colorScheme.errorContainer
                                    item.isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.isOverdue) Icons.Rounded.WarningAmber else Icons.Rounded.CalendarToday,
                                        contentDescription = null,
                                        tint = when {
                                            item.isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                                            item.isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = dueText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            item.isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                                            item.isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (task.notes.isNotBlank()) {
                        Text(
                            text = task.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_edit_btn_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش وظیفه",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_delete_btn_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف وظیفه",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (item.subtasks.isNotEmpty()) {
                val doneSubtasks = item.subtasks.count { it.isCompleted }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { subtasksExpanded = !subtasksExpanded }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "زیرکارها: ${PersianCalendarUtils.toPersianDigits(doneSubtasks.toString())} از ${PersianCalendarUtils.toPersianDigits(item.subtasks.size.toString())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (subtasksExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (subtasksExpanded) "بستن زیرکارها" else "نمایش زیرکارها",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(
                    visible = subtasksExpanded,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item.subtasks.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleSubtask(sub.id, !sub.isCompleted) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = sub.isCompleted,
                                    onCheckedChange = { checked -> onToggleSubtask(sub.id, checked) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                Text(
                                    text = sub.title,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (sub.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

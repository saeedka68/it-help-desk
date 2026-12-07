package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectStatus
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import com.example.ui.ProjectEditorFormState
import com.example.ui.TaskEditorFormState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectEditorSheet(
    form: ProjectEditorFormState,
    isSaving: Boolean,
    onUpdateForm: ((ProjectEditorFormState) -> ProjectEditorFormState) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .testTag("project_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (form.isEditing) "ویرایش پروژه" else "پروژه جدید",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            OutlinedTextField(
                value = form.title,
                onValueChange = { value -> onUpdateForm { it.copy(title = value) } },
                label = { Text("عنوان پروژه *") },
                placeholder = { Text("مثلاً ارتقای فایروال شعبه مرکزی") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_title_input")
            )

            OutlinedTextField(
                value = form.category,
                onValueChange = { value -> onUpdateForm { it.copy(category = value) } },
                label = { Text("دسته‌بندی") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_category_input")
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProjectEditorFormState.DEFAULT_CATEGORIES.forEach { cat ->
                    FilterChip(
                        selected = form.category.equals(cat, ignoreCase = true),
                        onClick = { onUpdateForm { it.copy(category = cat) } },
                        label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            Text(
                text = "وضعیت پروژه",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProjectStatus.allOptions.forEach { status ->
                    FilterChip(
                        selected = form.status == status,
                        onClick = { onUpdateForm { it.copy(status = status) } },
                        label = {
                            Text(
                                text = ProjectStatus.labelFa(status),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("project_status_chip_${status.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = form.description,
                onValueChange = { value -> onUpdateForm { it.copy(description = value) } },
                label = { Text("توضیحات پروژه") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_description_input")
            )

            form.validationError?.let { errorMsg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("انصراف")
                }
                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("project_save_btn")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (form.isEditing) "ذخیره تغییرات" else "ایجاد پروژه")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    form: TaskEditorFormState,
    projects: List<ProjectEntity>,
    isSaving: Boolean,
    onUpdateForm: ((TaskEditorFormState) -> TaskEditorFormState) -> Unit,
    onAddSubtask: (String) -> Unit,
    onToggleSubtask: (String) -> Unit,
    onRemoveSubtask: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newSubtaskInput by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = form.dueDateMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = datePickerState.selectedDateMillis
                        if (picked != null) {
                            val normalized = PersianCalendarUtils.todayStartOfDayMillis(picked)
                            onUpdateForm { it.copy(dueDateMillis = normalized) }
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("تایید")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("انصراف")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .testTag("task_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (form.isEditing) "ویرایش وظیفه" else "وظیفه جدید",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            OutlinedTextField(
                value = form.title,
                onValueChange = { value -> onUpdateForm { it.copy(title = value) } },
                label = { Text("عنوان وظیفه *") },
                placeholder = { Text("مثلاً بررسی پورت‌های باز سوئیچ هسته") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input")
            )

            Text(
                text = "اتصال به پروژه (اختیاری)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = form.projectId == null,
                    onClick = { onUpdateForm { it.copy(projectId = null) } },
                    label = { Text("وظیفه مستقل (بدون پروژه)") }
                )
                projects.forEach { project ->
                    FilterChip(
                        selected = form.projectId == project.id,
                        onClick = { onUpdateForm { it.copy(projectId = project.id) } },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = project.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Text(
                text = "اولویت و وضعیت",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaskPriority.allOptions.forEach { priority ->
                    FilterChip(
                        selected = form.priority == priority,
                        onClick = { onUpdateForm { it.copy(priority = priority) } },
                        label = { Text("اولویت: ${TaskPriority.labelFa(priority)}") },
                        modifier = Modifier.testTag("task_priority_chip_${priority.lowercase()}")
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaskStatus.allOptions.forEach { status ->
                    FilterChip(
                        selected = form.status == status,
                        onClick = { onUpdateForm { it.copy(status = status) } },
                        label = { Text(TaskStatus.labelFa(status)) },
                        modifier = Modifier.testTag("task_status_chip_${status.lowercase()}")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val dueReadable = form.dueDateMillis?.let { millis ->
                    PersianCalendarUtils.toPersianDigits(
                        PersianCalendarUtils.formatJalaliReadable(millis)
                    )
                } ?: "بدون تاریخ سررسید"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "مهلت انجام: $dueReadable",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (form.dueDateMillis != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تقویم")
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val todayStart = PersianCalendarUtils.todayStartOfDayMillis()
                    FilterChip(
                        selected = form.dueDateMillis == todayStart,
                        onClick = { onUpdateForm { it.copy(dueDateMillis = todayStart) } },
                        label = { Text("امروز") }
                    )
                    val tomorrowStart = PersianCalendarUtils.addDaysToMillis(todayStart, 1)
                    FilterChip(
                        selected = form.dueDateMillis == tomorrowStart,
                        onClick = { onUpdateForm { it.copy(dueDateMillis = tomorrowStart) } },
                        label = { Text("فردا") }
                    )
                    val threeDaysStart = PersianCalendarUtils.addDaysToMillis(todayStart, 3)
                    FilterChip(
                        selected = form.dueDateMillis == threeDaysStart,
                        onClick = { onUpdateForm { it.copy(dueDateMillis = threeDaysStart) } },
                        label = { Text("۳ روز دیگر") }
                    )
                    val nextWeekStart = PersianCalendarUtils.addDaysToMillis(todayStart, 7)
                    FilterChip(
                        selected = form.dueDateMillis == nextWeekStart,
                        onClick = { onUpdateForm { it.copy(dueDateMillis = nextWeekStart) } },
                        label = { Text("هفته آینده") }
                    )
                    if (form.dueDateMillis != null) {
                        FilterChip(
                            selected = false,
                            onClick = { onUpdateForm { it.copy(dueDateMillis = null) } },
                            label = { Text("حذف سررسید") }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = form.notes,
                onValueChange = { value -> onUpdateForm { it.copy(notes = value) } },
                label = { Text("یادداشت و جزئیات") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_notes_input")
            )

            HorizontalDivider()

            Text(
                text = "زیرکارها (${PersianCalendarUtils.toPersianDigits(form.subtasks.size.toString())})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newSubtaskInput,
                    onValueChange = { newSubtaskInput = it },
                    label = { Text("زیرکار جدید") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("task_new_subtask_input")
                )
                IconButton(
                    onClick = {
                        if (newSubtaskInput.isNotBlank()) {
                            onAddSubtask(newSubtaskInput)
                            newSubtaskInput = ""
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("task_add_subtask_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "افزودن زیرکار",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            form.subtasks.forEach { subtask ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = subtask.isCompleted,
                            onCheckedChange = { onToggleSubtask(subtask.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Text(
                            text = subtask.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (subtask.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onRemoveSubtask(subtask.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف زیرکار",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            form.validationError?.let { errorMsg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("انصراف")
                }
                Button(
                    onClick = {
                        if (newSubtaskInput.isNotBlank()) {
                            onAddSubtask(newSubtaskInput)
                            newSubtaskInput = ""
                        }
                        onSave()
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("task_save_btn")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (form.isEditing) "ذخیره تغییرات" else "ذخیره وظیفه")
                }
            }
        }
    }
}

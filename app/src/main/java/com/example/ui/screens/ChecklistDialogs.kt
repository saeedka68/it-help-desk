package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChecklistWithSteps
import com.example.data.local.ChecklistAttachmentItem
import com.example.ui.ChecklistEditorFormState
import com.example.ui.EditableChecklistStep
import com.example.ui.theme.LocalCloudTokens

@Composable
fun ChecklistRunnerDialog(
    item: ChecklistWithSteps,
    onToggleStep: (stepId: String, isCompleted: Boolean) -> Unit,
    onResetSteps: () -> Unit,
    onEdit: () -> Unit,
    onOpenAttachment: (ChecklistAttachmentItem) -> Unit = {},
    onDismiss: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navChecklistsAccent
    val doneColor = if (cloudTokens.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val progressColor = if (item.isAllDone) doneColor else accent

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 660.dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = cloudTokens.cloudSurface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.checklist.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.checklist.category,
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                        }
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("runner_edit_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "ویرایش چک‌لیست",
                                tint = accent
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("runner_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "بستن"
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Progress Banner
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (item.isAllDone) {
                                    "تمام مراحل انجام شدند"
                                } else {
                                    "پیشرفت اجرا:"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = progressColor
                            )
                            Text(
                                text = "${item.completedCount} از ${item.totalCount} (${item.progressPercent}%)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = progressColor,
                                modifier = Modifier.testTag("runner_progress_text")
                            )
                        }
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            color = progressColor,
                            trackColor = progressColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(9.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        if (item.checklist.description.isNotBlank()) {
                            Text(
                                text = item.checklist.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Interactive Steps + Visual Guides & Attachments
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.attachments.isNotEmpty()) {
                            ChecklistAttachmentsSection(
                                attachments = item.attachments,
                                isEditable = false,
                                onOpenAttachment = onOpenAttachment,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        item.steps.forEachIndexed { index, step ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (step.isCompleted) {
                                    doneColor.copy(alpha = if (cloudTokens.isDark) 0.14f else 0.09f)
                                } else {
                                    cloudTokens.cloudSurfaceElevated
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (step.isCompleted) {
                                        doneColor.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onToggleStep(step.id, !step.isCompleted) }
                                    .testTag("checklist_step_${step.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = step.isCompleted,
                                        onCheckedChange = { checked -> onToggleStep(step.id, checked) }
                                    )
                                    Text(
                                        text = "${index + 1}. ${step.title}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (step.isCompleted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        textDecoration = if (step.isCompleted) TextDecoration.LineThrough else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Bottom Reset + Done Actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onResetSteps,
                            enabled = item.completedCount > 0,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("runner_reset_steps_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("بازنشانی مراحل")
                        }

                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("تایید و بستن")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChecklistEditorDialog(
    form: ChecklistEditorFormState,
    isSaving: Boolean,
    isPickingAttachment: Boolean = false,
    onUpdateForm: ((ChecklistEditorFormState) -> ChecklistEditorFormState) -> Unit,
    onPickAttachments: () -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    onOpenAttachment: (ChecklistAttachmentItem) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val scrollState = rememberScrollState()
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    fun requestClose() {
        if (isSaving || isPickingAttachment) return
        if (form.hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("تغییرات ذخیره نشده است") },
            text = { Text("تغییرات چک‌لیست هنوز ذخیره نشده‌اند. آیا بدون ذخیره خارج می‌شوید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) {
                    Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Button(onClick = { showDiscardDialog = false }) {
                    Text("ماندن و ادامه")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = cloudTokens.cloudSurface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Pinned Top Header with Green Check + Close X
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (form.isEditing) "ویرایش چک‌لیست" else "چک‌لیست جدید",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val greenTone = cloudTokens.contractSpectrum.safe
                        Surface(
                            shape = CircleShape,
                            color = greenTone.containerColor,
                            border = BorderStroke(1.2.dp, greenTone.borderColor)
                        ) {
                            IconButton(
                                onClick = { if (!isSaving) onSave() },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("checklist_header_save_btn")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = greenTone.contentColor
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = if (form.isEditing) "ذخیره تغییرات" else "ذخیره چک‌لیست",
                                        tint = greenTone.contentColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { requestClose() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("checklist_header_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "بستن فرم"
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        form.validationError?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = form.title,
                            onValueChange = { v -> onUpdateForm { it.copy(title = v) } },
                            label = { Text("عنوان چک‌لیست *") },
                            placeholder = { Text("مثلاً: بررسی قطعی VPN شعب یا راه‌اندازی سرور جدید") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checklist_title_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "دسته‌بندی",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChecklistEditorFormState.DEFAULT_CATEGORIES.forEach { cat ->
                                    FilterChip(
                                        selected = form.category == cat,
                                        onClick = { onUpdateForm { it.copy(category = cat) } },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = form.description,
                            onValueChange = { v -> onUpdateForm { it.copy(description = v) } },
                            label = { Text("توضیحات مختصر (اختیاری)") },
                            placeholder = { Text("هدف از اجرای این راهنما یا نکات پیش‌نیاز...") },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checklist_desc_input")
                        )

                        // Steps List Builder
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "مراحل چک‌لیست (${form.steps.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = {
                                    onUpdateForm { state ->
                                        state.copy(steps = state.steps + EditableChecklistStep(null, "", false))
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("checklist_add_step_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("افزودن مرحله")
                            }
                        }

                        form.steps.forEachIndexed { index, step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = step.title,
                                    onValueChange = { text ->
                                        onUpdateForm { state ->
                                            val updated = state.steps.toMutableList()
                                            updated[index] = step.copy(title = text)
                                            state.copy(steps = updated)
                                        }
                                    },
                                    label = { Text("مرحله ${index + 1}") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("checklist_step_input_$index")
                                )

                                if (form.steps.size > 1) {
                                    Column {
                                        if (index > 0) {
                                            IconButton(
                                                onClick = {
                                                    onUpdateForm { state ->
                                                        val list = state.steps.toMutableList()
                                                        val moved = list.removeAt(index)
                                                        list.add(index - 1, moved)
                                                        state.copy(steps = list)
                                                    }
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ArrowUpward,
                                                    contentDescription = "انتقال به بالا",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (index < form.steps.lastIndex) {
                                            IconButton(
                                                onClick = {
                                                    onUpdateForm { state ->
                                                        val list = state.steps.toMutableList()
                                                        val moved = list.removeAt(index)
                                                        list.add(index + 1, moved)
                                                        state.copy(steps = list)
                                                    }
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ArrowDownward,
                                                    contentDescription = "انتقال به پایین",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            onUpdateForm { state ->
                                                val list = state.steps.toMutableList()
                                                list.removeAt(index)
                                                state.copy(steps = list)
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "حذف مرحله",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        ChecklistAttachmentsSection(
                            attachments = form.attachments,
                            isEditable = true,
                            isPickingAttachment = isPickingAttachment,
                            onAddAttachmentsClick = onPickAttachments,
                            onOpenAttachment = onOpenAttachment,
                            onRemoveAttachment = { item -> onRemoveAttachment(item.id) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { if (!isSaving) onSave() },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("checklist_bottom_save_btn")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (form.isEditing) "ذخیره تغییرات" else "ذخیره چک‌لیست")
                        }
                    }
                }
            }
        }
    }
}

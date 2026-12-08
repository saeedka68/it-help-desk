package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ReferenceFilter
import com.example.data.ReferenceItemUi
import com.example.data.local.CustomReferenceKind
import com.example.ui.ReferenceEntryEditorState
import com.example.ui.ReferenceSectionUiState
import com.example.ui.components.CloudFormHeaderBar
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortErrorReferenceSection(
    state: ReferenceSectionUiState,
    accentColor: Color,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (ReferenceFilter) -> Unit,
    onOpenAdd: () -> Unit,
    onOpenEdit: (ReferenceItemUi) -> Unit,
    onRequestDelete: (ReferenceItemUi) -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CloudSurfaceCard(cornerRadius = 26.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مرجع پورت‌ها و کدهای خطا",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${state.filteredItems.size} مورد نمایش داده‌شده (${state.customCount} مورد سفارشی)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    CloudPillButton(
                        text = "+ افزودن مورد جدید",
                        icon = Icons.Rounded.Add,
                        isCompact = true,
                        containerColor = accentColor,
                        onClick = onOpenAdd,
                        modifier = Modifier.testTag("ref_add_custom_btn")
                    )
                }

                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("جستجوی شماره پورت، کد خطا یا توضیح (مثل 445، 502، SMB)...") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن جستجو")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ref_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReferenceFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.selectedFilter == filter,
                            onClick = { onFilterSelect(filter) },
                            label = { Text(filter.labelFa) },
                            modifier = Modifier.testTag("ref_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (state.filteredItems.isEmpty()) {
            CloudSurfaceCard(cornerRadius = 24.dp, elevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "موردی مطابق جستجو یا فیلتر انتخاب‌شده یافت نشد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextButtonAdd(onOpenAdd)
                }
            }
        } else {
            state.filteredItems.forEach { item ->
                ReferenceItemCard(
                    item = item,
                    accentColor = accentColor,
                    onCopy = {
                        val copySummary = buildString {
                            append(item.codeOrPort)
                            if (item.protocolOrSource.isNotBlank()) {
                                append(" (").append(item.protocolOrSource).append(")")
                            }
                            append(" - ").append(item.titleFa)
                            if (item.descriptionFa.isNotBlank()) {
                                append("\n").append(item.descriptionFa)
                            }
                        }
                        onCopyText(copySummary, "اطلاعات «${item.codeOrPort}» کپی شد")
                    },
                    onEdit = { onOpenEdit(item) },
                    onDelete = { onRequestDelete(item) },
                    isDark = cloudTokens.isDark
                )
            }
        }
    }
}

@Composable
private fun OutlinedTextButtonAdd(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("افزودن مورد جدید")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReferenceItemCard(
    item: ReferenceItemUi,
    accentColor: Color,
    isDark: Boolean,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    CloudSurfaceCard(
        cornerRadius = 22.dp,
        elevation = 5.dp,
        modifier = Modifier.testTag("ref_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = if (isDark) 0.25f else 0.14f)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = item.codeOrPort,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cloudTokens.cloudSurfaceElevated
                    ) {
                        Text(
                            text = item.kind,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (item.protocolOrSource.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = item.protocolOrSource,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (item.isCustom) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.testTag("ref_custom_badge_${item.id}")
                        ) {
                            Text(
                                text = "سفارشی",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ref_copy_btn_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "کپی اطلاعات",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (item.isCustom) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ref_edit_btn_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "ویرایش مورد سفارشی",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ref_delete_btn_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "حذف مورد سفارشی",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = item.titleFa,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.descriptionFa.isNotBlank()) {
                Text(
                    text = item.descriptionFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.noteFa.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cloudTokens.cloudSurfaceElevated,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "یادداشت: ${item.noteFa}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ReferenceEntryEditorDialog(
    form: ReferenceEntryEditorState,
    isSaving: Boolean,
    onUpdateForm: ((ReferenceEntryEditorState) -> ReferenceEntryEditorState) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cloudTokens.cloudSurface,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CloudFormHeaderBar(
                    title = if (form.isEditing) "ویرایش مورد سفارشی" else "افزودن پورت یا کد خطای جدید",
                    onSave = onSave,
                    onClose = onDismiss,
                    saveContentDescription = if (form.isEditing) "ذخیره تغییرات" else "افزودن",
                    closeContentDescription = "بستن",
                    isSaving = isSaving,
                    saveEnabled = !isSaving,
                    closeEnabled = !isSaving,
                    saveTestTag = "ref_editor_header_save_btn",
                    closeTestTag = "ref_editor_close_btn"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "نوع مورد",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CustomReferenceKind.allOptions.forEach { kind ->
                            FilterChip(
                                selected = form.kind == kind,
                                onClick = { onUpdateForm { it.copy(kind = kind) } },
                                label = { Text(kind) },
                                modifier = Modifier.testTag("ref_editor_kind_$kind")
                            )
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = form.codeOrPort,
                            onValueChange = { value -> onUpdateForm { it.copy(codeOrPort = value) } },
                            label = { Text("شماره پورت یا کد خطا *") },
                            placeholder = { Text("مثلاً 8443 یا 0x80070005") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ref_editor_code_input")
                        )

                        OutlinedTextField(
                            value = form.protocolOrSource,
                            onValueChange = { value -> onUpdateForm { it.copy(protocolOrSource = value) } },
                            label = { Text("پروتکل یا منبع (اختیاری)") },
                            placeholder = { Text("TCP / UDP / Windows / Nginx") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ref_editor_protocol_input")
                        )
                    }

                    OutlinedTextField(
                        value = form.titleFa,
                        onValueChange = { value -> onUpdateForm { it.copy(titleFa = value) } },
                        label = { Text("عنوان فارسی *") },
                        placeholder = { Text("مثلاً پنل فایروال یا خطای دسترسی") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ref_editor_title_input")
                    )

                    OutlinedTextField(
                        value = form.descriptionFa,
                        onValueChange = { value -> onUpdateForm { it.copy(descriptionFa = value) } },
                        label = { Text("توضیحات (اختیاری)") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ref_editor_desc_input")
                    )

                    OutlinedTextField(
                        value = form.noteFa,
                        onValueChange = { value -> onUpdateForm { it.copy(noteFa = value) } },
                        label = { Text("راهنمای رفع خطا / یادداشت (اختیاری)") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ref_editor_note_input")
                    )
                }

                if (form.validationErrorFa != null) {
                    Text(
                        text = form.validationErrorFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("ref_editor_error_text")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("ref_editor_cancel_btn")
                    ) {
                        Text("انصراف")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onSave,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("ref_editor_save_btn")
                    ) {
                        Text(if (form.isEditing) "ذخیره تغییرات" else "افزودن")
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteCustomReferenceConfirmDialog(
    item: ReferenceItemUi,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("حذف مورد سفارشی") },
        text = {
            Text("آیا می‌خواهید مورد «${item.codeOrPort} — ${item.titleFa}» را برای همیشه حذف کنید؟")
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("ref_delete_confirm_btn")
            ) {
                Text("حذف", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ref_delete_cancel_btn")
            ) {
                Text("انصراف")
            }
        }
    )
}

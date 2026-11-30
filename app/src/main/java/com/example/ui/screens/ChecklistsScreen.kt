package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChecklistWithSteps
import com.example.data.local.ChecklistAttachmentItem
import com.example.ui.ChecklistsUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChecklistsScreen(
    uiState: ChecklistsUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onAddChecklist: () -> Unit,
    onEditChecklist: (ChecklistWithSteps) -> Unit,
    onToggleStep: (stepId: String, isCompleted: Boolean) -> Unit,
    onResetSteps: (checklistId: String) -> Unit,
    onDeleteChecklist: (ChecklistWithSteps) -> Unit,
    onOpenAttachment: (ChecklistAttachmentItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navChecklistsAccent
    val doneColor = if (cloudTokens.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

    var activeRunnerChecklistId by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<ChecklistWithSteps?>(null) }

    val activeRunnerItem = remember(activeRunnerChecklistId, uiState.items) {
        activeRunnerChecklistId?.let { id -> uiState.items.find { it.checklist.id == id } }
    }

    if (activeRunnerItem != null) {
        ChecklistRunnerDialog(
            item = activeRunnerItem,
            onToggleStep = onToggleStep,
            onResetSteps = { onResetSteps(activeRunnerItem.checklist.id) },
            onEdit = {
                activeRunnerChecklistId = null
                onEditChecklist(activeRunnerItem)
            },
            onOpenAttachment = onOpenAttachment,
            onDismiss = { activeRunnerChecklistId = null }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف چک‌لیست") },
            text = { Text("آیا می‌خواهید چک‌لیست «${target.checklist.title}» و تمام مراحل آن حذف شوند؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (activeRunnerChecklistId == target.checklist.id) {
                            activeRunnerChecklistId = null
                        }
                        onDeleteChecklist(target)
                        deleteTarget = null
                    }
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    val totalChecklists = uiState.items.size
    val completedChecklists = uiState.items.count { it.isAllDone }
    val filtered = uiState.filteredItems

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("checklists_lazy_column")
    ) {
        // Header Summary + Search + Category Filter
        item(key = "checklists_header") {
            CloudSurfaceCard(
                cornerRadius = 26.dp,
                elevation = 8.dp,
                accentBorderColor = accent.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FactCheck,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "چک‌لیست‌ها و راهنمای عملیات",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$totalChecklists چک‌لیست • $completedChecklists تکمیل‌شده",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("جستجو در عنوان یا مراحل چک‌لیست...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن جستجو")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checklists_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.availableCategories.forEach { cat ->
                            val selected = uiState.selectedCategory == cat
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) accent else cloudTokens.cloudSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onSelectCategory(cat) }
                            ) {
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "checklists_empty") {
                CloudSurfaceCard(
                    cornerRadius = 24.dp,
                    elevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAddCheck,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (uiState.items.isEmpty()) {
                                "هنوز چک‌لیستی ثبت نشده است"
                            } else {
                                "چک‌لیستی با این فیلتر پیدا نشد"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "می‌توانید برای عیب‌یابی شبکه، راه‌اندازی سرور یا پذیرش کاربر جدید چک‌لیست گام‌به‌گام بسازید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CloudPillButton(
                            text = "ایجاد چک‌لیست جدید",
                            icon = Icons.Rounded.Add,
                            containerColor = accent,
                            contentColor = Color.White,
                            onClick = onAddChecklist
                        )
                    }
                }
            }
        } else {
            items(
                items = filtered,
                key = { it.checklist.id }
            ) { item ->
                val progressColor = if (item.isAllDone) doneColor else accent
                CloudSurfaceCard(
                    cornerRadius = 24.dp,
                    elevation = 6.dp,
                    accentBorderColor = if (item.isAllDone) doneColor.copy(alpha = 0.45f) else null,
                    modifier = Modifier.testTag("checklist_card_${item.checklist.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeRunnerChecklistId = item.checklist.id }
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Category + Attachment Badge + Progress Badge FlowRow
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.13f),
                                border = BorderStroke(0.7.dp, accent.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = item.checklist.category,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            if (item.attachments.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(
                                        0.7.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier.testTag("checklist_attachments_badge_${item.checklist.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AttachFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "${item.attachments.size} ضمیمه",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = progressColor.copy(alpha = 0.14f),
                                border = BorderStroke(0.7.dp, progressColor.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (item.isAllDone) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = doneColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = "${item.completedCount} از ${item.totalCount} (${item.progressPercent}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = progressColor
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = item.checklist.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (item.checklist.description.isNotBlank()) {
                                Text(
                                    text = item.checklist.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            color = progressColor,
                            trackColor = progressColor.copy(alpha = 0.15f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )

                        // Preview first 2 steps
                        if (item.steps.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                item.steps.take(2).forEachIndexed { idx, step ->
                                    Text(
                                        text = "${if (step.isCompleted) "✓" else "${idx + 1}."} ${step.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (step.isCompleted) doneColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.steps.size > 2) {
                                    Text(
                                        text = "و ${item.steps.size - 2} مرحله دیگر... (برای اجرا لمس کنید)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent
                                    )
                                }
                            }
                        }

                        // Action Buttons Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onResetSteps(item.checklist.id) },
                                enabled = item.completedCount > 0,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_checklist_${item.checklist.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("بازنشانی مراحل", style = MaterialTheme.typography.labelMedium)
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onEditChecklist(item) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("edit_checklist_${item.checklist.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "ویرایش چک‌لیست",
                                        tint = accent
                                    )
                                }
                                IconButton(
                                    onClick = { deleteTarget = item },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_checklist_${item.checklist.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "حذف چک‌لیست",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

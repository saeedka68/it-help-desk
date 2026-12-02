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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NoteFollowUp
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteFollowUpStatus
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.VaultEntryCodec
import com.example.ui.theme.LocalCloudTokens

@Composable
fun NoteFollowUpsSection(
    followUpsJson: String,
    onUpdateFollowUpsJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navNotesAccent
    val items = remember(followUpsJson) { NoteFollowUpCodec.decode(followUpsJson) }

    var editingItem by remember { mutableStateOf<NoteFollowUp?>(null) }
    var showAddOrEditDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<NoteFollowUp?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (items.isNotEmpty()) accent.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("note_followups_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "سوابق پیگیری",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (items.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.13f),
                            border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "${VaultEntryCodec.toPersianDigits(items.size)} مورد",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        editingItem = null
                        showAddOrEditDialog = true
                    },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("note_add_followup_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "ثبت پیگیری جدید",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "هنوز پیگیری‌ای ثبت نشده است. می‌توانید تماس‌ها، تیکت‌ها و اقدامات بعدی این یادداشت را به ترتیب زمانی ثبت کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("note_followups_empty_text")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { item ->
                        FollowUpTimelineCard(
                            item = item,
                            onEdit = {
                                editingItem = item
                                showAddOrEditDialog = true
                            },
                            onRequestDelete = {
                                deleteCandidate = item
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddOrEditDialog) {
        FollowUpEditorDialog(
            editingItem = editingItem,
            onDismiss = {
                showAddOrEditDialog = false
                editingItem = null
            },
            onSave = { dateLabelFa, status, summary ->
                val current = NoteFollowUpCodec.decode(followUpsJson)
                val target = editingItem
                val updated = if (target == null) {
                    current + NoteFollowUpCodec.createNewFollowUp(
                        summary = summary,
                        status = status,
                        dateLabelFa = dateLabelFa
                    )
                } else {
                    current.map {
                        if (it.id == target.id) {
                            it.copy(
                                dateLabelFa = dateLabelFa.trim().ifBlank { it.dateLabelFa },
                                status = status.trim(),
                                summary = summary.trim()
                            )
                        } else {
                            it
                        }
                    }
                }
                onUpdateFollowUpsJson(NoteFollowUpCodec.encode(updated))
                showAddOrEditDialog = false
                editingItem = null
            }
        )
    }

    deleteCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("حذف سابقه پیگیری") },
            text = {
                Text("آیا از حذف پیگیری تاریخ «${candidate.dateLabelFa}» اطمینان دارید؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = items.filterNot { it.id == candidate.id }
                        onUpdateFollowUpsJson(NoteFollowUpCodec.encode(updated))
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("note_followup_delete_confirm_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("انصراف")
                }
            },
            modifier = Modifier.testTag("note_followup_delete_confirm_dialog")
        )
    }
}

@Composable
private fun FollowUpTimelineCard(
    item: NoteFollowUp,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val statusColor = resolveFollowUpStatusColor(item.status, cloudTokens.isDark)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cloudTokens.cloudSurface,
        border = BorderStroke(0.9.dp, statusColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_followup_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.dateLabelFa,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.status.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.12f),
                            border = BorderStroke(0.7.dp, statusColor.copy(alpha = 0.38f))
                        ) {
                            Text(
                                text = item.status,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("note_edit_followup_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش پیگیری",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("note_delete_followup_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف پیگیری",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FollowUpEditorDialog(
    editingItem: NoteFollowUp?,
    onDismiss: () -> Unit,
    onSave: (dateLabelFa: String, status: String, summary: String) -> Unit
) {
    val initialDate = remember(editingItem) {
        editingItem?.dateLabelFa ?: PersianCalendarUtils.toPersianDigits(
            PersianCalendarUtils.formatJalaliDateTimeNumeric(System.currentTimeMillis())
        )
    }
    var dateLabel by remember(editingItem) { mutableStateOf(initialDate) }
    var statusText by remember(editingItem) {
        mutableStateOf(editingItem?.status ?: NoteFollowUpStatus.FOLLOWED_UP)
    }
    var summaryText by remember(editingItem) { mutableStateOf(editingItem?.summary.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingItem == null) "ثبت پیگیری جدید" else "ویرایش پیگیری",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = dateLabel,
                    onValueChange = { dateLabel = it },
                    label = { Text("تاریخ و ساعت (شمسی)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_followup_date_input")
                )

                Text(
                    text = "وضعیت پیگیری:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NoteFollowUpStatus.presets.forEachIndexed { idx, preset ->
                        FilterChip(
                            selected = statusText == preset,
                            onClick = { statusText = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("note_followup_status_$idx")
                        )
                    }
                }

                OutlinedTextField(
                    value = statusText,
                    onValueChange = { statusText = it },
                    label = { Text("برچسب وضعیت (قابل ویرایش)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_followup_custom_status_input")
                )

                OutlinedTextField(
                    value = summaryText,
                    onValueChange = {
                        summaryText = it
                        errorMsg = null
                    },
                    label = { Text("شرح اقدام یا نتیجه پیگیری *") },
                    minLines = 3,
                    maxLines = 6,
                    isError = errorMsg != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_followup_summary_input")
                )

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (summaryText.trim().isEmpty()) {
                        errorMsg = "شرح پیگیری نمی‌تواند خالی باشد."
                        return@TextButton
                    }
                    onSave(dateLabel, statusText, summaryText)
                },
                modifier = Modifier.testTag("note_followup_save_btn")
            ) {
                Text(if (editingItem == null) "ثبت پیگیری" else "ذخیره تغییرات")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
        modifier = Modifier.testTag("note_followup_editor_dialog")
    )
}

private fun resolveFollowUpStatusColor(status: String, isDark: Boolean): Color {
    return when (status.trim()) {
        NoteFollowUpStatus.RESOLVED -> if (isDark) Color(0xFF34D399) else Color(0xFF047857)
        NoteFollowUpStatus.NEEDS_FOLLOW_UP -> if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
        NoteFollowUpStatus.WAITING_RESPONSE -> if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
        else -> if (isDark) Color(0xFF2DD4BF) else Color(0xFF0F766E)
    }
}

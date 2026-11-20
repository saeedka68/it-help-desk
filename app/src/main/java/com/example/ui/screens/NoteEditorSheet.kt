package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.NoteEntity
import com.example.ui.components.CloudPillButton
import com.example.ui.theme.LocalCloudTokens

private val presetNoteTags = listOf(
    "شبکه",
    "عیب‌یابی",
    "یادآوری",
    "امنیت",
    "اسکریپت",
    "عمومی"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorSheet(
    categories: List<CommandCategoryEntity>,
    commands: List<CommandItemEntity>,
    editingNote: NoteEntity?,
    initialLinkedCategoryId: String? = null,
    initialLinkedCommandId: String? = null,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        content: String,
        tag: String,
        linkedCategoryId: String?,
        linkedCategoryTitleSnapshot: String,
        linkedCommandId: String?,
        linkedCommandTitleSnapshot: String,
        isPinned: Boolean
    ) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current

    val initialTitle = remember(editingNote?.id) { editingNote?.title.orEmpty() }
    val initialContent = remember(editingNote?.id) { editingNote?.content.orEmpty() }
    val initialTag = remember(editingNote?.id) { editingNote?.tag.orEmpty() }
    val initialTagPreset = remember(editingNote?.id) {
        when {
            initialTag.isBlank() -> ""
            presetNoteTags.any { it.equals(initialTag, ignoreCase = true) } ->
                presetNoteTags.first { it.equals(initialTag, ignoreCase = true) }
            else -> "__CUSTOM__"
        }
    }
    val initialCustomTag = remember(editingNote?.id) {
        if (initialTagPreset == "__CUSTOM__") initialTag else ""
    }
    val initialCatId = remember(editingNote?.id, initialLinkedCategoryId) {
        editingNote?.linkedCategoryId ?: initialLinkedCategoryId?.takeIf { it.isNotBlank() }
    }
    val initialCmdId = remember(editingNote?.id, initialLinkedCommandId) {
        editingNote?.linkedCommandId ?: initialLinkedCommandId?.takeIf { it.isNotBlank() }
    }
    val initialPinned = remember(editingNote?.id) { editingNote?.isPinned ?: false }

    var title by remember(editingNote?.id) { mutableStateOf(initialTitle) }
    var content by remember(editingNote?.id) { mutableStateOf(initialContent) }
    var selectedTagPreset by remember(editingNote?.id) { mutableStateOf(initialTagPreset) }
    var customTagInput by remember(editingNote?.id) { mutableStateOf(initialCustomTag) }
    var linkedCategoryId by remember(editingNote?.id, initialLinkedCategoryId) { mutableStateOf(initialCatId) }
    var linkedCommandId by remember(editingNote?.id, initialLinkedCommandId) { mutableStateOf(initialCmdId) }
    var isPinned by remember(editingNote?.id) { mutableStateOf(initialPinned) }

    var catMenuExpanded by remember { mutableStateOf(false) }
    var cmdMenuExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val resolvedTag = when (selectedTagPreset) {
        "__CUSTOM__" -> customTagInput.trim()
        else -> selectedTagPreset
    }

    val hasUnsavedChanges by remember(
        editingNote?.id,
        initialTitle,
        initialContent,
        initialTag,
        initialCatId,
        initialCmdId,
        initialPinned
    ) {
        derivedStateOf {
            if (editingNote == null) {
                title.isNotBlank() ||
                    content.isNotBlank() ||
                    resolvedTag.isNotBlank() ||
                    isPinned ||
                    linkedCategoryId != initialCatId ||
                    linkedCommandId != initialCmdId
            } else {
                title != initialTitle ||
                    content != initialContent ||
                    resolvedTag != initialTag ||
                    linkedCategoryId != initialCatId ||
                    linkedCommandId != initialCmdId ||
                    isPinned != initialPinned
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { targetValue ->
            if (targetValue == SheetValue.Hidden && hasUnsavedChanges) {
                showDiscardDialog = true
                false
            } else {
                true
            }
        }
    )

    fun requestClose() {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    val selectedCategory = categories.find { it.id == linkedCategoryId }
    val selectedCommand = commands.find { it.id == linkedCommandId }
    val filteredCommands = remember(commands, linkedCategoryId) {
        if (linkedCategoryId.isNullOrBlank()) commands
        else commands.filter { it.categoryId == linkedCategoryId }
    }

    ModalBottomSheet(
        onDismissRequest = { requestClose() },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !hasUnsavedChanges),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        BackHandler(enabled = hasUnsavedChanges) {
            showDiscardDialog = true
        }

        if (showDiscardDialog) {
            AlertDialog(
                onDismissRequest = { showDiscardDialog = false },
                title = { Text("خروج بدون ذخیره؟") },
                text = {
                    Text(
                        if (editingNote == null) {
                            "یادداشت جدید هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟"
                        } else {
                            "تغییرات یادداشت هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟"
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onDismiss()
                        },
                        modifier = Modifier.testTag("note_discard_exit_btn")
                    ) {
                        Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.testTag("note_stay_continue_btn")
                    ) {
                        Text("ماندن و ادامه")
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (editingNote == null) "افزودن یادداشت جدید" else "ویرایش یادداشت",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(
                    onClick = { requestClose() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    validationError = null
                },
                label = { Text("عنوان یادداشت *") },
                placeholder = { Text("مثال: تنظیمات DNS سرور داخلی") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_note_title")
            )

            OutlinedTextField(
                value = content,
                onValueChange = {
                    content = it
                    validationError = null
                },
                label = { Text("متن یادداشت *") },
                placeholder = { Text("جزئیات، IPها، نکات عیب‌یابی یا خروجی مهم را بنویسید...") },
                minLines = 3,
                maxLines = 7,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_note_content")
            )

            // Optional Tag Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "برچسب یادداشت (اختیاری)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val noTagSelected = selectedTagPreset.isEmpty()
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (noTagSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (noTagSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedTagPreset = "" }
                            .testTag("note_tag_none")
                    ) {
                        Text(
                            text = "بدون برچسب",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (noTagSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    presetNoteTags.forEach { tag ->
                        val isSelected = selectedTagPreset == tag
                        val tagColor = noteTagColor(tag, cloudTokens.isDark)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) tagColor else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) tagColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedTagPreset = tag }
                                .testTag("note_tag_chip_$tag")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else tagColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val isCustomTag = selectedTagPreset == "__CUSTOM__"
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isCustomTag) cloudTokens.navNotesAccent else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isCustomTag) cloudTokens.navNotesAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedTagPreset = "__CUSTOM__" }
                            .testTag("note_tag_custom")
                    ) {
                        Text(
                            text = "برچسب دلخواه",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isCustomTag) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (selectedTagPreset == "__CUSTOM__") {
                    OutlinedTextField(
                        value = customTagInput,
                        onValueChange = { customTagInput = it },
                        label = { Text("نام برچسب دلخواه") },
                        placeholder = { Text("مثال: فایروال، اکتیو دایرکتوری، مشتری...") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_custom_note_tag")
                    )
                }
            }

            // Optional Linked Category Picker
            Box(modifier = Modifier.fillMaxWidth()) {
                val catLabel = when {
                    selectedCategory != null -> selectedCategory.titleFa
                    !linkedCategoryId.isNullOrBlank() && editingNote?.linkedCategoryTitleSnapshot?.isNotBlank() == true ->
                        "${editingNote.linkedCategoryTitleSnapshot} (حذف‌شده)"
                    else -> "بدون ارجاع به دسته‌بندی"
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { catMenuExpanded = true }
                        .testTag("note_category_selector")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "دسته‌بندی مرتبط (اختیاری)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = catLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!linkedCategoryId.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    linkedCategoryId = null
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LinkOff,
                                    contentDescription = "حذف ارجاع دسته‌بندی",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                DropdownMenu(
                    expanded = catMenuExpanded,
                    onDismissRequest = { catMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("بدون ارجاع به دسته‌بندی") },
                        onClick = {
                            linkedCategoryId = null
                            catMenuExpanded = false
                        }
                    )
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.titleFa) },
                            onClick = {
                                linkedCategoryId = cat.id
                                if (linkedCommandId != null && commands.find { it.id == linkedCommandId }?.categoryId != cat.id) {
                                    linkedCommandId = null
                                }
                                catMenuExpanded = false
                            }
                        )
                    }
                }
            }

            // Optional Linked Command Picker
            Box(modifier = Modifier.fillMaxWidth()) {
                val cmdLabel = when {
                    selectedCommand != null -> selectedCommand.titleFa
                    !linkedCommandId.isNullOrBlank() && editingNote?.linkedCommandTitleSnapshot?.isNotBlank() == true ->
                        "${editingNote.linkedCommandTitleSnapshot} (حذف‌شده)"
                    else -> "بدون ارجاع به دستور"
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { cmdMenuExpanded = true }
                        .testTag("note_command_selector")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = cloudTokens.navNotesAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "دستور مرتبط (اختیاری)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cloudTokens.navNotesAccent
                                )
                                Text(
                                    text = cmdLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!linkedCommandId.isNullOrBlank()) {
                            IconButton(
                                onClick = { linkedCommandId = null },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LinkOff,
                                    contentDescription = "حذف ارجاع دستور",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                DropdownMenu(
                    expanded = cmdMenuExpanded,
                    onDismissRequest = { cmdMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("بدون ارجاع به دستور") },
                        onClick = {
                            linkedCommandId = null
                            cmdMenuExpanded = false
                        }
                    )
                    filteredCommands.forEach { cmd ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${cmd.titleFa} (${cmd.shellType})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                linkedCommandId = cmd.id
                                if (linkedCategoryId.isNullOrBlank()) {
                                    linkedCategoryId = cmd.categoryId
                                }
                                cmdMenuExpanded = false
                            }
                        )
                    }
                }
            }

            // Pin Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = if (isPinned) cloudTokens.notePinText else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "سنجاق کردن در بالای دفترچه یادداشت",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isPinned,
                    onCheckedChange = { isPinned = it }
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            CloudPillButton(
                text = if (editingNote == null) "ذخیره یادداشت" else "ثبت تغییرات یادداشت",
                icon = Icons.Rounded.Save,
                containerColor = cloudTokens.navNotesAccent,
                contentColor = Color.White,
                onClick = {
                    when {
                        title.isBlank() -> validationError = "عنوان یادداشت را وارد کنید."
                        content.isBlank() -> validationError = "متن یادداشت را وارد کنید."
                        else -> {
                            val catSnapshot = selectedCategory?.titleFa
                                ?: if (!linkedCategoryId.isNullOrBlank()) editingNote?.linkedCategoryTitleSnapshot.orEmpty() else ""
                            val cmdSnapshot = selectedCommand?.titleFa
                                ?: if (!linkedCommandId.isNullOrBlank()) editingNote?.linkedCommandTitleSnapshot.orEmpty() else ""
                            onSave(
                                editingNote?.id,
                                title,
                                content,
                                resolvedTag,
                                linkedCategoryId,
                                catSnapshot,
                                linkedCommandId,
                                cmdSnapshot,
                                isPinned
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_note_button")
            )
        }
    }
}

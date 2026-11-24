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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.ui.NoteEditorFormState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.extractSelectedText
import com.example.ui.components.normalizeSelectedCommandText
import com.example.ui.components.rememberNoteSelectionTextToolbar
import com.example.ui.editorPresetNoteTags
import com.example.ui.theme.LocalCloudTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    form: NoteEditorFormState,
    draftSavedAt: Long?,
    categories: List<CommandCategoryEntity>,
    commands: List<CommandItemEntity>,
    onUpdateForm: ((NoteEditorFormState) -> NoteEditorFormState) -> Unit,
    onRestoreDraft: () -> Unit,
    onDismissDraft: () -> Unit,
    onNavigateBackClean: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onSave: (linkedCategoryTitleSnapshot: String, linkedCommandTitleSnapshot: String) -> Unit,
    onSaveSelectionToCommands: (selectedCommandText: String, linkedCategoryId: String?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current

    var catMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var cmdMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    fun requestExit() {
        if (form.hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onNavigateBackClean()
        }
    }

    // Intercept system Back identically to TopAppBar Back button
    BackHandler(enabled = !showDiscardDialog) {
        requestExit()
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("خروج بدون ذخیره؟") },
            text = {
                Text(
                    if (form.editingNoteId == null) {
                        "یادداشت جدید هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟ با خروج بدون ذخیره، پیش‌نویس موقت نیز حذف می‌شود."
                    } else {
                        "تغییرات یادداشت هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟ با خروج بدون ذخیره، پیش‌نویس موقت نیز حذف می‌شود."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDiscardAndExit()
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

    val selectedCategory = categories.find { it.id == form.linkedCategoryId }
    val selectedCommand = commands.find { it.id == form.linkedCommandId }
    val filteredCommands = remember(commands, form.linkedCategoryId) {
        if (form.linkedCategoryId.isNullOrBlank()) commands
        else commands.filter { it.categoryId == form.linkedCategoryId }
    }

    fun triggerSave() {
        when {
            form.title.isBlank() -> validationError = "عنوان یادداشت را وارد کنید."
            form.content.isBlank() -> validationError = "متن یادداشت را وارد کنید."
            else -> {
                val catSnapshot = selectedCategory?.titleFa
                    ?: if (!form.linkedCategoryId.isNullOrBlank()) form.initialCategoryTitleSnapshot else ""
                val cmdSnapshot = selectedCommand?.titleFa
                    ?: if (!form.linkedCommandId.isNullOrBlank()) form.initialCommandTitleSnapshot else ""
                onSave(catSnapshot, cmdSnapshot)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0.dp),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { requestExit() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("note_editor_top_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (form.editingNoteId == null) "افزودن یادداشت جدید" else "ویرایش یادداشت",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (form.hasUnsavedChanges) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (draftSavedAt != null) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = cloudTokens.navNotesAccent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "پیش‌نویس خودکار ذخیره شد",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cloudTokens.navNotesAccent
                                        )
                                    } else {
                                        Text(
                                            text = "در حال ذخیره پیش‌نویس...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { triggerSave() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("note_editor_top_save")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                tint = cloudTokens.navNotesAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "ذخیره",
                                color = cloudTokens.navNotesAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            form.availableRecoveryDraft?.let { recovery ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, cloudTokens.navNotesAccent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_recovery_draft_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                tint = cloudTokens.navNotesAccent
                            )
                            Text(
                                text = "پیش‌نویس ذخیره‌نشده قبلی یافت شد",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val previewText = recovery.title.ifBlank { recovery.content }.trim()
                        if (previewText.isNotEmpty()) {
                            Text(
                                text = "متن پیش‌نویس: $previewText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CloudPillButton(
                                text = "بازیابی پیش‌نویس",
                                icon = Icons.Rounded.Restore,
                                isCompact = true,
                                containerColor = cloudTokens.navNotesAccent,
                                contentColor = Color.White,
                                onClick = {
                                    validationError = null
                                    onRestoreDraft()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("note_restore_draft_btn")
                            )
                            TextButton(
                                onClick = onDismissDraft,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("note_dismiss_draft_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("حذف پیش‌نویس", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = form.title,
                        onValueChange = { newVal ->
                            validationError = null
                            onUpdateForm { it.copy(title = newVal) }
                        },
                        label = { Text("عنوان یادداشت *") },
                        placeholder = { Text("مثال: تنظیمات DNS سرور داخلی") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_note_title")
                    )

                    var contentFieldValue by remember(form.editingNoteId) {
                        mutableStateOf(
                            TextFieldValue(
                                text = form.content,
                                selection = TextRange(form.content.length)
                            )
                        )
                    }
                    LaunchedEffect(form.content) {
                        if (contentFieldValue.text != form.content) {
                            contentFieldValue = TextFieldValue(
                                text = form.content,
                                selection = TextRange(form.content.length)
                            )
                        }
                    }

                    val saveToCommandsLabel = stringResource(R.string.action_save_to_commands)
                    val editorSelectionToolbar = rememberNoteSelectionTextToolbar(
                        saveToCommandsLabel = saveToCommandsLabel,
                        canSaveSelection = {
                            !contentFieldValue.selection.collapsed &&
                                extractSelectedText(contentFieldValue).isNotBlank()
                        },
                        onSaveToCommands = { _ ->
                            val rawSelected = extractSelectedText(contentFieldValue)
                            val normalized = normalizeSelectedCommandText(rawSelected)
                            if (normalized.isNotBlank()) {
                                val collapsePos = maxOf(
                                    contentFieldValue.selection.start,
                                    contentFieldValue.selection.end
                                ).coerceIn(0, contentFieldValue.text.length)
                                contentFieldValue = contentFieldValue.copy(selection = TextRange(collapsePos))
                                onSaveSelectionToCommands(normalized, form.linkedCategoryId)
                            }
                        }
                    )

                    CompositionLocalProvider(LocalTextToolbar provides editorSelectionToolbar) {
                        OutlinedTextField(
                            value = contentFieldValue,
                            onValueChange = { nextValue ->
                                contentFieldValue = nextValue
                                if (nextValue.text != form.content) {
                                    validationError = null
                                    onUpdateForm { it.copy(content = nextValue.text) }
                                }
                            },
                            label = { Text("متن یادداشت *") },
                            placeholder = { Text("جزئیات، IPها، نکات عیب‌یابی یا خروجی مهم را بنویسید...") },
                            minLines = 5,
                            maxLines = 12,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_note_content")
                        )
                    }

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
                            val noTagSelected = form.selectedTagPreset.isEmpty()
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
                                    .clickable {
                                        onUpdateForm { it.copy(selectedTagPreset = "") }
                                    }
                                    .testTag("note_tag_none")
                            ) {
                                Text(
                                    text = "بدون برچسب",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (noTagSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }

                            editorPresetNoteTags.forEach { tag ->
                                val isSelected = form.selectedTagPreset == tag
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
                                        .clickable {
                                            onUpdateForm { it.copy(selectedTagPreset = tag) }
                                        }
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

                            val isCustomTag = form.selectedTagPreset == "__CUSTOM__"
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
                                    .clickable {
                                        onUpdateForm { it.copy(selectedTagPreset = "__CUSTOM__") }
                                    }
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

                        if (form.selectedTagPreset == "__CUSTOM__") {
                            OutlinedTextField(
                                value = form.customTagInput,
                                onValueChange = { newVal ->
                                    onUpdateForm { it.copy(customTagInput = newVal) }
                                },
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
                            !form.linkedCategoryId.isNullOrBlank() && form.initialCategoryTitleSnapshot.isNotBlank() ->
                                "${form.initialCategoryTitleSnapshot} (حذف‌شده)"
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
                                if (!form.linkedCategoryId.isNullOrBlank()) {
                                    IconButton(
                                        onClick = {
                                            onUpdateForm { it.copy(linkedCategoryId = null) }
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
                                    onUpdateForm { it.copy(linkedCategoryId = null) }
                                    catMenuExpanded = false
                                }
                            )
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.titleFa) },
                                    onClick = {
                                        onUpdateForm { state ->
                                            val resetCmd = state.linkedCommandId != null &&
                                                commands.find { it.id == state.linkedCommandId }?.categoryId != cat.id
                                            state.copy(
                                                linkedCategoryId = cat.id,
                                                linkedCommandId = if (resetCmd) null else state.linkedCommandId
                                            )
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
                            !form.linkedCommandId.isNullOrBlank() && form.initialCommandTitleSnapshot.isNotBlank() ->
                                "${form.initialCommandTitleSnapshot} (حذف‌شده)"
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
                                if (!form.linkedCommandId.isNullOrBlank()) {
                                    IconButton(
                                        onClick = {
                                            onUpdateForm { it.copy(linkedCommandId = null) }
                                        },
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
                                    onUpdateForm { it.copy(linkedCommandId = null) }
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
                                        onUpdateForm { state ->
                                            state.copy(
                                                linkedCommandId = cmd.id,
                                                linkedCategoryId = if (state.linkedCategoryId.isNullOrBlank()) cmd.categoryId else state.linkedCategoryId
                                            )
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
                                tint = if (form.isPinned) cloudTokens.notePinText else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "سنجاق کردن در بالای دفترچه یادداشت",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = form.isPinned,
                            onCheckedChange = { checked ->
                                onUpdateForm { it.copy(isPinned = checked) }
                            }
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
                        text = if (form.editingNoteId == null) "ذخیره یادداشت" else "ثبت تغییرات یادداشت",
                        icon = Icons.Rounded.Save,
                        containerColor = cloudTokens.navNotesAccent,
                        contentColor = Color.White,
                        onClick = { triggerSave() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_note_button")
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

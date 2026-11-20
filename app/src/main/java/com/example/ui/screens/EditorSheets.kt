package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.SavedAttachmentFile
import com.example.ui.components.AttachmentPreviewGallery
import com.example.ui.components.CloudPillButton
import com.example.ui.components.categoryAccentPalette
import com.example.ui.components.categoryIconOptions
import com.example.ui.components.extractCommandPlaceholders
import com.example.ui.components.shellPromptPrefix
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.TerminalAccent
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText
import kotlinx.coroutines.launch

private val presetShellRunners = listOf(
    "CMD",
    "PowerShell",
    "Bash / Linux",
    "Terminal",
    "Python",
    "SQL"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParameterBuilderSheet(
    item: CommandItemEntity,
    placeholders: List<String>,
    onDismiss: () -> Unit,
    onCopyReady: (String, String) -> Unit,
    onShareReady: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val values = remember(item.id) {
        mutableStateMapOf<String, String>().apply {
            placeholders.forEach { put(it, "") }
        }
    }

    val builtCommand = remember(item.command, values.toMap()) {
        var result = item.command
        placeholders.forEach { key ->
            val v = values[key]?.trim().orEmpty()
            if (v.isNotEmpty()) {
                result = result.replace("<$key>", v)
            }
        }
        result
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
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "سفارشی‌سازی پارامترهای دستور",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            Text(
                text = item.titleFa,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            placeholders.forEach { param ->
                val hint = when (param.lowercase()) {
                    "username" -> "مثال: ali.rezaei"
                    "servicename" -> "مثال: Spooler یا wuauserv"
                    "pid" -> "مثال: 4812"
                    "ip" -> "مثال: 192.168.1.10"
                    "port" -> "مثال: 443 یا 3389"
                    else -> "مقدار جایگزین برای <$param>"
                }
                OutlinedTextField(
                    value = values[param].orEmpty(),
                    onValueChange = { values[param] = it },
                    label = { Text("مقدار <$param>") },
                    placeholder = { Text(hint) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("param_input_$param")
                )
            }

            Text(
                text = "پیش‌نمایش دستور آماده:",
                style = MaterialTheme.typography.labelLarge
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(TerminalBg)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Text(
                            text = "${shellPromptPrefix(item.shellType)} ",
                            style = CodeTextStyle,
                            color = TerminalAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = builtCommand,
                            style = CodeTextStyle,
                            color = TerminalText
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CloudPillButton(
                    text = "کپی دستور آماده",
                    icon = Icons.Rounded.ContentCopy,
                    onClick = {
                        onCopyReady(item.id, builtCommand)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_ready_command_button")
                )
                CloudPillButton(
                    text = "ارسال",
                    icon = Icons.Rounded.Share,
                    onClick = {
                        onShareReady(builtCommand)
                        onDismiss()
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shadowTint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandEditorSheet(
    categories: List<CommandCategoryEntity>,
    initialCategoryId: String,
    editingCommand: CommandItemEntity?,
    existingAttachments: List<AttachmentEntity> = emptyList(),
    onViewAttachment: (AttachmentEntity) -> Unit = {},
    onDeleteExistingAttachment: (AttachmentEntity) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        categoryId: String,
        titleFa: String,
        command: String,
        descriptionFa: String,
        notesFa: String,
        requiresAdmin: Boolean,
        shellType: String,
        pendingAttachments: List<SavedAttachmentFile>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialCategoryIdValue = remember(editingCommand?.id, initialCategoryId, categories) {
        editingCommand?.categoryId
            ?: initialCategoryId.ifBlank { categories.firstOrNull()?.id.orEmpty() }
    }
    var selectedCategoryId by remember(editingCommand?.id, initialCategoryId) {
        mutableStateOf(initialCategoryIdValue)
    }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    val initialTitleFa = remember(editingCommand?.id) { editingCommand?.titleFa.orEmpty() }
    val initialCommandText = remember(editingCommand?.id) { editingCommand?.command.orEmpty() }
    val initialDescriptionFa = remember(editingCommand?.id) { editingCommand?.descriptionFa.orEmpty() }
    val initialNotesFa = remember(editingCommand?.id) { editingCommand?.notesFa.orEmpty() }
    val initialRequiresAdmin = remember(editingCommand?.id) { editingCommand?.requiresAdmin ?: true }

    var titleFa by remember(editingCommand?.id) { mutableStateOf(initialTitleFa) }
    var command by remember(editingCommand?.id) { mutableStateOf(initialCommandText) }
    var descriptionFa by remember(editingCommand?.id) { mutableStateOf(initialDescriptionFa) }
    var notesFa by remember(editingCommand?.id) { mutableStateOf(initialNotesFa) }
    var requiresAdmin by remember(editingCommand?.id) { mutableStateOf(initialRequiresAdmin) }

    val initialShell = remember(editingCommand?.id) {
        editingCommand?.shellType?.trim()?.ifBlank { "Terminal" } ?: "Terminal"
    }
    val initialMatch = remember(initialShell) {
        presetShellRunners.find { it.equals(initialShell, ignoreCase = true) }
    }
    var selectedShellPreset by remember(editingCommand?.id) {
        mutableStateOf(initialMatch ?: "__CUSTOM__")
    }
    var customShellInput by remember(editingCommand?.id) {
        mutableStateOf(if (initialMatch == null) initialShell else "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val pendingFiles = remember(editingCommand?.id) { mutableStateListOf<SavedAttachmentFile>() }

    val currentResolvedShell = if (selectedShellPreset == "__CUSTOM__") {
        customShellInput.trim()
    } else {
        selectedShellPreset
    }

    val hasUnsavedChanges by remember(
        editingCommand?.id,
        initialCategoryIdValue,
        initialTitleFa,
        initialCommandText,
        initialDescriptionFa,
        initialNotesFa,
        initialRequiresAdmin,
        initialShell
    ) {
        derivedStateOf {
            if (editingCommand == null) {
                titleFa.isNotBlank() ||
                    command.isNotBlank() ||
                    descriptionFa.isNotBlank() ||
                    notesFa.isNotBlank() ||
                    !requiresAdmin ||
                    selectedCategoryId != initialCategoryIdValue ||
                    currentResolvedShell != initialShell ||
                    pendingFiles.isNotEmpty()
            } else {
                titleFa != initialTitleFa ||
                    command != initialCommandText ||
                    descriptionFa != initialDescriptionFa ||
                    notesFa != initialNotesFa ||
                    requiresAdmin != initialRequiresAdmin ||
                    selectedCategoryId != initialCategoryIdValue ||
                    currentResolvedShell != initialShell ||
                    pendingFiles.isNotEmpty()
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

    fun discardAndClose() {
        pendingFiles.forEach { AttachmentStorage.deleteLocalFile(it.localPath) }
        pendingFiles.clear()
        showDiscardDialog = false
        onDismiss()
    }

    fun requestClose() {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                AttachmentStorage.copyUriToInternalStorage(context, uri, forceIsImage = true)
                    .onSuccess { pendingFiles.add(it) }
                    .onFailure { validationError = "خطا در آپلود تصویر: ${it.localizedMessage}" }
            }
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                AttachmentStorage.copyUriToInternalStorage(context, uri, forceIsImage = false)
                    .onSuccess { pendingFiles.add(it) }
                    .onFailure { validationError = "خطا در آپلود فایل: ${it.localizedMessage}" }
            }
        }
    }

    val selectedCategory = categories.find { it.id == selectedCategoryId } ?: categories.firstOrNull()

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
                        if (editingCommand == null) {
                            "دستور جدید هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟"
                        } else {
                            "تغییرات دستور هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟"
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { discardAndClose() },
                        modifier = Modifier.testTag("command_discard_exit_btn")
                    ) {
                        Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.testTag("command_stay_continue_btn")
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
                    text = if (editingCommand == null) "افزودن دستور جدید" else "ویرایش و تکمیل دستور",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(
                    onClick = { requestClose() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            // Category picker
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { categoryDropdownExpanded = true }
                        .testTag("command_category_selector")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "دسته‌بندی",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = selectedCategory?.titleFa ?: "انتخاب دسته‌بندی",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                DropdownMenu(
                    expanded = categoryDropdownExpanded,
                    onDismissRequest = { categoryDropdownExpanded = false }
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.titleFa) },
                            onClick = {
                                selectedCategoryId = cat.id
                                categoryDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = titleFa,
                onValueChange = {
                    titleFa = it
                    validationError = null
                },
                label = { Text("عنوان فارسی دستور *") },
                placeholder = { Text("مثال: پاک‌سازی حافظه پنهان DNS") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_command_title")
            )

            // Execution environment (Shell / Runner) selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "محیط اجرا (Shell / ابزار اجرا) *",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetShellRunners.forEach { runner ->
                        val isSelected = selectedShellPreset == runner
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    selectedShellPreset = runner
                                    validationError = null
                                }
                                .testTag("shell_chip_$runner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = runner,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val isCustomSelected = selectedShellPreset == "__CUSTOM__"
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isCustomSelected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isCustomSelected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                selectedShellPreset = "__CUSTOM__"
                                validationError = null
                            }
                            .testTag("shell_chip_custom")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "سایر (دلخواه)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCustomSelected) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (selectedShellPreset == "__CUSTOM__") {
                    OutlinedTextField(
                        value = customShellInput,
                        onValueChange = {
                            customShellInput = it
                            validationError = null
                        },
                        label = { Text("نام محیط اجرای دلخواه *") },
                        placeholder = { Text("مثال: Docker، Cisco IOS، MikroTik، Git Bash") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_custom_shell")
                    )
                }
            }

            val resolvedShell = if (selectedShellPreset == "__CUSTOM__") customShellInput.trim() else selectedShellPreset
            val commandPlaceholder = when (resolvedShell.lowercase()) {
                "cmd" -> "ipconfig /flushdns"
                "powershell" -> "Clear-DnsClientCache"
                "bash / linux" -> "sudo systemctl status nginx"
                "python" -> "python3 -m http.server 8080"
                "sql" -> "SELECT * FROM users;"
                else -> "ping 8.8.8.8"
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = command,
                    onValueChange = {
                        command = it
                        validationError = null
                    },
                    label = { Text("متن دستور (Command) *") },
                    placeholder = { Text(commandPlaceholder) },
                    trailingIcon = {
                        if (command.isNotEmpty()) {
                            IconButton(
                                onClick = { command = "" },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن دستور")
                            }
                        }
                    },
                    textStyle = CodeTextStyle,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_command_code")
                )
            }

            val detectedParams = remember(command) { extractCommandPlaceholders(command) }
            if (detectedParams.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "پارامترها:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    detectedParams.forEach { param ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "<$param>",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = descriptionFa,
                onValueChange = {
                    descriptionFa = it
                    validationError = null
                },
                label = { Text("توضیحات فارسی کاربرد *") },
                placeholder = { Text("توضیح دهید این دستور چه کاری انجام می‌دهد") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_command_desc")
            )

            OutlinedTextField(
                value = notesFa,
                onValueChange = { notesFa = it },
                label = { Text("نکته یا هشدار تکمیلی (اختیاری)") },
                placeholder = { Text("مثلاً: از <Username> برای مقداردهی تعاملی استفاده کنید") },
                minLines = 1,
                maxLines = 3,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_command_notes")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "نیاز به اجرای دستور با دسترسی مدیر (Administrator / sudo)",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = requiresAdmin,
                    onCheckedChange = { requiresAdmin = it }
                )
            }

            // Upload & Preview Attachments Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "آپلود و پیوست عکس یا فایل (اختیاری)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudPillButton(
                        text = "آپلود عکس",
                        icon = Icons.Rounded.Image,
                        isCompact = true,
                        onClick = {
                            pickPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_upload_photo_btn")
                    )
                    CloudPillButton(
                        text = "آپلود فایل",
                        icon = Icons.Rounded.UploadFile,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.secondary,
                        onClick = { pickFileLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_upload_file_btn")
                    )
                }

                val combinedAttachments = remember(existingAttachments, pendingFiles.toList()) {
                    existingAttachments + pendingFiles.map { file ->
                        AttachmentEntity(
                            id = file.id,
                            commandId = editingCommand?.id.orEmpty(),
                            fileName = file.fileName,
                            mimeType = file.mimeType,
                            localPath = file.localPath,
                            sizeBytes = file.sizeBytes,
                            isImage = file.isImage
                        )
                    }
                }
                if (combinedAttachments.isNotEmpty()) {
                    AttachmentPreviewGallery(
                        attachments = combinedAttachments,
                        onViewAttachment = onViewAttachment,
                        onDeleteAttachment = { att ->
                            val pendingMatch = pendingFiles.find { it.id == att.id }
                            if (pendingMatch != null) {
                                AttachmentStorage.deleteLocalFile(pendingMatch.localPath)
                                pendingFiles.remove(pendingMatch)
                            } else {
                                onDeleteExistingAttachment(att)
                            }
                        }
                    )
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            CloudPillButton(
                text = if (editingCommand == null) "ذخیره و افزودن دستور" else "ثبت تغییرات دستور",
                icon = Icons.Rounded.Save,
                onClick = {
                    val finalShell = if (selectedShellPreset == "__CUSTOM__") {
                        customShellInput.trim()
                    } else {
                        selectedShellPreset
                    }
                    when {
                        selectedCategory == null -> validationError = "لطفاً یک دسته‌بندی انتخاب کنید."
                        titleFa.isBlank() -> validationError = "عنوان فارسی دستور را وارد کنید."
                        finalShell.isBlank() -> validationError = "نام محیط اجرای دستور (مثل CMD، PowerShell یا Bash) را وارد کنید."
                        command.isBlank() -> validationError = "متن دستور را وارد کنید."
                        descriptionFa.isBlank() -> validationError = "توضیحات کاربرد دستور را وارد کنید."
                        else -> onSave(
                            editingCommand?.id,
                            selectedCategory.id,
                            titleFa,
                            command,
                            descriptionFa,
                            notesFa,
                            requiresAdmin,
                            finalShell,
                            pendingFiles.toList()
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_command_button")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditorSheet(
    editingCategory: CommandCategoryEntity?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        titleFa: String,
        subtitleFa: String,
        iconKey: String,
        accentHex: Long
    ) -> Unit
) {
    val initialTitle = remember(editingCategory?.id) { editingCategory?.titleFa.orEmpty() }
    val initialSubtitle = remember(editingCategory?.id) { editingCategory?.subtitleFa.orEmpty() }
    val initialIcon = remember(editingCategory?.id) { editingCategory?.iconKey ?: "custom" }
    val initialAccent = remember(editingCategory?.id) { editingCategory?.accentHex ?: 0xFF1565C0L }

    var titleFa by remember(editingCategory?.id) { mutableStateOf(initialTitle) }
    var subtitleFa by remember(editingCategory?.id) { mutableStateOf(initialSubtitle) }
    var selectedIconKey by remember(editingCategory?.id) { mutableStateOf(initialIcon) }
    var selectedAccentHex by remember(editingCategory?.id) { mutableLongStateOf(initialAccent) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasUnsavedChanges by remember(editingCategory?.id, initialTitle, initialSubtitle, initialIcon, initialAccent) {
        derivedStateOf {
            if (editingCategory == null) {
                titleFa.isNotBlank() ||
                    subtitleFa.isNotBlank() ||
                    selectedIconKey != initialIcon ||
                    selectedAccentHex != initialAccent
            } else {
                titleFa != initialTitle ||
                    subtitleFa != initialSubtitle ||
                    selectedIconKey != initialIcon ||
                    selectedAccentHex != initialAccent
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
                text = { Text("تغییرات دسته‌بندی هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟") },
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
                    TextButton(onClick = { showDiscardDialog = false }) {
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
                    text = if (editingCategory == null) "افزودن دسته‌بندی جدید" else "ویرایش دسته‌بندی",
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
                value = titleFa,
                onValueChange = {
                    titleFa = it
                    errorMsg = null
                },
                label = { Text("نام دسته‌بندی (فارسی) *") },
                placeholder = { Text("مثال: مجازی‌سازی و Hyper-V") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_category_title")
            )

            OutlinedTextField(
                value = subtitleFa,
                onValueChange = { subtitleFa = it },
                label = { Text("توضیح کوتاه") },
                placeholder = { Text("مثال: مدیریت ماشین‌های مجازی و سوییچ شبکه") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_category_subtitle")
            )

            Text(
                text = "رنگ سایه دکمه ابری:",
                style = MaterialTheme.typography.labelLarge
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                categoryAccentPalette.forEach { hex ->
                    val isSelected = selectedAccentHex == hex
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                            .clickable { selectedAccentHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "انتخاب شده",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = "آیکون دسته‌بندی:",
                style = MaterialTheme.typography.labelLarge
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categoryIconOptions.forEach { opt ->
                    val isSelected = selectedIconKey == opt.key
                    val accent = Color(selectedAccentHex)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.8.dp,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { selectedIconKey = opt.key }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.labelFa,
                                tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = opt.labelFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            CloudPillButton(
                text = if (editingCategory == null) "ایجاد دسته‌بندی ابری" else "ذخیره دسته‌بندی",
                icon = Icons.Rounded.Save,
                containerColor = Color(selectedAccentHex),
                onClick = {
                    if (titleFa.isBlank()) {
                        errorMsg = "نام دسته‌بندی را وارد کنید."
                    } else {
                        onSave(editingCategory?.id, titleFa, subtitleFa, selectedIconKey, selectedAccentHex)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_category_button")
            )
        }
    }
}

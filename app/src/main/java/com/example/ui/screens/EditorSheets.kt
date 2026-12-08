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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.ParameterProfileEntity
import com.example.data.local.SavedAttachmentFile
import com.example.ui.CommandEditorFormState
import com.example.ui.components.AttachmentPreviewGallery
import com.example.ui.components.CloudFormHeaderBar
import com.example.ui.components.CloudHeaderCloseButton
import com.example.ui.components.CloudHeaderSaveCheckButton
import com.example.ui.components.CloudPillButton
import com.example.ui.components.categoryAccentPalette
import com.example.ui.components.categoryIconOptions
import com.example.ui.components.extractCommandPlaceholders
import com.example.ui.components.shellPromptPrefix
import com.example.ui.editorPresetShellRunners
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.TerminalAccent
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText
import kotlinx.coroutines.launch

private fun parseParameterProfileValues(json: String): Map<String, String> {
    if (json.isBlank()) return emptyMap()
    return runCatching {
        val obj = org.json.JSONObject(json)
        buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, obj.optString(key, ""))
            }
        }
    }.getOrDefault(emptyMap())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParameterBuilderSheet(
    item: CommandItemEntity,
    placeholders: List<String>,
    savedProfiles: List<ParameterProfileEntity> = emptyList(),
    onSaveProfile: (name: String, valuesJson: String) -> Unit = { _, _ -> },
    onDeleteProfile: (profileId: String) -> Unit = {},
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
    var showSaveProfileDialog by rememberSaveable(item.id) { mutableStateOf(false) }
    var newProfileName by rememberSaveable(item.id) { mutableStateOf("") }
    var profileError by remember { mutableStateOf<String?>(null) }

    val matchingProfiles = remember(savedProfiles, item.id) {
        savedProfiles.filter { it.commandId == item.id || it.commandId.isBlank() }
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

    if (showSaveProfileDialog) {
        val submitSaveProfile = {
            val clean = newProfileName.trim()
            if (clean.isEmpty()) {
                profileError = "نام پروفایل نمی‌تواند خالی باشد."
            } else {
                val json = org.json.JSONObject(values.toMap()).toString()
                onSaveProfile(clean, json)
                newProfileName = ""
                profileError = null
                showSaveProfileDialog = false
            }
        }
        AlertDialog(
            onDismissRequest = {
                showSaveProfileDialog = false
                profileError = null
            },
            title = {
                CloudFormHeaderBar(
                    title = "ذخیره پروفایل پارامتر",
                    onSave = submitSaveProfile,
                    onClose = {
                        showSaveProfileDialog = false
                        profileError = null
                    },
                    saveContentDescription = "ذخیره پروفایل",
                    closeContentDescription = "انصراف",
                    saveTestTag = "param_profile_header_save_btn",
                    closeTestTag = "param_profile_header_close_btn",
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "نامی برای این مجموعه مقادیر پارامتر انتخاب کنید تا در استفاده‌های بعدی سریع اعمال شود:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = {
                            newProfileName = it
                            profileError = null
                        },
                        label = { Text("نام پروفایل (مثلاً سرور اصلی)") },
                        singleLine = true,
                        isError = profileError != null,
                        supportingText = profileError?.let { err -> { Text(err) } },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("param_profile_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = submitSaveProfile,
                    modifier = Modifier.testTag("confirm_save_param_profile_btn")
                ) {
                    Text("ذخیره پروفایل")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveProfileDialog = false
                        profileError = null
                    }
                ) {
                    Text("انصراف")
                }
            }
        )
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

            if (matchingProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "پروفایل‌های ذخیره‌شده:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matchingProfiles.forEach { profile ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.testTag("param_profile_chip_${profile.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clickable {
                                            val parsed = parseParameterProfileValues(profile.valuesJson)
                                            placeholders.forEach { key ->
                                                parsed[key]?.let { restoredVal ->
                                                    values[key] = restoredVal
                                                }
                                            }
                                        }
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { onDeleteProfile(profile.id) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "حذف پروفایل ${profile.name}",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        profileError = null
                        showSaveProfileDialog = true
                    },
                    modifier = Modifier.testTag("open_save_param_profile_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ذخیره پروفایل پارامتر")
                }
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
fun CommandEditorScreen(
    form: CommandEditorFormState,
    draftSavedAt: Long?,
    categories: List<CommandCategoryEntity>,
    existingAttachments: List<AttachmentEntity> = emptyList(),
    onUpdateForm: ((CommandEditorFormState) -> CommandEditorFormState) -> Unit,
    onAddPendingAttachment: (SavedAttachmentFile) -> Unit,
    onRemoveAttachment: (attachmentId: String) -> Unit,
    onViewAttachment: (AttachmentEntity) -> Unit = {},
    onRestoreDraft: () -> Unit,
    onDismissDraft: () -> Unit,
    onNavigateBackClean: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onSave: (categoryId: String, finalShell: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var categoryDropdownExpanded by rememberSaveable { mutableStateOf(false) }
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

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                AttachmentStorage.copyUriToInternalStorage(context, uri, forceIsImage = true)
                    .onSuccess { onAddPendingAttachment(it) }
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
                    .onSuccess { onAddPendingAttachment(it) }
                    .onFailure { validationError = "خطا در آپلود فایل: ${it.localizedMessage}" }
            }
        }
    }

    val selectedCategory = categories.find { it.id == form.selectedCategoryId } ?: categories.firstOrNull()

    fun triggerSave() {
        val finalShell = if (form.selectedShellPreset == "__CUSTOM__") {
            form.customShellInput.trim()
        } else {
            form.selectedShellPreset
        }
        when {
            selectedCategory == null -> validationError = "لطفاً یک دسته‌بندی انتخاب کنید."
            form.titleFa.isBlank() -> validationError = "عنوان فارسی دستور را وارد کنید."
            finalShell.isBlank() -> validationError = "نام محیط اجرای دستور (مثل CMD، PowerShell یا Bash) را وارد کنید."
            form.command.isBlank() -> validationError = "متن دستور را وارد کنید."
            form.descriptionFa.isBlank() -> validationError = "توضیحات کاربرد دستور را وارد کنید."
            else -> onSave(selectedCategory.id, finalShell)
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("خروج بدون ذخیره؟") },
            text = {
                Text(
                    if (form.editingCommandId == null) {
                        "دستور جدید هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟ با خروج بدون ذخیره، پیش‌نویس موقت نیز حذف می‌شود."
                    } else {
                        "تغییرات دستور هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟ با خروج بدون ذخیره، پیش‌نویس موقت نیز حذف می‌شود."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDiscardAndExit()
                    },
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
                                .testTag("command_editor_top_back")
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
                                text = if (form.editingCommandId == null) "افزودن دستور جدید" else "ویرایش و تکمیل دستور",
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
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "پیش‌نویس خودکار ذخیره شد",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            CloudHeaderSaveCheckButton(
                                onClick = { triggerSave() },
                                contentDescription = if (form.editingCommandId == null) "ذخیره دستور" else "ثبت تغییرات دستور",
                                testTag = "command_editor_top_save"
                            )
                            CloudHeaderCloseButton(
                                onClick = { requestExit() },
                                contentDescription = "بستن",
                                testTag = "command_editor_top_close"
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
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_recovery_draft_banner")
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
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "پیش‌نویس ذخیره‌نشده دستور یافت شد",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val previewText = recovery.titleFa.ifBlank { recovery.command }.trim()
                        if (previewText.isNotEmpty()) {
                            Text(
                                text = "متن پیش‌نویس: $previewText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                                onClick = {
                                    validationError = null
                                    onRestoreDraft()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("command_restore_draft_btn")
                            )
                            TextButton(
                                onClick = onDismissDraft,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("command_dismiss_draft_btn")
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
                                        onUpdateForm { it.copy(selectedCategoryId = cat.id) }
                                        categoryDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = form.titleFa,
                        onValueChange = { newVal ->
                            validationError = null
                            onUpdateForm { it.copy(titleFa = newVal) }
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
                            editorPresetShellRunners.forEach { runner ->
                                val isSelected = form.selectedShellPreset == runner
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
                                            validationError = null
                                            onUpdateForm { it.copy(selectedShellPreset = runner) }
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

                            val isCustomSelected = form.selectedShellPreset == "__CUSTOM__"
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
                                        validationError = null
                                        onUpdateForm { it.copy(selectedShellPreset = "__CUSTOM__") }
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

                        if (form.selectedShellPreset == "__CUSTOM__") {
                            OutlinedTextField(
                                value = form.customShellInput,
                                onValueChange = { newVal ->
                                    validationError = null
                                    onUpdateForm { it.copy(customShellInput = newVal) }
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

                    val resolvedShell = form.currentResolvedShell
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
                            value = form.command,
                            onValueChange = { newVal ->
                                validationError = null
                                onUpdateForm { it.copy(command = newVal) }
                            },
                            label = { Text("متن دستور (Command) *") },
                            placeholder = { Text(commandPlaceholder) },
                            trailingIcon = {
                                if (form.command.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onUpdateForm { it.copy(command = "") } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن دستور")
                                    }
                                }
                            },
                            textStyle = CodeTextStyle,
                            singleLine = false,
                            minLines = 4,
                            maxLines = 14,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_command_code")
                        )
                    }

                    val detectedParams = remember(form.command) { extractCommandPlaceholders(form.command) }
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
                        value = form.descriptionFa,
                        onValueChange = { newVal ->
                            validationError = null
                            onUpdateForm { it.copy(descriptionFa = newVal) }
                        },
                        label = { Text("توضیحات فارسی کاربرد *") },
                        placeholder = { Text("توضیح دهید این دستور چه کاری انجام می‌دهد") },
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_command_desc")
                    )

                    OutlinedTextField(
                        value = form.notesFa,
                        onValueChange = { newVal ->
                            onUpdateForm { it.copy(notesFa = newVal) }
                        },
                        label = { Text("نکته یا هشدار تکمیلی (اختیاری)") },
                        placeholder = { Text("مثلاً: از <Username> برای مقداردهی تعاملی استفاده کنید") },
                        minLines = 1,
                        maxLines = 4,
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
                            checked = form.requiresAdmin,
                            onCheckedChange = { checked ->
                                onUpdateForm { it.copy(requiresAdmin = checked) }
                            }
                        )
                    }

                    // Upload & Preview Attachments Section (deferred commit/delete until Save)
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

                        val visibleExisting = remember(existingAttachments, form.pendingDeleteAttachmentIds) {
                            existingAttachments.filterNot { it.id in form.pendingDeleteAttachmentIds }
                        }
                        val combinedAttachments = remember(visibleExisting, form.pendingFiles) {
                            visibleExisting + form.pendingFiles.map { file ->
                                AttachmentEntity(
                                    id = file.id,
                                    commandId = form.editingCommandId.orEmpty(),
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
                                    onRemoveAttachment(att.id)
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
                        text = if (form.editingCommandId == null) "ذخیره و افزودن دستور" else "ثبت تغییرات دستور",
                        icon = Icons.Rounded.Save,
                        onClick = { triggerSave() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_command_button")
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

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
    val entityKey = editingCategory?.id ?: "new"
    val initialTitle = remember(entityKey) { editingCategory?.titleFa.orEmpty() }
    val initialSubtitle = remember(entityKey) { editingCategory?.subtitleFa.orEmpty() }
    val initialIcon = remember(entityKey) { editingCategory?.iconKey ?: "custom" }
    val initialAccent = remember(entityKey) { editingCategory?.accentHex ?: 0xFF1565C0L }

    var titleFa by rememberSaveable(entityKey) { mutableStateOf(initialTitle) }
    var subtitleFa by rememberSaveable(entityKey) { mutableStateOf(initialSubtitle) }
    var selectedIconKey by rememberSaveable(entityKey) { mutableStateOf(initialIcon) }
    var selectedAccentHex by rememberSaveable(entityKey) { mutableLongStateOf(initialAccent) }
    var errorMsg by rememberSaveable(entityKey) { mutableStateOf<String?>(null) }
    var showDiscardDialog by rememberSaveable(entityKey) { mutableStateOf(false) }

    val hasUnsavedChanges by remember(entityKey, initialTitle, initialSubtitle, initialIcon, initialAccent) {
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

    fun requestClose() {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    fun submitCategorySave() {
        if (titleFa.isBlank()) {
            errorMsg = "نام دسته‌بندی را وارد کنید."
        } else {
            onSave(editingCategory?.id, titleFa, subtitleFa, selectedIconKey, selectedAccentHex)
        }
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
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
                        },
                        modifier = Modifier.testTag("category_discard_exit_btn")
                    ) {
                        Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.testTag("category_stay_continue_btn")
                    ) {
                        Text("ماندن و ادامه")
                    }
                }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { requestClose() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Consume sheet click so scrim isn't triggered */ }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CloudFormHeaderBar(
                        title = if (editingCategory == null) "افزودن دسته‌بندی جدید" else "ویرایش دسته‌بندی",
                        onSave = { submitCategorySave() },
                        onClose = { requestClose() },
                        saveContentDescription = if (editingCategory == null) "ایجاد دسته‌بندی" else "ذخیره دسته‌بندی",
                        closeContentDescription = "بستن",
                        saveTestTag = "category_header_save_btn",
                        closeTestTag = "category_editor_close_btn"
                    )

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
                        onClick = { submitCategorySave() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_category_button")
                    )
                }
            }
        }
    }
}

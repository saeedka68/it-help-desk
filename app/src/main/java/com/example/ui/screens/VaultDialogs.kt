package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AppSettings
import com.example.data.local.CsvVaultParser
import com.example.data.local.JsonVaultParseResult
import com.example.data.local.JsonVaultParser
import com.example.data.local.MappedCsvVaultRow
import com.example.data.local.ParsedCsvTable
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultJsonImportSummary
import com.example.ui.VaultSyncUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val presetVaultCategories = listOf(
    "سرورها",
    "تجهیزات شبکه",
    "دیتابیس",
    "اکتیو دایرکتوری",
    "فایروال / VPN",
    "پنل وب / ایمیل"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultEntryEditorSheet(
    editingEntry: VaultEntryEntity?,
    initialPlainPassword: String,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        category: String,
        host: String,
        username: String,
        plainPassword: String,
        notes: String
    ) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val entityKey = editingEntry?.id ?: "new"

    val initTitle = remember(entityKey) { editingEntry?.title.orEmpty() }
    val initCat = remember(entityKey) { editingEntry?.category.orEmpty() }
    val initHost = remember(entityKey) { editingEntry?.host.orEmpty() }
    val initUser = remember(entityKey) { editingEntry?.username.orEmpty() }
    val initPass = remember(entityKey, initialPlainPassword) { initialPlainPassword }
    val initNotes = remember(entityKey) { editingEntry?.notes.orEmpty() }

    var title by rememberSaveable(entityKey) { mutableStateOf(initTitle) }
    var category by rememberSaveable(entityKey) { mutableStateOf(initCat) }
    var host by rememberSaveable(entityKey) { mutableStateOf(initHost) }
    var username by rememberSaveable(entityKey) { mutableStateOf(initUser) }
    var password by remember(entityKey, initialPlainPassword) { mutableStateOf(initPass) }
    var notes by rememberSaveable(entityKey) { mutableStateOf(initNotes) }
    var passwordVisible by rememberSaveable(entityKey) { mutableStateOf(false) }
    var validationError by rememberSaveable(entityKey) { mutableStateOf<String?>(null) }
    var showDiscardDialog by rememberSaveable(entityKey) { mutableStateOf(false) }

    val hasUnsavedChanges by remember(entityKey, initTitle, initCat, initHost, initUser, initPass, initNotes) {
        derivedStateOf {
            title != initTitle ||
                category != initCat ||
                host != initHost ||
                username != initUser ||
                password != initPass ||
                notes != initNotes
        }
    }

    fun requestClose() {
        if (hasUnsavedChanges) showDiscardDialog = true else onDismiss()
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
                text = { Text("تغییرات حساب کاربری هنوز ذخیره نشده است. می‌خواهید بدون ذخیره خارج شوید؟") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onDismiss()
                        },
                        modifier = Modifier.testTag("vault_discard_exit_btn")
                    ) {
                        Text("خروج بدون ذخیره", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.testTag("vault_stay_continue_btn")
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
                    ) { /* Consume inner clicks */ }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (editingEntry == null) "افزودن حساب جدید" else "ویرایش حساب خزانه",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { requestClose() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_editor_close_btn")
                        ) {
                            Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                        }
                    }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    validationError = null
                },
                label = { Text("عنوان حساب / سرویس *") },
                placeholder = { Text("مثلاً: میکروتیک دفتر مرکزی یا سرور دیتابیس") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_editor_title")
            )

            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("دسته‌بندی (اختیاری)") },
                placeholder = { Text("مثلاً: سرورها، تجهیزات شبکه...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presetVaultCategories.forEach { preset ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (category == preset) accent else MaterialTheme.colorScheme.surfaceVariant,
                        onClick = { category = if (category == preset) "" else preset }
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (category == preset) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("آدرس سرور / IP / URL") },
                placeholder = { Text("192.168.10.1 یا https://panel.local") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("نام کاربری (Username)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_editor_username")
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("رمز عبور (ذخیره رمزنگاری‌شده با Keystore)") },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                password = VaultCrypto.generateStrongPassword(16)
                                passwordVisible = true
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "تولید رمز قوی"
                            )
                        }
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "مخفی کردن رمز" else "نمایش رمز"
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_editor_password")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("توضیحات (اختیاری)") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

                    CloudPillButton(
                        text = if (editingEntry == null) "ذخیره در خزانه" else "ثبت تغییرات",
                        icon = Icons.Rounded.Save,
                        containerColor = accent,
                        onClick = {
                            if (title.trim().isEmpty()) {
                                validationError = "عنوان حساب نمی‌تواند خالی باشد."
                                return@CloudPillButton
                            }
                            onSave(editingEntry?.id, title, category, host, username, password, notes)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_editor_save_btn")
                    )
                }
            }
        }
    }
}

@Composable
fun CsvImportMappingDialog(
    table: ParsedCsvTable,
    onDismiss: () -> Unit,
    onConfirmImport: (List<MappedCsvVaultRow>) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    var mapping by remember(table) { mutableStateOf(table.suggestedMapping) }
    val mappedPreview = remember(table, mapping) {
        CsvVaultParser.applyMapping(table.rows, mapping)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.UploadFile, contentDescription = null, tint = accent)
                Text("تطبیق ستون‌های فایل CSV")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = "${table.rows.size} ردیف و ${table.headers.size} ستون شناسایی شد (جداکننده: «${if (table.detectedDelimiter == '\t') "Tab" else table.detectedDelimiter}»). هر ردیف پس از ورود با Keystore رمزنگاری می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                CsvFieldMapperRow(
                    fieldLabel = "عنوان / نام سرویس",
                    headers = table.headers,
                    selectedCol = mapping.titleCol,
                    onSelect = { mapping = mapping.copy(titleCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "دسته‌بندی",
                    headers = table.headers,
                    selectedCol = mapping.categoryCol,
                    onSelect = { mapping = mapping.copy(categoryCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "آدرس / Host / IP",
                    headers = table.headers,
                    selectedCol = mapping.hostCol,
                    onSelect = { mapping = mapping.copy(hostCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "نام کاربری",
                    headers = table.headers,
                    selectedCol = mapping.usernameCol,
                    onSelect = { mapping = mapping.copy(usernameCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "رمز عبور",
                    headers = table.headers,
                    selectedCol = mapping.passwordCol,
                    onSelect = { mapping = mapping.copy(passwordCol = it) }
                )
                CsvFieldMapperRow(
                    fieldLabel = "توضیحات / یادداشت",
                    headers = table.headers,
                    selectedCol = mapping.notesCol,
                    onSelect = { mapping = mapping.copy(notesCol = it) }
                )

                if (mappedPreview.isNotEmpty()) {
                    Text(
                        text = "پیش‌نمایش اولین ردیف:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val first = mappedPreview.first()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("عنوان: ${first.title}", style = MaterialTheme.typography.bodySmall)
                            if (first.host.isNotBlank()) Text("آدرس: ${first.host}", style = MaterialTheme.typography.bodySmall)
                            if (first.username.isNotBlank()) Text("کاربر: ${first.username}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "رمز: ${if (first.password.isNotBlank()) "•••••••• (تنظیم‌شده)" else "خالی"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = mappedPreview.isNotEmpty(),
                onClick = { onConfirmImport(mappedPreview) },
                modifier = Modifier.testTag("confirm_csv_import_btn")
            ) {
                Text("ورود ${mappedPreview.size} حساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun CsvFieldMapperRow(
    fieldLabel: String,
    headers: List<String>,
    selectedCol: Int?,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = selectedCol?.let { headers.getOrNull(it) } ?: "— انتخاب نشده —"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = fieldLabel,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.width(168.dp)
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("— هیچ‌کدام —") },
                    onClick = {
                        expanded = false
                        onSelect(null)
                    }
                )
                headers.forEachIndexed { idx, header ->
                    DropdownMenuItem(
                        text = { Text("${idx + 1}. $header") },
                        onClick = {
                            expanded = false
                            onSelect(idx)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultGitHubSyncSheet(
    settings: AppSettings,
    hasVaultSnapshot: Boolean,
    syncState: VaultSyncUiState,
    onDismiss: () -> Unit,
    onTwoWaySync: (masterPassword: String, filePath: String) -> Unit,
    onPull: (masterPassword: String, filePath: String) -> Unit,
    onPush: (masterPassword: String, filePath: String) -> Unit,
    onRestoreSnapshot: () -> Unit,
    onClearSyncState: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    var filePath by remember(settings.vaultGitHubFilePath) { mutableStateOf(settings.vaultGitHubFilePath) }
    var masterPassword by remember { mutableStateOf("") }
    var masterPwdVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isSyncing = syncState is VaultSyncUiState.Syncing

    ModalBottomSheet(
        onDismissRequest = {
            if (!isSyncing) {
                onClearSyncState()
                onDismiss()
            }
        },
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "همگام‌سازی رمزنگاری‌شده خزانه",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مخزن: ${settings.githubRepo} (${settings.githubBranch})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    enabled = !isSyncing,
                    onClick = {
                        onClearSyncState()
                        onDismiss()
                    }
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.1f),
                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "تمام حساب‌ها پیش از ارسال به GitHub با الگوریتم PBKDF2 + AES-256-GCM و «رمز اصلی» شما رمزنگاری می‌شوند و هیچ متن خامی در گیت‌هاب قابل خواندن نخواهد بود. رمز اصلی روی دستگاه ذخیره نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (!settings.hasGitHubToken) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "توکن دسترسی GitHub (PAT) هنوز در تب «تنظیمات» ثبت نشده است. برای همگام‌سازی ابتدا توکن را در بخش تنظیمات ذخیره کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = filePath,
                onValueChange = { filePath = it },
                label = { Text("مسیر فایل رمزنگاری‌شده در مخزن") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = masterPassword,
                onValueChange = {
                    masterPassword = it
                    localError = null
                },
                label = { Text("رمز اصلی رمزنگاری (Master Password) *") },
                placeholder = { Text("رمز قوی و یکتا وارد کنید") },
                singleLine = true,
                visualTransformation = if (masterPwdVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                trailingIcon = {
                    IconButton(onClick = { masterPwdVisible = !masterPwdVisible }) {
                        Icon(
                            imageVector = if (masterPwdVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "نمایش/مخفی کردن رمز اصلی"
                        )
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_sync_master_pwd_input")
            )

            // Status / Last sync info
            if (settings.lastVaultSyncAt > 0L || settings.lastVaultSyncMessage.isNotBlank()) {
                val formatted = if (settings.lastVaultSyncAt > 0L) {
                    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(settings.lastVaultSyncAt))
                } else ""
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (formatted.isNotBlank()) {
                            Text("آخرین وضعیت ($formatted):", style = MaterialTheme.typography.labelSmall)
                        }
                        if (settings.lastVaultSyncMessage.isNotBlank()) {
                            Text(settings.lastVaultSyncMessage, style = MaterialTheme.typography.bodySmall)
                        }
                        if (settings.lastVaultGitHubFileSha.isNotBlank()) {
                            Text(
                                text = "SHA: ${settings.lastVaultGitHubFileSha.take(12)}...",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!localError.isNullOrBlank()) {
                Text(
                    text = localError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            when (syncState) {
                is VaultSyncUiState.Syncing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("در حال رمزنگاری و ارتباط امن با GitHub...")
                    }
                }
                is VaultSyncUiState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncState.messageFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is VaultSyncUiState.Conflict -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncState.messageFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is VaultSyncUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildString {
                                append(syncState.messageFa)
                                if (syncState.rolledBack) {
                                    append("\nبکاپ خودکار پیش از همگام‌سازی بازیابی شد.")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                VaultSyncUiState.Idle -> Unit
            }

            CloudPillButton(
                text = "همگام‌سازی دوطرفه (رمزنگاری‌شده)",
                icon = Icons.Rounded.Sync,
                containerColor = accent,
                enabled = !isSyncing && settings.hasGitHubToken,
                onClick = {
                    if (masterPassword.length < 4) {
                        localError = "لطفاً یک رمز اصلی معتبر (حداقل ۴ کاراکتر) وارد کنید."
                        return@CloudPillButton
                    }
                    onTwoWaySync(masterPassword, filePath)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_two_way_sync_btn")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    enabled = !isSyncing && settings.hasGitHubToken,
                    onClick = {
                        if (masterPassword.isBlank()) {
                            localError = "رمز اصلی را وارد کنید."
                            return@OutlinedButton
                        }
                        onPull(masterPassword, filePath)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("دریافت (Pull)")
                }

                OutlinedButton(
                    enabled = !isSyncing && settings.hasGitHubToken,
                    onClick = {
                        if (masterPassword.length < 4) {
                            localError = "رمز اصلی (حداقل ۴ کاراکتر) را وارد کنید."
                            return@OutlinedButton
                        }
                        onPush(masterPassword, filePath)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ارسال (Push)")
                }
            }

            if (hasVaultSnapshot) {
                TextButton(
                    enabled = !isSyncing,
                    onClick = onRestoreSnapshot,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("بازیابی آخرین بکاپ خودکار خزانه")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultImportSheet(
    onDismiss: () -> Unit,
    onPickJsonFile: () -> Unit,
    onPickCsvFile: () -> Unit,
    onCopyJsonTemplate: () -> Unit,
    onExportJsonTemplate: () -> Unit,
    onImportJsonText: (rawJson: String, onResult: (Result<VaultJsonImportSummary>) -> Unit) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current

    var rawJsonText by rememberSaveable { mutableStateOf("") }
    var jsonTextError by rememberSaveable { mutableStateOf<String?>(null) }
    var isImportingJsonText by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ورود گروهی حساب‌ها به خزانه",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "از طریق انتخاب فایل JSON/CSV یا چسباندن مستقیم متن JSON",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_import_sheet_close_btn")
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            // Import Action Buttons (File Picker)
            CloudPillButton(
                text = "انتخاب فایل JSON",
                icon = Icons.Rounded.Code,
                containerColor = accent,
                onClick = onPickJsonFile,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_pick_json_btn")
            )

            OutlinedButton(
                onClick = onPickCsvFile,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("vault_pick_csv_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("انتخاب فایل CSV (خروجی اکسل یا مرورگر)")
            }

            // Direct Paste JSON Text Section
            CloudSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                elevation = 6.dp,
                accentBorderColor = accent.copy(alpha = 0.35f)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "ورود با چسباندن متن JSON",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }

                        if (rawJsonText.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    rawJsonText = ""
                                    jsonTextError = null
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("vault_clear_json_text_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "پاک کردن متن",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = rawJsonText,
                        onValueChange = {
                            rawJsonText = it
                            jsonTextError = null
                        },
                        label = { Text("چسباندن متن JSON") },
                        placeholder = {
                            Text(
                                text = "[{\"title\": \"...\", \"username\": \"...\", \"password\": \"\", \"url\": \"...\", \"notes\": \"...\"}]",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    textDirection = TextDirection.Ltr
                                )
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        isError = jsonTextError != null,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_json_text_input")
                    )

                    if (!jsonTextError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_json_text_error")
                        ) {
                            Text(
                                text = jsonTextError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isImportingJsonText,
                            onClick = {
                                val pasted = clipboardManager.getText()?.text.orEmpty()
                                if (pasted.isBlank()) {
                                    jsonTextError = "کلیپ‌بورد خالی است یا متنی برای چسباندن ندارد."
                                } else {
                                    rawJsonText = pasted
                                    jsonTextError = null
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_paste_json_clipboard_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "چسباندن از کلیپبورد",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        CloudPillButton(
                            text = if (isImportingJsonText) "در حال ثبت..." else "ثبت و ایمپورت",
                            icon = Icons.Rounded.CheckCircle,
                            containerColor = accent,
                            enabled = !isImportingJsonText,
                            isCompact = true,
                            onClick = {
                                if (rawJsonText.isBlank()) {
                                    jsonTextError = "متن JSON خالی است؛ لطفاً آرایه حساب‌ها را وارد کنید یا از دکمه چسباندن استفاده کنید."
                                    return@CloudPillButton
                                }
                                isImportingJsonText = true
                                jsonTextError = null
                                onImportJsonText(rawJsonText) { res ->
                                    isImportingJsonText = false
                                    res.onSuccess {
                                        rawJsonText = ""
                                        jsonTextError = null
                                    }.onFailure { err ->
                                        jsonTextError = err.localizedMessage ?: "ساختار متن JSON معتبر نیست."
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_submit_json_text_btn")
                        )
                    }
                }
            }

            // Soft-3D JSON Template Helper Card
            CloudSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                elevation = 6.dp,
                accentBorderColor = accent.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "راهنمای قالب استاندارد JSON",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = "فایل با رمزگذاری UTF-8 باید شامل آرایه‌ای از آبجکت‌ها با کلیدهای title، username، password، url و notes باشد. تمام کاراکترها (اسلش، نقطه، فاصله، نمادها و متن فارسی) بدون تغییر حفظ شده و حساب‌های فعلی دست‌نخورده باقی می‌مانند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = JsonVaultParser.SAMPLE_TEMPLATE_JSON,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCopyJsonTemplate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_copy_json_template_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "کپی قالب خالی",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onExportJsonTemplate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_export_json_template_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ذخیره فایل قالب",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JsonImportPreviewDialog(
    parseResult: JsonVaultParseResult,
    onDismiss: () -> Unit,
    onConfirmImport: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Code, contentDescription = null, tint = accent)
                Text("پیش‌نمایش ورود فایل JSON")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (parseResult.items.isNotEmpty()) {
                                "${parseResult.items.size} حساب معتبر آماده ورود و رمزنگاری با Keystore است."
                            } else {
                                "هیچ حساب معتبری برای ورود در فایل یافت نشد."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (parseResult.emptyPasswordCount > 0) {
                            Text(
                                text = "${parseResult.emptyPasswordCount} مورد بدون رمز عبور هستند و بعداً از طریق ویرایش قابل تکمیل خواهند بود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (parseResult.skippedCount > 0) {
                            Text(
                                text = "${parseResult.skippedCount} مورد خالی یا نامعتبر به صورت امن نادیده گرفته شد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (parseResult.nonSensitiveErrors.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "موارد ردشده:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            parseResult.nonSensitiveErrors.forEach { detail ->
                                Text(
                                    text = "• $detail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                if (parseResult.items.isNotEmpty()) {
                    Text(
                        text = "پیش‌نمایش موارد (${minOf(parseResult.items.size, 3)} از ${parseResult.items.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    parseResult.items.take(3).forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "عنوان: ${item.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.url.isNotBlank()) {
                                    Text(
                                        text = "آدرس: ${item.url}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.username.isNotBlank()) {
                                    Text(
                                        text = "کاربر: ${item.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.notes.isNotBlank()) {
                                    Text(
                                        text = "یادداشت: ${item.notes}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "رمز عبور: ${if (item.password.isNotEmpty()) "•••••••• (تنظیم‌شده)" else "خالی (قابل تکمیل بعدی)"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parseResult.items.isNotEmpty(),
                onClick = onConfirmImport,
                modifier = Modifier.testTag("confirm_json_import_btn")
            ) {
                Text("ورود ${parseResult.items.size} حساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
fun JsonImportSummaryDialog(
    summary: VaultJsonImportSummary,
    onDismiss: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, tint = accent)
                Text("خلاصه ورود فایل JSON")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "حساب‌های واردشده: ${summary.importedCount} مورد",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = "موارد ردشده (خالی یا نامعتبر): ${summary.skippedCount} مورد",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (summary.emptyPasswordCount > 0) {
                            Text(
                                text = "موارد بدون رمز عبور: ${summary.emptyPasswordCount} مورد (قابل تکمیل در ویرایش حساب)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "تمام رمزهای عبور با Android Keystore رمزنگاری شدند و حساب‌های قبلی خزانه بدون تغییر باقی ماندند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (summary.nonSensitiveDetails.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "جزئیات موارد نادیده گرفته‌شده:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            summary.nonSensitiveDetails.forEach { line ->
                                Text(text = "• $line", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_json_summary_btn")
            ) {
                Text("تایید")
            }
        }
    )
}

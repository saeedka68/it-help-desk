package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.MainUiState
import com.example.ui.UpdateUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText
import com.example.ui.theme.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UpdateAndManageScreen(
    uiState: MainUiState,
    updateState: UpdateUiState,
    sampleManifestJson: String,
    onCheckOnlineUpdate: (String) -> Unit,
    onApplyUpdate: (com.example.data.remote.RemoteManifestDto) -> Unit,
    onClearUpdateState: () -> Unit,
    onOpenAddCommand: () -> Unit,
    onOpenAddCategory: () -> Unit,
    onExportJson: (onlyCustom: Boolean, (String) -> Unit) -> Unit,
    onImportJson: (String, (Result<Pair<Int, Int>>) -> Unit) -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onResetDefaults: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var manifestUrlInput by remember(uiState.settings.remoteManifestUrl) {
        mutableStateOf(uiState.settings.remoteManifestUrl)
    }
    var showSchemaGuide by remember { mutableStateOf(false) }
    var showPasteImportDialog by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    val createJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("فایل پشتیبان JSON با موفقیت ذخیره شد.")
            }.onFailure {
                onShowMessage("خطا در ذخیره فایل: ${it.localizedMessage}")
            }
        }
    }

    val openJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("امکان خواندن فایل وجود ندارد")
            }.onSuccess { content ->
                onImportJson(content) { res ->
                    res.onSuccess { (cats, cmds) ->
                        onShowMessage("$cats دسته‌بندی و $cmds دستور از فایل وارد شد.")
                    }.onFailure { err ->
                        onShowMessage("خطا در ورود فایل: ${err.localizedMessage}")
                    }
                }
            }.onFailure {
                onShowMessage("خطا در باز کردن فایل: ${it.localizedMessage}")
            }
        }
    }

    if (showPasteImportDialog) {
        AlertDialog(
            onDismissRequest = { showPasteImportDialog = false },
            title = { Text("افزودن دستورات از متن JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "متن JSON سازگار با کاتالوگ برنامه را در کادر زیر وارد کنید:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = pastedJson,
                            onValueChange = { pastedJson = it },
                            minLines = 5,
                            maxLines = 9,
                            textStyle = CodeTextStyle,
                            placeholder = { Text("{ \"categories\": [...], \"commands\": [...] }") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onImportJson(pastedJson) { res ->
                            res.onSuccess { (cats, cmds) ->
                                showPasteImportDialog = false
                                pastedJson = ""
                                onShowMessage("$cats دسته و $cmds دستور جدید با موفقیت اضافه شد.")
                            }.onFailure { err ->
                                onShowMessage("ساختار JSON نامعتبر: ${err.localizedMessage}")
                            }
                        }
                    }
                ) {
                    Text("ثبت و افزودن")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteImportDialog = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("بازنشانی به نسخه اولیه") },
            text = { Text("تمام دستورات سفارشی و تغییرات حذف و مجموعه ۴۲ دستور پایه اسکریپت بازیابی می‌شوند. ادامه می‌دهید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDefaults()
                    }
                ) {
                    Text("بازنشانی", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Online Update Section
        item {
            CloudSurfaceCard(
                cornerRadius = 28.dp,
                elevation = 10.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "به‌روزرسانی آنلاین برنامه و دستورات",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "نسخه برنامه: ${BuildConfig.VERSION_NAME} (کد ${BuildConfig.VERSION_CODE}) • کاتالوگ: ${uiState.settings.catalogVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (uiState.settings.lastUpdateCheckAt > 0L) {
                        val formatter = remember {
                            SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault())
                        }
                        Text(
                            text = "آخرین بررسی: ${formatter.format(Date(uiState.settings.lastUpdateCheckAt))} • ${uiState.settings.lastUpdateMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = manifestUrlInput,
                            onValueChange = {
                                manifestUrlInput = it
                                if (updateState !is UpdateUiState.Idle) onClearUpdateState()
                            },
                            label = { Text("Remote Update Manifest URL (JSON)") },
                            placeholder = { Text("https://raw.githubusercontent.com/.../manifest.json") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manifest_url_input")
                        )
                    }

                    CloudPillButton(
                        text = if (updateState is UpdateUiState.Checking) "در حال بررسی..." else "بررسی و دریافت آپدیت آنلاین",
                        icon = Icons.Rounded.CloudDownload,
                        enabled = updateState !is UpdateUiState.Checking,
                        onClick = { onCheckOnlineUpdate(manifestUrlInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("check_online_update_btn")
                    )

                    if (updateState is UpdateUiState.Checking) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("در حال اتصال به مخزن آنلاین...", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (updateState is UpdateUiState.UpToDate) {
                        StatusBannerCard(
                            icon = Icons.Rounded.CheckCircle,
                            tint = Color(0xFF2E7D32),
                            title = "همه‌چیز به‌روز است",
                            body = "نسخه کاتالوگ شما (${updateState.version}) جدیدترین نسخه موجود در سرور است."
                        )
                    }

                    if (updateState is UpdateUiState.Applied) {
                        StatusBannerCard(
                            icon = Icons.Rounded.CheckCircle,
                            tint = Color(0xFF2E7D32),
                            title = "آپدیت با موفقیت اعمال شد",
                            body = updateState.messageFa
                        )
                    }

                    if (updateState is UpdateUiState.Error) {
                        StatusBannerCard(
                            icon = Icons.Rounded.ErrorOutline,
                            tint = MaterialTheme.colorScheme.error,
                            title = "خطا در بررسی آپدیت آنلاین",
                            body = updateState.messageFa
                        )
                    }

                    if (updateState is UpdateUiState.UpdateAvailable) {
                        val manifest = updateState.manifest
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "نسخه جدید آماده دریافت است! (کاتالوگ ${manifest.catalogVersion})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (manifest.changelogFa.isNotBlank()) {
                                    Text(
                                        text = manifest.changelogFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (updateState.hasNewCatalog) {
                                    CloudPillButton(
                                        text = "اعمال آپدیت دستورات (${manifest.commands.size} دستور)",
                                        icon = Icons.Rounded.Download,
                                        isCompact = true,
                                        onClick = { onApplyUpdate(manifest) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (updateState.hasNewAppBinary && !manifest.apkDownloadUrl.isNullOrBlank()) {
                                    CloudPillButton(
                                        text = "دانلود نسخه جدید برنامه (${manifest.latestAppVersionName})",
                                        icon = Icons.Rounded.CloudDownload,
                                        isCompact = true,
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        onClick = {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(manifest.apkDownloadUrl))
                                            context.startActivity(intent)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    // Expandable JSON Schema Guide for Developer / Self-hosting updates
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        onClick = { showSchemaGuide = !showSchemaGuide }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "راهنمای ساختار فایل JSON آپدیت آنلاین",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Icon(
                                imageVector = if (showSchemaGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                        }
                    }

                    AnimatedVisibility(visible = showSchemaGuide) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "برای آپدیت آنلاین دستورات و نسخه برنامه، فایل JSON زیر را روی گیت‌هاب یا سرور خود قرار دهید و آدرس آن را بالا وارد کنید (دستورات سفارشی و علاقه‌مندی‌های کاربر حفظ می‌شوند):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(TerminalBg)
                                        .border(1.dp, TerminalBorder, RoundedCornerShape(14.dp))
                                        .padding(12.dp)
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = sampleManifestJson,
                                        style = CodeTextStyle,
                                        color = TerminalText
                                    )
                                }
                            }
                            CloudPillButton(
                                text = "کپی الگوی JSON آپدیت",
                                icon = Icons.Rounded.ContentCopy,
                                isCompact = true,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shadowTint = MaterialTheme.colorScheme.secondary,
                                onClick = { onCopyText(sampleManifestJson, "الگوی JSON آپدیت کپی شد.") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // 2. Extensibility & Backup (Import/Export)
        item {
            CloudSurfaceCard(
                cornerRadius = 28.dp,
                elevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "گسترش، تکمیل و پشتیبان‌گیری",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "دستورات و بخش‌های جدید اضافه کنید یا از کل مجموعه خروجی JSON بگیرید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudPillButton(
                            text = "افزودن دستور",
                            icon = Icons.Rounded.Add,
                            isCompact = true,
                            onClick = onOpenAddCommand,
                            modifier = Modifier.weight(1f)
                        )
                        CloudPillButton(
                            text = "افزودن بخش",
                            icon = Icons.Rounded.CreateNewFolder,
                            isCompact = true,
                            containerColor = MaterialTheme.colorScheme.secondary,
                            onClick = onOpenAddCategory,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudPillButton(
                            text = "خروجی فایل JSON",
                            icon = Icons.Rounded.UploadFile,
                            isCompact = true,
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            onClick = {
                                onExportJson(false) { json ->
                                    pendingExportJson = json
                                    createJsonFileLauncher.launch("it-commands-backup.json")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CloudPillButton(
                            text = "ورود از فایل JSON",
                            icon = Icons.Rounded.FileOpen,
                            isCompact = true,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shadowTint = MaterialTheme.colorScheme.secondary,
                            onClick = {
                                openJsonFileLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    CloudPillButton(
                        text = "ورود سریع با چسباندن متن JSON",
                        icon = Icons.Rounded.ContentCopy,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shadowTint = MaterialTheme.colorScheme.outline,
                        onClick = { showPasteImportDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 3. Appearance & Reset
        item {
            CloudSurfaceCard(
                cornerRadius = 28.dp,
                elevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ظاهر و تنظیمات",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeOptionButton(
                            label = "سیستم",
                            icon = Icons.Rounded.SettingsBrightness,
                            selected = uiState.settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { onChangeTheme(ThemeMode.SYSTEM) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionButton(
                            label = "ابری روشن",
                            icon = Icons.Rounded.LightMode,
                            selected = uiState.settings.themeMode == ThemeMode.LIGHT,
                            onClick = { onChangeTheme(ThemeMode.LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionButton(
                            label = "آسمان شب",
                            icon = Icons.Rounded.DarkMode,
                            selected = uiState.settings.themeMode == ThemeMode.DARK,
                            onClick = { onChangeTheme(ThemeMode.DARK) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    CloudPillButton(
                        text = "بازنشانی به ۴۲ دستور پیش‌فرض اسکریپت",
                        icon = Icons.Rounded.RestartAlt,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shadowTint = MaterialTheme.colorScheme.error,
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CloudPillButton(
        text = label,
        icon = icon,
        isCompact = true,
        containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        shadowTint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
private fun StatusBannerCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = tint
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

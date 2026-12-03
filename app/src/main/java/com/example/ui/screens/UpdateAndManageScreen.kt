package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.BackupRestoreSelection
import com.example.data.local.NavigationDisplayMode
import com.example.data.local.RELEASES_MANIFEST_URL
import com.example.ui.FullBackupUiState
import com.example.ui.GitHubPushUiState
import com.example.ui.MainUiState
import com.example.ui.SelectiveSyncUiState
import com.example.ui.UpdateUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.components.DeveloperTelegramChip
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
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
    gitHubPushState: GitHubPushUiState,
    sampleManifestJson: String,
    onCheckOnlineUpdate: (String) -> Unit,
    onApplyUpdate: (com.example.data.remote.RemoteManifestDto) -> Unit,
    onClearUpdateState: () -> Unit,
    onSaveGitHubSyncConfig: (repo: String, branch: String, filePath: String, plainToken: String?, autoPushEnabled: Boolean, pushNow: Boolean) -> Unit,
    onToggleGitHubAutoPush: (Boolean) -> Unit,
    onPushToGitHubNow: () -> Unit,
    onClearGitHubToken: () -> Unit,
    onClearGitHubPushState: () -> Unit,
    onOpenAddCommand: () -> Unit,
    onOpenAddCategory: () -> Unit,
    onExportJson: (onlyCustom: Boolean, (String) -> Unit) -> Unit,
    onImportJson: (String, (Result<Pair<Int, Int>>) -> Unit) -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onResetDefaults: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onTwoWaySyncNow: () -> Unit = {},
    onPullFromGitHubNow: () -> Unit = {},
    onRestoreLastSnapshot: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onOpenCatalog: () -> Unit = {},
    selectiveSyncState: SelectiveSyncUiState = SelectiveSyncUiState.Idle,
    onTwoWaySelectiveSync: (passphrase: String, filePath: String) -> Unit = { _, _ -> },
    onPullSelectiveSync: (passphrase: String, filePath: String) -> Unit = { _, _ -> },
    onPushSelectiveSync: (passphrase: String, filePath: String) -> Unit = { _, _ -> },
    onRestoreLastSelectiveSnapshot: () -> Unit = {},
    onClearSelectiveSyncState: () -> Unit = {},
    fullBackupState: FullBackupUiState = FullBackupUiState.Idle,
    onExportFullBackup: (Uri) -> Unit = {},
    onExportEncryptedFullBackup: (Uri, String) -> Unit = { _, _ -> },
    onInspectFullBackup: (Uri) -> Unit = {},
    onUnlockAndInspectEncryptedBackup: (Uri, String) -> Unit = { _, _ -> },
    onConfirmRestoreFullBackup: (BackupRestoreSelection) -> Unit = {},
    onDismissBackupPreview: () -> Unit = {},
    onClearFullBackupState: () -> Unit = {},
    onToggleWeeklyBackupReminder: (Boolean) -> Unit = {},
    onSetAppBiometricLockEnabled: (Boolean) -> Unit = {},
    onSetAwaitingExternalPicker: (Boolean) -> Unit = {},
    onSaveManifestUrl: (String) -> Unit = {},
    onChangeNavigationDisplayMode: (NavigationDisplayMode) -> Unit = {},
    onChangeCompactCardDensity: (Boolean) -> Unit = {},
    onOpenWorkspaceCsvJson: () -> Unit = {},
    onSaveAutoGitHubSyncConfig: (enabled: Boolean?, intervalHours: Long?, plainPassphrase: String?) -> Unit = { _, _, _ -> },
    onClearAutoGitHubSyncPassphrase: () -> Unit = {},
    onRunAutoGitHubSyncNow: () -> Unit = {},
    onSaveAutoLocalBackupConfig: (enabled: Boolean?, intervalHours: Long?, plainPassphrase: String?) -> Unit = { _, _, _ -> },
    onPickAutoLocalBackupFolder: () -> Unit = {},
    onClearAutoLocalBackupTargetFolder: () -> Unit = {},
    onClearAutoLocalBackupPassphrase: () -> Unit = {},
    onRunAutoLocalBackupNow: () -> Unit = {}
) {
    val context = LocalContext.current
    var manifestUrlInput by remember(uiState.settings.remoteManifestUrl) {
        mutableStateOf(uiState.settings.remoteManifestUrl)
    }
    var githubRepoInput by remember(uiState.settings.githubRepo) {
        mutableStateOf(uiState.settings.githubRepo)
    }
    var githubBranchInput by remember(uiState.settings.githubBranch) {
        mutableStateOf(uiState.settings.githubBranch)
    }
    var githubFilePathInput by remember(uiState.settings.githubFilePath) {
        mutableStateOf(uiState.settings.githubFilePath)
    }
    var githubTokenInput by remember { mutableStateOf("") }
    var showTokenPlain by remember { mutableStateOf(false) }

    var showSchemaGuide by remember { mutableStateOf(false) }
    var showPasteImportDialog by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showRestoreSnapshotConfirm by remember { mutableStateOf(false) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedBackupPassphrase by remember { mutableStateOf<String?>(null) }

    val createJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        onSetAwaitingExternalPicker(false)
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
        onSetAwaitingExternalPicker(false)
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

    val createEncryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        onSetAwaitingExternalPicker(false)
        val passphrase = pendingEncryptedBackupPassphrase
        pendingEncryptedBackupPassphrase = null
        if (uri != null && !passphrase.isNullOrBlank()) {
            onExportEncryptedFullBackup(uri, passphrase)
        }
    }

    val openFullBackupZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        onSetAwaitingExternalPicker(false)
        if (uri != null) {
            onInspectFullBackup(uri)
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

    if (showRestoreSnapshotConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreSnapshotConfirm = false },
            title = { Text("بازیابی آخرین بکاپ خودکار") },
            text = {
                Text("دستورات و دسته‌بندی‌ها به آخرین نسخه پشتیبان ثبت‌شده پیش از همگام‌سازی بازگردانده می‌شوند (فایل‌ها و تصاویر پیوست‌شده حفظ می‌شوند). ادامه می‌دهید؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreSnapshotConfirm = false
                        onRestoreLastSnapshot()
                    }
                ) {
                    Text("بازیابی بکاپ", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreSnapshotConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_lazy_list")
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_it_toolkit_icon),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .shadow(6.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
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

                    Surface(
                        onClick = onOpenChangelog,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_changelog_card")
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "تغییرات نسخه‌ها",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "نسخه فعلی: ${BuildConfig.VERSION_NAME} (کد ${BuildConfig.VERSION_CODE}) • مشاهده تازه‌ها و سوابق آپدیت",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "مشاهده",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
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
                            label = { Text("آدرس مانیفست آپدیت آنلاین (JSON)") },
                            placeholder = { Text(RELEASES_MANIFEST_URL) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manifest_url_input")
                        )
                    }

                    Surface(
                        onClick = {
                            manifestUrlInput = RELEASES_MANIFEST_URL
                            if (updateState !is UpdateUiState.Idle) onClearUpdateState()
                            onSaveManifestUrl(RELEASES_MANIFEST_URL)
                            onShowMessage("آدرس مخزن عمومی Releases جایگذاری و ذخیره شد.")
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("manifest_quick_fill_releases_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "پر کردن خودکار آدرس مخزن Releases",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "پر کردن خودکار آدرس مخزن عمومی Releases",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = RELEASES_MANIFEST_URL,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "آدرس آپدیت آنلاین مستقل از مخزن خصوصی همگام‌سازی GitHub نگهداری می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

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
                                val updateBannerTitle = when {
                                    updateState.hasNewCatalog && updateState.hasNewAppBinary ->
                                        "نسخه جدید برنامه (${manifest.latestAppVersionName}) و کاتالوگ (${manifest.catalogVersion}) آماده دریافت است!"
                                    updateState.hasNewAppBinary ->
                                        "نسخه جدید برنامه آماده دریافت است! (نسخه ${manifest.latestAppVersionName} • کد ${manifest.latestAppVersionCode})"
                                    else ->
                                        "نسخه جدید دستورات آماده دریافت است! (کاتالوگ ${manifest.catalogVersion})"
                                }
                                Text(
                                    text = updateBannerTitle,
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
                                    val apkUrl = manifest.apkDownloadUrl.trim()
                                    CloudPillButton(
                                        text = "دانلود نسخه جدید برنامه (${manifest.latestAppVersionName})",
                                        icon = Icons.Rounded.CloudDownload,
                                        isCompact = true,
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        onClick = {
                                            if (apkUrl.startsWith("https://") || apkUrl.startsWith("http://")) {
                                                runCatching {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl))
                                                    context.startActivity(intent)
                                                }.onFailure {
                                                    onShowMessage("مرورگری برای باز کردن لینک دانلود یافت نشد.")
                                                }
                                            } else {
                                                onShowMessage("آدرس دانلود نسخه جدید معتبر نیست.")
                                            }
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

        // 1.5 Consolidated Two-Way GitHub Sync (Commands, Notes & Follow-ups, Contracts, Checklists, Support Contacts & Settings; excludes Password Manager & Network Topology)
        item {
            CloudSurfaceCard(
                cornerRadius = 28.dp,
                elevation = 8.dp,
                modifier = Modifier.testTag("github_sync_section_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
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
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "همگام‌سازی دوطرفه با GitHub",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "شامل دستورات، یادداشت‌ها و پیگیری‌ها، قراردادها، چک‌لیست‌ها، ارتباط با پشتیبان‌ها و تنظیمات (بدون پسوردها و توپولوژی شبکه)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = githubRepoInput,
                                onValueChange = { githubRepoInput = it },
                                label = { Text("GitHub Repository (owner/repo)") },
                                placeholder = { Text("saeedka68/it-help-desk") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("github_repo_input")
                            )

                            OutlinedTextField(
                                value = githubBranchInput,
                                onValueChange = { githubBranchInput = it },
                                label = { Text("Branch") },
                                placeholder = { Text("main") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("github_branch_input")
                            )

                            OutlinedTextField(
                                value = githubTokenInput,
                                onValueChange = {
                                    githubTokenInput = it
                                    if (gitHubPushState !is GitHubPushUiState.Idle) onClearGitHubPushState()
                                },
                                label = {
                                    Text(
                                        if (uiState.settings.hasGitHubToken) {
                                            "GitHub Token (Saved securely — enter to replace)"
                                        } else {
                                            "GitHub Personal Access Token (PAT)"
                                        }
                                    )
                                },
                                placeholder = { Text("github_pat_... یا ghp_...") },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Rounded.Key, contentDescription = null)
                                },
                                trailingIcon = {
                                    Row {
                                        IconButton(onClick = { showTokenPlain = !showTokenPlain }) {
                                            Icon(
                                                imageVector = if (showTokenPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                        if (uiState.settings.hasGitHubToken) {
                                            IconButton(
                                                onClick = {
                                                    githubTokenInput = ""
                                                    onClearGitHubToken()
                                                    onShowMessage("توکن GitHub حذف شد و Auto-Push غیرفعال گردید.")
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = stringResource(R.string.cd_delete),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                },
                                visualTransformation = if (showTokenPlain) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("github_token_input")
                            )
                        }
                    }

                    Text(
                        text = "نکته امنیتی: توکن GitHub (با دسترسی Contents: Read and write) به‌صورت رمزنگاری‌شده با Android Keystore فقط روی دستگاه خودتان ذخیره می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Auto-push toggle row
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Push خودکار هنگام تغییر دستورات",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (uiState.settings.hasGitHubToken) {
                                        if (uiState.settings.githubAutoPushEnabled) "فعال • تغییرات به‌طور خودکار ارسال می‌شوند"
                                        else "غیرفعال • فقط با دکمه همگام‌سازی/ارسال دستی انجام می‌شود"
                                    } else {
                                        "ابتدا توکن دسترسی GitHub (PAT) را در بالا ثبت کنید"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.settings.githubAutoPushEnabled,
                                onCheckedChange = { checked ->
                                    if (checked && !uiState.settings.hasGitHubToken && githubTokenInput.isBlank()) {
                                        onShowMessage("لطفاً ابتدا توکن GitHub (PAT) را وارد و ذخیره کنید.")
                                    } else if (githubTokenInput.isNotBlank()) {
                                        onSaveGitHubSyncConfig(
                                            githubRepoInput,
                                            githubBranchInput,
                                            githubFilePathInput,
                                            githubTokenInput,
                                            checked,
                                            false
                                        )
                                        githubTokenInput = ""
                                    } else {
                                        onToggleGitHubAutoPush(checked)
                                    }
                                },
                                modifier = Modifier.testTag("github_auto_push_switch")
                            )
                        }
                    }

                    CloudPillButton(
                        text = "ذخیره تنظیمات مخزن و توکن GitHub",
                        icon = Icons.Rounded.CheckCircle,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.secondary,
                        onClick = {
                            val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                            val willHaveToken = tokenToSave != null || uiState.settings.hasGitHubToken
                            val enableAuto = if (willHaveToken) true else uiState.settings.githubAutoPushEnabled
                            onSaveGitHubSyncConfig(
                                githubRepoInput,
                                githubBranchInput,
                                githubFilePathInput,
                                tokenToSave,
                                enableAuto,
                                false
                            )
                            githubTokenInput = ""
                            onShowMessage(
                                if (willHaveToken) "تنظیمات گیت‌هاب ذخیره و Auto-Push فعال شد."
                                else "تنظیمات مخزن ذخیره شد. برای Push توکن را وارد کنید."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_github_sync_btn")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // Consolidated encrypted workspace sync (All sections except Password Manager & Network Topology + Periodic Auto Sync)
                    ConsolidatedWorkspaceSyncPanel(
                        uiState = uiState,
                        selectiveSyncState = selectiveSyncState,
                        onTwoWaySelectiveSync = { passphrase, filePath ->
                            val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                            if (tokenToSave != null ||
                                githubRepoInput.trim() != uiState.settings.githubRepo ||
                                githubBranchInput.trim() != uiState.settings.githubBranch
                            ) {
                                onSaveGitHubSyncConfig(
                                    githubRepoInput,
                                    githubBranchInput,
                                    githubFilePathInput,
                                    tokenToSave,
                                    uiState.settings.githubAutoPushEnabled,
                                    false
                                )
                                if (tokenToSave != null) githubTokenInput = ""
                            }
                            onTwoWaySelectiveSync(passphrase, filePath)
                        },
                        onPullSelectiveSync = { passphrase, filePath ->
                            val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                            if (tokenToSave != null ||
                                githubRepoInput.trim() != uiState.settings.githubRepo ||
                                githubBranchInput.trim() != uiState.settings.githubBranch
                            ) {
                                onSaveGitHubSyncConfig(
                                    githubRepoInput,
                                    githubBranchInput,
                                    githubFilePathInput,
                                    tokenToSave,
                                    uiState.settings.githubAutoPushEnabled,
                                    false
                                )
                                if (tokenToSave != null) githubTokenInput = ""
                            }
                            onPullSelectiveSync(passphrase, filePath)
                        },
                        onPushSelectiveSync = { passphrase, filePath ->
                            val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                            if (tokenToSave != null ||
                                githubRepoInput.trim() != uiState.settings.githubRepo ||
                                githubBranchInput.trim() != uiState.settings.githubBranch
                            ) {
                                onSaveGitHubSyncConfig(
                                    githubRepoInput,
                                    githubBranchInput,
                                    githubFilePathInput,
                                    tokenToSave,
                                    uiState.settings.githubAutoPushEnabled,
                                    false
                                )
                                if (tokenToSave != null) githubTokenInput = ""
                            }
                            onPushSelectiveSync(passphrase, filePath)
                        },
                        onRestoreLastSelectiveSnapshot = onRestoreLastSelectiveSnapshot,
                        onClearSelectiveSyncState = onClearSelectiveSyncState,
                        onSaveAutoGitHubSyncConfig = onSaveAutoGitHubSyncConfig,
                        onClearAutoGitHubSyncPassphrase = onClearAutoGitHubSyncPassphrase,
                        onRunAutoGitHubSyncNow = onRunAutoGitHubSyncNow,
                        onShowMessage = onShowMessage
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // Catalog Manifest (update.json) Direct Sync Subsection
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "همگام‌سازی فایل کاتالوگ (update.json)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            val shaShort = uiState.settings.lastGitHubFileSha.take(10).ifBlank { "ثبت‌نشده" }
                            Text(
                                text = buildString {
                                    append("SHA مخزن: $shaShort • ")
                                    append(
                                        if (uiState.settings.hasPendingLocalChanges) {
                                            "دارای تغییرات جدید دستورات"
                                        } else {
                                            "همگام با آخرین کاتالوگ"
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.settings.hasPendingLocalChanges) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )

                            if (uiState.settings.lastGitHubPushAt > 0L) {
                                val formatter = remember {
                                    SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault())
                                }
                                Text(
                                    text = "آخرین همگام‌سازی کاتالوگ: ${formatter.format(Date(uiState.settings.lastGitHubPushAt))} • ${uiState.settings.lastGitHubPushMessage}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = githubFilePathInput,
                                    onValueChange = { githubFilePathInput = it },
                                    label = { Text("Catalog Manifest Path") },
                                    placeholder = { Text("update.json") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("github_path_input")
                                )
                            }

                            CloudPillButton(
                                text = if (gitHubPushState is GitHubPushUiState.Pushing) "در حال همگام‌سازی..." else "همگام‌سازی دوطرفه کاتالوگ",
                                icon = Icons.Rounded.Sync,
                                isCompact = true,
                                enabled = gitHubPushState !is GitHubPushUiState.Pushing,
                                onClick = {
                                    val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                                    onSaveGitHubSyncConfig(
                                        githubRepoInput,
                                        githubBranchInput,
                                        githubFilePathInput,
                                        tokenToSave,
                                        uiState.settings.githubAutoPushEnabled,
                                        false
                                    )
                                    if (tokenToSave != null) githubTokenInput = ""
                                    onTwoWaySyncNow()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("two_way_sync_btn")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CloudPillButton(
                                    text = "دریافت از گیت‌هاب (Pull)",
                                    icon = Icons.Rounded.CloudDownload,
                                    isCompact = true,
                                    enabled = gitHubPushState !is GitHubPushUiState.Pushing,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    shadowTint = MaterialTheme.colorScheme.secondary,
                                    onClick = {
                                        val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                                        onSaveGitHubSyncConfig(
                                            githubRepoInput,
                                            githubBranchInput,
                                            githubFilePathInput,
                                            tokenToSave,
                                            uiState.settings.githubAutoPushEnabled,
                                            false
                                        )
                                        if (tokenToSave != null) githubTokenInput = ""
                                        onPullFromGitHubNow()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pull_github_now_btn")
                                )

                                CloudPillButton(
                                    text = "Push فوری",
                                    icon = Icons.Rounded.CloudUpload,
                                    isCompact = true,
                                    enabled = gitHubPushState !is GitHubPushUiState.Pushing,
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    onClick = {
                                        val tokenToSave = githubTokenInput.takeIf { it.isNotBlank() }
                                        onSaveGitHubSyncConfig(
                                            githubRepoInput,
                                            githubBranchInput,
                                            githubFilePathInput,
                                            tokenToSave,
                                            uiState.settings.githubAutoPushEnabled,
                                            true
                                        )
                                        if (tokenToSave != null) githubTokenInput = ""
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("push_github_now_btn")
                                )
                            }

                            if (gitHubPushState is GitHubPushUiState.Pushing) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("در حال بررسی SHA و همگام‌سازی با GitHub...", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            if (gitHubPushState is GitHubPushUiState.Success) {
                                StatusBannerCard(
                                    icon = Icons.Rounded.CheckCircle,
                                    tint = Color(0xFF2E7D32),
                                    title = "همگام‌سازی موفق با GitHub",
                                    body = gitHubPushState.messageFa
                                )
                            }

                            if (gitHubPushState is GitHubPushUiState.Conflict) {
                                val conflictColor = Color(0xFFEF6C00)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = conflictColor.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, conflictColor.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.WarningAmber,
                                                contentDescription = null,
                                                tint = conflictColor,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "تداخل نسخه (عدم تطابق SHA)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = conflictColor
                                                )
                                                Text(
                                                    text = gitHubPushState.messageFa,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        CloudPillButton(
                                            text = "دریافت و ادغام مجدد (Sync)",
                                            icon = Icons.Rounded.Sync,
                                            isCompact = true,
                                            containerColor = conflictColor,
                                            onClick = onTwoWaySyncNow,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("resolve_conflict_sync_btn")
                                        )
                                    }
                                }
                            }

                            if (gitHubPushState is GitHubPushUiState.Error) {
                                StatusBannerCard(
                                    icon = Icons.Rounded.ErrorOutline,
                                    tint = MaterialTheme.colorScheme.error,
                                    title = "خطا در همگام‌سازی با GitHub",
                                    body = gitHubPushState.messageFa
                                )
                            }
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
                                    onSetAwaitingExternalPicker(true)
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
                                onSetAwaitingExternalPicker(true)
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

                    if (uiState.hasPreSyncSnapshot) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        if (uiState.settings.lastSnapshotAt > 0L) {
                            val snapFormatter = remember {
                                SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault())
                            }
                            Text(
                                text = "آخرین بکاپ خودکار: ${snapFormatter.format(Date(uiState.settings.lastSnapshotAt))} • ${uiState.settings.lastSnapshotReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CloudPillButton(
                            text = "بازیابی آخرین بکاپ خودکار پیش از همگام‌سازی",
                            icon = Icons.Rounded.History,
                            isCompact = true,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shadowTint = MaterialTheme.colorScheme.secondary,
                            onClick = { showRestoreSnapshotConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_snapshot_btn")
                        )
                    }
                }
            }
        }

        // 2.5 Full Encrypted Local Backup & Restore (All Modules + Internal Topologies + Selective Restore + Auto Schedule)
        item {
            EncryptedFullBackupCard(
                uiState = uiState,
                fullBackupState = fullBackupState,
                onRequestCreateEncryptedBackup = { chosenPassphrase ->
                    pendingEncryptedBackupPassphrase = chosenPassphrase
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    onSetAwaitingExternalPicker(true)
                    createEncryptedBackupLauncher.launch("it-toolkit-backup-$stamp.itbak")
                },
                onRequestOpenBackupFile = {
                    onSetAwaitingExternalPicker(true)
                    openFullBackupZipLauncher.launch(arrayOf("*/*"))
                },
                onUnlockAndInspectEncryptedBackup = onUnlockAndInspectEncryptedBackup,
                onConfirmRestoreFullBackup = onConfirmRestoreFullBackup,
                onDismissBackupPreview = onDismissBackupPreview,
                onClearFullBackupState = onClearFullBackupState,
                onSaveAutoLocalBackupConfig = onSaveAutoLocalBackupConfig,
                onPickAutoLocalBackupFolder = onPickAutoLocalBackupFolder,
                onClearAutoLocalBackupTargetFolder = onClearAutoLocalBackupTargetFolder,
                onClearAutoLocalBackupPassphrase = onClearAutoLocalBackupPassphrase,
                onRunAutoLocalBackupNow = onRunAutoLocalBackupNow
            )
        }

        // 2.75 Security (Biometric App Lock) & Weekly Backup Reminder Settings
        item {
            SecurityAndRemindersCard(
                uiState = uiState,
                onToggleWeeklyBackupReminder = onToggleWeeklyBackupReminder,
                onSetAppBiometricLockEnabled = onSetAppBiometricLockEnabled,
                onSetAwaitingExternalPicker = onSetAwaitingExternalPicker,
                onShowMessage = onShowMessage
            )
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Text(
                        text = "نحوه نمایش منوها و ناوبری",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavigationDisplayMode.entries.forEach { mode ->
                            val selected = uiState.settings.navigationDisplayMode == mode
                            Surface(
                                onClick = { onChangeNavigationDisplayMode(mode) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.2.dp else 0.7.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("nav_mode_${mode.name}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { onChangeNavigationDisplayMode(mode) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.labelFa,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = mode.descriptionFa,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "حالت فشرده کارت‌ها",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "کاهش فاصله‌ها و ارتفاع کارت‌ها برای نمایش موارد بیشتر در صفحه اصلی",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.settings.compactCardDensity,
                                onCheckedChange = onChangeCompactCardDensity,
                                modifier = Modifier.testTag("compact_density_switch")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenWorkspaceCsvJson,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_workspace_csv_json_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TableView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ورود و خروجی CSV / JSON (دستورات، یادداشت‌ها، ارتباط با پشتیبان‌ها، چک‌لیست)",
                            style = MaterialTheme.typography.labelLarge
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

        // 4. About Software Section (درباره نرم افزار)
        item {
            CloudSurfaceCard(
                cornerRadius = 28.dp,
                elevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                        .testTag("about_section_card"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "درباره نرم افزار",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    // Brand Logo Showcase (uses both uploaded logo assets)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = LocalCloudTokens.current.cloudSurfaceElevated,
                            shadowElevation = 8.dp,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier.size(96.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_it_toolkit_brand),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "IT Toolkit",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "جعبه ابزار جامع و تعاملی دستورات خط فرمان و مدیریت سیستم ویژه کارشناسان IT و شبکه",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Software details rows
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AboutInfoRow(
                            label = "نام نرم‌افزار",
                            value = "IT Toolkit"
                        )
                        AboutInfoRow(
                            label = "نسخه برنامه",
                            value = "${BuildConfig.VERSION_NAME} (کد ${BuildConfig.VERSION_CODE})"
                        )
                        AboutInfoRow(
                            label = "نسخه کاتالوگ دستورات",
                            value = uiState.settings.catalogVersion
                        )
                        AboutInfoRow(
                            label = "مجموعه دستورات",
                            value = "${uiState.categories.size} دسته‌بندی • ${uiState.allCommands.size} دستور فعال"
                        )
                        AboutInfoRow(
                            label = "امکانات کلیدی",
                            value = "جستجوی بلادرنگ، سفارشی‌سازی پارامترها، پیوست عکس و فایل، پشتیبان JSON و آپدیت آنلاین"
                        )
                    }

                    // Creator highlight card + Telegram Contact Chip
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "سازنده و توسعه‌دهنده:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = "saeed karimi",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DeveloperTelegramChip(
                                    testTag = "settings_developer_telegram_chip",
                                    onFallbackOrCopied = onShowMessage
                                )
                            }
                        }
                    }

                    // Prominent action card for Comprehensive Catalog (کاتالوگ جامع)
                    Surface(
                        onClick = onOpenCatalog,
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("about_comprehensive_catalog_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondary
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "کاتالوگ جامع",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "دسترسی مستقیم به همه دستورات، دسته‌بندی‌ها، پارامترها و راهنماها",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "ورود به کاتالوگ جامع",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    CloudPillButton(
                        text = "تغییرات نسخه‌ها (نسخه فعلی ${BuildConfig.VERSION_NAME} • کد ${BuildConfig.VERSION_CODE})",
                        icon = Icons.Rounded.History,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shadowTint = MaterialTheme.colorScheme.primary,
                        onClick = onOpenChangelog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("about_changelog_btn")
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutInfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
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

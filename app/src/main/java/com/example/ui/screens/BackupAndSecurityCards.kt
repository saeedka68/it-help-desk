package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.data.local.BackupCrypto
import com.example.ui.AppLockHelper
import com.example.ui.FullBackupUiState
import com.example.ui.MainUiState
import com.example.ui.SelectiveSyncUiState
import com.example.ui.VaultAuthAvailability
import com.example.ui.VaultBiometricHelper
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.findHostFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findHostFragmentActivity()
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectiveEncryptedWorkspaceSyncCard(
    uiState: MainUiState,
    selectiveSyncState: SelectiveSyncUiState,
    onTwoWaySelectiveSync: (passphrase: String, filePath: String) -> Unit,
    onPullSelectiveSync: (passphrase: String, filePath: String) -> Unit,
    onPushSelectiveSync: (passphrase: String, filePath: String) -> Unit,
    onRestoreLastSelectiveSnapshot: () -> Unit,
    onClearSelectiveSyncState: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var filePathInput by remember(uiState.settings.selectiveSyncGitHubFilePath) {
        mutableStateOf(uiState.settings.selectiveSyncGitHubFilePath)
    }
    var passphraseInput by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var inlinePassphraseError by remember { mutableStateOf<String?>(null) }
    var showRestoreSnapshotConfirm by remember { mutableStateOf(false) }

    if (showRestoreSnapshotConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreSnapshotConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("بازیابی اسنپ‌شات همگام‌سازی انتخابی") },
            text = {
                Text(
                    "دستورات، دسته‌بندی‌ها، علاقه‌مندی‌ها، چک‌لیست‌ها، یادداشت‌ها، قراردادها و پروفایل‌های پارامتر به آخرین وضعیت پیش از همگام‌سازی انتخابی بازگردانده می‌شوند. رمزهای خزانه و نقشه‌های توپولوژی کاملاً دست‌نخورده باقی می‌مانند."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreSnapshotConfirm = false
                        onRestoreLastSelectiveSnapshot()
                    },
                    modifier = Modifier.testTag("selective_sync_confirm_snapshot_btn")
                ) {
                    Text("بازیابی اسنپ‌شات")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreSnapshotConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    CloudSurfaceCard(
        cornerRadius = 28.dp,
        elevation = 8.dp,
        modifier = modifier.testTag("selective_sync_section_card")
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
                    imageVector = Icons.Rounded.EnhancedEncryption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "همگام‌سازی انتخابی رمزنگاری‌شده با GitHub",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "همگام‌سازی کل فضای کاری با AES-256-GCM و بررسی تداخل SHA، بدون ارسال رمزهای خزانه و نقشه‌های توپولوژی.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Included & Excluded scope badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "شامل: دستورات • دسته‌ها • علاقه‌مندی‌ها • چک‌لیست‌ها • یادداشت‌ها • قراردادها • پارامترها",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "مستثنی (فقط محلی): رمزهای خزانه، ریموت و نقشه‌های توپولوژی",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Status & SHA info pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val shaShort = uiState.settings.lastSelectiveSyncGitHubFileSha
                        .take(10)
                        .ifBlank { "ثبت‌نشده" }
                    Text(
                        text = "SHA همگام‌سازی انتخابی: $shaShort",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.settings.hasPendingSelectiveSyncChanges) {
                            "وضعیت محلی: دارای تغییرات جدید آماده ارسال به GitHub"
                        } else {
                            "وضعیت محلی: همگام با آخرین فایل رمزنگاری‌شده"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.settings.hasPendingSelectiveSyncChanges) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (uiState.settings.lastSelectiveSyncAt > 0L) {
                        val formatter = remember {
                            SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault())
                        }
                        Text(
                            text = "آخرین نتیجه: ${formatter.format(Date(uiState.settings.lastSelectiveSyncAt))} • ${uiState.settings.lastSelectiveSyncMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            if (!uiState.settings.hasGitHubToken) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "راهنما: برای ارسال یا همگام‌سازی دوطرفه، ابتدا مخزن و توکن GitHub (PAT) را در کارت «همگام‌سازی دوطرفه با GitHub» در بالا ذخیره کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filePathInput,
                        onValueChange = { filePathInput = it },
                        label = { Text("Selective Sync File Path in Repo") },
                        placeholder = { Text("data/workspace_sync.enc.json") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("selective_sync_path_input")
                    )

                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = {
                            passphraseInput = it
                            inlinePassphraseError = null
                            if (selectiveSyncState !is SelectiveSyncUiState.Idle) {
                                onClearSelectiveSyncState()
                            }
                        },
                        label = { Text("Encryption Passphrase (In-Memory Only)") },
                        placeholder = { Text("حداقل ۶ کاراکتر شامل حروف و عدد") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Password, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    imageVector = if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassphrase) "مخفی کردن رمز" else "نمایش رمز"
                                )
                            }
                        },
                        isError = inlinePassphraseError != null,
                        supportingText = inlinePassphraseError?.let { err -> { Text(err) } },
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("selective_sync_passphrase_input")
                    )
                }
            }

            Text(
                text = "نکته امنیتی: رمز عبور همگام‌سازی ابری فقط در حافظه موقت این نشست نگه‌داری می‌شود و هرگز در دیتابیس یا فایل ذخیره نمی‌گردد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val isSyncing = selectiveSyncState is SelectiveSyncUiState.Syncing

            fun validateAndRun(requireCreationStrength: Boolean, action: () -> Unit) {
                val pwd = passphraseInput
                if (pwd.isBlank()) {
                    inlinePassphraseError = "لطفاً رمز عبور همگام‌سازی را وارد کنید."
                    onShowMessage("لطفاً رمز عبور همگام‌سازی ابری را وارد کنید.")
                    return
                }
                if (requireCreationStrength) {
                    BackupCrypto.validateCreationPassphrase(pwd).onFailure { err ->
                        val msg = err.localizedMessage ?: "رمز عبور باید حداقل ۶ کاراکتر شامل حروف و عدد باشد."
                        inlinePassphraseError = msg
                        onShowMessage(msg)
                        return
                    }
                }
                action()
            }

            CloudPillButton(
                text = if (isSyncing) "در حال همگام‌سازی انتخابی..." else "همگام‌سازی دوطرفه انتخابی (Two-Way)",
                icon = Icons.Rounded.Sync,
                enabled = !isSyncing,
                onClick = {
                    validateAndRun(requireCreationStrength = true) {
                        onTwoWaySelectiveSync(passphraseInput, filePathInput)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selective_sync_twoway_btn")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CloudPillButton(
                    text = "دریافت (Pull)",
                    icon = Icons.Rounded.CloudDownload,
                    isCompact = true,
                    enabled = !isSyncing,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shadowTint = MaterialTheme.colorScheme.secondary,
                    onClick = {
                        validateAndRun(requireCreationStrength = false) {
                            onPullSelectiveSync(passphraseInput, filePathInput)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selective_sync_pull_btn")
                )

                CloudPillButton(
                    text = "ارسال (Push)",
                    icon = Icons.Rounded.CloudUpload,
                    isCompact = true,
                    enabled = !isSyncing,
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    onClick = {
                        validateAndRun(requireCreationStrength = true) {
                            onPushSelectiveSync(passphraseInput, filePathInput)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selective_sync_push_btn")
                )
            }

            if (isSyncing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "در حال رمزنگاری AES-256-GCM و همگام‌سازی با GitHub...",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (selectiveSyncState is SelectiveSyncUiState.Success) {
                SecurityStatusBanner(
                    icon = Icons.Rounded.CheckCircle,
                    tint = Color(0xFF2E7D32),
                    title = "همگام‌سازی انتخابی انجام شد",
                    body = selectiveSyncState.messageFa
                )
            }

            if (selectiveSyncState is SelectiveSyncUiState.Conflict) {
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
                                    text = "تداخل نسخه در همگام‌سازی انتخابی",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = conflictColor
                                )
                                Text(
                                    text = selectiveSyncState.messageFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        CloudPillButton(
                            text = "حل تداخل با همگام‌سازی دوطرفه",
                            icon = Icons.Rounded.Sync,
                            isCompact = true,
                            containerColor = conflictColor,
                            onClick = {
                                validateAndRun(requireCreationStrength = true) {
                                    onTwoWaySelectiveSync(passphraseInput, filePathInput)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selective_sync_resolve_conflict_btn")
                        )
                    }
                }
            }

            if (selectiveSyncState is SelectiveSyncUiState.Error) {
                val extra = if (selectiveSyncState.rolledBack) {
                    "\nداده‌ها به‌صورت خودکار به وضعیت پیش از همگام‌سازی بازگردانده شدند."
                } else ""
                SecurityStatusBanner(
                    icon = Icons.Rounded.ErrorOutline,
                    tint = MaterialTheme.colorScheme.error,
                    title = "خطا در همگام‌سازی انتخابی",
                    body = selectiveSyncState.messageFa + extra
                )
            }

            if (uiState.hasSelectiveSyncSnapshot) {
                OutlinedButton(
                    onClick = { showRestoreSnapshotConfirm = true },
                    enabled = !isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("selective_sync_restore_snapshot_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("بازگردانی آخرین اسنپ‌شات پیش از همگام‌سازی انتخابی")
                }
            }
        }
    }
}

@Composable
fun EncryptedFullBackupCard(
    uiState: MainUiState,
    fullBackupState: FullBackupUiState,
    onRequestCreateEncryptedBackup: (passphrase: String) -> Unit,
    onRequestOpenBackupFile: () -> Unit,
    onUnlockAndInspectEncryptedBackup: (sourceUri: android.net.Uri, passphrase: String) -> Unit,
    onConfirmRestoreFullBackup: () -> Unit,
    onDismissBackupPreview: () -> Unit,
    onClearFullBackupState: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreatePassphraseDialog by remember { mutableStateOf(false) }
    var restorePassphraseInput by remember(fullBackupState) { mutableStateOf("") }
    var showRestorePassphrasePlain by remember { mutableStateOf(false) }

    if (showCreatePassphraseDialog) {
        CreateEncryptedBackupPassphraseDialog(
            onDismiss = { showCreatePassphraseDialog = false },
            onConfirmPassphrase = { chosenPassphrase ->
                showCreatePassphraseDialog = false
                onRequestCreateEncryptedBackup(chosenPassphrase)
            }
        )
    }

    if (fullBackupState is FullBackupUiState.PassphraseRequiredForRestore) {
        AlertDialog(
            onDismissRequest = onDismissBackupPreview,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("رمزگشایی فایل بکاپ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "این فایل بکاپ با الگوریتم AES-256-GCM رمزنگاری شده است. برای بررسی محتوا و بازیابی، رمز عبور بکاپ را وارد کنید:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = restorePassphraseInput,
                            onValueChange = { restorePassphraseInput = it },
                            label = { Text("Backup Passphrase") },
                            singleLine = true,
                            isError = fullBackupState.errorFa != null,
                            supportingText = fullBackupState.errorFa?.let { err -> { Text(err) } },
                            visualTransformation = if (showRestorePassphrasePlain) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showRestorePassphrasePlain = !showRestorePassphrasePlain }) {
                                    Icon(
                                        imageVector = if (showRestorePassphrasePlain) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = "تغییر نمایش رمز"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_restore_passphrase_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUnlockAndInspectEncryptedBackup(
                            fullBackupState.sourceUri,
                            restorePassphraseInput
                        )
                    },
                    modifier = Modifier.testTag("backup_restore_unlock_btn")
                ) {
                    Text("رمزگشایی و بررسی")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissBackupPreview,
                    modifier = Modifier.testTag("backup_restore_passphrase_cancel_btn")
                ) {
                    Text("انصراف")
                }
            }
        )
    }

    if (fullBackupState is FullBackupUiState.PreviewReady) {
        val summary = fullBackupState.summary
        val dateText = remember(summary.exportedAt) {
            SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault()).format(Date(summary.exportedAt))
        }
        AlertDialog(
            onDismissRequest = onDismissBackupPreview,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("تایید بازیابی بکاپ کامل") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = if (summary.isEncrypted) {
                                "فایل رمزنگاری‌شده AES-256-GCM تایید و باز شد"
                            } else {
                                "آرشیو بکاپ ZIP تایید شد"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "نسخه برنامه ${summary.appVersionName} • تاریخ $dateText",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "• ${summary.categoryCount} دسته‌بندی و ${summary.commandCount} دستور\n" +
                            "• ${summary.noteCount} یادداشت • ${summary.contractCount} قرارداد\n" +
                            "• ${summary.topologyCount} نقشه توپولوژی (${summary.topologyFileCount} فایل داخلی)\n" +
                            "• ${summary.checklistCount} چک‌لیست (${summary.checklistAttachmentFileCount} فایل ضمیمه) • ${summary.contactCount} مخاطب\n" +
                            "• ${summary.vaultCount} حساب خزانه • ${summary.remoteProfileCount} پروفایل ریموت\n" +
                            "• ${summary.parameterProfileCount} پروفایل پارامتر • ${summary.customReferenceCount} مرجع پورت/خطای سفارشی" +
                            if (summary.includesAppSettings) " • شامل تنظیمات برنامه" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "بازیابی این بکاپ جایگزین داده‌های فعلی خواهد شد؛ در صورت بروز هرگونه خطا، وضعیت قبلی به‌صورت خودکار بازگردانده می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmRestoreFullBackup,
                    modifier = Modifier.testTag("full_backup_confirm_restore_btn")
                ) {
                    Text("تایید و بازیابی")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissBackupPreview,
                    modifier = Modifier.testTag("full_backup_cancel_restore_btn")
                ) {
                    Text("انصراف")
                }
            }
        )
    }

    CloudSurfaceCard(
        cornerRadius = 28.dp,
        elevation = 8.dp,
        modifier = modifier.testTag("full_backup_section_card")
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
                    imageVector = Icons.Rounded.FolderZip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "بکاپ و بازیابی کامل محلی رمزنگاری‌شده",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "پشتیبان‌گیری رمزنگاری‌شده (AES-256-GCM + PBKDF2) از کل جداول برنامه، پروفایل‌های پارامتر، خزانه، تنظیمات و فایل‌های توپولوژی.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val lastBackupLabel = remember(uiState.settings.lastLocalBackupAt) {
                if (uiState.settings.lastLocalBackupAt > 0L) {
                    val fmt = SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault())
                    "آخرین بکاپ محلی: ${fmt.format(Date(uiState.settings.lastLocalBackupAt))}"
                } else {
                    "هنوز بکاپ محلی ثبت نشده است"
                }
            }
            Text(
                text = lastBackupLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )

            val isBusy = fullBackupState is FullBackupUiState.Working
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CloudPillButton(
                    text = "ساخت بکاپ رمزنگاری‌شده",
                    icon = Icons.Rounded.UploadFile,
                    isCompact = true,
                    enabled = !isBusy,
                    onClick = {
                        onClearFullBackupState()
                        showCreatePassphraseDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("full_backup_export_btn")
                )

                CloudPillButton(
                    text = "بازیابی از فایل بکاپ",
                    icon = Icons.Rounded.Restore,
                    isCompact = true,
                    enabled = !isBusy,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shadowTint = MaterialTheme.colorScheme.secondary,
                    onClick = {
                        onClearFullBackupState()
                        onRequestOpenBackupFile()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("full_backup_restore_btn")
                )
            }

            when (fullBackupState) {
                is FullBackupUiState.Working -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(fullBackupState.messageFa, style = MaterialTheme.typography.bodySmall)
                    }
                }
                is FullBackupUiState.Success -> {
                    SecurityStatusBanner(
                        icon = Icons.Rounded.CheckCircle,
                        tint = Color(0xFF2E7D32),
                        title = "عملیات بکاپ کامل انجام شد",
                        body = fullBackupState.messageFa
                    )
                }
                is FullBackupUiState.Error -> {
                    SecurityStatusBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        tint = MaterialTheme.colorScheme.error,
                        title = "خطا در بکاپ یا بازیابی فایل",
                        body = fullBackupState.messageFa
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun CreateEncryptedBackupPassphraseDialog(
    onDismiss: () -> Unit,
    onConfirmPassphrase: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.EnhancedEncryption,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("تعیین رمز عبور فایل بکاپ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "برای محافظت از فایل بکاپ در هر دستگاهی، یک رمز عبور ترکیبی از حروف و عدد (حداقل ۶ کاراکتر) انتخاب کنید. این رمز ذخیره نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = {
                                passphrase = it
                                errorMessage = null
                            },
                            label = { Text("Backup Passphrase") },
                            placeholder = { Text("حروف + عدد (حداقل ۶ کاراکتر)") },
                            singleLine = true,
                            visualTransformation = if (showPassphrase) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                    Icon(
                                        imageVector = if (showPassphrase) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = "نمایش یا مخفی کردن رمز"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_backup_passphrase_input")
                        )

                        OutlinedTextField(
                            value = confirmPassphrase,
                            onValueChange = {
                                confirmPassphrase = it
                                errorMessage = null
                            },
                            label = { Text("Confirm Passphrase") },
                            singleLine = true,
                            visualTransformation = if (showPassphrase) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            isError = errorMessage != null,
                            supportingText = errorMessage?.let { err -> { Text(err) } },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_backup_passphrase_confirm_input")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val check = BackupCrypto.validateCreationPassphrase(passphrase)
                    if (check.isFailure) {
                        errorMessage = check.exceptionOrNull()?.localizedMessage
                            ?: "رمز عبور نامعتبر است."
                    } else if (passphrase != confirmPassphrase) {
                        errorMessage = "تکرار رمز عبور با رمز اصلی یکسان نیست."
                    } else {
                        onConfirmPassphrase(passphrase)
                    }
                },
                modifier = Modifier.testTag("create_backup_passphrase_confirm_btn")
            ) {
                Text("انتخاب محل ذخیره بکاپ")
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
fun SecurityAndRemindersCard(
    uiState: MainUiState,
    onToggleWeeklyBackupReminder: (Boolean) -> Unit,
    onSetAppBiometricLockEnabled: (Boolean) -> Unit,
    onSetAwaitingExternalPicker: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostFragmentActivity() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onSetAwaitingExternalPicker(false)
        if (granted) {
            onToggleWeeklyBackupReminder(true)
            onShowMessage("یادآوری هفتگی بکاپ محلی با موفقیت فعال شد.")
        } else {
            onToggleWeeklyBackupReminder(false)
            onShowMessage("برای دریافت اعلان یادآوری هفتگی، اجازه دسترسی اعلان‌ها (Notification) را تایید کنید.")
        }
    }

    CloudSurfaceCard(
        cornerRadius = 28.dp,
        elevation = 8.dp,
        modifier = modifier.testTag("security_and_reminders_card")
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
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "امنیت دسترسی و یادآوری بکاپ",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "مدیریت قفل ورود برنامه با حسگر اثرانگشت/رمز دستگاه و یادآور هفتگی تهیه بکاپ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Weekly local backup reminder toggle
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "یادآوری هفتگی بکاپ",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (uiState.settings.weeklyBackupReminderEnabled) {
                                    "فعال • هر ۷ روز یک اعلان فارسی برای تهیه بکاپ ارسال می‌شود"
                                } else {
                                    "غیرفعال • دریافت اعلان دوره‌ای برای تهیه بکاپ رمزنگاری‌شده"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = uiState.settings.weeklyBackupReminderEnabled,
                        onCheckedChange = { wantEnable ->
                            if (!wantEnable) {
                                onToggleWeeklyBackupReminder(false)
                                onShowMessage("یادآوری هفتگی بکاپ غیرفعال شد.")
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onToggleWeeklyBackupReminder(true)
                                    onShowMessage("یادآوری هفتگی بکاپ فعال شد.")
                                } else {
                                    onSetAwaitingExternalPicker(true)
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                onToggleWeeklyBackupReminder(true)
                                onShowMessage("یادآوری هفتگی بکاپ فعال شد.")
                            }
                        },
                        modifier = Modifier.testTag("weekly_backup_reminder_switch")
                    )
                }
            }

            // 2. App Biometric Unlock toggle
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "قفل بیومتریک ورود به برنامه",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (uiState.settings.appBiometricLockEnabled) {
                                    "فعال • قفل صفحه/اثرانگشت هنگام ورود یا بازگشت به برنامه لازم است"
                                } else {
                                    "اختیاری • محافظت دسترسی با اثر انگشت یا پین/الگوی دستگاه"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = uiState.settings.appBiometricLockEnabled,
                        onCheckedChange = { wantEnable ->
                            if (!wantEnable) {
                                onSetAppBiometricLockEnabled(false)
                                onShowMessage("قفل بیومتریک ورود به برنامه غیرفعال شد.")
                            } else {
                                val host = activity
                                if (host == null) {
                                    onSetAppBiometricLockEnabled(true)
                                    return@Switch
                                }
                                when (val avail = AppLockHelper.checkAvailability(host)) {
                                    VaultAuthAvailability.Ready -> {
                                        AppLockHelper.authenticate(
                                            activity = host,
                                            titleFa = "تایید فعال‌سازی قفل برنامه",
                                            subtitleFa = "برای فعال کردن قفل ورود برنامه، اثر انگشت یا رمز دستگاه را تایید کنید",
                                            onSuccess = {
                                                onSetAppBiometricLockEnabled(true)
                                                onShowMessage("قفل بیومتریک ورود به برنامه با موفقیت فعال شد.")
                                            },
                                            onError = { msg, _ ->
                                                onShowMessage(msg)
                                            }
                                        )
                                    }
                                    VaultAuthAvailability.NeedsDeviceSecuritySetup -> {
                                        onShowMessage("ابتدا در تنظیمات گوشی قفل صفحه (پین، الگو یا اثر انگشت) تنظیم کنید.")
                                        VaultBiometricHelper.openDeviceSecuritySettings(context)
                                    }
                                    is VaultAuthAvailability.Unavailable -> {
                                        onShowMessage(avail.reasonFa)
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("app_biometric_lock_switch")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Text(
                text = "نکته: قفل بیومتریک با Keystore فقط برای محافظت ورود به برنامه است؛ فایل‌های بکاپ محلی و همگام‌سازی ابری همچنان با رمز عبور حروفی-عددی شما محافظت می‌شوند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SecurityStatusBanner(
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

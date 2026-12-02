package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BackupCrypto
import com.example.data.local.ImportConflictResolution
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultImportPreparedRow
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens

enum class VaultExportFormat(
    val labelFa: String,
    val descriptionFa: String,
    val isPlaintext: Boolean
) {
    ENCRYPTED_ITVAULT(
        labelFa = "فایل رمزنگاری‌شده (.itvault)",
        descriptionFa = "پیشنهادی • رمزنگاری AES-256-GCM با رمز عبور دلخواه",
        isPlaintext = false
    ),
    PLAIN_CSV(
        labelFa = "فایل CSV (اکسل UTF-8)",
        descriptionFa = "بدون رمزنگاری • نیازمند تایید امنیتی و احراز هویت",
        isPlaintext = true
    ),
    PLAIN_JSON(
        labelFa = "فایل JSON متن باز",
        descriptionFa = "بدون رمزنگاری • نیازمند تایید امنیتی و احراز هویت",
        isPlaintext = true
    )
}

@Composable
fun VaultExportDialog(
    entriesCount: Int,
    onDismiss: () -> Unit,
    onExportEncrypted: (passphrase: String) -> Unit,
    onConfirmPlaintextExport: (VaultExportFormat) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent

    var selectedFormat by rememberSaveable { mutableStateOf(VaultExportFormat.ENCRYPTED_ITVAULT) }
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var passphraseVisible by remember { mutableStateOf(false) }
    var acceptedPlaintextRisk by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .testTag("vault_export_dialog"),
            cornerRadius = 28.dp,
            elevation = 16.dp,
            accentBorderColor = accent.copy(alpha = 0.42f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Download, contentDescription = null, tint = accent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "خروجی از خزانه حساب‌ها",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${VaultEntryCodec.toPersianDigits(entriesCount)} حساب برای ذخیره آماده است",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VaultExportFormatOptionRow(
                        format = VaultExportFormat.ENCRYPTED_ITVAULT,
                        icon = Icons.Rounded.EnhancedEncryption,
                        selected = selectedFormat == VaultExportFormat.ENCRYPTED_ITVAULT,
                        accentColor = accent,
                        onSelect = {
                            selectedFormat = VaultExportFormat.ENCRYPTED_ITVAULT
                            acceptedPlaintextRisk = false
                            errorMessage = null
                        },
                        testTag = "vault_export_option_encrypted"
                    )

                    VaultExportFormatOptionRow(
                        format = VaultExportFormat.PLAIN_CSV,
                        icon = Icons.Rounded.TableView,
                        selected = selectedFormat == VaultExportFormat.PLAIN_CSV,
                        accentColor = MaterialTheme.colorScheme.error,
                        onSelect = {
                            selectedFormat = VaultExportFormat.PLAIN_CSV
                            acceptedPlaintextRisk = false
                            errorMessage = null
                        },
                        testTag = "vault_export_option_csv"
                    )

                    VaultExportFormatOptionRow(
                        format = VaultExportFormat.PLAIN_JSON,
                        icon = Icons.Rounded.Code,
                        selected = selectedFormat == VaultExportFormat.PLAIN_JSON,
                        accentColor = MaterialTheme.colorScheme.error,
                        onSelect = {
                            selectedFormat = VaultExportFormat.PLAIN_JSON
                            acceptedPlaintextRisk = false
                            errorMessage = null
                        },
                        testTag = "vault_export_option_json"
                    )

                    AnimatedVisibility(visible = !selectedFormat.isPlaintext) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = {
                                    passphrase = it
                                    errorMessage = null
                                },
                                label = { Text("رمز عبور فایل رمزنگاری‌شده *") },
                                singleLine = true,
                                visualTransformation = if (passphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { passphraseVisible = !passphraseVisible },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (passphraseVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (passphraseVisible) "مخفی کردن" else "نمایش"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vault_export_passphrase_input")
                            )

                            OutlinedTextField(
                                value = confirmPassphrase,
                                onValueChange = {
                                    confirmPassphrase = it
                                    errorMessage = null
                                },
                                label = { Text("تکرار رمز عبور *") },
                                singleLine = true,
                                visualTransformation = if (passphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vault_export_passphrase_confirm_input")
                            )
                        }
                    }

                    AnimatedVisibility(visible = selectedFormat.isPlaintext) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_plaintext_export_warning")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "هشدار امنیتی خروجی متن باز",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Text(
                                    text = "فایل خروجی بدون رمزنگاری و به صورت متن باز (Plaintext) ذخیره می‌شود و هرکسی با دسترسی به فایل می‌تواند تمام نام‌های کاربری و رمزها را بخواند. برای ذخیره، تایید شما و احراز هویت اثر انگشت/قفل دستگاه الزامی است.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            acceptedPlaintextRisk = !acceptedPlaintextRisk
                                            errorMessage = null
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("vault_plaintext_confirm_checkbox_row")
                                ) {
                                    Checkbox(
                                        checked = acceptedPlaintextRisk,
                                        onCheckedChange = {
                                            acceptedPlaintextRisk = it
                                            errorMessage = null
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.testTag("vault_plaintext_confirm_checkbox")
                                    )
                                    Text(
                                        text = "با آگاهی کامل از ریسک امنیتی، خروجی متن باز را تایید می‌کنم.",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("vault_export_error_text")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("vault_export_cancel_btn")
                    ) {
                        Text("انصراف")
                    }
                    CloudPillButton(
                        text = if (selectedFormat.isPlaintext) {
                            "احراز هویت و ذخیره فایل"
                        } else {
                            "انتخاب مسیر و ذخیره رمزنگاری‌شده"
                        },
                        icon = if (selectedFormat.isPlaintext) Icons.Rounded.Lock else Icons.Rounded.Download,
                        containerColor = if (selectedFormat.isPlaintext) MaterialTheme.colorScheme.error else accent,
                        enabled = entriesCount > 0 && (!selectedFormat.isPlaintext || acceptedPlaintextRisk),
                        isCompact = true,
                        onClick = {
                            if (entriesCount == 0) {
                                errorMessage = "خزانه خالی است."
                                return@CloudPillButton
                            }
                            if (!selectedFormat.isPlaintext) {
                                if (passphrase != confirmPassphrase) {
                                    errorMessage = "رمز عبور و تکرار آن یکسان نیستند."
                                    return@CloudPillButton
                                }
                                BackupCrypto.validateCreationPassphrase(passphrase).onFailure { err ->
                                    errorMessage = err.localizedMessage ?: "رمز عبور انتخابی معتبر نیست."
                                    return@CloudPillButton
                                }
                                onExportEncrypted(passphrase)
                            } else {
                                if (!acceptedPlaintextRisk) {
                                    errorMessage = "ابتدا تیک تایید ریسک خروجی متن باز را فعال کنید."
                                    return@CloudPillButton
                                }
                                onConfirmPlaintextExport(selectedFormat)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vault_export_confirm_btn")
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultExportFormatOptionRow(
    format: VaultExportFormat,
    icon: ImageVector,
    selected: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    onSelect: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = if (selected) 1.3.dp else 0.7.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = format.labelFa,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = format.descriptionFa,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun EncryptedVaultUnlockDialog(
    onDismiss: () -> Unit,
    onConfirmPassphrase: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.EnhancedEncryption, contentDescription = null)
                Text("بازگشایی فایل خزانه رمزنگاری‌شده")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "برای رمزگشایی فایل .itvault رمز عبوری که هنگام خروجی گرفتن تعیین کرده‌اید را وارد کنید:",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        localError = null
                    },
                    label = { Text("رمز عبور فایل") },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("encrypted_vault_import_passphrase_input")
                )
                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (passphrase.isBlank()) {
                        localError = "رمز عبور نمی‌تواند خالی باشد."
                        return@TextButton
                    }
                    onConfirmPassphrase(passphrase)
                },
                modifier = Modifier.testTag("encrypted_vault_import_unlock_btn")
            ) {
                Text("رمزگشایی و پیش‌نمایش")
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
fun VaultPreSaveDuplicateResolverPanel(
    rows: List<VaultImportPreparedRow>,
    onUpdateResolution: (rowKey: String, resolution: ImportConflictResolution) -> Unit,
    onApplyAllResolution: (ImportConflictResolution) -> Unit
) {
    val duplicateRows = remember(rows) { rows.filter { it.matchedExistingId != null } }
    if (duplicateRows.isEmpty()) return

    val cloudTokens = LocalCloudTokens.current
    val warningTone = cloudTokens.contractSpectrum.warning

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_presave_duplicates_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = warningTone.containerColor,
            border = BorderStroke(0.9.dp, warningTone.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = warningTone.indicatorColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${VaultEntryCodec.toPersianDigits(duplicateRows.size)} مورد تکراری با خزانه فعلی پیدا شد",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = warningTone.contentColor
                    )
                }
                Text(
                    text = "پیش از ذخیره‌سازی مشخص کنید هر مورد رد شود، جایگزین شود یا ادغام گردد:",
                    style = MaterialTheme.typography.bodySmall,
                    color = warningTone.contentColor
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onApplyAllResolution(ImportConflictResolution.SKIP) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("vault_dup_all_skip_btn")
                    ) {
                        Text("رد کردن همه", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onApplyAllResolution(ImportConflictResolution.REPLACE) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("vault_dup_all_replace_btn")
                    ) {
                        Text("جایگزینی همه", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onApplyAllResolution(ImportConflictResolution.MERGE) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("vault_dup_all_merge_btn")
                    ) {
                        Text("ادغام همه", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        duplicateRows.forEach { dup ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_dup_item_${dup.key}")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "ورودی: ${dup.title}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "مورد موجود: ${dup.matchedExistingTitle.orEmpty()} (${dup.duplicateReasonFa.orEmpty()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ImportConflictResolution.entries.forEach { option ->
                            FilterChip(
                                selected = dup.resolution == option,
                                onClick = { onUpdateResolution(dup.key, option) },
                                label = { Text(option.labelFa, style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = if (dup.resolution == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("vault_dup_res_${dup.key}_${option.name}")
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.RemoteProfileEntity
import com.example.data.network.RdpHelper
import com.example.data.network.RdpLaunchConfig
import com.example.data.network.RdpPortCheckResult
import com.example.ui.RdpResolutionPreset
import com.example.ui.RemoteUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens

@Composable
fun RdpTabContent(
    uiState: RemoteUiState,
    accentColor: Color,
    onNewProfile: () -> Unit,
    onLoadProfile: (RemoteProfileEntity) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onDomainChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleSaveSecret: (Boolean) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onSelectResolution: (RdpResolutionPreset) -> Unit,
    onNotesChange: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onCheckPort: () -> Unit,
    onCancelPortCheck: () -> Unit,
    onLaunchRdp: () -> Unit,
    onShareRdpFile: () -> Unit,
    onCopyRdpConfig: (String, String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    var showRdpPassword by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Saved RDP Profiles
        CloudSurfaceCard(cornerRadius = 22.dp, elevation = 6.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "پروفایل‌های ذخیره‌شده RDP (${uiState.rdpProfiles.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (uiState.rdpSelectedProfileId != null) {
                        IconButton(onClick = { onDeleteProfile(uiState.rdpSelectedProfileId) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف پروفایل انتخاب‌شده",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.rdpSelectedProfileId == null,
                        onClick = onNewProfile,
                        label = { Text("اتصال جدید") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    uiState.rdpProfiles.forEach { profile ->
                        val selected = uiState.rdpSelectedProfileId == profile.id
                        FilterChip(
                            selected = selected,
                            onClick = { onLoadProfile(profile) },
                            label = { Text("${profile.title} (${profile.host})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.18f),
                                selectedLabelColor = accentColor
                            )
                        )
                    }
                }
            }
        }

        // RDP Connection Form
        CloudSurfaceCard(cornerRadius = 22.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = null,
                        tint = accentColor
                    )
                    Text(
                        text = "مشخصات اتصال Remote Desktop (RDP)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = uiState.rdpTitle,
                    onValueChange = onTitleChange,
                    label = { Text("عنوان اتصال (اختیاری)") },
                    placeholder = { Text("مثال: سرور فایل ویندوز") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rdp_title_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = uiState.rdpHost,
                            onValueChange = onHostChange,
                            label = { Text("Host / IP") },
                            placeholder = { Text("192.168.1.50") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(2.2f)
                                .testTag("rdp_host_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = uiState.rdpPort,
                            onValueChange = onPortChange,
                            label = { Text("Port") },
                            placeholder = { Text("3389") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rdp_port_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = uiState.rdpUsername,
                            onValueChange = onUsernameChange,
                            label = { Text("Username") },
                            placeholder = { Text("Administrator") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("rdp_username_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = uiState.rdpDomain,
                            onValueChange = onDomainChange,
                            label = { Text("Domain (اختیاری)") },
                            placeholder = { Text("CORP") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rdp_domain_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = uiState.rdpPassword,
                        onValueChange = onPasswordChange,
                        label = { Text("Password (اختیاری)") },
                        singleLine = true,
                        visualTransformation = if (showRdpPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showRdpPassword = !showRdpPassword }) {
                                Icon(
                                    imageVector = if (showRdpPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showRdpPassword) "پنهان کردن رمز" else "نمایش رمز"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rdp_password_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = uiState.rdpSaveSecret,
                        onCheckedChange = onToggleSaveSecret
                    )
                    Text(
                        text = "ذخیره رمز در پروفایل با رمزنگاری Keystore (در فایل .rdp نوشته نمی‌شود)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Display / Resolution settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "حالت تمام‌صفحه (Fullscreen)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = uiState.rdpFullscreen,
                        onCheckedChange = onToggleFullscreen
                    )
                }

                if (!uiState.rdpFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RdpResolutionPreset.presets.forEach { preset ->
                            val selected = uiState.rdpWidth == preset.width && uiState.rdpHeight == preset.height
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectResolution(preset) },
                                label = { Text("${preset.width}×${preset.height}") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = uiState.rdpNotes,
                    onValueChange = onNotesChange,
                    label = { Text("یادداشت اتصال (اختیاری)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                // Port Check Result Banner
                uiState.rdpPortCheckResult?.let { res ->
                    val ok = res is RdpPortCheckResult.Reachable
                    val color = if (ok) Color(0xFF047857) else MaterialTheme.colorScheme.error
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = color.copy(alpha = if (cloudTokens.isDark) 0.20f else 0.10f),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = color
                            )
                            Text(
                                text = when (res) {
                                    is RdpPortCheckResult.Reachable ->
                                        "پورت ${res.port} روی ${res.host} در دسترس است (${res.latencyMs} میلی‌ثانیه)."
                                    is RdpPortCheckResult.Unreachable -> res.messageFa
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = color
                            )
                        }
                    }
                }

                uiState.rdpErrorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                uiState.rdpStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = accentColor
                    )
                }

                // Primary Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudPillButton(
                        text = "باز کردن در کلاینت RDP",
                        icon = Icons.Rounded.OpenInNew,
                        containerColor = accentColor,
                        contentColor = Color.White,
                        isCompact = true,
                        onClick = onLaunchRdp,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("btn_rdp_launch")
                    )

                    if (uiState.rdpIsCheckingPort) {
                        CloudPillButton(
                            text = "لغو بررسی",
                            icon = Icons.Rounded.Stop,
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            isCompact = true,
                            onClick = onCancelPortCheck,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        OutlinedButton(
                            onClick = onCheckPort,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_rdp_check_port")
                        ) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تست پورت")
                        }
                    }
                }

                if (uiState.rdpIsCheckingPort) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("در حال بررسی اتصال TCP پورت RDP...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveProfile,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_rdp_save_profile")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ذخیره پروفایل")
                    }

                    OutlinedButton(
                        onClick = onShareRdpFile,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_rdp_share_file")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("فایل .rdp")
                    }
                }

                OutlinedButton(
                    onClick = {
                        val port = uiState.rdpPort.toIntOrNull() ?: 3389
                        val host = uiState.rdpHost.trim()
                        if (host.isEmpty()) {
                            onCopyRdpConfig("", "ابتدا آدرس سرور RDP را وارد کنید.")
                        } else {
                            val text = RdpHelper.buildRdpFileContent(
                                RdpLaunchConfig(
                                    title = uiState.rdpTitle,
                                    host = host,
                                    port = port,
                                    username = uiState.rdpUsername,
                                    domain = uiState.rdpDomain,
                                    fullscreen = uiState.rdpFullscreen,
                                    width = uiState.rdpWidth,
                                    height = uiState.rdpHeight
                                )
                            )
                            onCopyRdpConfig(text, "محتوای پیکربندی .rdp کپی شد.")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_rdp_copy_config")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("کپی متن پیکربندی استاندارد .rdp")
                }
            }
        }
    }
}

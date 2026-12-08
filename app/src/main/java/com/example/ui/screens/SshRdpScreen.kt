package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.SshAuthType
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.RemoteProfileEntity
import com.example.data.network.RdpHelper
import com.example.data.network.SshPromptKind
import com.example.ui.RdpResolutionPreset
import com.example.ui.RemoteTab
import com.example.ui.RemoteUiState
import com.example.ui.SshConnectionStatus
import com.example.ui.SshConsoleWindowMode
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.components.Soft3DIconBadge
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.TerminalAccent
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText

@Composable
fun SshRdpScreen(
    uiState: RemoteUiState,
    catalogCategories: List<CommandCategoryEntity>,
    catalogCommands: List<CommandItemEntity>,
    onSelectTab: (RemoteTab) -> Unit,
    // SSH actions
    onNewSshProfile: () -> Unit,
    onLoadSshProfile: (RemoteProfileEntity) -> Unit,
    onSshTitleChange: (String) -> Unit,
    onSshHostChange: (String) -> Unit,
    onSshPortChange: (String) -> Unit,
    onSshUsernameChange: (String) -> Unit,
    onSelectSshAuthType: (SshAuthType) -> Unit,
    onSshPasswordChange: (String) -> Unit,
    onSshPrivateKeyChange: (String) -> Unit,
    onSshKeyPassphraseChange: (String) -> Unit,
    onToggleSshSaveSecret: (Boolean) -> Unit,
    onSshNotesChange: (String) -> Unit,
    onPickPrivateKeyFile: () -> Unit,
    onSaveSshProfile: () -> Unit,
    onConnectSsh: () -> Unit,
    onDisconnectSsh: () -> Unit,
    onRespondHostKey: (Boolean) -> Unit,
    onSshCommandInputChange: (String) -> Unit,
    onExecuteSshCommand: (String?) -> Unit,
    onCancelSshCommand: () -> Unit,
    onClearSshOutput: () -> Unit,
    onInjectCatalogCommand: (String, Boolean) -> Unit,
    onSendSshQuickInput: (String, Boolean) -> Unit = { _, _ -> },
    onSendSshControlC: () -> Unit = {},
    onRestartSshShell: () -> Unit = {},
    onToggleSshSecretInput: () -> Unit = {},
    onToggleSshAutoScroll: (Boolean) -> Unit = {},
    onFillSshRecentCommand: (String) -> Unit = {},
    onSetSshConsoleWindowMode: (SshConsoleWindowMode) -> Unit = {},
    onAdjustSshConsoleHeight: (Float) -> Unit = {},
    onRevokeKnownHost: (String) -> Unit,
    onClearAllKnownHosts: () -> Unit,
    // RDP actions
    onNewRdpProfile: () -> Unit,
    onLoadRdpProfile: (RemoteProfileEntity) -> Unit,
    onRdpTitleChange: (String) -> Unit,
    onRdpHostChange: (String) -> Unit,
    onRdpPortChange: (String) -> Unit,
    onRdpUsernameChange: (String) -> Unit,
    onRdpDomainChange: (String) -> Unit,
    onRdpPasswordChange: (String) -> Unit,
    onToggleRdpSaveSecret: (Boolean) -> Unit,
    onToggleRdpFullscreen: (Boolean) -> Unit,
    onSelectRdpResolution: (RdpResolutionPreset) -> Unit,
    onRdpNotesChange: (String) -> Unit,
    onSaveRdpProfile: () -> Unit,
    onCheckRdpPort: () -> Unit,
    onCancelRdpPortCheck: () -> Unit,
    onLaunchRdp: () -> Unit,
    onShareRdpFile: () -> Unit,
    onDismissRdpNoClient: () -> Unit,
    onDeleteProfile: (String) -> Unit,
    onCopyText: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val remoteStyle = cloudTokens.remoteStyle
    val accent = remoteStyle.accent
    val context = LocalContext.current

    var showCatalogSheet by remember { mutableStateOf(false) }
    var showKnownHostsDialog by remember { mutableStateOf(false) }

    uiState.pendingHostKeyChallenge?.let { challenge ->
        SshHostKeyVerificationDialog(
            challenge = challenge,
            onTrustAndContinue = { onRespondHostKey(true) },
            onRejectAndDisconnect = { onRespondHostKey(false) }
        )
    }

    if (showKnownHostsDialog) {
        SshKnownHostsDialog(
            knownHosts = uiState.knownHosts,
            onRevokeHost = onRevokeKnownHost,
            onClearAll = onClearAllKnownHosts,
            onDismiss = { showKnownHostsDialog = false }
        )
    }

    if (showCatalogSheet) {
        SshCatalogCommandPickerSheet(
            categories = catalogCategories,
            commands = catalogCommands,
            onSelectCommand = { commandText, runNow ->
                showCatalogSheet = false
                onInjectCatalogCommand(commandText, runNow)
            },
            onDismiss = { showCatalogSheet = false }
        )
    }

    uiState.rdpNoClientInfo?.let { info ->
        RdpNoClientInstalledDialog(
            info = info,
            onShareRdpFile = {
                RdpHelper.shareRdpFile(context, info.rdpFileUri, info.rdpFileName)
            },
            onCopyRdpConfig = {
                onCopyText(info.rdpConfigText, "محتوای فایل .rdp کپی شد.")
            },
            onOpenPlayStore = {
                if (!RdpHelper.openRdpClientStoreSuggestion(context)) {
                    onShowMessage("امکان باز کردن فروشگاه برنامه وجود ندارد.")
                }
            },
            onDismiss = onDismissRdpNoClient
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Card + SSH/RDP Segmented Switcher
        item {
            CloudSurfaceCard(cornerRadius = 24.dp, elevation = 8.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Soft3DIconBadge(
                                icon = Icons.Rounded.SettingsRemote,
                                contentDescription = "SSH و Remote Desktop",
                                style = remoteStyle,
                                size = 48.dp,
                                iconSize = 24.dp,
                                cornerRadius = 15.dp
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "SSH و Remote Desktop",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "اجرای غیرمسدودکننده در پس‌زمینه • رمزنگاری Keystore",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showKnownHostsDialog = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("btn_known_hosts")
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("کلیدها (${uiState.knownHosts.size})")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RemoteModeChip(
                            label = "کلاینت SSH",
                            icon = Icons.Rounded.Terminal,
                            selected = uiState.selectedTab == RemoteTab.SSH,
                            accentColor = accent,
                            testTag = "tab_ssh",
                            onClick = { onSelectTab(RemoteTab.SSH) },
                            modifier = Modifier.weight(1f)
                        )
                        RemoteModeChip(
                            label = "Remote Desktop",
                            icon = Icons.Rounded.DesktopWindows,
                            selected = uiState.selectedTab == RemoteTab.RDP,
                            accentColor = accent,
                            testTag = "tab_rdp",
                            onClick = { onSelectTab(RemoteTab.RDP) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (uiState.selectedTab == RemoteTab.SSH) {
            item {
                SshTabContent(
                    uiState = uiState,
                    accentColor = accent,
                    onNewProfile = onNewSshProfile,
                    onLoadProfile = onLoadSshProfile,
                    onDeleteProfile = onDeleteProfile,
                    onTitleChange = onSshTitleChange,
                    onHostChange = onSshHostChange,
                    onPortChange = onSshPortChange,
                    onUsernameChange = onSshUsernameChange,
                    onSelectAuthType = onSelectSshAuthType,
                    onPasswordChange = onSshPasswordChange,
                    onPrivateKeyChange = onSshPrivateKeyChange,
                    onKeyPassphraseChange = onSshKeyPassphraseChange,
                    onToggleSaveSecret = onToggleSshSaveSecret,
                    onNotesChange = onSshNotesChange,
                    onPickPrivateKeyFile = onPickPrivateKeyFile,
                    onSaveProfile = onSaveSshProfile,
                    onConnect = onConnectSsh,
                    onDisconnect = onDisconnectSsh,
                    onCommandInputChange = onSshCommandInputChange,
                    onExecuteCommand = onExecuteSshCommand,
                    onCancelCommand = onCancelSshCommand,
                    onSendQuickInput = onSendSshQuickInput,
                    onSendControlC = onSendSshControlC,
                    onRestartShell = onRestartSshShell,
                    onToggleSecretInput = onToggleSshSecretInput,
                    onToggleAutoScroll = onToggleSshAutoScroll,
                    onFillRecentCommand = onFillSshRecentCommand,
                    onSetConsoleWindowMode = onSetSshConsoleWindowMode,
                    onAdjustConsoleHeight = onAdjustSshConsoleHeight,
                    onOpenCatalogPicker = { showCatalogSheet = true },
                    onClearOutput = onClearSshOutput,
                    onCopyOutput = {
                        val out = uiState.fullTerminalText
                        if (out.isBlank()) {
                            onShowMessage("خروجی برای کپی وجود ندارد.")
                        } else {
                            onCopyText(out, "خروجی نشست SSH کپی شد.")
                        }
                    }
                )
            }
        } else {
            item {
                RdpTabContent(
                    uiState = uiState,
                    accentColor = accent,
                    onNewProfile = onNewRdpProfile,
                    onLoadProfile = onLoadRdpProfile,
                    onDeleteProfile = onDeleteProfile,
                    onTitleChange = onRdpTitleChange,
                    onHostChange = onRdpHostChange,
                    onPortChange = onRdpPortChange,
                    onUsernameChange = onRdpUsernameChange,
                    onDomainChange = onRdpDomainChange,
                    onPasswordChange = onRdpPasswordChange,
                    onToggleSaveSecret = onToggleRdpSaveSecret,
                    onToggleFullscreen = onToggleRdpFullscreen,
                    onSelectResolution = onSelectRdpResolution,
                    onNotesChange = onRdpNotesChange,
                    onSaveProfile = onSaveRdpProfile,
                    onCheckPort = onCheckRdpPort,
                    onCancelPortCheck = onCancelRdpPortCheck,
                    onLaunchRdp = onLaunchRdp,
                    onShareRdpFile = onShareRdpFile,
                    onCopyRdpConfig = { text, msg ->
                        if (text.isBlank()) onShowMessage(msg) else onCopyText(text, msg)
                    }
                )
            }
        }
    }
}

@Composable
private fun RemoteModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Color.White.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outline.copy(alpha = if (cloudTokens.isDark) 0.4f else 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SshTabContent(
    uiState: RemoteUiState,
    accentColor: Color,
    onNewProfile: () -> Unit,
    onLoadProfile: (RemoteProfileEntity) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onSelectAuthType: (SshAuthType) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPrivateKeyChange: (String) -> Unit,
    onKeyPassphraseChange: (String) -> Unit,
    onToggleSaveSecret: (Boolean) -> Unit,
    onNotesChange: (String) -> Unit,
    onPickPrivateKeyFile: () -> Unit,
    onSaveProfile: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onCommandInputChange: (String) -> Unit,
    onExecuteCommand: (String?) -> Unit,
    onCancelCommand: () -> Unit,
    onSendQuickInput: (String, Boolean) -> Unit,
    onSendControlC: () -> Unit,
    onRestartShell: () -> Unit,
    onToggleSecretInput: () -> Unit,
    onToggleAutoScroll: (Boolean) -> Unit,
    onFillRecentCommand: (String) -> Unit,
    onSetConsoleWindowMode: (SshConsoleWindowMode) -> Unit,
    onAdjustConsoleHeight: (Float) -> Unit,
    onOpenCatalogPicker: () -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val cloudTokens = LocalCloudTokens.current
    var showPassword by remember { mutableStateOf(false) }
    var showPassphrase by remember { mutableStateOf(false) }
    var revealSecretInput by remember { mutableStateOf(false) }
    var connectionFormExpanded by rememberSaveable { mutableStateOf(true) }

    val isConnected = uiState.sshStatus == SshConnectionStatus.CONNECTED
    val isConnecting = uiState.sshStatus == SshConnectionStatus.CONNECTING ||
        uiState.sshStatus == SshConnectionStatus.AWAITING_HOST_KEY

    LaunchedEffect(uiState.sshStatus) {
        when (uiState.sshStatus) {
            SshConnectionStatus.CONNECTED -> connectionFormExpanded = false
            SshConnectionStatus.DISCONNECTED -> connectionFormExpanded = true
            else -> Unit
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Saved SSH Profiles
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
                        text = "پروفایل‌های SSH (${uiState.sshProfiles.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (uiState.sshSelectedProfileId != null) {
                        IconButton(
                            onClick = { onDeleteProfile(uiState.sshSelectedProfileId) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف پروفایل SSH",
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
                        selected = uiState.sshSelectedProfileId == null,
                        onClick = onNewProfile,
                        label = { Text("نشست جدید") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    uiState.sshProfiles.forEach { profile ->
                        FilterChip(
                            selected = uiState.sshSelectedProfileId == profile.id,
                            onClick = { onLoadProfile(profile) },
                            label = { Text("${profile.title} (${profile.host}:${profile.port})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.18f),
                                selectedLabelColor = accentColor
                            )
                        )
                    }
                }
            }
        }

        // Connection Form (auto-collapses when connected for maximum terminal workspace)
        CloudSurfaceCard(cornerRadius = 22.dp, elevation = 8.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val statusColor = when (uiState.sshStatus) {
                    SshConnectionStatus.CONNECTED -> cloudTokens.navVaultAccent
                    SshConnectionStatus.CONNECTING, SshConnectionStatus.AWAITING_HOST_KEY -> MaterialTheme.colorScheme.tertiary
                    SshConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = when (uiState.sshStatus) {
                                SshConnectionStatus.CONNECTED -> "متصل: ${uiState.sshConnectedLabel}"
                                SshConnectionStatus.CONNECTING -> "در حال برقراری اتصال..."
                                SshConnectionStatus.AWAITING_HOST_KEY -> "منتظر تایید کلید میزبان..."
                                SshConnectionStatus.DISCONNECTED -> "قطع / آماده اتصال"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isConnecting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        if (isConnected) {
                            IconButton(
                                onClick = { connectionFormExpanded = !connectionFormExpanded },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_ssh_toggle_form")
                            ) {
                                Icon(
                                    imageVector = if (connectionFormExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (connectionFormExpanded) "جمع کردن تنظیمات اتصال" else "نمایش تنظیمات اتصال"
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = connectionFormExpanded || !isConnected,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

                OutlinedTextField(
                    value = uiState.sshTitle,
                    onValueChange = onTitleChange,
                    label = { Text("عنوان سرور (اختیاری)") },
                    placeholder = { Text("مثال: سرور لینوکس اوبونتو") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = uiState.sshHost,
                            onValueChange = onHostChange,
                            label = { Text("Host / IP") },
                            placeholder = { Text("192.168.1.10") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(2.2f)
                                .testTag("ssh_host_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = uiState.sshPort,
                            onValueChange = onPortChange,
                            label = { Text("Port") },
                            placeholder = { Text("22") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ssh_port_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = uiState.sshUsername,
                        onValueChange = onUsernameChange,
                        label = { Text("Username") },
                        placeholder = { Text("root یا ubuntu") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ssh_username_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                // Auth Type Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.sshAuthType == SshAuthType.PASSWORD,
                        onClick = { onSelectAuthType(SshAuthType.PASSWORD) },
                        label = { Text("احراز هویت با Password") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Password, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = uiState.sshAuthType == SshAuthType.PRIVATE_KEY,
                        onClick = { onSelectAuthType(SshAuthType.PRIVATE_KEY) },
                        label = { Text("کلید خصوصی") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (uiState.sshAuthType == SshAuthType.PASSWORD) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = uiState.sshPassword,
                            onValueChange = onPasswordChange,
                            label = { Text("SSH Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showPassword) "پنهان کردن رمز" else "نمایش رمز"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ssh_password_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "متن کلید خصوصی (PEM / OpenSSH)",
                            style = MaterialTheme.typography.labelMedium
                        )
                        TextButton(onClick = onPickPrivateKeyFile) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("انتخاب از فایل")
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = uiState.sshPrivateKey,
                            onValueChange = onPrivateKeyChange,
                            placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                            minLines = 3,
                            maxLines = 5,
                            textStyle = CodeTextStyle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ssh_private_key_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = uiState.sshKeyPassphrase,
                            onValueChange = onKeyPassphraseChange,
                            label = { Text("Key Passphrase (در صورت وجود)") },
                            singleLine = true,
                            visualTransformation = if (showPassphrase) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                    Icon(
                                        imageVector = if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "تغییر نمایش Passphrase"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = uiState.sshSaveSecret,
                        onCheckedChange = onToggleSaveSecret
                    )
                    Text(
                        text = "ذخیره اطلاعات حساس با رمزنگاری Keystore (هرگز به‌صورت متن خام ذخیره نمی‌شود)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                    OutlinedTextField(
                        value = uiState.sshNotes,
                        onValueChange = onNotesChange,
                        label = { Text("یادداشت سرور (اختیاری)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    }
                }

                uiState.sshErrorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                uiState.sshStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = accentColor
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isConnected || isConnecting) {
                        CloudPillButton(
                            text = if (isConnecting) "لغو اتصال" else "قطع اتصال",
                            icon = if (isConnecting) Icons.Rounded.Close else Icons.Rounded.LinkOff,
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            isCompact = true,
                            onClick = onDisconnect,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("btn_ssh_disconnect")
                        )
                    } else {
                        CloudPillButton(
                            text = "اتصال",
                            icon = Icons.Rounded.PlayArrow,
                            containerColor = accentColor,
                            contentColor = Color.White,
                            isCompact = true,
                            onClick = {
                                focusManager.clearFocus()
                                onConnect()
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("btn_ssh_connect")
                        )
                    }

                    OutlinedButton(
                        onClick = onSaveProfile,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_ssh_save_profile")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ذخیره پروفایل")
                    }
                }
            }
        }

        // Interactive PTY Terminal & Command Execution Card (Compact / Resizable Standard / Maximized)
        val terminalListState = rememberLazyListState()
        SshConsoleSection(
            uiState = uiState,
            accentColor = accentColor,
            terminalListState = terminalListState,
            onCommandInputChange = onCommandInputChange,
            onExecuteCommand = onExecuteCommand,
            onCancelCommand = onCancelCommand,
            onSendQuickInput = onSendQuickInput,
            onSendControlC = onSendControlC,
            onRestartShell = onRestartShell,
            onToggleSecretInput = onToggleSecretInput,
            onToggleAutoScroll = onToggleAutoScroll,
            onFillRecentCommand = onFillRecentCommand,
            onOpenCatalogPicker = onOpenCatalogPicker,
            onClearOutput = onClearOutput,
            onCopyOutput = onCopyOutput,
            onSelectWindowMode = onSetConsoleWindowMode,
            onAdjustConsoleHeight = onAdjustConsoleHeight
        )
    }
}

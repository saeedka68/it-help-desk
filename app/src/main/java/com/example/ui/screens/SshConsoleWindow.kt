package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.network.SshPromptKind
import com.example.ui.RemoteUiState
import com.example.ui.SshConnectionStatus
import com.example.ui.SshConsoleWindowMode
import com.example.ui.SshTerminalEntry
import com.example.ui.TerminalLineKind
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.TerminalAccent
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText

@Composable
internal fun SshConsoleSection(
    uiState: RemoteUiState,
    accentColor: Color,
    terminalListState: LazyListState,
    onCommandInputChange: (String) -> Unit,
    onExecuteCommand: (String?) -> Unit,
    onCancelCommand: () -> Unit,
    onSendQuickInput: (String, Boolean) -> Unit,
    onSendControlC: () -> Unit,
    onRestartShell: () -> Unit,
    onToggleSecretInput: () -> Unit,
    onToggleAutoScroll: (Boolean) -> Unit,
    onFillRecentCommand: (String) -> Unit,
    onOpenCatalogPicker: () -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: () -> Unit,
    onSelectWindowMode: (SshConsoleWindowMode) -> Unit,
    onAdjustConsoleHeight: (Float) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val isConnected = uiState.sshStatus == SshConnectionStatus.CONNECTED
    val entries = uiState.sshTerminalEntries
    val lastEntryId = entries.lastOrNull()?.id
    val lastEntryLen = entries.lastOrNull()?.text?.length ?: 0

    val isScrolledAwayFromBottom by remember {
        derivedStateOf {
            val layoutInfo = terminalListState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            layoutInfo.totalItemsCount > 0 && lastVisible < layoutInfo.totalItemsCount - 2
        }
    }

    LaunchedEffect(terminalListState.isScrollInProgress) {
        if (!terminalListState.isScrollInProgress && isScrolledAwayFromBottom && uiState.sshAutoScroll) {
            onToggleAutoScroll(false)
        }
    }

    LaunchedEffect(lastEntryId, lastEntryLen, uiState.sshAutoScroll, uiState.sshConsoleWindowMode) {
        if (uiState.sshAutoScroll && entries.isNotEmpty()) {
            terminalListState.scrollToItem(entries.lastIndex)
        }
    }

    val isSecretMode = uiState.sshSecretInputMode || uiState.sshPromptKind == SshPromptKind.PASSWORD
    val shellSubtitle = when {
        !isConnected -> "آماده اتصال"
        uiState.sshPromptKind == SshPromptKind.PASSWORD -> "در انتظار ورود رمز (حالت مخفی)"
        uiState.sshPromptKind == SshPromptKind.CONFIRMATION -> "در انتظار تایید تعاملی"
        uiState.sshShellActive -> "پوسته PTY تعاملی فعال (sudo / root)"
        uiState.sshShellExited -> "پوسته بسته شد — می‌توانید دوباره باز کنید"
        else -> "حالت اجرای تک‌دستور"
    }
    val subtitleColor = when {
        uiState.sshPromptKind == SshPromptKind.PASSWORD -> MaterialTheme.colorScheme.tertiary
        uiState.sshShellActive -> cloudTokens.navVaultAccent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    if (uiState.sshConsoleWindowMode == SshConsoleWindowMode.MAXIMIZED) {
        SshMaximizedConsoleDialog(
            uiState = uiState,
            accentColor = accentColor,
            isConnected = isConnected,
            isSecretMode = isSecretMode,
            shellSubtitle = shellSubtitle,
            subtitleColor = subtitleColor,
            entries = entries,
            terminalListState = terminalListState,
            isScrolledAwayFromBottom = isScrolledAwayFromBottom,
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
            onSelectWindowMode = onSelectWindowMode
        )
    }

    when (uiState.sshConsoleWindowMode) {
        SshConsoleWindowMode.COMPACT,
        SshConsoleWindowMode.MAXIMIZED -> {
            SshCompactConsoleDock(
                uiState = uiState,
                accentColor = accentColor,
                isConnected = isConnected,
                shellSubtitle = if (uiState.sshConsoleWindowMode == SshConsoleWindowMode.MAXIMIZED) {
                    "کنسول در حالت تمام‌صفحه فعال است"
                } else {
                    shellSubtitle
                },
                subtitleColor = subtitleColor,
                onSendControlC = onSendControlC,
                onSelectWindowMode = onSelectWindowMode
            )
        }

        SshConsoleWindowMode.STANDARD -> {
            CloudSurfaceCard(
                cornerRadius = 22.dp,
                elevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .testTag("ssh_console_standard_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SshConsoleHeaderRow(
                        title = "ترمینال تعاملی و اجرای دستور SSH",
                        subtitle = shellSubtitle,
                        subtitleColor = subtitleColor,
                        isConnected = isConnected,
                        shellExited = uiState.sshShellExited,
                        mode = SshConsoleWindowMode.STANDARD,
                        onRestartShell = onRestartShell,
                        onOpenCatalogPicker = onOpenCatalogPicker,
                        onSelectWindowMode = onSelectWindowMode
                    )

                    SshTerminalViewport(
                        entries = entries,
                        terminalListState = terminalListState,
                        showJumpToBottom = isScrolledAwayFromBottom || !uiState.sshAutoScroll,
                        onJumpToBottom = { onToggleAutoScroll(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(uiState.sshConsoleHeightDp.dp)
                    )

                    SshConsoleResizeHandle(
                        heightDp = uiState.sshConsoleHeightDp,
                        onAdjustHeight = onAdjustConsoleHeight
                    )

                    SshInteractivePromptBanner(
                        visible = isConnected && uiState.sshShellActive && uiState.sshPromptKind != SshPromptKind.NONE,
                        uiState = uiState,
                        onSendQuickInput = onSendQuickInput,
                        onSendControlC = onSendControlC
                    )

                    SshConsoleInputAndActions(
                        uiState = uiState,
                        accentColor = accentColor,
                        isConnected = isConnected,
                        isSecretMode = isSecretMode,
                        onCommandInputChange = onCommandInputChange,
                        onExecuteCommand = onExecuteCommand,
                        onCancelCommand = onCancelCommand,
                        onSendQuickInput = onSendQuickInput,
                        onSendControlC = onSendControlC,
                        onToggleSecretInput = onToggleSecretInput,
                        onFillRecentCommand = onFillRecentCommand,
                        onCopyOutput = onCopyOutput,
                        onClearOutput = onClearOutput
                    )
                }
            }
        }
    }
}

@Composable
private fun SshCompactConsoleDock(
    uiState: RemoteUiState,
    accentColor: Color,
    isConnected: Boolean,
    shellSubtitle: String,
    subtitleColor: Color,
    onSendControlC: () -> Unit,
    onSelectWindowMode: (SshConsoleWindowMode) -> Unit
) {
    val lastLine = uiState.sshTerminalEntries.lastOrNull()?.text.orEmpty()
    CloudSurfaceCard(
        cornerRadius = 20.dp,
        elevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ssh_console_compact_dock")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (uiState.sshConnectedLabel.isNotBlank()) {
                                "کنسول SSH • ${uiState.sshConnectedLabel}"
                            } else {
                                "کنسول تعاملی SSH (کوچک‌شده)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = shellSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isConnected && uiState.sshShellActive) {
                        TextButton(
                            onClick = onSendControlC,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_ssh_compact_ctrl_c")
                        ) {
                            Text("^C", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(
                        onClick = { onSelectWindowMode(SshConsoleWindowMode.STANDARD) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_ssh_mode_standard")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "باز کردن پنجره استاندارد کنسول",
                            tint = accentColor
                        )
                    }
                    IconButton(
                        onClick = { onSelectWindowMode(SshConsoleWindowMode.MAXIMIZED) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_ssh_mode_maximized")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "نمایش تمام‌صفحه کنسول",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (lastLine.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TerminalBg,
                        border = BorderStroke(0.8.dp, TerminalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = lastLine,
                            style = CodeTextStyle,
                            color = TerminalText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SshMaximizedConsoleDialog(
    uiState: RemoteUiState,
    accentColor: Color,
    isConnected: Boolean,
    isSecretMode: Boolean,
    shellSubtitle: String,
    subtitleColor: Color,
    entries: List<SshTerminalEntry>,
    terminalListState: LazyListState,
    isScrolledAwayFromBottom: Boolean,
    onCommandInputChange: (String) -> Unit,
    onExecuteCommand: (String?) -> Unit,
    onCancelCommand: () -> Unit,
    onSendQuickInput: (String, Boolean) -> Unit,
    onSendControlC: () -> Unit,
    onRestartShell: () -> Unit,
    onToggleSecretInput: () -> Unit,
    onToggleAutoScroll: (Boolean) -> Unit,
    onFillRecentCommand: (String) -> Unit,
    onOpenCatalogPicker: () -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: () -> Unit,
    onSelectWindowMode: (SshConsoleWindowMode) -> Unit
) {
    Dialog(
        onDismissRequest = { onSelectWindowMode(SshConsoleWindowMode.STANDARD) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true
        )
    ) {
        BackHandler {
            onSelectWindowMode(SshConsoleWindowMode.STANDARD)
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("ssh_console_maximized_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SshConsoleHeaderRow(
                    title = if (uiState.sshConnectedLabel.isNotBlank()) {
                        "SSH • ${uiState.sshConnectedLabel}"
                    } else {
                        "کنسول تمام‌صفحه SSH"
                    },
                    subtitle = shellSubtitle,
                    subtitleColor = subtitleColor,
                    isConnected = isConnected,
                    shellExited = uiState.sshShellExited,
                    mode = SshConsoleWindowMode.MAXIMIZED,
                    onRestartShell = onRestartShell,
                    onOpenCatalogPicker = onOpenCatalogPicker,
                    onSelectWindowMode = onSelectWindowMode
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                SshTerminalViewport(
                    entries = entries,
                    terminalListState = terminalListState,
                    showJumpToBottom = isScrolledAwayFromBottom || !uiState.sshAutoScroll,
                    onJumpToBottom = { onToggleAutoScroll(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                SshInteractivePromptBanner(
                    visible = isConnected && uiState.sshShellActive && uiState.sshPromptKind != SshPromptKind.NONE,
                    uiState = uiState,
                    onSendQuickInput = onSendQuickInput,
                    onSendControlC = onSendControlC
                )

                SshConsoleInputAndActions(
                    uiState = uiState,
                    accentColor = accentColor,
                    isConnected = isConnected,
                    isSecretMode = isSecretMode,
                    onCommandInputChange = onCommandInputChange,
                    onExecuteCommand = onExecuteCommand,
                    onCancelCommand = onCancelCommand,
                    onSendQuickInput = onSendQuickInput,
                    onSendControlC = onSendControlC,
                    onToggleSecretInput = onToggleSecretInput,
                    onFillRecentCommand = onFillRecentCommand,
                    onCopyOutput = onCopyOutput,
                    onClearOutput = onClearOutput
                )
            }
        }
    }
}

@Composable
private fun SshConsoleHeaderRow(
    title: String,
    subtitle: String,
    subtitleColor: Color,
    isConnected: Boolean,
    shellExited: Boolean,
    mode: SshConsoleWindowMode,
    onRestartShell: () -> Unit,
    onOpenCatalogPicker: () -> Unit,
    onSelectWindowMode: (SshConsoleWindowMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenCatalogPicker,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_ssh_pick_catalog")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = "انتخاب دستور از کاتالوگ",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = { onSelectWindowMode(SshConsoleWindowMode.COMPACT) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_ssh_mode_compact")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Minimize,
                        contentDescription = "کوچک‌نمایی پنجره کنسول"
                    )
                }

                if (mode == SshConsoleWindowMode.MAXIMIZED) {
                    IconButton(
                        onClick = { onSelectWindowMode(SshConsoleWindowMode.STANDARD) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_ssh_exit_fullscreen")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = "خروج از حالت تمام‌صفحه",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    IconButton(
                        onClick = { onSelectWindowMode(SshConsoleWindowMode.MAXIMIZED) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_ssh_mode_maximized")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "نمایش تمام‌صفحه کنسول"
                        )
                    }
                }
            }
        }

        if (isConnected && shellExited) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                TextButton(
                    onClick = onRestartShell,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_ssh_restart_shell")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("شروع مجدد Shell")
                }
            }
        }
    }
}

@Composable
private fun SshTerminalViewport(
    entries: List<SshTerminalEntry>,
    terminalListState: LazyListState,
    showJumpToBottom: Boolean,
    onJumpToBottom: () -> Unit,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(TerminalBg)
                .border(1.dp, TerminalBorder, RoundedCornerShape(16.dp))
        ) {
            if (entries.isEmpty()) {
                Text(
                    text = "$ ready — پس از اتصال، ترمینال تعاملی PTY (با پشتیبانی از sudo و رمز عبور) باز می‌شود.",
                    style = CodeTextStyle,
                    color = TerminalText.copy(alpha = 0.65f),
                    modifier = Modifier.padding(12.dp)
                )
            } else {
                LazyColumn(
                    state = terminalListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("ssh_terminal_output_list"),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        val color = when (entry.kind) {
                            TerminalLineKind.COMMAND -> TerminalAccent
                            TerminalLineKind.STDOUT -> TerminalText
                            TerminalLineKind.STDERR -> Color(0xFFFBBF24)
                            TerminalLineKind.ERROR -> Color(0xFFF87171)
                            TerminalLineKind.INFO -> Color(0xFF93C5FD)
                        }
                        val prefix = when (entry.kind) {
                            TerminalLineKind.COMMAND -> "$ "
                            TerminalLineKind.STDERR -> "[stderr] "
                            TerminalLineKind.ERROR -> "[error] "
                            TerminalLineKind.INFO -> "• "
                            TerminalLineKind.STDOUT -> ""
                        }
                        Text(
                            text = "$prefix${entry.text}",
                            style = CodeTextStyle,
                            color = color
                        )
                    }
                }
            }

            if (showJumpToBottom) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = TerminalAccent.copy(alpha = 0.9f),
                    onClick = onJumpToBottom,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .testTag("btn_ssh_scroll_bottom")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = "اسکرول خودکار به انتها",
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "انتها",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SshConsoleResizeHandle(
    heightDp: Float,
    onAdjustHeight: (Float) -> Unit
) {
    val density = LocalDensity.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(density) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val deltaDp = with(density) { dragAmount.toDp().value }
                    onAdjustHeight(deltaDp)
                }
            }
            .testTag("ssh_console_resize_handle")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "تغییر ارتفاع پنجره کنسول SSH",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "بکشید برای تغییر ارتفاع (${heightDp.toInt()}dp)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SshInteractivePromptBanner(
    visible: Boolean,
    uiState: RemoteUiState,
    onSendQuickInput: (String, Boolean) -> Unit,
    onSendControlC: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140))
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (uiState.sshPromptKind == SshPromptKind.PASSWORD) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
            },
            border = BorderStroke(
                1.dp,
                if (uiState.sshPromptKind == SshPromptKind.PASSWORD) {
                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh_interactive_prompt_banner")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.sshPromptKind == SshPromptKind.PASSWORD) {
                            Icons.Rounded.Lock
                        } else {
                            Icons.Rounded.Terminal
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = if (uiState.sshPromptKind == SshPromptKind.PASSWORD) {
                            "سرور منتظر رمز عبور (sudo / root) است"
                        } else {
                            "سرور منتظر پاسخ تایید است"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                uiState.sshPromptHint?.let { hint ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = hint,
                            style = CodeTextStyle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.sshPromptKind == SshPromptKind.PASSWORD) {
                        if (uiState.sshPassword.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = { onSendQuickInput(uiState.sshPassword, true) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_ssh_send_profile_password")
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ارسال رمز پروفایل")
                            }
                        }
                        OutlinedButton(
                            onClick = onSendControlC,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("لغو (^C)")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { onSendQuickInput("y", false) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("y (بله)")
                        }
                        OutlinedButton(
                            onClick = { onSendQuickInput("n", false) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("n (خیر)")
                        }
                        OutlinedButton(
                            onClick = { onSendQuickInput("", false) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Enter ↵")
                        }
                        OutlinedButton(
                            onClick = onSendControlC,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("^C")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SshConsoleInputAndActions(
    uiState: RemoteUiState,
    accentColor: Color,
    isConnected: Boolean,
    isSecretMode: Boolean,
    onCommandInputChange: (String) -> Unit,
    onExecuteCommand: (String?) -> Unit,
    onCancelCommand: () -> Unit,
    onSendQuickInput: (String, Boolean) -> Unit,
    onSendControlC: () -> Unit,
    onToggleSecretInput: () -> Unit,
    onFillRecentCommand: (String) -> Unit,
    onCopyOutput: () -> Unit,
    onClearOutput: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var revealSecretInput by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = uiState.sshCommandInput,
                onValueChange = onCommandInputChange,
                placeholder = {
                    Text(
                        if (isSecretMode) "رمز sudo / ورودی مخفی..."
                        else "sudo su  |  uname -a  |  ورودی تعاملی..."
                    )
                },
                textStyle = CodeTextStyle,
                singleLine = true,
                visualTransformation = if (isSecretMode && !revealSecretInput) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isSecretMode) KeyboardType.Password else KeyboardType.Ascii,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (!isConnected) focusManager.clearFocus()
                        onExecuteCommand(null)
                    }
                ),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSecretMode) {
                            IconButton(
                                onClick = { revealSecretInput = !revealSecretInput },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (revealSecretInput) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (revealSecretInput) "پنهان کردن ورودی" else "نمایش ورودی"
                                )
                            }
                        }
                        IconButton(
                            onClick = onToggleSecretInput,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_ssh_toggle_secret")
                        ) {
                            Icon(
                                imageVector = if (isSecretMode) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = if (isSecretMode) "حالت ورودی مخفی فعال است" else "فعال‌سازی حالت ورودی مخفی (رمز)",
                                tint = if (isSecretMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ssh_command_input"),
                shape = RoundedCornerShape(14.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CloudPillButton(
                text = if (isSecretMode) "ارسال رمز" else "ارسال / اجرا",
                icon = if (isSecretMode) Icons.Rounded.Lock else Icons.AutoMirrored.Rounded.Send,
                containerColor = if (isSecretMode) MaterialTheme.colorScheme.tertiary else accentColor,
                contentColor = Color.White,
                enabled = isConnected && (!uiState.sshIsRunningCommand || uiState.sshShellActive),
                isCompact = true,
                onClick = { onExecuteCommand(null) },
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("btn_ssh_run_cmd")
            )

            if (uiState.sshIsRunningCommand || (isConnected && uiState.sshShellActive)) {
                OutlinedButton(
                    onClick = if (uiState.sshShellActive) onSendControlC else onCancelCommand,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_ssh_cancel_cmd")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "توقف / Ctrl+C",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (uiState.sshShellActive) "^C" else "توقف",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isConnected && uiState.sshShellActive) {
                IconButton(
                    onClick = { onSendQuickInput("", false) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_ssh_send_enter")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                        contentDescription = "ارسال Enter"
                    )
                }
            }

            IconButton(
                onClick = onCopyOutput,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_ssh_copy_output")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "کپی خروجی"
                )
            }

            IconButton(
                onClick = onClearOutput,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_ssh_clear_output")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ClearAll,
                    contentDescription = "پاک کردن خروجی"
                )
            }
        }

        if (uiState.sshRecentCommands.isNotEmpty()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.sshRecentCommands.forEach { recent ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            onClick = { onFillRecentCommand(recent) }
                        ) {
                            Text(
                                text = recent,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

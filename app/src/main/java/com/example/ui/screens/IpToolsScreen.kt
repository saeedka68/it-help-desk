package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.network.DnsRecordType
import com.example.data.network.IpToolsEngine
import com.example.data.network.PingSummary
import com.example.data.network.SubnetCalculationResult
import com.example.ui.IpToolTab
import com.example.ui.IpToolsUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.TerminalAccent
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText

@Composable
fun IpToolsScreen(
    uiState: IpToolsUiState,
    onAppear: () -> Unit,
    onRefreshDeviceIp: () -> Unit,
    onSelectTool: (IpToolTab) -> Unit,
    onPingHostChange: (String) -> Unit,
    onPingCountChange: (String) -> Unit,
    onPingTimeoutChange: (String) -> Unit,
    onStartPing: () -> Unit,
    onStopPing: () -> Unit,
    onClearPing: () -> Unit,
    onDnsQueryChange: (String) -> Unit,
    onSelectDnsRecordType: (DnsRecordType) -> Unit,
    onStartDns: () -> Unit,
    onStopDns: () -> Unit,
    onClearDns: () -> Unit,
    onTracerouteTargetChange: (String) -> Unit,
    onTracerouteMaxHopsChange: (String) -> Unit,
    onStartTraceroute: () -> Unit,
    onStopTraceroute: () -> Unit,
    onClearTraceroute: () -> Unit,
    onCalcIpOrCidrChange: (String) -> Unit,
    onCalcMaskChange: (String) -> Unit,
    onCalculateSubnet: () -> Unit,
    onClearCalc: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navIpToolsAccent

    LaunchedEffect(Unit) {
        onAppear()
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Device Current IP Banner (Local + Async Public + Refresh)
        item(key = "device_ip_card") {
            DeviceIpSummaryCard(
                uiState = uiState,
                accentColor = accent,
                onRefresh = onRefreshDeviceIp,
                onCopyText = onCopyText
            )
        }

        // 2. Tool Switcher Pills
        item(key = "tool_selector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IpToolTab.entries.forEach { tab ->
                    val selected = uiState.selectedTool == tab
                    val icon = when (tab) {
                        IpToolTab.PING -> Icons.Rounded.NetworkPing
                        IpToolTab.DNS -> Icons.Rounded.Dns
                        IpToolTab.TRACEROUTE -> Icons.Rounded.Route
                        IpToolTab.CALCULATOR -> Icons.Rounded.Calculate
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) accent else cloudTokens.cloudSurface,
                        shadowElevation = if (selected) 8.dp else 2.dp,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) accent else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectTool(tab) }
                            .testTag("ip_subtab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) Color.White else accent,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = tab.labelFa,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 3. Active Tool Content
        item(key = "active_tool_${uiState.selectedTool.name}") {
            when (uiState.selectedTool) {
                IpToolTab.PING -> PingToolSection(
                    uiState = uiState,
                    accentColor = accent,
                    onHostChange = onPingHostChange,
                    onCountChange = onPingCountChange,
                    onTimeoutChange = onPingTimeoutChange,
                    onStart = onStartPing,
                    onStop = onStopPing,
                    onClear = onClearPing,
                    onCopyText = onCopyText
                )

                IpToolTab.DNS -> DnsLookupToolSection(
                    uiState = uiState,
                    accentColor = accent,
                    onQueryChange = onDnsQueryChange,
                    onSelectType = onSelectDnsRecordType,
                    onStart = onStartDns,
                    onStop = onStopDns,
                    onClear = onClearDns,
                    onCopyText = onCopyText
                )

                IpToolTab.TRACEROUTE -> TracerouteToolSection(
                    uiState = uiState,
                    accentColor = accent,
                    onTargetChange = onTracerouteTargetChange,
                    onMaxHopsChange = onTracerouteMaxHopsChange,
                    onStart = onStartTraceroute,
                    onStop = onStopTraceroute,
                    onClear = onClearTraceroute,
                    onCopyText = onCopyText
                )

                IpToolTab.CALCULATOR -> IpCalculatorToolSection(
                    uiState = uiState,
                    accentColor = accent,
                    onIpOrCidrChange = onCalcIpOrCidrChange,
                    onMaskChange = onCalcMaskChange,
                    onCalculate = onCalculateSubnet,
                    onClear = onClearCalc,
                    onCopyText = onCopyText
                )
            }
        }
    }
}

@Composable
private fun DeviceIpSummaryCard(
    uiState: IpToolsUiState,
    accentColor: Color,
    onRefresh: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val info = uiState.deviceIpInfo

    CloudSurfaceCard(
        cornerRadius = 28.dp,
        elevation = 10.dp,
        accentBorderColor = accentColor.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(
                                elevation = 6.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = accentColor.copy(alpha = 0.4f),
                                spotColor = accentColor.copy(alpha = 0.45f)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = if (cloudTokens.isDark) 0.25f else 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lan,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "IP Tools و عیب‌یابی شبکه",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (info.isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = if (info.isOnline) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = info.transportLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                CloudPillButton(
                    text = "بروزرسانی",
                    icon = Icons.Rounded.Refresh,
                    isCompact = true,
                    enabled = !info.isLoading,
                    containerColor = accentColor,
                    contentColor = Color.White,
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_device_ip_btn")
                )
            }

            if (info.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                    Text(
                        text = "در حال دریافت IP محلی و عمومی دستگاه...",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IpAddressBadgeTile(
                        title = "IP محلی (Local)",
                        value = info.localIpv4 ?: "در دسترس نیست",
                        subLabel = info.interfaceName ?: info.localIpv6,
                        canCopy = !info.localIpv4.isNullOrBlank(),
                        onCopy = {
                            info.localIpv4?.let { onCopyText(it, "IP محلی ($it) کپی شد") }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    IpAddressBadgeTile(
                        title = "IP عمومی (Public)",
                        value = info.publicIp ?: "آفلاین / ناموفق",
                        subLabel = info.publicIpError,
                        canCopy = !info.publicIp.isNullOrBlank(),
                        isError = info.publicIp == null,
                        onCopy = {
                            info.publicIp?.let { onCopyText(it, "IP عمومی ($it) کپی شد") }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (info.dnsServers.isNotEmpty()) {
                    Text(
                        text = "DNS شبکه: ${info.dnsServers.joinToString(" ، ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!info.statusNote.isNullOrBlank()) {
                    Text(
                        text = info.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun IpAddressBadgeTile(
    title: String,
    value: String,
    subLabel: String?,
    canCopy: Boolean,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            0.8.dp,
            if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(if (canCopy) Modifier.clickable(onClick = onCopy) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (canCopy) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "کپی IP",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = CodeTextStyle,
                    fontWeight = FontWeight.Bold,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subLabel.isNullOrBlank()) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PingToolSection(
    uiState: IpToolsUiState,
    accentColor: Color,
    onHostChange: (String) -> Unit,
    onCountChange: (String) -> Unit,
    onTimeoutChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val hasOutput = uiState.pingLines.isNotEmpty() || uiState.pingSummary != null || uiState.pingError != null

    CloudSurfaceCard(
        cornerRadius = 26.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToolSectionHeader(
                title = "تست دسترسی Ping",
                subtitle = "بررسی پایداری، زمان پاسخ (ms) و اتلاف بسته مقصد",
                icon = Icons.Rounded.NetworkPing,
                accentColor = accentColor
            )

            LtrInputField(
                value = uiState.pingHost,
                onValueChange = onHostChange,
                label = "Host یا IP مقصد",
                placeholder = "8.8.8.8 یا google.com",
                imeAction = ImeAction.Done,
                onImeAction = {
                    focusManager.clearFocus()
                    if (!uiState.pingRunning) onStart()
                },
                testTag = "ping_host_input"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LtrInputField(
                    value = uiState.pingCount,
                    onValueChange = onCountChange,
                    label = "تعداد (1-20)",
                    placeholder = "4",
                    keyboardType = KeyboardType.Number,
                    showClearButton = false,
                    modifier = Modifier.weight(1f),
                    testTag = "ping_count_input"
                )
                LtrInputField(
                    value = uiState.pingTimeoutSec,
                    onValueChange = onTimeoutChange,
                    label = "Timeout (ثانیه)",
                    placeholder = "2",
                    keyboardType = KeyboardType.Number,
                    showClearButton = false,
                    modifier = Modifier.weight(1f),
                    testTag = "ping_timeout_input"
                )
            }

            ToolActionButtonsRow(
                isRunning = uiState.pingRunning,
                startLabel = "شروع Ping",
                accentColor = accentColor,
                hasOutput = hasOutput,
                onStart = {
                    focusManager.clearFocus()
                    onStart()
                },
                onStop = onStop,
                onCopy = {
                    val text = buildString {
                        uiState.pingLines.forEach { appendLine(it.rawText) }
                        uiState.pingSummary?.let {
                            appendLine()
                            append(it.toFormattedText())
                        }
                    }.trim()
                    if (text.isNotEmpty()) {
                        onCopyText(text, "خروجی Ping کپی شد")
                    }
                },
                onClear = onClear,
                startTestTag = "ping_start_btn",
                stopTestTag = "ping_stop_btn"
            )

            ErrorBanner(uiState.pingError)

            AnimatedVisibility(visible = uiState.pingSummary != null) {
                uiState.pingSummary?.let { summary ->
                    PingSummaryBanner(summary = summary)
                }
            }

            if (uiState.pingStoppedManually && uiState.pingSummary == null) {
                Text(
                    text = "عملیات Ping توسط کاربر متوقف شد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (uiState.pingLines.isNotEmpty()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(TerminalBg)
                            .border(1.dp, TerminalBorder, RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            uiState.pingLines.forEach { line ->
                                Text(
                                    text = line.rawText,
                                    style = CodeTextStyle,
                                    color = if (line.isSuccess) TerminalAccent else TerminalText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PingSummaryBanner(summary: PingSummary) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "خلاصه Ping: ${summary.targetHost} (${summary.resolvedIp})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "ارسال: ${summary.transmitted} • دریافت: ${summary.received} • اتلاف: ${summary.lossPercent}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (summary.minMs != null && summary.avgMs != null && summary.maxMs != null) {
                Text(
                    text = "کمینه: ${IpToolsEngine.formatMs(summary.minMs)} ms • میانگین: ${IpToolsEngine.formatMs(summary.avgMs)} ms • بیشینه: ${IpToolsEngine.formatMs(summary.maxMs)} ms",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DnsLookupToolSection(
    uiState: IpToolsUiState,
    accentColor: Color,
    onQueryChange: (String) -> Unit,
    onSelectType: (DnsRecordType) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val hasOutput = uiState.dnsResult != null || uiState.dnsError != null

    CloudSurfaceCard(
        cornerRadius = 26.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToolSectionHeader(
                title = "استعلام رکوردهای DNS",
                subtitle = "بررسی رکوردهای A, AAAA, MX, TXT, NS, CNAME, PTR, SOA",
                icon = Icons.Rounded.Dns,
                accentColor = accentColor
            )

            LtrInputField(
                value = uiState.dnsQuery,
                onValueChange = onQueryChange,
                label = "دامنه یا IP",
                placeholder = "github.com یا 8.8.8.8",
                imeAction = ImeAction.Done,
                onImeAction = {
                    focusManager.clearFocus()
                    if (!uiState.dnsRunning) onStart()
                },
                testTag = "dns_query_input"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DnsRecordType.entries.forEach { recType ->
                    val selected = uiState.dnsRecordType == recType
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) accentColor else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectType(recType) }
                            .testTag("dns_type_${recType.wireType}")
                    ) {
                        Text(
                            text = recType.wireType,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            ToolActionButtonsRow(
                isRunning = uiState.dnsRunning,
                startLabel = "استعلام DNS",
                accentColor = accentColor,
                hasOutput = hasOutput,
                onStart = {
                    focusManager.clearFocus()
                    onStart()
                },
                onStop = onStop,
                onCopy = {
                    uiState.dnsResult?.let {
                        onCopyText(it.toFormattedText(), "نتایج DNS کپی شد")
                    }
                },
                onClear = onClear,
                startTestTag = "dns_start_btn",
                stopTestTag = "dns_stop_btn"
            )

            ErrorBanner(uiState.dnsError)

            uiState.dnsResult?.let { res ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "منبع: ${res.providerLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor
                        )
                        Text(
                            text = "${res.records.size} رکورد",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!res.noteFa.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = res.noteFa,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }

                    res.records.forEach { rec ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onCopyText(rec.data, "مقدار رکورد کپی شد")
                                    }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = accentColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = rec.type,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "TTL: ${rec.ttlSeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = rec.data,
                                        style = CodeTextStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = rec.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TracerouteToolSection(
    uiState: IpToolsUiState,
    accentColor: Color,
    onTargetChange: (String) -> Unit,
    onMaxHopsChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val hasOutput = uiState.tracerouteHops.isNotEmpty() ||
        uiState.tracerouteError != null ||
        uiState.tracerouteStatusNote != null

    CloudSurfaceCard(
        cornerRadius = 26.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToolSectionHeader(
                title = "ردیابی مسیر (Traceroute)",
                subtitle = "نمایش گام‌به‌گام روترهای مسیر با قابلیت توقف آنی",
                icon = Icons.Rounded.Route,
                accentColor = accentColor
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LtrInputField(
                    value = uiState.tracerouteTarget,
                    onValueChange = onTargetChange,
                    label = "مقصد (Host / IP)",
                    placeholder = "1.1.1.1",
                    imeAction = ImeAction.Done,
                    onImeAction = {
                        focusManager.clearFocus()
                        if (!uiState.tracerouteRunning) onStart()
                    },
                    modifier = Modifier.weight(1.7f),
                    testTag = "traceroute_target_input"
                )
                LtrInputField(
                    value = uiState.tracerouteMaxHops,
                    onValueChange = onMaxHopsChange,
                    label = "حداکثر Hop",
                    placeholder = "20",
                    keyboardType = KeyboardType.Number,
                    showClearButton = false,
                    modifier = Modifier.weight(1f),
                    testTag = "traceroute_hops_input"
                )
            }

            ToolActionButtonsRow(
                isRunning = uiState.tracerouteRunning,
                startLabel = "شروع Traceroute",
                accentColor = accentColor,
                hasOutput = hasOutput,
                onStart = {
                    focusManager.clearFocus()
                    onStart()
                },
                onStop = onStop,
                onCopy = {
                    val text = buildString {
                        appendLine("Traceroute to ${uiState.tracerouteTarget} (${uiState.tracerouteResolvedIp.orEmpty()})")
                        uiState.tracerouteHops.forEach { appendLine(it.toFormattedLine()) }
                    }.trim()
                    if (uiState.tracerouteHops.isNotEmpty()) {
                        onCopyText(text, "خروجی Traceroute کپی شد")
                    }
                },
                onClear = onClear,
                startTestTag = "traceroute_start_btn",
                stopTestTag = "traceroute_stop_btn"
            )

            ErrorBanner(uiState.tracerouteError)

            if (!uiState.tracerouteResolvedIp.isNullOrBlank()) {
                Text(
                    text = "IP مقصد: ${uiState.tracerouteResolvedIp}" +
                        if (uiState.tracerouteRunning) " • در حال بررسی گام به گام..." else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor
                )
            }

            if (!uiState.tracerouteStatusNote.isNullOrBlank()) {
                Text(
                    text = uiState.tracerouteStatusNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (uiState.tracerouteHops.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.tracerouteHops.forEach { hop ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (hop.isDestinationReached) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            },
                            border = BorderStroke(
                                0.7.dp,
                                if (hop.isDestinationReached) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (hop.isTimeout) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        accentColor.copy(alpha = 0.16f)
                                    }
                                ) {
                                    Text(
                                        text = "${hop.hopNumber}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hop.isTimeout) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else accentColor,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                hop.isTimeout -> "*  Request Timed Out"
                                                !hop.hopIp.isNullOrBlank() -> hop.hopIp
                                                else -> "-"
                                            },
                                            style = CodeTextStyle,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hop.isTimeout) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!hop.hostName.isNullOrBlank() && hop.hostName != hop.hopIp) {
                                            Text(
                                                text = hop.hostName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = hop.rttMs?.let { "${IpToolsEngine.formatMs(it)} ms" } ?: "*",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hop.isDestinationReached) {
                                        MaterialTheme.colorScheme.primary
                                    } else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IpCalculatorToolSection(
    uiState: IpToolsUiState,
    accentColor: Color,
    onIpOrCidrChange: (String) -> Unit,
    onMaskChange: (String) -> Unit,
    onCalculate: () -> Unit,
    onClear: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val hasOutput = uiState.calcResult != null || uiState.calcError != null

    CloudSurfaceCard(
        cornerRadius = 26.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToolSectionHeader(
                title = "محاسبه‌گر IP و ساب‌نت (آفلاین)",
                subtitle = "ورودی با فرمت CIDR (مثل 192.168.1.10/24) یا IP + Subnet Mask",
                icon = Icons.Rounded.Calculate,
                accentColor = accentColor
            )

            LtrInputField(
                value = uiState.calcIpOrCidr,
                onValueChange = onIpOrCidrChange,
                label = "آدرس IP یا CIDR *",
                placeholder = "192.168.1.10/24",
                imeAction = ImeAction.Next,
                testTag = "calc_ip_cidr_input"
            )

            LtrInputField(
                value = uiState.calcMaskInput,
                onValueChange = onMaskChange,
                label = "Subnet Mask یا پیشوند (اختیاری در صورت وارد کردن /CIDR)",
                placeholder = "255.255.255.0 یا 24",
                imeAction = ImeAction.Done,
                onImeAction = {
                    focusManager.clearFocus()
                    onCalculate()
                },
                testTag = "calc_mask_input"
            )

            ToolActionButtonsRow(
                isRunning = false,
                startLabel = "محاسبه",
                accentColor = accentColor,
                hasOutput = hasOutput,
                onStart = {
                    focusManager.clearFocus()
                    onCalculate()
                },
                onStop = {},
                onCopy = {
                    uiState.calcResult?.let {
                        onCopyText(it.toFormattedText(), "نتیجه محاسبه IP کپی شد")
                    }
                },
                onClear = onClear,
                startTestTag = "calc_start_btn",
                stopTestTag = "calc_stop_btn"
            )

            ErrorBanner(uiState.calcError)

            uiState.calcResult?.let { res ->
                SubnetResultGrid(result = res, accentColor = accentColor, onCopyText = onCopyText)
            }
        }
    }
}

@Composable
private fun SubnetResultGrid(
    result: SubnetCalculationResult,
    accentColor: Color,
    onCopyText: (String, String) -> Unit
) {
    val rows = listOf(
        "آدرس شبکه (Network)" to "${result.networkAddress}/${result.cidrPrefix}",
        "آدرس پخش (Broadcast)" to result.broadcastAddress,
        "ماسک شبکه (Subnet Mask)" to result.subnetMask,
        "ماسک معکوس (Wildcard)" to result.wildcardMask,
        "اولین Host قابل استفاده" to result.firstUsableHost,
        "آخرین Host قابل استفاده" to result.lastUsableHost,
        "کل آدرس‌ها / Host قابل استفاده" to "${result.totalAddresses}  /  ${result.usableHosts}",
        "کلاس آدرس" to result.ipClass,
        "نوع شبکه" to result.addressTypeFa,
        "ماسک دودویی (Binary)" to result.binaryMask
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { (label, value) ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(0.7.dp, accentColor.copy(alpha = 0.2f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onCopyText(value, "$label کپی شد") }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = value,
                            style = CodeTextStyle,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolSectionHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(21.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LtrInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Ascii,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    showClearButton: Boolean = true
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(label)
                }
            },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                if (showClearButton && value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن")
                    }
                }
            },
            singleLine = true,
            textStyle = CodeTextStyle,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(onDone = { onImeAction() }, onGo = { onImeAction() }),
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun ToolActionButtonsRow(
    isRunning: Boolean,
    startLabel: String,
    accentColor: Color,
    hasOutput: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    startTestTag: String,
    stopTestTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isRunning) {
            CloudPillButton(
                text = "توقف",
                icon = Icons.Rounded.Stop,
                isCompact = true,
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                onClick = onStop,
                modifier = Modifier
                    .weight(1.3f)
                    .testTag(stopTestTag)
            )
        } else {
            CloudPillButton(
                text = startLabel,
                icon = Icons.Rounded.PlayArrow,
                isCompact = true,
                containerColor = accentColor,
                contentColor = Color.White,
                onClick = onStart,
                modifier = Modifier
                    .weight(1.3f)
                    .testTag(startTestTag)
            )
        }

        CloudPillButton(
            text = "کپی خروجی",
            icon = Icons.Rounded.ContentCopy,
            isCompact = true,
            enabled = hasOutput,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shadowTint = MaterialTheme.colorScheme.secondary,
            onClick = onCopy,
            modifier = Modifier.weight(1f)
        )

        CloudPillButton(
            text = "پاک کردن",
            icon = Icons.Rounded.DeleteSweep,
            isCompact = true,
            enabled = hasOutput && !isRunning,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shadowTint = MaterialTheme.colorScheme.outline,
            onClick = onClear,
            modifier = Modifier.weight(0.95f)
        )
    }
}

@Composable
private fun ErrorBanner(message: String?) {
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

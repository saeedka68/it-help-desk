package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.network.TcpPortScanEntry
import com.example.data.network.TcpPortScanResult
import com.example.data.network.TcpPortStatus
import com.example.ui.IpToolsUiState
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens

@Composable
internal fun PortScannerToolSection(
    uiState: IpToolsUiState,
    accentColor: Color,
    onHostChange: (String) -> Unit,
    onPortsChange: (String) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onApplyCommonPorts: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val cloudTokens = LocalCloudTokens.current

    val displayedEntries: List<TcpPortScanEntry> =
        uiState.portScanResult?.entries ?: uiState.portScanLiveEntries

    val effectiveReportText = when {
        uiState.portScanResult != null -> uiState.portScanResult.toFormattedText()
        displayedEntries.isNotEmpty() -> TcpPortScanResult(
            targetHost = uiState.portScanHost.trim(),
            resolvedIp = uiState.portScanHost.trim(),
            totalRequested = uiState.portScanTotalRequested.coerceAtLeast(displayedEntries.size),
            entries = displayedEntries,
            wasCancelled = uiState.portScanStoppedManually
        ).toFormattedText()
        else -> ""
    }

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
                title = "اسکن سریع پورت TCP",
                subtitle = "بررسی باز، بسته یا Timeout بودن پورت‌های رایج IT یا بازه دلخواه روی یک IP یا Hostname",
                icon = Icons.Rounded.Radar,
                accentColor = accentColor
            )

            LtrInputField(
                value = uiState.portScanHost,
                onValueChange = onHostChange,
                label = "آدرس IP یا Hostname مقصد",
                placeholder = "192.168.1.1 یا server.local",
                testTag = "portscan_host_input",
                imeAction = ImeAction.Next
            )

            LtrInputField(
                value = uiState.portScanPortsInput,
                onValueChange = onPortsChange,
                label = "پورت‌ها یا بازه (با کاما یا خط تیره جدا کنید)",
                placeholder = "22, 53, 80, 443, 445, 1433, 3389, 8080, 8000-8010",
                testTag = "portscan_ports_input",
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Go,
                onImeAction = {
                    focusManager.clearFocus()
                    onStart()
                }
            )

            // Quick port presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "بسته‌های آماده و پیش‌فرض:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PortPresetChip(
                        label = "پورت‌های رایج IT",
                        onClick = onApplyCommonPorts,
                        accentColor = accentColor,
                        testTag = "portscan_preset_common"
                    )
                    PortPresetChip(
                        label = "وب (80, 443, 8080, 8443)",
                        onClick = { onPortsChange("80, 443, 8080, 8443") },
                        accentColor = accentColor,
                        testTag = "portscan_preset_web"
                    )
                    PortPresetChip(
                        label = "ریموت (22, 3389, 5900)",
                        onClick = { onPortsChange("22, 3389, 5900") },
                        accentColor = accentColor,
                        testTag = "portscan_preset_remote"
                    )
                    PortPresetChip(
                        label = "دیتابیس (1433, 3306, 5432, 6379)",
                        onClick = { onPortsChange("1433, 3306, 5432, 6379") },
                        accentColor = accentColor,
                        testTag = "portscan_preset_db"
                    )
                }
            }

            // Timeout selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "مهلت هر پورت:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf(400, 800, 1500).forEach { timeout ->
                    val selected = uiState.portScanTimeoutMs == timeout
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) accentColor else cloudTokens.cloudSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !uiState.portScanRunning) { onTimeoutChange(timeout) }
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${timeout}ms",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            ErrorBanner(uiState.portScanError)

            ToolActionButtonsRow(
                isRunning = uiState.portScanRunning,
                startLabel = "شروع اسکن",
                accentColor = accentColor,
                hasOutput = displayedEntries.isNotEmpty(),
                onStart = {
                    focusManager.clearFocus()
                    onStart()
                },
                onStop = onStop,
                onCopy = {
                    if (effectiveReportText.isNotBlank()) {
                        onCopyText(effectiveReportText, "نتیجه اسکن پورت‌ها کپی شد")
                    }
                },
                onClear = onClear,
                startTestTag = "portscan_start_btn",
                stopTestTag = "portscan_stop_btn",
                copyTestTag = "portscan_copy_btn"
            )

            // Progress indicator while scanning
            if (uiState.portScanRunning) {
                val total = uiState.portScanTotalRequested.coerceAtLeast(1)
                val done = uiState.portScanLiveEntries.size.coerceAtMost(total)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "در حال اسکن غیرهم‌زمان پورت‌ها...",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$done از $total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { done.toFloat() / total.toFloat() },
                        color = accentColor,
                        trackColor = accentColor.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }

            // Results Summary + Per-port Cards
            if (displayedEntries.isNotEmpty()) {
                val openCount = displayedEntries.count { it.status == TcpPortStatus.OPEN }
                val closedCount = displayedEntries.count { it.status == TcpPortStatus.CLOSED }
                val timeoutCount = displayedEntries.count { it.status == TcpPortStatus.TIMEOUT }

                val openColor = if (cloudTokens.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                val closedColor = if (cloudTokens.isDark) Color(0xFF94A3B8) else Color(0xFF475569)
                val timeoutColor = if (cloudTokens.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cloudTokens.cloudSurfaceElevated,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val resolvedIp = uiState.portScanResult?.resolvedIp
                        val targetLabel = if (!resolvedIp.isNullOrBlank() && resolvedIp != uiState.portScanHost.trim()) {
                            "${uiState.portScanHost.trim()} ($resolvedIp)"
                        } else {
                            uiState.portScanHost.trim()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "نتایج اسکن برای: $targetLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.portScanStoppedManually || uiState.portScanResult?.wasCancelled == true) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "متوقف‌شده",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PortSummaryPill(
                                label = "باز: $openCount",
                                color = openColor,
                                modifier = Modifier.weight(1f)
                            )
                            PortSummaryPill(
                                label = "بسته: $closedCount",
                                color = closedColor,
                                modifier = Modifier.weight(1f)
                            )
                            PortSummaryPill(
                                label = "تایم‌اوت: $timeoutCount",
                                color = timeoutColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portscan_results_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    displayedEntries.forEach { entry ->
                        val statusColor = when (entry.status) {
                            TcpPortStatus.OPEN -> openColor
                            TcpPortStatus.CLOSED -> closedColor
                            TcpPortStatus.TIMEOUT -> timeoutColor
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = statusColor.copy(alpha = if (cloudTokens.isDark) 0.12f else 0.08f),
                            border = BorderStroke(0.9.dp, statusColor.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("portscan_entry_${entry.port}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(statusColor.copy(alpha = 0.18f))
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = entry.port.toString(),
                                                style = CodeTextStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = statusColor
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = entry.serviceName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = entry.latencyMs?.let { "${it} ms" } ?: "بدون پاسخ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = statusColor.copy(alpha = 0.18f),
                                    border = BorderStroke(0.7.dp, statusColor.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = entry.status.labelFa,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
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
private fun PortPresetChip(
    label: String,
    onClick: () -> Unit,
    accentColor: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.11f),
        border = BorderStroke(0.9.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun PortSummaryPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.7.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

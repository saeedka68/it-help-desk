package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.SavedTargetDeviceDisplay
import com.example.data.SavedTargetDeviceRepository
import com.example.data.VaultDeviceLinkOption
import com.example.data.VaultLinkStatus
import com.example.data.local.PersianCalendarUtils
import com.example.data.network.DevicePingResult
import com.example.data.network.DevicePingState
import com.example.data.network.IpToolsEngine
import com.example.ui.components.CloudFormHeaderBar
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SavedTargetDevicesCard(
    savedDevices: List<SavedTargetDeviceDisplay>,
    vaultLinkOptions: List<VaultDeviceLinkOption>,
    selectedDeviceId: String?,
    accentColor: Color,
    onSelectDevice: (SavedTargetDeviceDisplay) -> Unit,
    onSaveDevice: (
        existingId: String?,
        name: String,
        hostOrIp: String,
        note: String,
        linkedVaultEntryId: String?,
        linkedVaultTitleSnapshot: String,
        onDone: (Result<Unit>) -> Unit
    ) -> Unit,
    onDeleteDevice: (String) -> Unit,
    onSyncFromVault: (deviceId: String, preferredIp: String?) -> Unit,
    onBulkImportFromVault: (List<VaultDeviceLinkOption>) -> Unit = {},
    bulkPingRunning: Boolean = false,
    bulkPingResults: Map<String, DevicePingResult> = emptyMap(),
    bulkPingCheckedIds: Set<String> = emptySet(),
    bulkPingTotalTargets: Int = 0,
    bulkPingCompletedTargets: Int = 0,
    bulkPingLastCheckedAt: Long? = null,
    onStartBulkPing: (List<String>?) -> Unit = {},
    onStopBulkPing: () -> Unit = {},
    onPingSingleDevice: (String) -> Unit = {},
    onToggleBulkPingSelection: (String) -> Unit = {},
    onSelectAllBulkPing: (List<String>) -> Unit = {},
    onClearBulkPingSelection: () -> Unit = {}
) {
    val cloudTokens = LocalCloudTokens.current
    var isExpanded by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var showBulkVaultPicker by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var editingTarget by remember { mutableStateOf<SavedTargetDeviceDisplay?>(null) }
    var deleteCandidate by remember { mutableStateOf<SavedTargetDeviceDisplay?>(null) }

    val filteredDevices = remember(savedDevices, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            savedDevices
        } else {
            savedDevices.filter { item ->
                item.device.name.contains(q, ignoreCase = true) ||
                    item.effectiveHostOrIp.contains(q, ignoreCase = true) ||
                    item.device.note.contains(q, ignoreCase = true) ||
                    item.linkedVaultTitle.contains(q, ignoreCase = true)
            }
        }
    }

    val reachableCount = remember(savedDevices, bulkPingResults) {
        savedDevices.count { bulkPingResults[it.device.id]?.state == DevicePingState.REACHABLE }
    }
    val unreachableCount = remember(savedDevices, bulkPingResults) {
        savedDevices.count { bulkPingResults[it.device.id]?.state == DevicePingState.UNREACHABLE }
    }
    val hasAnyPingResult = reachableCount > 0 || unreachableCount > 0 || bulkPingRunning
    val effectiveSelectionMode = selectionMode || bulkPingCheckedIds.isNotEmpty()

    CloudSurfaceCard(
        cornerRadius = 26.dp,
        elevation = 8.dp,
        accentBorderColor = if (selectedDeviceId != null) {
            accentColor.copy(alpha = 0.42f)
        } else {
            null
        },
        modifier = Modifier.testTag("saved_devices_card")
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = if (cloudTokens.isDark) 0.24f else 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Router,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "دستگاه‌های ذخیره‌شده",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accentColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${PersianCalendarUtils.toPersianDigits(savedDevices.size.toString())} مورد",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "انتخاب سریع مقصد برای Ping، DNS، Traceroute و اسکن پورت",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (savedDevices.isNotEmpty()) {
                        IconButton(
                            onClick = { isExpanded = !isExpanded },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_saved_devices_expand_btn")
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "جمع کردن فهرست" else "باز کردن فهرست",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    CloudPillButton(
                        text = "افزودن",
                        icon = Icons.Rounded.Add,
                        isCompact = true,
                        containerColor = accentColor,
                        contentColor = Color.White,
                        onClick = {
                            editingTarget = null
                            showEditor = true
                        },
                        modifier = Modifier.testTag("add_saved_device_btn")
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded || savedDevices.isEmpty(),
                enter = fadeIn() + expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut() + shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Action bar: Bulk Ping, Multi-select toggle, and Bulk Import from Password Manager
                    if (savedDevices.isNotEmpty() || vaultLinkOptions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (savedDevices.isNotEmpty()) {
                                if (bulkPingRunning) {
                                    CloudPillButton(
                                        text = "توقف",
                                        icon = Icons.Rounded.Stop,
                                        isCompact = true,
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                        onClick = onStopBulkPing,
                                        modifier = Modifier.testTag("stop_bulk_ping_btn")
                                    )
                                } else {
                                    val pingLabel = if (bulkPingCheckedIds.isNotEmpty()) {
                                        "پینگ انتخاب‌شده‌ها (${PersianCalendarUtils.toPersianDigits(bulkPingCheckedIds.size.toString())})"
                                    } else {
                                        "پینگ گروهی"
                                    }
                                    CloudPillButton(
                                        text = pingLabel,
                                        icon = Icons.Rounded.NetworkPing,
                                        isCompact = true,
                                        containerColor = cloudTokens.contractSpectrum.safe.indicatorColor,
                                        contentColor = Color.White,
                                        onClick = { onStartBulkPing(null) },
                                        modifier = Modifier.testTag("start_bulk_ping_btn")
                                    )
                                }

                                FilterChip(
                                    selected = effectiveSelectionMode,
                                    onClick = {
                                        if (effectiveSelectionMode) {
                                            selectionMode = false
                                            onClearBulkPingSelection()
                                        } else {
                                            selectionMode = true
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = if (effectiveSelectionMode) "خروج از انتخاب" else "انتخاب چندتایی",
                                            maxLines = 1
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Checklist,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("toggle_bulk_ping_selection_btn")
                                )

                                if (effectiveSelectionMode && filteredDevices.isNotEmpty()) {
                                    val allFilteredSelected = filteredDevices.all { it.device.id in bulkPingCheckedIds }
                                    TextButton(
                                        onClick = {
                                            if (allFilteredSelected) {
                                                onClearBulkPingSelection()
                                            } else {
                                                onSelectAllBulkPing(filteredDevices.map { it.device.id })
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("select_all_bulk_ping_btn")
                                    ) {
                                        Text(if (allFilteredSelected) "لغو انتخاب" else "انتخاب همه")
                                    }
                                }
                            }

                            if (vaultLinkOptions.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showBulkVaultPicker = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_bulk_vault_import_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("افزودن از خزانه", maxLines = 1)
                                }
                            }
                        }
                    }

                    if (hasAnyPingResult) {
                        BulkPingSummaryBar(
                            isRunning = bulkPingRunning,
                            completedTargets = bulkPingCompletedTargets,
                            totalTargets = bulkPingTotalTargets,
                            reachableCount = reachableCount,
                            unreachableCount = unreachableCount,
                            lastCheckedAt = bulkPingLastCheckedAt
                        )
                    }

                    if (savedDevices.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "هنوز دستگاهی ذخیره نشده است. با دکمه «افزودن»، IP یا Host سرورها را ثبت کنید یا با «افزودن از خزانه» چند دستگاه را یکجا وارد نمایید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    } else {
                        if (savedDevices.size > 4) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("جستجو در دستگاه‌های ذخیره‌شده...") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Clear,
                                                contentDescription = "پاک کردن جستجو"
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_devices_search_input")
                            )
                        }

                        if (filteredDevices.isEmpty()) {
                            Text(
                                text = "دستگاهی مطابق جستجوی شما یافت نشد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            )
                        } else {
                            filteredDevices.forEach { item ->
                                val isSelected = item.device.id == selectedDeviceId
                                SavedTargetDeviceRow(
                                    item = item,
                                    isSelected = isSelected,
                                    accentColor = accentColor,
                                    selectionMode = effectiveSelectionMode,
                                    isCheckedForBulkPing = item.device.id in bulkPingCheckedIds,
                                    pingResult = bulkPingResults[item.device.id],
                                    onToggleCheck = { onToggleBulkPingSelection(item.device.id) },
                                    onPingSingle = { onPingSingleDevice(item.device.id) },
                                    onSelect = { onSelectDevice(item) },
                                    onEdit = {
                                        editingTarget = item
                                        showEditor = true
                                    },
                                    onDelete = { deleteCandidate = item },
                                    onSyncFromVault = { preferredIp ->
                                        onSyncFromVault(item.device.id, preferredIp)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBulkVaultPicker) {
        VaultEntryPickerDialog(
            options = vaultLinkOptions,
            selectedEntryId = null,
            allowMultiSelect = true,
            bulkImportOnly = true,
            onDismiss = { showBulkVaultPicker = false },
            onSelectEntry = {},
            onConfirmMultiSelect = { pickedList ->
                showBulkVaultPicker = false
                onBulkImportFromVault(pickedList)
            }
        )
    }

    if (showEditor) {
        SavedTargetDeviceEditorDialog(
            editingItem = editingTarget,
            vaultLinkOptions = vaultLinkOptions,
            accentColor = accentColor,
            onDismiss = {
                showEditor = false
                editingTarget = null
            },
            onSave = { name, hostOrIp, note, linkedVaultId, linkedVaultTitle, onDialogResult ->
                onSaveDevice(
                    editingTarget?.device?.id,
                    name,
                    hostOrIp,
                    note,
                    linkedVaultId,
                    linkedVaultTitle
                ) { res ->
                    if (res.isSuccess) {
                        showEditor = false
                        editingTarget = null
                    }
                    onDialogResult(res)
                }
            },
            onBulkImportFromVault = { pickedList ->
                showEditor = false
                editingTarget = null
                onBulkImportFromVault(pickedList)
            }
        )
    }

    deleteCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("حذف دستگاه ذخیره‌شده") },
            text = {
                Text(
                    "آیا دستگاه «${candidate.device.name}» (${candidate.effectiveHostOrIp}) از فهرست دستگاه‌های IP Tools حذف شود؟ (ورودی‌های Password Manager دست‌نخورده باقی می‌مانند.)"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDevice(candidate.device.id)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_saved_device_btn")
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun BulkPingSummaryBar(
    isRunning: Boolean,
    completedTargets: Int,
    totalTargets: Int,
    reachableCount: Int,
    unreachableCount: Int,
    lastCheckedAt: Long?
) {
    val spectrum = LocalCloudTokens.current.contractSpectrum
    val timeText = remember(lastCheckedAt) {
        lastCheckedAt?.takeIf { it > 0L }?.let { millis ->
            val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
            PersianCalendarUtils.toPersianDigits(fmt.format(Date(millis)))
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bulk_ping_summary_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(spectrum.safe.indicatorColor)
                    )
                    Text(
                        text = "در دسترس: ${PersianCalendarUtils.toPersianDigits(reachableCount.toString())}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(spectrum.critical.indicatorColor)
                    )
                    Text(
                        text = "عدم پاسخ: ${PersianCalendarUtils.toPersianDigits(unreachableCount.toString())}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isRunning) {
                    Text(
                        text = "${PersianCalendarUtils.toPersianDigits(completedTargets.toString())}/${PersianCalendarUtils.toPersianDigits(totalTargets.toString())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else if (timeText != null) {
                    Text(
                        text = "آخرین بررسی: $timeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            if (isRunning && totalTargets > 0) {
                val progress = (completedTargets.toFloat() / totalTargets.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                    color = spectrum.safe.indicatorColor,
                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )
            }
        }
    }
}

@Composable
private fun DevicePingStatusCircle(
    deviceId: String,
    deviceName: String,
    pingResult: DevicePingResult?,
    onClick: () -> Unit
) {
    val spectrum = LocalCloudTokens.current.contractSpectrum
    val state = pingResult?.state ?: DevicePingState.IDLE
    val infiniteTransition = rememberInfiniteTransition(label = "ping_pulse_$deviceId")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ping_pulse_scale_$deviceId"
    )

    val accessibilityLabel = when (state) {
        DevicePingState.IDLE -> "بررسی پینگ $deviceName"
        DevicePingState.CHECKING -> "در حال پینگ $deviceName"
        DevicePingState.REACHABLE -> {
            val rttPart = pingResult?.rttMs?.let { "، ${IpToolsEngine.formatMs(it)} میلی‌ثانیه" }.orEmpty()
            "$deviceName در دسترس است$rttPart. لمس برای بررسی مجدد"
        }
        DevicePingState.UNREACHABLE -> "$deviceName بدون پاسخ است. لمس برای بررسی مجدد"
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = accessibilityLabel }
            .testTag("ping_status_circle_$deviceId"),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            DevicePingState.IDLE -> {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            shape = CircleShape
                        )
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                )
            }
            DevicePingState.CHECKING -> {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(spectrum.caution.indicatorColor.copy(alpha = 0.22f))
                    )
                    CircularProgressIndicator(
                        strokeWidth = 2.2.dp,
                        color = spectrum.caution.indicatorColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            DevicePingState.REACHABLE -> {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(spectrum.safe.indicatorColor.copy(alpha = 0.22f))
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(spectrum.safe.indicatorColor)
                            .border(1.2.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                    )
                }
            }
            DevicePingState.UNREACHABLE -> {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(spectrum.critical.indicatorColor.copy(alpha = 0.20f))
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(spectrum.critical.indicatorColor)
                            .border(1.2.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedTargetDeviceRow(
    item: SavedTargetDeviceDisplay,
    isSelected: Boolean,
    accentColor: Color,
    selectionMode: Boolean = false,
    isCheckedForBulkPing: Boolean = false,
    pingResult: DevicePingResult? = null,
    onToggleCheck: () -> Unit = {},
    onPingSingle: () -> Unit = {},
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSyncFromVault: (String?) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val spectrum = cloudTokens.contractSpectrum
    val containerColor = if (isSelected) {
        accentColor.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val borderColor = if (isSelected) {
        accentColor
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 0.8.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = if (selectionMode) onToggleCheck else onSelect)
            .testTag("saved_device_card_${item.device.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = isCheckedForBulkPing,
                        onCheckedChange = { onToggleCheck() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bulk_ping_checkbox_${item.device.id}")
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.device.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSelected) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accentColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "انتخاب‌شده",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = item.effectiveHostOrIp,
                                style = CodeTextStyle,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        when (pingResult?.state) {
                            DevicePingState.CHECKING -> {
                                Text(
                                    text = "در حال بررسی...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = spectrum.caution.indicatorColor,
                                    maxLines = 1
                                )
                            }
                            DevicePingState.REACHABLE -> {
                                val rtt = pingResult.rttMs
                                val pillText = if (rtt != null) {
                                    "${PersianCalendarUtils.toPersianDigits(IpToolsEngine.formatMs(rtt))} ms"
                                } else {
                                    "آنلاین"
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = spectrum.safe.indicatorColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = pillText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = spectrum.safe.indicatorColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                            DevicePingState.UNREACHABLE -> {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = spectrum.critical.indicatorColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "عدم پاسخ",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = spectrum.critical.indicatorColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }

                    if (item.device.note.isNotBlank()) {
                        Text(
                            text = item.device.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Action icons: Edit, Delete (trash), followed immediately by the Ping status circle
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("edit_saved_device_${item.device.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش دستگاه",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_saved_device_${item.device.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف دستگاه",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    DevicePingStatusCircle(
                        deviceId = item.device.id,
                        deviceName = item.device.name,
                        pingResult = pingResult,
                        onClick = onPingSingle
                    )
                }
            }

            when (item.linkStatus) {
                VaultLinkStatus.NONE -> Unit
                VaultLinkStatus.ACTIVE -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "متصل به Password Manager: ${item.linkedVaultTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                VaultLinkStatus.HOST_DIFFERS -> {
                    val suggestedIp = item.linkedVaultIps.firstOrNull().orEmpty()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = suggestedIp.isNotEmpty()) {
                                onSyncFromVault(suggestedIp)
                            }
                            .testTag("sync_saved_device_vault_${item.device.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Password Manager (${item.linkedVaultTitle}): $suggestedIp • بروزرسانی آدرس",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                VaultLinkStatus.MISSING_ENTRY -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            val namePart = item.linkedVaultTitle.takeIf { it.isNotBlank() }?.let { "«$it» " }.orEmpty()
                            Text(
                                text = "ورودی مرتبط ${namePart}در Password Manager حذف شده است",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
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
private fun SavedTargetDeviceEditorDialog(
    editingItem: SavedTargetDeviceDisplay?,
    vaultLinkOptions: List<VaultDeviceLinkOption>,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        hostOrIp: String,
        note: String,
        linkedVaultEntryId: String?,
        linkedVaultTitleSnapshot: String,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    onBulkImportFromVault: (List<VaultDeviceLinkOption>) -> Unit = {}
) {
    var name by remember(editingItem) { mutableStateOf(editingItem?.device?.name.orEmpty()) }
    var hostOrIp by remember(editingItem) { mutableStateOf(editingItem?.effectiveHostOrIp.orEmpty()) }
    var note by remember(editingItem) { mutableStateOf(editingItem?.device?.note.orEmpty()) }
    var linkedVaultId by remember(editingItem) { mutableStateOf(editingItem?.device?.linkedVaultEntryId) }
    var linkedVaultTitleSnapshot by remember(editingItem) {
        mutableStateOf(editingItem?.linkedVaultTitle.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showVaultPicker by remember { mutableStateOf(false) }

    val selectedVaultOption = remember(linkedVaultId, vaultLinkOptions) {
        linkedVaultId?.let { id -> vaultLinkOptions.find { it.id == id } }
    }

    fun submitDeviceSave() {
        val cleanName = name.trim()
        val cleanHost = SavedTargetDeviceRepository.extractCleanHostCandidate(hostOrIp)
        when {
            cleanName.isEmpty() -> {
                validationError = "نام دستگاه نمی‌تواند خالی باشد."
            }
            !IpToolsEngine.isValidHostOrIp(cleanHost) -> {
                validationError = "آدرس Host یا IP معتبر وارد کنید (مثلاً 192.168.1.1 یا server.local)."
            }
            else -> {
                onSave(
                    cleanName,
                    cleanHost,
                    note.trim(),
                    linkedVaultId,
                    selectedVaultOption?.title ?: linkedVaultTitleSnapshot
                ) { res ->
                    res.onFailure { err ->
                        validationError = err.localizedMessage ?: "خطا در ذخیره دستگاه"
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            CloudFormHeaderBar(
                title = if (editingItem == null) "افزودن دستگاه جدید" else "ویرایش دستگاه ذخیره‌شده",
                onSave = { submitDeviceSave() },
                onClose = onDismiss,
                saveContentDescription = "ذخیره دستگاه",
                closeContentDescription = "بستن",
                saveTestTag = "saved_device_header_save_btn",
                closeTestTag = "saved_device_header_close_btn"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text("نام دستگاه *") },
                    placeholder = { Text("مثلاً روتر مرکزی یا سرور ESXi") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_device_name_input")
                )

                LtrInputField(
                    value = hostOrIp,
                    onValueChange = {
                        hostOrIp = it
                        validationError = null
                    },
                    label = "Host یا IP مقصد *",
                    placeholder = "192.168.1.1 یا server.local",
                    imeAction = ImeAction.Next,
                    testTag = "saved_device_host_input"
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("توضیح یا موقعیت (اختیاری)") },
                    placeholder = { Text("مثلاً رک شماره ۲ یا فایروال شعبه") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_device_note_input")
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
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
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "اتصال به Password Manager (اختیاری)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        when {
                            linkedVaultId.isNullOrBlank() -> {
                                Text(
                                    text = "هیچ ورودی از Password Manager متصل نشده است.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            selectedVaultOption == null -> {
                                Text(
                                    text = "ورودی قبلی («${linkedVaultTitleSnapshot.ifBlank { "نامشخص" }}») در Password Manager حذف شده است. می‌توانید اتصال را تغییر دهید یا قطع کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            else -> {
                                Text(
                                    text = buildString {
                                        append("متصل به: ${selectedVaultOption.title}")
                                        if (selectedVaultOption.category.isNotBlank()) {
                                            append(" (${selectedVaultOption.category})")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (selectedVaultOption.ips.isNotEmpty()) {
                                    Text(
                                        text = "آدرس‌های ثبت‌شده در Password Manager (لمس برای جایگذاری):",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        selectedVaultOption.ips.forEach { ipOption ->
                                            val normalizedCurrent = SavedTargetDeviceRepository.extractCleanHostCandidate(hostOrIp)
                                            FilterChip(
                                                selected = normalizedCurrent.equals(ipOption, ignoreCase = true),
                                                onClick = {
                                                    hostOrIp = ipOption
                                                    validationError = null
                                                },
                                                label = {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(ipOption, style = CodeTextStyle)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "این ورودی در Password Manager فاقد IP/Host ثبت‌شده است؛ آدرس مقصد را بالا به‌صورت دستی وارد کنید.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showVaultPicker = true },
                                enabled = vaultLinkOptions.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pick_vault_link_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (linkedVaultId.isNullOrBlank()) {
                                        "انتخاب از Password Manager"
                                    } else {
                                        "تغییر ورودی"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!linkedVaultId.isNullOrBlank()) {
                                TextButton(
                                    onClick = {
                                        linkedVaultId = null
                                        linkedVaultTitleSnapshot = ""
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("unlink_vault_link_btn")
                                ) {
                                    Text("قطع اتصال")
                                }
                            }
                        }

                        Text(
                            text = if (vaultLinkOptions.isEmpty()) {
                                "در حال حاضر هیچ ورودی در Password Manager ثبت نشده است."
                            } else {
                                "فقط شناسه، عنوان و IP/Host متصل می‌شود؛ نام کاربری و رمزهای عبور در Password Manager باقی می‌مانند."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ErrorBanner(validationError)
            }
        },
        confirmButton = {
            Button(
                onClick = { submitDeviceSave() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("save_saved_device_btn")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )

    if (showVaultPicker) {
        VaultEntryPickerDialog(
            options = vaultLinkOptions,
            selectedEntryId = linkedVaultId,
            allowMultiSelect = editingItem == null,
            bulkImportOnly = false,
            onDismiss = { showVaultPicker = false },
            onSelectEntry = { picked ->
                val prevOptionFirstIp = selectedVaultOption?.ips?.firstOrNull()
                linkedVaultId = picked.id
                linkedVaultTitleSnapshot = picked.title
                if (name.isBlank()) {
                    name = picked.title
                }
                val firstIp = picked.ips.firstOrNull().orEmpty()
                if (firstIp.isNotEmpty() && (hostOrIp.isBlank() || hostOrIp.trim() == prevOptionFirstIp)) {
                    hostOrIp = firstIp
                }
                validationError = null
                showVaultPicker = false
            },
            onConfirmMultiSelect = { pickedList ->
                showVaultPicker = false
                onBulkImportFromVault(pickedList)
            }
        )
    }
}

@Composable
private fun VaultEntryPickerDialog(
    options: List<VaultDeviceLinkOption>,
    selectedEntryId: String?,
    allowMultiSelect: Boolean = true,
    bulkImportOnly: Boolean = false,
    onDismiss: () -> Unit,
    onSelectEntry: (VaultDeviceLinkOption) -> Unit,
    onConfirmMultiSelect: ((List<VaultDeviceLinkOption>) -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val filtered = remember(options, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            options
        } else {
            options.filter { opt ->
                opt.title.contains(q, ignoreCase = true) ||
                    opt.category.contains(q, ignoreCase = true) ||
                    opt.ips.any { ip -> ip.contains(q, ignoreCase = true) }
            }
        }
    }
    val selectedOptions = remember(options, selectedIds) {
        options.filter { it.id in selectedIds }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "انتخاب از Password Manager",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (allowMultiSelect && selectedIds.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "${PersianCalendarUtils.toPersianDigits(selectedIds.size.toString())} انتخاب‌شده",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("جستجو بر اساس عنوان، دسته یا IP...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_link_search_input")
                )

                if (allowMultiSelect && filtered.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val allFilteredChecked = filtered.all { it.id in selectedIds }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    selectedIds = if (allFilteredChecked) {
                                        selectedIds - filtered.map { it.id }.toSet()
                                    } else {
                                        selectedIds + filtered.map { it.id }
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("vault_picker_select_all_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (allFilteredChecked) "لغو فیلترشده‌ها" else "انتخاب همه")
                            }
                            if (selectedIds.isNotEmpty()) {
                                TextButton(
                                    onClick = { selectedIds = emptySet() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vault_picker_clear_all_btn")
                                ) {
                                    Text("لغو انتخاب")
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Text(
                        text = "موردی یافت نشد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { option ->
                            val isChecked = option.id in selectedIds
                            val isChosen = (!bulkImportOnly && option.id == selectedEntryId) || isChecked
                            val hasValidIp = option.ips.isNotEmpty()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = if (isChosen) 1.3.dp else 0.7.dp,
                                    color = if (isChosen) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (allowMultiSelect && (bulkImportOnly || selectedIds.isNotEmpty())) {
                                            selectedIds = if (isChecked) {
                                                selectedIds - option.id
                                            } else {
                                                selectedIds + option.id
                                            }
                                        } else {
                                            onSelectEntry(option)
                                        }
                                    }
                                    .testTag("vault_link_option_${option.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (allowMultiSelect) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedIds = if (checked) {
                                                    selectedIds + option.id
                                                } else {
                                                    selectedIds - option.id
                                                }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("vault_link_checkbox_${option.id}")
                                        )
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = option.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (option.category.isNotBlank()) {
                                                Text(
                                                    text = option.category,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(start = 6.dp)
                                                )
                                            }
                                        }
                                        if (hasValidIp) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = option.ips.joinToString("  •  "),
                                                    style = CodeTextStyle,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "بدون IP یا Host ثبت‌شده",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (allowMultiSelect && onConfirmMultiSelect != null && (bulkImportOnly || selectedIds.isNotEmpty())) {
                Button(
                    onClick = { onConfirmMultiSelect(selectedOptions) },
                    enabled = selectedOptions.isNotEmpty(),
                    modifier = Modifier.testTag("vault_picker_confirm_multi_btn")
                ) {
                    Text("افزودن انتخاب‌شده‌ها (${PersianCalendarUtils.toPersianDigits(selectedIds.size.toString())})")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("بستن")
                }
            }
        },
        dismissButton = {
            if (allowMultiSelect && onConfirmMultiSelect != null && (bulkImportOnly || selectedIds.isNotEmpty())) {
                TextButton(onClick = onDismiss) {
                    Text("انصراف")
                }
            }
        }
    )
}

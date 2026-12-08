package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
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
import com.example.data.network.IpToolsEngine
import com.example.ui.components.CloudFormHeaderBar
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens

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
    onSyncFromVault: (deviceId: String, preferredIp: String?) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    var isExpanded by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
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
                    if (savedDevices.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "هنوز دستگاهی ذخیره نشده است. با دکمه «افزودن»، IP یا Host سرورها را ثبت کنید یا از Password Manager متصل نمایید.",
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
private fun SavedTargetDeviceRow(
    item: SavedTargetDeviceDisplay,
    isSelected: Boolean,
    accentColor: Color,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSyncFromVault: (String?) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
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
            .clickable(onClick = onSelect)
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

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = item.effectiveHostOrIp,
                            style = CodeTextStyle,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) accentColor else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
    ) -> Unit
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
            }
        )
    }
}

@Composable
private fun VaultEntryPickerDialog(
    options: List<VaultDeviceLinkOption>,
    selectedEntryId: String?,
    onDismiss: () -> Unit,
    onSelectEntry: (VaultDeviceLinkOption) -> Unit
) {
    var query by remember { mutableStateOf("") }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("انتخاب از Password Manager") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            val isChosen = option.id == selectedEntryId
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
                                    .clickable { onSelectEntry(option) }
                                    .testTag("vault_link_option_${option.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (option.ips.isNotEmpty()) {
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        }
    )
}

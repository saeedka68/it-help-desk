package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.ContractEntity
import com.example.data.worker.ContractReminderWorker
import com.example.ui.ContractDisplayItem
import com.example.ui.ContractFilterChip
import com.example.ui.ContractSummaryCounters
import com.example.ui.ContractUrgencyLevel
import com.example.ui.ContractsUiState
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.ContractSpectrumTokens
import com.example.ui.theme.ContractToneStyle
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.delay

@Composable
fun ContractsScreen(
    uiState: ContractsUiState,
    onRefreshNow: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilterChip: (ContractFilterChip) -> Unit,
    onSelectCategoryFilter: (String) -> Unit,
    onAddContract: () -> Unit,
    onViewContractDetails: (ContractDisplayItem) -> Unit = {},
    onOpenAttachment: (ContractAttachmentItem) -> Unit = {},
    onEditContract: (ContractEntity) -> Unit,
    onRenewOneYear: (ContractDisplayItem) -> Unit,
    onDeleteContract: (ContractEntity) -> Unit,
    modifier: Modifier = Modifier,
    focusedContractId: String? = null,
    focusedContractTick: Int = 0
) {
    val context = LocalContext.current
    val cloudTokens = LocalCloudTokens.current
    val listState = rememberLazyListState()
    var deleteTarget by remember { mutableStateOf<ContractEntity?>(null) }
    var activeHighlightContractId by remember { mutableStateOf<String?>(null) }
    var hasNotificationPermission by remember {
        mutableStateOf(ContractReminderWorker.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    LaunchedEffect(Unit) {
        onRefreshNow()
        hasNotificationPermission = ContractReminderWorker.hasNotificationPermission(context)
    }

    LaunchedEffect(focusedContractId, focusedContractTick, uiState.visibleItems) {
        val targetId = focusedContractId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val itemIdx = uiState.visibleItems.indexOfFirst { it.contract.id == targetId }
        if (itemIdx >= 0) {
            val showPermissionBanner = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission
            val headerCount = if (showPermissionBanner) 3 else 2
            listState.animateScrollToItem(headerCount + itemIdx)
            activeHighlightContractId = targetId
            delay(2600L)
            if (activeHighlightContractId == targetId) {
                activeHighlightContractId = null
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف قرارداد") },
            text = { Text("آیا مطمئن هستید که می‌خواهید قرارداد «${target.title}» را حذف کنید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteContract(target)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("contract_delete_confirm_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("contracts_lazy_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Summary Counters Header Card
        item(key = "summary_header") {
            ContractSummaryHeaderCard(
                summary = uiState.summary,
                selectedFilter = uiState.selectedFilterChip,
                onSelectFilter = onSelectFilterChip
            )
        }

        // Notification permission prompt on Android 13+ when not yet granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            item(key = "notif_permission_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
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
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "برای دریافت هشدار سررسید قراردادها در پس‌زمینه، مجوز اعلان را فعال کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("فعال‌سازی", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Search & Filter Controls
        item(key = "search_and_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("جستجو در عنوان، شرکت، کد یا تاریخ شمسی...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = "جستجوی قرارداد")
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(imageVector = Icons.Rounded.Clear, contentDescription = "پاک کردن جستجو")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contracts_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ContractFilterChip.entries.forEach { chip ->
                        FilterChip(
                            selected = uiState.selectedFilterChip == chip,
                            onClick = { onSelectFilterChip(chip) },
                            label = { Text(chip.labelFa) },
                            modifier = Modifier.testTag("contracts_filter_${chip.name.lowercase()}")
                        )
                    }
                }

                if (uiState.availableCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.availableCategories.forEach { cat ->
                            FilterChip(
                                selected = uiState.selectedCategoryFilter.equals(cat, ignoreCase = true),
                                onClick = { onSelectCategoryFilter(cat) },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "اولویت نمایش پیش‌فرض: منقضی‌شده و کمترین زمان باقیمانده تا اتمام",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (uiState.visibleItems.isEmpty()) {
            item(key = "empty_contracts") {
                CloudSurfaceCard(
                    cornerRadius = 24.dp,
                    elevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.EventNote,
                            contentDescription = null,
                            tint = cloudTokens.navContractsAccent,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (uiState.allItemsSorted.isEmpty()) {
                                "هنوز قراردادی ثبت نشده است"
                            } else {
                                "قراردادی با فیلتر فعلی یافت نشد"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (uiState.allItemsSorted.isEmpty()) {
                                "قراردادهای پشتیبانی، دامنه، لایسنس یا اینترنت را ثبت کنید تا بر اساس نزدیک‌ترین سررسید اولویت‌بندی شوند."
                            } else {
                                "فیلتر یا عبارت جستجو را تغییر دهید."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.allItemsSorted.isEmpty()) {
                            Button(
                                onClick = onAddContract,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ثبت اولین قرارداد")
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = uiState.visibleItems,
                key = { it.contract.id }
            ) { item ->
                ContractPriorityCard(
                    item = item,
                    spectrum = cloudTokens.contractSpectrum,
                    isFocused = item.contract.id == activeHighlightContractId,
                    onViewDetails = { onViewContractDetails(item) },
                    onOpenAttachment = onOpenAttachment,
                    onRenewOneYear = { onRenewOneYear(item) },
                    onEdit = { onEditContract(item.contract) },
                    onDelete = { deleteTarget = item.contract },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun ContractSummaryHeaderCard(
    summary: ContractSummaryCounters,
    selectedFilter: ContractFilterChip,
    onSelectFilter: (ContractFilterChip) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val spectrum = cloudTokens.contractSpectrum

    CloudSurfaceCard(
        cornerRadius = 22.dp,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "نمای کلی وضعیت قراردادها",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("contracts_counter_total")
                ) {
                    Text(
                        text = "کل: ${summary.totalCount}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CounterStatTile(
                    label = "منقضی‌شده",
                    count = summary.expiredCount,
                    tone = spectrum.expired,
                    isSelected = selectedFilter == ContractFilterChip.URGENT,
                    testTag = "contracts_counter_expired",
                    onClick = { onSelectFilter(ContractFilterChip.URGENT) },
                    modifier = Modifier.weight(1f)
                )
                CounterStatTile(
                    label = "نزدیک (≤۳۰ روز)",
                    count = summary.expiringSoonCount,
                    tone = spectrum.warning,
                    isSelected = selectedFilter == ContractFilterChip.URGENT,
                    testTag = "contracts_counter_soon",
                    onClick = { onSelectFilter(ContractFilterChip.URGENT) },
                    modifier = Modifier.weight(1f)
                )
                CounterStatTile(
                    label = "متوسط",
                    count = summary.cautionCount,
                    tone = spectrum.caution,
                    isSelected = selectedFilter == ContractFilterChip.CAUTION,
                    testTag = "contracts_counter_caution",
                    onClick = { onSelectFilter(ContractFilterChip.CAUTION) },
                    modifier = Modifier.weight(1f)
                )
                CounterStatTile(
                    label = "ایمن (>۹۰ روز)",
                    count = summary.safeCount,
                    tone = spectrum.safe,
                    isSelected = selectedFilter == ContractFilterChip.SAFE,
                    testTag = "contracts_counter_safe",
                    onClick = { onSelectFilter(ContractFilterChip.SAFE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CounterStatTile(
    label: String,
    count: Int,
    tone: ContractToneStyle,
    isSelected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = tone.containerColor,
        border = BorderStroke(
            width = if (isSelected) 1.6.dp else 0.9.dp,
            color = tone.borderColor.copy(alpha = if (isSelected) 1f else 0.65f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = tone.contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tone.contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContractPriorityCard(
    item: ContractDisplayItem,
    spectrum: ContractSpectrumTokens,
    isFocused: Boolean = false,
    onViewDetails: () -> Unit,
    onOpenAttachment: (ContractAttachmentItem) -> Unit,
    onRenewOneYear: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val contract = item.contract
    val tone = when (item.urgency) {
        ContractUrgencyLevel.EXPIRED -> spectrum.expired
        ContractUrgencyLevel.CRITICAL_RED -> spectrum.critical
        ContractUrgencyLevel.WARNING_ORANGE -> spectrum.warning
        ContractUrgencyLevel.CAUTION_YELLOW -> spectrum.caution
        ContractUrgencyLevel.SAFE_GREEN -> spectrum.safe
    }

    val cardShape = RoundedCornerShape(22.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onViewDetails)
            .testTag("contract_card_${contract.id}"),
        shape = cardShape,
        color = cloudTokens.cloudSurface,
        border = BorderStroke(
            width = if (isFocused) 2.2.dp else 1.2.dp,
            color = if (isFocused) MaterialTheme.colorScheme.primary else tone.borderColor.copy(alpha = if (cloudTokens.isDark) 0.55f else 0.45f)
        ),
        shadowElevation = if (isFocused) 12.dp else 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row: Urgency dot + Title + Category chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(tone.indicatorColor)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = contract.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (contract.partyOrVendor.isNotBlank() || contract.contractCode.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (contract.partyOrVendor.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Business,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = contract.partyOrVendor,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (contract.contractCode.isNotBlank()) {
                                    Text(
                                        text = "• کد: ${contract.contractCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (contract.category.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = contract.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Green-to-Red Expiration & Status Indicator Panel
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tone.containerColor,
                border = BorderStroke(1.dp, tone.borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contract_status_badge_${contract.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = tone.contentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = item.remainingLabelFa,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = tone.contentColor
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = tone.contentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "اتمام: ${item.endJalaliNumeric}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tone.contentColor
                            )
                        }
                    }

                    // Spectrum health bar (Red empty -> Green full)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(tone.contentColor.copy(alpha = 0.16f))
                    ) {
                        val barFraction = item.progressSafetyFraction.coerceIn(0.06f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barFraction)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(tone.indicatorColor, tone.borderColor)
                                    )
                                )
                        )
                    }

                    Text(
                        text = "شروع: ${item.startJalaliNumeric}  •  پایان: ${item.endJalaliReadable}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tone.contentColor.copy(alpha = 0.90f)
                    )
                }
            }

            if (contract.notes.isNotBlank()) {
                Text(
                    text = contract.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.attachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = null,
                            tint = cloudTokens.navContractsAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${item.attachments.size} فایل پیوست‌شده:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.attachments.forEach { att ->
                            val attIcon = when {
                                att.isImage -> Icons.Rounded.Image
                                att.isPdf -> Icons.Rounded.PictureAsPdf
                                else -> Icons.Rounded.Description
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = cloudTokens.cloudSurfaceElevated,
                                border = BorderStroke(0.8.dp, cloudTokens.navContractsAccent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenAttachment(att) }
                                    .testTag("contract_card_attachment_chip_${att.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = attIcon,
                                        contentDescription = null,
                                        tint = cloudTokens.navContractsAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action bar: "تمدید ۱ ساله" + Details + Edit + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRenewOneYear,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("contract_renew_btn_${contract.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Autorenew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "تمدید ۱ ساله",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onViewDetails,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_details_btn_${contract.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = "مشاهده جزئیات و ضمائم قرارداد ${contract.title}",
                            tint = cloudTokens.navContractsAccent
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_edit_btn_${contract.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش قرارداد ${contract.title}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_delete_btn_${contract.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف قرارداد ${contract.title}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

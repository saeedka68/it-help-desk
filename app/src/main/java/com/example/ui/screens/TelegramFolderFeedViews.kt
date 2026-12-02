package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ChecklistWithSteps
import com.example.data.local.AttachmentEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TodayDateBadgeInfo
import com.example.ui.ContactsDirectoryUiState
import com.example.ui.ContractUrgencyLevel
import com.example.ui.ContractsUiState
import com.example.ui.MainUiState
import com.example.ui.VaultUiState
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.components.CommandCard
import com.example.ui.components.Soft3DIconBadge
import com.example.ui.components.TelegramFolderTab
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.Soft3DSectionStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelegramAllOverviewFeed(
    uiState: MainUiState,
    contractUiState: ContractsUiState,
    checklistCount: Int,
    checklists: List<ChecklistWithSteps>,
    contactsUiState: ContactsDirectoryUiState,
    vaultUiState: VaultUiState,
    todayDateInfo: TodayDateBadgeInfo,
    onSelectFolder: (TelegramFolderTab) -> Unit,
    onOpenFavoritesRoute: () -> Unit,
    onOpenUtilitiesRoute: () -> Unit,
    onOpenManageRoute: () -> Unit,
    onCopyCommand: (CommandItemEntity) -> Unit,
    onOpenNote: (NoteEntity) -> Unit,
    onOpenContact: (DirectoryContactEntity) -> Unit,
    onCopyText: (String, String) -> Unit,
    onRequestUnlockVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val categoryTitleById = remember(uiState.allCategoriesRaw) {
        uiState.allCategoriesRaw.associate { it.id to it.titleFa }
    }
    val urgentContracts = remember(contractUiState.allItemsSorted) {
        contractUiState.allItemsSorted.filter {
            it.urgency == ContractUrgencyLevel.EXPIRED ||
                it.urgency == ContractUrgencyLevel.CRITICAL_RED ||
                it.urgency == ContractUrgencyLevel.WARNING_ORANGE
        }.take(3)
    }
    val highlightedNotes = remember(uiState.allNotes) {
        uiState.allNotes
            .sortedWith(
                compareByDescending<NoteEntity> { it.isPinned }
                    .thenByDescending { it.updatedAt }
            )
            .take(4)
    }
    val quickCommands = remember(uiState.allCommands) {
        val favorites = uiState.allCommands.filter { it.isFavorite }
        val recents = uiState.allCommands.filter { it.lastCopiedAt > 0L }
            .sortedByDescending { it.lastCopiedAt }
        (favorites + recents + uiState.allCommands)
            .distinctBy { it.id }
            .take(4)
    }
    val quickContacts = remember(contactsUiState.allContacts) {
        contactsUiState.allContacts
            .sortedWith(
                compareByDescending<DirectoryContactEntity> { it.isPinned }
                    .thenByDescending { it.updatedAt }
            )
            .take(4)
    }
    val quickChecklists = remember(checklists) { checklists.take(3) }

    LazyColumn(
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("telegram_all_overview_feed")
    ) {
        // Compact Today Date Pill + Quick Action Chips (no hero banner or menu cards)
        item(key = "telegram_date_and_quick_strip") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
                    shadowElevation = 2.dp,
                    border = BorderStroke(
                        0.8.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.testTag("telegram_today_date_pill")
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "تاریخ امروز",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(15.dp)
                                .align(Alignment.CenterVertically)
                        )
                        Text(
                            text = "${todayDateInfo.weekdayFa} • ${todayDateInfo.jalaliDateFa}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("hub_today_jalali_text")
                        )
                        Text(
                            text = "|",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = todayDateInfo.gregorianDateIso,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .testTag("hub_today_gregorian_text")
                            )
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        QuickAccessPill(
                            label = "علاقه‌مندی‌ها",
                            icon = Icons.Rounded.Star,
                            accent = cloudTokens.navFavoritesAccent,
                            testTag = "telegram_quick_favorites",
                            onClick = onOpenFavoritesRoute
                        )
                    }
                    item {
                        QuickAccessPill(
                            label = "ابزارهای کاربردی",
                            icon = Icons.Rounded.Build,
                            accent = cloudTokens.navUtilitiesAccent,
                            testTag = "telegram_quick_utilities",
                            onClick = onOpenUtilitiesRoute
                        )
                    }
                    item {
                        QuickAccessPill(
                            label = "پشتیبان و همگام‌سازی",
                            icon = Icons.Rounded.CloudSync,
                            accent = cloudTokens.navManageAccent,
                            testTag = "telegram_quick_manage",
                            onClick = onOpenManageRoute
                        )
                    }
                }
            }
        }

        // Urgent Contracts Alert Strip (if any)
        if (urgentContracts.isNotEmpty()) {
            item(key = "telegram_urgent_contracts") {
                TelegramSectionFeedHeader(
                    titleFa = "قراردادهای نیازمند توجه",
                    icon = Icons.AutoMirrored.Rounded.EventNote,
                    style = cloudTokens.contractsStyle,
                    count = urgentContracts.size,
                    onSeeAll = { onSelectFolder(TelegramFolderTab.CONTRACTS) }
                )
            }
            items(urgentContracts, key = { "urgent_contract_${it.contract.id}" }) { item ->
                val tone = when (item.urgency) {
                    ContractUrgencyLevel.EXPIRED -> cloudTokens.contractSpectrum.expired
                    ContractUrgencyLevel.CRITICAL_RED -> cloudTokens.contractSpectrum.critical
                    else -> cloudTokens.contractSpectrum.warning
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tone.containerColor,
                    border = BorderStroke(1.dp, tone.borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectFolder(TelegramFolderTab.CONTRACTS) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = tone.indicatorColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.contract.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = tone.contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.contract.partyOrVendor.ifBlank { "بدون طرف حساب" }} • پایان: ${item.endJalaliNumeric}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tone.contentColor.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = item.remainingLabelFa,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tone.indicatorColor
                        )
                    }
                }
            }
        }

        // Password Manager Compact Status Strip
        item(key = "telegram_vault_status_row") {
            CloudSurfaceCard(
                cornerRadius = 18.dp,
                elevation = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (vaultUiState.isUnlocked) {
                            onSelectFolder(TelegramFolderTab.VAULT)
                        } else {
                            onRequestUnlockVault()
                        }
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Soft3DIconBadge(
                        icon = if (vaultUiState.isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = "Password Manager",
                        style = cloudTokens.vaultStyle,
                        size = 38.dp,
                        iconSize = 18.dp,
                        cornerRadius = 12.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Password Manager",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (vaultUiState.isUnlocked) {
                                "باز است • ${vaultUiState.entries.size} حساب ذخیره شده"
                            } else {
                                "قفل است • برای مشاهده ${vaultUiState.entries.size} حساب ضربه بزنید"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onSelectFolder(TelegramFolderTab.VAULT) }) {
                        Text("باز کردن")
                    }
                }
            }
        }

        // Notes Preview Rows
        if (highlightedNotes.isNotEmpty()) {
            item(key = "telegram_notes_header") {
                TelegramSectionFeedHeader(
                    titleFa = "یادداشت‌های اخیر و پین‌شده",
                    icon = Icons.AutoMirrored.Rounded.StickyNote2,
                    style = cloudTokens.notesStyle,
                    count = uiState.allNotes.size,
                    onSeeAll = { onSelectFolder(TelegramFolderTab.NOTES) }
                )
            }
            items(highlightedNotes, key = { "tg_note_${it.id}" }) { note ->
                CloudSurfaceCard(
                    cornerRadius = 16.dp,
                    elevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenNote(note) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.AutoMirrored.Rounded.StickyNote2,
                            contentDescription = null,
                            tint = cloudTokens.navNotesAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = note.title.ifBlank { "یادداشت بدون عنوان" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (note.content.isNotBlank()) {
                                Text(
                                    text = note.content.replace('\n', ' '),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Favorite / Recent Commands Quick Copy Rows
        if (quickCommands.isNotEmpty()) {
            item(key = "telegram_commands_header") {
                TelegramSectionFeedHeader(
                    titleFa = "دستورات پرکاربرد",
                    icon = Icons.Rounded.Terminal,
                    style = cloudTokens.menuStyle,
                    count = uiState.allCommands.size,
                    onSeeAll = { onSelectFolder(TelegramFolderTab.COMMANDS) }
                )
            }
            items(quickCommands, key = { "tg_cmd_${it.id}" }) { cmd ->
                CloudSurfaceCard(
                    cornerRadius = 16.dp,
                    elevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectFolder(TelegramFolderTab.COMMANDS) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cmd.titleFa,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = cmd.command,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            categoryTitleById[cmd.categoryId]?.let { catTitle ->
                                Text(
                                    text = catTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { onCopyCommand(cmd) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "کپی دستور",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Checklists Summary
        if (quickChecklists.isNotEmpty()) {
            item(key = "telegram_checklists_header") {
                TelegramSectionFeedHeader(
                    titleFa = "چک‌لیست‌های فعال",
                    icon = Icons.Rounded.FactCheck,
                    style = cloudTokens.checklistsStyle,
                    count = checklistCount,
                    onSeeAll = { onSelectFolder(TelegramFolderTab.CHECKLISTS) }
                )
            }
            items(quickChecklists, key = { "tg_chk_${it.checklist.id}" }) { chk ->
                val doneSteps = chk.steps.count { it.isCompleted }
                val totalSteps = chk.steps.size
                CloudSurfaceCard(
                    cornerRadius = 16.dp,
                    elevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectFolder(TelegramFolderTab.CHECKLISTS) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = chk.checklist.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.navChecklistsAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$doneSteps از $totalSteps",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = cloudTokens.navChecklistsAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Contacts Quick Preview
        if (quickContacts.isNotEmpty()) {
            item(key = "telegram_contacts_header") {
                TelegramSectionFeedHeader(
                    titleFa = "مخاطبین سریع",
                    icon = Icons.Rounded.ContactPhone,
                    style = cloudTokens.contactsStyle,
                    count = contactsUiState.allContacts.size,
                    onSeeAll = { onSelectFolder(TelegramFolderTab.CONTACTS) }
                )
            }
            items(quickContacts, key = { "tg_contact_${it.id}" }) { contact ->
                CloudSurfaceCard(
                    cornerRadius = 16.dp,
                    elevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenContact(contact) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = contact.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    contact.roleOrCompany.takeIf { it.isNotBlank() },
                                    contact.phone.takeIf { it.isNotBlank() }
                                ).joinToString(" • ").ifBlank { contact.tag },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (contact.phone.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    onCopyText(contact.phone, "شماره ${contact.name} کپی شد")
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "کپی شماره تماس",
                                    tint = cloudTokens.navContactsAccent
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
private fun QuickAccessPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    Surface(
        shape = RoundedCornerShape(50),
        color = cloudTokens.cloudSurface.copy(alpha = 0.92f),
        shadowElevation = 2.dp,
        border = BorderStroke(0.9.dp, accent.copy(alpha = 0.32f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TelegramSectionFeedHeader(
    titleFa: String,
    icon: ImageVector,
    style: Soft3DSectionStyle,
    count: Int,
    onSeeAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Soft3DIconBadge(
                icon = icon,
                contentDescription = null,
                style = style,
                size = 28.dp,
                iconSize = 15.dp,
                cornerRadius = 9.dp
            )
            Text(
                text = "$titleFa ($count)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        TextButton(onClick = onSeeAll) {
            Text(
                text = "مشاهده همه",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private enum class TelegramCommandFilter(val labelFa: String) {
    ALL("همه"),
    FAVORITES("منتخب"),
    RECENT("اخیر"),
    CUSTOM("سفارشی")
}

@Composable
fun TelegramCommandsDirectList(
    uiState: MainUiState,
    onSearchQueryChange: (String) -> Unit,
    onCopyCommand: (CommandItemEntity) -> Unit,
    onShareCommand: (CommandItemEntity) -> Unit,
    onToggleFavorite: (CommandItemEntity) -> Unit,
    onEditCommand: (CommandItemEntity) -> Unit,
    onDeleteCommand: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit,
    onViewAttachment: (AttachmentEntity) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    onAddNoteForCommand: (CommandItemEntity) -> Unit,
    onAddCommand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val focusManager = LocalFocusManager.current
    var selectedQuickFilter by rememberSaveable { mutableStateOf(TelegramCommandFilter.ALL) }
    var selectedCategoryId by rememberSaveable { mutableStateOf("") }

    val categoryTitleById = remember(uiState.allCategoriesRaw) {
        uiState.allCategoriesRaw.associate { it.id to it.titleFa }
    }

    val filteredCommands = remember(
        uiState.allCommands,
        uiState.searchQuery,
        selectedQuickFilter,
        selectedCategoryId,
        categoryTitleById
    ) {
        val base = when (selectedQuickFilter) {
            TelegramCommandFilter.ALL -> uiState.allCommands
            TelegramCommandFilter.FAVORITES -> uiState.allCommands.filter { it.isFavorite }
            TelegramCommandFilter.RECENT -> uiState.allCommands.filter { it.lastCopiedAt > 0L }
                .sortedByDescending { it.lastCopiedAt }
            TelegramCommandFilter.CUSTOM -> uiState.allCommands.filter { it.isCustom }
        }
        val byCat = if (selectedCategoryId.isBlank()) {
            base
        } else {
            base.filter { it.categoryId == selectedCategoryId }
        }
        val tokens = uiState.searchQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            byCat
        } else {
            byCat.filter { cmd ->
                val searchable = buildString {
                    append(cmd.titleFa).append(' ')
                    append(cmd.command).append(' ')
                    append(cmd.descriptionFa).append(' ')
                    append(cmd.notesFa).append(' ')
                    append(cmd.shellType).append(' ')
                    append(categoryTitleById[cmd.categoryId].orEmpty())
                }
                tokens.all { token -> searchable.contains(token, ignoreCase = true) }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Direct search input
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = "جستجوی مستقیم در تمام دستورات...",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "جستجوی دستورات",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "پاک کردن جستجو")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cloudTokens.cloudSurface.copy(alpha = 0.95f),
                unfocusedContainerColor = cloudTokens.cloudSurface.copy(alpha = 0.85f)
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("telegram_commands_search_input")
        )

        // Direct filter & category chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(TelegramCommandFilter.entries, key = { it.name }) { filter ->
                val selected = filter == selectedQuickFilter
                FilterChip(
                    selected = selected,
                    onClick = { selectedQuickFilter = filter },
                    label = { Text(filter.labelFa, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
            if (uiState.allCategoriesRaw.isNotEmpty()) {
                item(key = "_cat_all") {
                    FilterChip(
                        selected = selectedCategoryId.isBlank(),
                        onClick = { selectedCategoryId = "" },
                        label = { Text("همه دسته‌ها", style = MaterialTheme.typography.labelMedium) }
                    )
                }
                items(uiState.allCategoriesRaw, key = { "cat_chip_${it.id}" }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = {
                            selectedCategoryId = if (selectedCategoryId == cat.id) "" else cat.id
                        },
                        label = { Text(cat.titleFa, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        if (filteredCommands.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "دستوری مطابق فیلتر یا جستجو یافت نشد",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onAddCommand) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("افزودن دستور جدید")
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("telegram_commands_direct_list")
            ) {
                items(filteredCommands, key = { it.id }) { cmd ->
                    CommandCard(
                        item = cmd,
                        categoryTitle = categoryTitleById[cmd.categoryId],
                        attachments = uiState.attachmentsByCommandId[cmd.id].orEmpty(),
                        onCopy = onCopyCommand,
                        onShare = onShareCommand,
                        onToggleFavorite = onToggleFavorite,
                        onEdit = onEditCommand,
                        onCustomizeParams = onCustomizeParams,
                        onAttachMedia = onAttachMedia,
                        onViewAttachment = onViewAttachment,
                        onDeleteAttachment = onDeleteAttachment,
                        onDelete = onDeleteCommand,
                        onAddNote = onAddNoteForCommand
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultPhotoAttachment
import com.example.data.local.VaultPhotoAttachmentCodec
import com.example.data.local.VaultPhotoStorage
import com.example.ui.VaultUiState
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun VaultScreen(
    uiState: VaultUiState,
    onRequestUnlock: () -> Unit,
    onOpenDeviceSecuritySettings: () -> Unit,
    onLockNow: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onAddEntry: () -> Unit,
    onEditEntry: (VaultEntryEntity) -> Unit,
    onDeleteEntry: (VaultEntryEntity) -> Unit,
    onToggleRevealPassword: (VaultEntryEntity) -> Unit,
    onCopyUsername: (VaultEntryEntity) -> Unit,
    onCopyPassword: (VaultEntryEntity) -> Unit,
    onClearClipboardNow: () -> Unit,
    onOpenImportSheet: () -> Unit,
    onOpenVaultSync: () -> Unit,
    onToggleMultiSelect: (Boolean) -> Unit,
    onStartMultiSelectWithEntry: (String) -> Unit,
    onToggleSelectEntry: (String) -> Unit,
    onSelectAllEntries: () -> Unit,
    onCancelSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteAll: () -> Unit,
    onToggleRevealPairPassword: (VaultEntryEntity, Int) -> Unit = { entry, _ -> onToggleRevealPassword(entry) },
    onCopyIp: (VaultEntryEntity, String) -> Unit = { _, _ -> },
    onCopyPairUsername: (VaultEntryEntity, String) -> Unit = { entry, _ -> onCopyUsername(entry) },
    onCopyPairPassword: (VaultEntryEntity, Int) -> Unit = { entry, _ -> onCopyPassword(entry) },
    onMergeSelected: ((primaryEntryId: String, mergedTitle: String, mergedCategory: String, onDone: (Result<String>) -> Unit) -> Unit)? = null,
    onSelectDuplicateGroupForMerge: (List<String>) -> Unit = { ids ->
        if (ids.size >= 2) {
            onStartMultiSelectWithEntry(ids.first())
            ids.drop(1).forEach { id -> onToggleSelectEntry(id) }
        }
    },
    onOpenExportDialog: (() -> Unit)? = null,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    onDeleteEntryPhoto: ((VaultEntryEntity, VaultPhotoAttachment) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navVaultAccent
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val searchBringIntoViewRequester = remember { BringIntoViewRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.isUnlocked) {
        if (!uiState.isUnlocked && uiState.authErrorMessage == null) {
            onRequestUnlock()
        }
    }

    if (!uiState.isUnlocked) {
        VaultLockedGate(
            authErrorMessage = uiState.authErrorMessage,
            needsDeviceLockSetup = uiState.needsDeviceLockSetup,
            entriesCount = uiState.entries.size,
            accent = accent,
            onRequestUnlock = onRequestUnlock,
            onOpenDeviceSecuritySettings = onOpenDeviceSecuritySettings,
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = uiState.isMultiSelectMode) {
        onCancelSelection()
    }

    var deleteTarget by remember { mutableStateOf<VaultEntryEntity?>(null) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var isMerging by remember { mutableStateOf(false) }
    var showDuplicateReviewSheet by remember { mutableStateOf(false) }
    var previewPhotoTarget by remember { mutableStateOf<Pair<VaultEntryEntity, VaultPhotoAttachment>?>(null) }

    previewPhotoTarget?.let { (photoEntry, photoItem) ->
        VaultPhotoPreviewDialog(
            photo = photoItem,
            onDismiss = { previewPhotoTarget = null },
            onDelete = if (onDeleteEntryPhoto != null) {
                {
                    onDeleteEntryPhoto(photoEntry, photoItem)
                    previewPhotoTarget = null
                }
            } else {
                null
            }
        )
    }

    if (showDuplicateReviewSheet) {
        if (uiState.duplicateGroups.isNotEmpty()) {
            VaultDuplicateReviewSheet(
                duplicateGroups = uiState.duplicateGroups,
                allEntries = uiState.entries,
                onDismiss = { showDuplicateReviewSheet = false },
                onSelectGroupForMerge = { groupIds ->
                    onSelectDuplicateGroupForMerge(groupIds)
                    showDuplicateReviewSheet = false
                }
            )
        } else {
            showDuplicateReviewSheet = false
        }
    }

    if (showMergeDialog && onMergeSelected != null) {
        val selectedList = remember(uiState.entries, uiState.selectedEntryIds) {
            uiState.entries.filter { it.id in uiState.selectedEntryIds }
        }
        if (selectedList.size >= 2) {
            VaultMergeDialog(
                selectedEntries = selectedList,
                isMerging = isMerging,
                onDismiss = {
                    if (!isMerging) showMergeDialog = false
                },
                onConfirmMerge = { primaryEntryId, mergedTitle, mergedCategory ->
                    isMerging = true
                    onMergeSelected(primaryEntryId, mergedTitle, mergedCategory) { res ->
                        isMerging = false
                        if (res.isSuccess) {
                            showMergeDialog = false
                        }
                    }
                }
            )
        } else {
            showMergeDialog = false
        }
    }

    if (showDeleteSelectedConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteSelectedConfirm = false },
            title = { Text("حذف حساب‌های انتخاب‌شده") },
            text = { Text("آیا مطمئن هستید که می‌خواهید ${uiState.selectedEntryIds.size} حساب انتخاب‌شده را حذف کنید؟ این عملیات قابل بازگشت نیست.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSelectedConfirm = false
                        onDeleteSelected()
                    },
                    modifier = Modifier.testTag("confirm_delete_selected_btn")
                ) {
                    Text("حذف موارد", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text("حذف تمام حساب‌های خزانه") },
            text = { Text("هشدار: تمام ${uiState.entries.size} حساب ذخیره‌شده در خزانه برای همیشه حذف خواهند شد! این عملیات غیرقابل بازگشت است.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllConfirm = false
                        onDeleteAll()
                    },
                    modifier = Modifier.testTag("confirm_delete_all_btn")
                ) {
                    Text("حذف همه", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف حساب از خزانه") },
            text = { Text("آیا می‌خواهید اطلاعات ورود «${target.title}» را برای همیشه حذف کنید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteEntry(target)
                    },
                    modifier = Modifier.testTag("confirm_delete_vault_btn")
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

    val isImeVisible = WindowInsets.isImeVisible
    var isSearchFocused by remember { mutableStateOf(false) }
    var wasImeVisible by remember { mutableStateOf(false) }
    val isSearchActive = isSearchFocused || isImeVisible

    LaunchedEffect(isSearchFocused) {
        onSearchFocusChanged(isSearchFocused)
    }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isSearchFocused) {
            focusManager.clearFocus()
        }
        wasImeVisible = isImeVisible
    }

    LaunchedEffect(isSearchFocused, isImeVisible) {
        if (isSearchFocused || isImeVisible) {
            delay(100)
            runCatching { searchBringIntoViewRequester.bringIntoView() }
        }
    }

    LaunchedEffect(uiState.searchQuery, isSearchActive) {
        if (isSearchActive && uiState.filteredEntries.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    BackHandler(enabled = !uiState.isMultiSelectMode && isSearchFocused) {
        focusManager.clearFocus()
    }

    val displayed = uiState.filteredEntries

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        val showCompactSearchHeader = isSearchActive && maxHeight >= 250.dp
        val showCategoryChips = uiState.availableCategories.isNotEmpty() && (!isSearchActive || maxHeight >= 280.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Password Manager Header Bar when Search / Keyboard is active
            AnimatedVisibility(visible = showCompactSearchHeader) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("vault_compact_search_header"),
                    shape = RoundedCornerShape(18.dp),
                    color = cloudTokens.cloudSurface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.vault_header_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    textDirection = TextDirection.Ltr
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("vault_compact_header_title")
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${displayed.size}/${uiState.entries.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        TextButton(
                            onClick = { focusManager.clearFocus() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_close_search_focus_btn")
                        ) {
                            Text("بستن")
                        }
                    }
                }
            }

            // Full Vault Security Header Card (collapses cleanly when searching or keyboard is open)
            AnimatedVisibility(visible = !isSearchActive) {
                CloudSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    cornerRadius = 26.dp,
                    elevation = 10.dp,
                    accentBorderColor = accent.copy(alpha = 0.4f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = cloudTokens.cloudSurfaceElevated,
                                    shadowElevation = 5.dp,
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .size(50.dp)
                                        .testTag("vault_brand_logo")
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.logo_it_toolkit_brand),
                                        contentDescription = stringResource(R.string.cd_app_logo),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(5.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.vault_header_title),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            textDirection = TextDirection.Ltr
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("vault_header_title")
                                    )
                                    Text(
                                        text = "${uiState.entries.size} حساب • رمزنگاری امن Keystore",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onLockNow)
                            .testTag("vault_lock_now_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "قفل کردن خزانه",
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "قفل",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                }

                // Quick actions row: JSON/CSV Import & Encrypted GitHub Sync
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenImportSheet,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vault_import_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ورود JSON / CSV",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenVaultSync,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vault_github_sync_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.settings.hasPendingVaultChanges) {
                                "سینک رمزنگاری‌شده •"
                            } else {
                                "سینک گیت‌هاب"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onOpenExportDialog != null) {
                    OutlinedButton(
                        onClick = onOpenExportDialog,
                        enabled = uiState.entries.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("vault_export_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "خروجی گرفتن از خزانه (.itvault / CSV / JSON)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Always-accessible Action Controls (Select / Delete All) if entries are present
                if (uiState.entries.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onToggleMultiSelect(!uiState.isMultiSelectMode) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (uiState.isMultiSelectMode) accent else accent.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_toggle_multiselect_btn")
                        ) {
                            Icon(
                                imageVector = if (uiState.isMultiSelectMode) Icons.Rounded.CheckCircle else Icons.Rounded.SelectAll,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isMultiSelectMode) "لغو انتخاب" else "انتخاب",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { showDeleteAllConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_delete_all_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "حذف همه",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
            }

        // Duplicate Detection Suggestion Banner (hidden when no duplicates or while searching with IME)
        if (uiState.duplicateGroups.isNotEmpty() && !isSearchActive) {
            val warningTone = cloudTokens.contractSpectrum.warning
            CloudSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("vault_duplicate_banner"),
                cornerRadius = 20.dp,
                elevation = 8.dp,
                accentBorderColor = warningTone.borderColor
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = warningTone.containerColor,
                        border = BorderStroke(0.8.dp, warningTone.borderColor)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "هشدار موارد تکراری",
                            tint = warningTone.indicatorColor,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${VaultEntryCodec.toPersianDigits(uiState.duplicateGroups.size)} گروه احتمالی تکراری شناسایی شد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "برای بررسی و ادغام انتخابی کلیک کنید",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    CloudPillButton(
                        text = "بررسی",
                        icon = Icons.AutoMirrored.Rounded.CallMerge,
                        containerColor = accent,
                        isCompact = true,
                        onClick = { showDuplicateReviewSheet = true },
                        modifier = Modifier.testTag("vault_review_duplicates_btn")
                    )
                }
            }
        }

        // Multi-Select Action Bar
        AnimatedVisibility(visible = uiState.isMultiSelectMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${uiState.selectedEntryIds.size} مورد انتخاب شد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        TextButton(
                            onClick = onCancelSelection,
                            modifier = Modifier.testTag("vault_clear_selection_btn")
                        ) {
                            Text("لغو انتخاب")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSelectAllEntries,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_select_all_btn")
                        ) {
                            Text("انتخاب همه")
                        }

                        OutlinedButton(
                            onClick = { showDeleteSelectedConfirm = true },
                            enabled = uiState.selectedEntryIds.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (uiState.selectedEntryIds.isNotEmpty()) 0.6f else 0.2f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_delete_selected_btn")
                        ) {
                            Icon(imageVector = Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "حذف انتخاب‌شده‌ها (${uiState.selectedEntryIds.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    AnimatedVisibility(visible = uiState.selectedEntryIds.size >= 2 && onMergeSelected != null) {
                        CloudPillButton(
                            text = "ادغام (${uiState.selectedEntryIds.size})",
                            icon = Icons.Rounded.CallMerge,
                            containerColor = accent,
                            isCompact = true,
                            onClick = { showMergeDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_merge_selected_btn")
                        )
                    }
                }
            }
        }

        // Clipboard 30s Auto-Clear Countdown Banner
        AnimatedVisibility(visible = uiState.clipboardClearRemainingSec > 0) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "رمز «${uiState.clipboardCopiedTitle}» کپی شد • پاک‌سازی خودکار کلیپ‌بورد تا ${uiState.clipboardClearRemainingSec} ثانیه",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    TextButton(
                        onClick = onClearClipboardNow,
                        modifier = Modifier.testTag("vault_clear_clipboard_now_btn")
                    ) {
                        Text("پاک‌کردن فوری")
                    }
                }
            }
        }

        // Instant Search Field (protected by BringIntoViewRequester & high-contrast Light/Dark styling)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .bringIntoViewRequester(searchBringIntoViewRequester)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "جستجو در عنوان، IP/آدرس، نام کاربری یا دسته...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = if (isSearchFocused) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_search_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp,
                    textDirection = TextDirection.Content
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { focusManager.clearFocus() },
                    onDone = { focusManager.clearFocus() }
                ),
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = accent,
                    focusedContainerColor = cloudTokens.cloudSurface,
                    unfocusedContainerColor = cloudTokens.cloudSurface,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    focusedLeadingIconColor = accent,
                    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .shadow(
                        elevation = if (isSearchFocused) 8.dp else 4.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = if (isSearchFocused) accent.copy(alpha = 0.25f) else cloudTokens.cloudShadow,
                        spotColor = if (isSearchFocused) accent.copy(alpha = 0.30f) else cloudTokens.cloudShadow
                    )
                    .onFocusChanged { focusState ->
                        isSearchFocused = focusState.isFocused
                        if (focusState.isFocused) {
                            coroutineScope.launch {
                                searchBringIntoViewRequester.bringIntoView()
                            }
                        }
                    }
                    .testTag("vault_search_input")
            )
        }

        // Category Filter Chips
        if (showCategoryChips) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultFilterChip(
                    label = "همه (${uiState.entries.size})",
                    selected = uiState.selectedCategory.isBlank(),
                    accent = accent,
                    onClick = { if (uiState.selectedCategory.isNotBlank()) onSelectCategory(uiState.selectedCategory) }
                )
                uiState.availableCategories.forEach { cat ->
                    VaultFilterChip(
                        label = cat,
                        selected = uiState.selectedCategory.equals(cat, ignoreCase = true),
                        accent = accent,
                        onClick = { onSelectCategory(cat) }
                    )
                }
            }
        }

        // Entries List / Empty State
        if (displayed.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = if (isSearchActive) 12.dp else 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CloudSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    elevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (uiState.entries.isEmpty()) {
                                "خزانه حساب‌ها خالی است"
                            } else {
                                "موردی مطابق جستجو یافت نشد"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (uiState.entries.isEmpty()) {
                                "می‌توانید حساب جدید اضافه کنید یا فایل‌های JSON و CSV (اکسل/مرورگر) را یک‌جا وارد نمایید."
                            } else {
                                "عبارت جستجو یا فیلتر دسته‌بندی را تغییر دهید."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.entries.isEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CloudPillButton(
                                    text = "افزودن حساب",
                                    icon = Icons.Rounded.Add,
                                    containerColor = accent,
                                    onClick = onAddEntry,
                                    isCompact = true
                                )
                                CloudPillButton(
                                    text = "ورود JSON / CSV",
                                    icon = Icons.Rounded.UploadFile,
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    onClick = onOpenImportSheet,
                                    isCompact = true
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("vault_entries_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = if (isSearchActive || uiState.isMultiSelectMode) 16.dp else 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(displayed, key = { it.id }) { entry ->
                    VaultEntryCard(
                        entry = entry,
                        revealedPlainPassword = uiState.revealedPasswords[entry.id],
                        revealedPairPasswords = uiState.revealedPairPasswords[entry.id].orEmpty(),
                        accent = accent,
                        isMultiSelectMode = uiState.isMultiSelectMode,
                        isSelected = uiState.selectedEntryIds.contains(entry.id),
                        onToggleSelect = { onToggleSelectEntry(entry.id) },
                        onLongPress = { onStartMultiSelectWithEntry(entry.id) },
                        onCopyIp = { ip -> onCopyIp(entry, ip) },
                        onToggleRevealPair = { pairIdx -> onToggleRevealPairPassword(entry, pairIdx) },
                        onCopyPairUsername = { username -> onCopyPairUsername(entry, username) },
                        onCopyPairPassword = { pairIdx -> onCopyPairPassword(entry, pairIdx) },
                        onOpenPhoto = { photo -> previewPhotoTarget = entry to photo },
                        onEdit = { onEditEntry(entry) },
                        onDelete = { deleteTarget = entry }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun VaultLockedGate(
    authErrorMessage: String?,
    needsDeviceLockSetup: Boolean,
    entriesCount: Int,
    accent: Color,
    onRequestUnlock: () -> Unit,
    onOpenDeviceSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        CloudSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 30.dp,
            elevation = 14.dp,
            accentBorderColor = accent.copy(alpha = 0.45f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(86.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = LocalCloudTokens.current.cloudSurfaceElevated,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .size(80.dp)
                            .testTag("vault_locked_brand_logo")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_it_toolkit_brand),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = accent,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = "قفل بیومتریک خزانه",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "خزانه حساب‌ها قفل است",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "برای محافظت از رمزهای عبور ($entriesCount حساب ذخیره‌شده)، دسترسی به این بخش با اثر انگشت یا قفل دستگاه و رمزنگاری Keystore انجام می‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!authErrorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                CloudPillButton(
                    text = "باز کردن قفل خزانه",
                    icon = Icons.Rounded.LockOpen,
                    containerColor = accent,
                    onClick = onRequestUnlock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_unlock_btn")
                )

                if (needsDeviceLockSetup) {
                    OutlinedButton(
                        onClick = onOpenDeviceSecuritySettings,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تنظیم قفل صفحه در گوشی")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultEntryCard(
    entry: VaultEntryEntity,
    revealedPlainPassword: String?,
    revealedPairPasswords: Map<Int, String>,
    accent: Color,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onCopyIp: (String) -> Unit,
    onToggleRevealPair: (Int) -> Unit,
    onCopyPairUsername: (String) -> Unit,
    onCopyPairPassword: (Int) -> Unit,
    onOpenPhoto: (VaultPhotoAttachment) -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val dateLabel = remember(entry.updatedAt) {
        SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(entry.updatedAt))
    }
    val ips = remember(entry.id, entry.host, entry.ipsJson) {
        VaultEntryCodec.extractIps(entry)
    }
    val credentialMetas = remember(entry.id, entry.username, entry.encryptedPassword, entry.credentialsMetaJson) {
        VaultEntryCodec.extractCredentialMetas(entry)
    }
    val photoAttachments = remember(entry.id, entry.attachmentsJson) {
        VaultPhotoAttachmentCodec.extractAttachments(entry)
    }

    CloudSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = {
                    if (isMultiSelectMode) {
                        onToggleSelect()
                    }
                },
                onLongClick = onLongPress
            )
            .testTag("vault_card_${entry.id}"),
        cornerRadius = 24.dp,
        elevation = if (isSelected) 12.dp else 8.dp,
        accentBorderColor = if (isSelected) accent else accent.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Title + Category Badge + Checkbox/Edit/Delete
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
                    if (isMultiSelectMode) {
                        androidx.compose.material3.Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelect() },
                            modifier = Modifier.testTag("vault_checkbox_${entry.id}")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (entry.category.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.14f),
                                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = entry.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (!isMultiSelectMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_edit_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "ویرایش حساب",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_delete_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف حساب",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // IP / Host Section (supports single or multiple IPs with individual quick copy)
            if (ips.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ips.forEachIndexed { ipIndex, ipValue ->
                            if (ipIndex > 0) {
                                HorizontalDivider(
                                    thickness = 0.6.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                                )
                            }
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
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Dns,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "IP",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = ipValue,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            textDirection = TextDirection.Ltr
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                IconButton(
                                    onClick = { onCopyIp(ipValue) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vault_copy_ip_${entry.id}_$ipIndex")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "کپی IP",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Side-by-Side Credential Pairs (User on Right / Pass on Left in RTL)
            if (credentialMetas.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    credentialMetas.forEachIndexed { pairIndex, meta ->
                        val resolvedPlain = revealedPairPasswords[pairIndex]
                            ?: if (pairIndex == 0) revealedPlainPassword else null
                        val isRevealed = resolvedPlain != null

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(0.8.dp, accent.copy(alpha = 0.24f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                // First child -> RIGHT side in RTL: User
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("vault_user_pane_${entry.id}_$pairIndex"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "User",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { onCopyPairUsername(meta.username) },
                                            enabled = meta.username.isNotBlank(),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("vault_copy_user_${entry.id}_$pairIndex")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "کپی نام کاربری",
                                                tint = if (meta.username.isNotBlank()) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = meta.username.ifBlank { "بدون نام کاربری" },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (meta.username.isNotBlank()) FontFamily.Monospace else FontFamily.Default,
                                            textDirection = if (meta.username.isNotBlank()) TextDirection.Ltr else TextDirection.Rtl
                                        ),
                                        color = if (meta.username.isNotBlank()) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                                )

                                // Second child -> LEFT side in RTL: Pass
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("vault_pass_pane_${entry.id}_$pairIndex"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Key,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Pass",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = accent
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onToggleRevealPair(pairIndex) },
                                                enabled = meta.hasPassword,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("vault_reveal_${entry.id}_$pairIndex")
                                            ) {
                                                Icon(
                                                    imageVector = if (isRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = if (isRevealed) "مخفی کردن رمز" else "نمایش موقت رمز",
                                                    tint = if (meta.hasPassword) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onCopyPairPassword(pairIndex) },
                                                enabled = meta.hasPassword,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("vault_copy_pwd_${entry.id}_$pairIndex")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "کپی رمز عبور (پاک‌سازی ۳۰ ثانیه)",
                                                    tint = if (meta.hasPassword) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = when {
                                            !meta.hasPassword -> "بدون رمز"
                                            isRevealed -> resolvedPlain.orEmpty()
                                            else -> "••••••••"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (meta.hasPassword) FontFamily.Monospace else FontFamily.Default,
                                            textDirection = if (meta.hasPassword) TextDirection.Ltr else TextDirection.Rtl
                                        ),
                                        fontWeight = FontWeight.Medium,
                                        color = if (!meta.hasPassword) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (entry.notes.isNotBlank()) {
                Text(
                    text = entry.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (photoAttachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "پیوست‌ها (${VaultEntryCodec.toPersianDigits(photoAttachments.size)})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        photoAttachments.forEach { attachment ->
                            val resolvedFile = remember(attachment.id, attachment.fileName) {
                                VaultPhotoStorage.resolvePhotoFile(context, attachment)
                            }
                            val exists = remember(resolvedFile) {
                                resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L
                            }
                            if (attachment.isImage) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(0.9.dp, accent.copy(alpha = 0.32f)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .size(width = 96.dp, height = 74.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenPhoto(attachment) }
                                        .testTag("vault_card_photo_${entry.id}_${attachment.id}")
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (exists && resolvedFile != null) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(resolvedFile)
                                                    .size(256)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = attachment.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.BrokenImage,
                                                contentDescription = "تصویر یافت نشد",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.52f),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                                .size(22.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ZoomIn,
                                                    contentDescription = "مشاهده تصویر",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = accent.copy(alpha = 0.08f),
                                    border = BorderStroke(0.9.dp, accent.copy(alpha = 0.32f)),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .height(74.dp)
                                        .width(156.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenPhoto(attachment) }
                                        .testTag("vault_card_photo_${entry.id}_${attachment.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                attachment.isPdf -> Icons.Rounded.PictureAsPdf
                                                attachment.isTextPreviewable -> Icons.Rounded.Description
                                                else -> Icons.Rounded.AttachFile
                                            },
                                            contentDescription = attachment.typeBadgeFa,
                                            tint = if (exists) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = attachment.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${attachment.typeBadgeFa} • ${VaultPhotoStorage.formatFileSize(attachment.sizeBytes)}",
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
                    }
                }
            }

            Text(
                text = "آخرین ویرایش: $dateLabel",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
private fun VaultFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val selectedTextColor = if (cloudTokens.isDark) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) accent else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

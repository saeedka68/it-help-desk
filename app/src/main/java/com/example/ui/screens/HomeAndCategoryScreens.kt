package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AttachmentEntity
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandDraftDto
import com.example.data.local.CommandItemEntity
import com.example.ui.CategoryWithCount
import com.example.ui.HomeFilter
import com.example.ui.MainUiState
import com.example.ui.components.CloudCategoryButton
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.components.CommandCard
import com.example.ui.components.iconForCategoryKey
import com.example.ui.theme.LocalCloudTokens

@Composable
fun HomeScreen(
    uiState: MainUiState,
    latestCommandDraft: CommandDraftDto? = null,
    onRestoreCommandDraft: (CommandDraftDto) -> Unit = {},
    onDismissCommandDraft: (String) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (HomeFilter) -> Unit,
    onCategoryClick: (String) -> Unit,
    onOpenOnlineUpdate: () -> Unit,
    onOpenAddCommand: () -> Unit,
    onOpenAddCategory: () -> Unit,
    onDeleteCategory: (CommandCategoryEntity) -> Unit = {},
    onCopyCommand: (CommandItemEntity) -> Unit,
    onShareCommand: (CommandItemEntity) -> Unit,
    onToggleFavorite: (CommandItemEntity) -> Unit,
    onEditCommand: (CommandItemEntity) -> Unit,
    onDeleteCommand: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit = {},
    onViewAttachment: (AttachmentEntity) -> Unit = {},
    onDeleteAttachment: (AttachmentEntity) -> Unit = {},
    onAddNoteForCommand: (CommandItemEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val categoryTitleById = remember(uiState.allCategoriesRaw) {
        uiState.allCategoriesRaw.associate { it.id to it.titleFa }
    }
    val focusManager = LocalFocusManager.current

    val isSearching = uiState.searchQuery.isNotBlank()
    val showingFilteredCommands = isSearching || uiState.selectedFilter != HomeFilter.ALL_CATEGORIES
    val displayedCommands = when {
        isSearching -> uiState.searchResults
        uiState.selectedFilter == HomeFilter.FAVORITES -> uiState.favoriteCommands
        uiState.selectedFilter == HomeFilter.RECENT -> uiState.recentCommands
        uiState.selectedFilter == HomeFilter.CUSTOM -> uiState.customCommands
        else -> emptyList()
    }

    BackHandler(enabled = showingFilteredCommands) {
        if (isSearching) {
            onSearchQueryChange("")
            focusManager.clearFocus()
        } else {
            onSelectFilter(HomeFilter.ALL_CATEGORIES)
        }
    }

    var showAboutDialog by remember { mutableStateOf(false) }
    var deleteCategoryTarget by remember { mutableStateOf<CategoryWithCount?>(null) }

    deleteCategoryTarget?.let { target ->
        DeleteCategoryConfirmDialog(
            category = target.category,
            commandCount = target.commandCount,
            onConfirm = {
                deleteCategoryTarget = null
                onDeleteCategory(target.category)
            },
            onDismiss = { deleteCategoryTarget = null }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            icon = {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = LocalCloudTokens.current.cloudSurfaceElevated,
                    shadowElevation = 6.dp,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier.size(76.dp)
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
            },
            title = {
                Text(
                    text = "درباره نرم افزار",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "IT Toolkit",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "نسخه برنامه: ${BuildConfig.VERSION_NAME} (کد ${BuildConfig.VERSION_CODE}) • کاتالوگ: ${uiState.settings.catalogVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "تهیه شده توسط",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "saeed karimi",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("بستن")
                }
            }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 900.dp -> 3
            maxWidth >= 520.dp -> 2
            else -> 1
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Search + Cloud Filter Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Persian Title + About + Quick Update Cloud Badge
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
                        Image(
                            painter = painterResource(id = R.drawable.logo_it_toolkit_icon),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .shadow(6.dp, RoundedCornerShape(14.dp))
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Column {
                            Text(
                                text = "IT Toolkit",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "جعبه ابزار تعاملی IT • نسخه کاتالوگ ${uiState.settings.catalogVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { showAboutDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("top_about_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.cd_about),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        CloudPillButton(
                            text = "آپدیت",
                            icon = Icons.Rounded.CloudSync,
                            isCompact = true,
                            onClick = onOpenOnlineUpdate,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shadowTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("top_online_update_btn")
                        )
                    }
                }

                // Cloud Search Field
                CloudSurfaceCard(
                    cornerRadius = 24.dp,
                    elevation = 8.dp
                ) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = "جستجوی بلادرنگ بر اساس نام دستور، کاربرد یا کد...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            AnimatedVisibility(
                                visible = uiState.searchQuery.isNotEmpty(),
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                IconButton(
                                    onClick = {
                                        onSearchQueryChange("")
                                        focusManager.clearFocus()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_search_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { focusManager.clearFocus() }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_commands_input")
                    )
                }

                // Interactive Cloud Filter Pills (also keeps scope active during search)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudFilterChip(
                        label = "همه دسته‌ها (${uiState.categories.size})",
                        icon = Icons.Rounded.Cloud,
                        selected = uiState.selectedFilter == HomeFilter.ALL_CATEGORIES,
                        onClick = {
                            onSearchQueryChange("")
                            onSelectFilter(HomeFilter.ALL_CATEGORIES)
                        },
                        testTag = "filter_all_categories"
                    )
                    CloudFilterChip(
                        label = "علاقه‌مندی‌ها (${uiState.favoriteCommands.size})",
                        icon = Icons.Rounded.Star,
                        selected = uiState.selectedFilter == HomeFilter.FAVORITES,
                        onClick = { onSelectFilter(HomeFilter.FAVORITES) },
                        testTag = "filter_favorites"
                    )
                    CloudFilterChip(
                        label = "اخیراً کپی‌شده (${uiState.recentCommands.size})",
                        icon = Icons.Rounded.History,
                        selected = uiState.selectedFilter == HomeFilter.RECENT,
                        onClick = { onSelectFilter(HomeFilter.RECENT) },
                        testTag = "filter_recent"
                    )
                    CloudFilterChip(
                        label = "سفارشی‌ها (${uiState.customCommands.size})",
                        icon = Icons.Rounded.Tune,
                        selected = uiState.selectedFilter == HomeFilter.CUSTOM,
                        onClick = { onSelectFilter(HomeFilter.CUSTOM) },
                        testTag = "filter_custom"
                    )
                }

                // Live Search Results Status Bar
                AnimatedVisibility(visible = isSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "نتیجه جستجو: ${displayedCommands.size} دستور یافت شد",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("search_results_count")
                        )
                        TextButton(
                            onClick = {
                                onSearchQueryChange("")
                                focusManager.clearFocus()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("نمایش منوی دسته‌ها")
                        }
                    }
                }
            }

            if (!showingFilteredCommands) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Optional Auto-Draft recovery banner
                    latestCommandDraft?.let { draft ->
                        item(span = { GridItemSpan(columns) }) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("commands_banner_draft_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "پیش‌نویس ذخیره‌نشده دستور",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val snippet = draft.titleFa.ifBlank { draft.command }.trim()
                                        if (snippet.isNotEmpty()) {
                                            Text(
                                                text = snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { onRestoreCommandDraft(draft) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("commands_banner_restore_draft")
                                    ) {
                                        Text("ادامه و بازیابی", fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(
                                        onClick = { onDismissCommandDraft(draft.targetKey) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "حذف پیش‌نویس"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Hero Info & Quick Actions Banner
                    item(span = { GridItemSpan(columns) }) {
                        HeroMenuBanner(
                            totalCategories = uiState.categories.size,
                            totalCommands = uiState.allCommands.size,
                            onAddCommand = onOpenAddCommand,
                            onAddCategory = onOpenAddCategory
                        )
                    }

                    // Cloud Category Buttons
                    if (uiState.categories.isEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            CloudSurfaceCard(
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
                                        imageVector = Icons.Rounded.Cloud,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = "هیچ دسته‌بندی در کاتالوگ باقی نمانده است",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "می‌توانید دسته‌بندی جدیدی بسازید یا از بخش تنظیمات کاتالوگ پیش‌فرض را بازیابی کنید.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CloudPillButton(
                                        text = "ایجاد دسته‌بندی جدید",
                                        icon = Icons.Rounded.CreateNewFolder,
                                        isCompact = true,
                                        onClick = onOpenAddCategory
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = uiState.categories,
                            key = { _, item -> item.category.id }
                        ) { index, item ->
                            CloudCategoryButton(
                                category = item.category,
                                commandCount = item.commandCount,
                                orderBadge = index + 1,
                                onClick = { onCategoryClick(item.category.id) },
                                onDeleteClick = { deleteCategoryTarget = item },
                                modifier = Modifier.testTag("category_cloud_btn_${item.category.id}")
                            )
                        }
                    }
                }
            } else {
                if (displayedCommands.isEmpty()) {
                    EmptyCommandsPlaceholder(
                        isSearch = isSearching,
                        onAddCommand = onOpenAddCommand
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = displayedCommands,
                            key = { it.id }
                        ) { cmd ->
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
    }
}

@Composable
private fun HeroMenuBanner(
    totalCategories: Int,
    totalCommands: Int,
    onAddCommand: () -> Unit,
    onAddCategory: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    CloudSurfaceCard(
        cornerRadius = 28.dp,
        elevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "منوی ابری دستورات و ابزارهای IT",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$totalCategories دسته‌بندی فعال • $totalCommands دستور آماده کپی و سفارشی‌سازی",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }

            // Admin note pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cloudTokens.adminBadgeBg,
                border = BorderStroke(0.8.dp, cloudTokens.adminBadgeText.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = cloudTokens.adminBadgeText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "نکته: برای اجرای دستورات سیستمی با دسترسی کامل، محیط اجرایی (CMD، PowerShell یا ترمینال) را با دسترسی مدیر (Run as Administrator / sudo) باز کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cloudTokens.adminBadgeText
                    )
                }
            }

            // Quick Expandability Cloud Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CloudPillButton(
                    text = "افزودن دستور جدید",
                    icon = Icons.Rounded.Add,
                    isCompact = true,
                    onClick = onAddCommand,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_add_command_btn")
                )
                CloudPillButton(
                    text = "دسته‌بندی جدید",
                    icon = Icons.Rounded.CreateNewFolder,
                    isCompact = true,
                    onClick = onAddCategory,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shadowTint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_add_category_btn")
                )
            }
        }
    }
}

@Composable
private fun CloudFilterChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        shadowElevation = if (selected) 6.dp else 2.dp,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.6f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg
            )
        }
    }
}

@Composable
fun CategoryDetailScreen(
    category: CommandCategoryEntity?,
    commands: List<CommandItemEntity>,
    attachmentsByCommandId: Map<String, List<AttachmentEntity>> = emptyMap(),
    onBack: () -> Unit,
    onAddCommandInCategory: (String) -> Unit,
    onDeleteCategory: (CommandCategoryEntity) -> Unit,
    onCopyCommand: (CommandItemEntity) -> Unit,
    onShareCommand: (CommandItemEntity) -> Unit,
    onToggleFavorite: (CommandItemEntity) -> Unit,
    onEditCommand: (CommandItemEntity) -> Unit,
    onDeleteCommand: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit = {},
    onViewAttachment: (AttachmentEntity) -> Unit = {},
    onDeleteAttachment: (AttachmentEntity) -> Unit = {},
    highlightedCommandId: String? = null,
    onAddNoteForCommand: (CommandItemEntity) -> Unit = {},
    onAddNoteForCategory: (CommandCategoryEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val cloudTokens = LocalCloudTokens.current
    val listState = rememberLazyListState()

    LaunchedEffect(highlightedCommandId, commands) {
        if (!highlightedCommandId.isNullOrBlank()) {
            val idx = commands.indexOfFirst { it.id == highlightedCommandId }
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
            }
        }
    }

    if (category == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("دسته‌بندی مورد نظر یافت نشد.")
            Spacer(modifier = Modifier.height(12.dp))
            CloudPillButton(text = "بازگشت به منو", onClick = onBack)
        }
        return
    }

    val accent = Color(category.accentHex)

    if (showDeleteConfirm) {
        DeleteCategoryConfirmDialog(
            category = category,
            commandCount = commands.size,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteCategory(category)
                onBack()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Cloud Category Header
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 28.dp,
            elevation = 10.dp,
            accentBorderColor = accent.copy(alpha = 0.35f)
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
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .testTag("category_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconForCategoryKey(category.iconKey),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column {
                            Text(
                                text = category.titleFa,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${commands.size} دستور در این بخش",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                        }
                    }

                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("category_detail_delete_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                if (category.subtitleFa.isNotBlank()) {
                    Text(
                        text = category.subtitleFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudPillButton(
                        text = "افزودن دستور جدید",
                        icon = Icons.Rounded.Add,
                        isCompact = true,
                        containerColor = accent,
                        onClick = { onAddCommandInCategory(category.id) },
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("add_command_in_category_btn")
                    )
                    CloudPillButton(
                        text = "یادداشت بخش",
                        icon = Icons.Rounded.StickyNote2,
                        isCompact = true,
                        containerColor = cloudTokens.navNotesAccent,
                        contentColor = Color.White,
                        onClick = { onAddNoteForCategory(category) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_note_for_category_btn")
                    )
                }
            }
        }

        if (commands.isEmpty()) {
            EmptyCommandsPlaceholder(
                isSearch = false,
                onAddCommand = { onAddCommandInCategory(category.id) }
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = commands,
                    key = { it.id }
                ) { cmd ->
                    CommandCard(
                        item = cmd,
                        categoryTitle = null,
                        attachments = attachmentsByCommandId[cmd.id].orEmpty(),
                        onCopy = onCopyCommand,
                        onShare = onShareCommand,
                        onToggleFavorite = onToggleFavorite,
                        onEdit = onEditCommand,
                        onCustomizeParams = onCustomizeParams,
                        onAttachMedia = onAttachMedia,
                        onViewAttachment = onViewAttachment,
                        onDeleteAttachment = onDeleteAttachment,
                        onDelete = onDeleteCommand,
                        onAddNote = onAddNoteForCommand,
                        isHighlighted = cmd.id == highlightedCommandId
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyCommandsPlaceholder(
    isSearch: Boolean,
    onAddCommand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (isSearch) Icons.Rounded.SearchOff else Icons.Rounded.Cloud,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isSearch) "دستوری با این عبارت یافت نشد" else "هنوز دستوری در این بخش ثبت نشده است",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isSearch) {
                "عبارت دیگری امتحان کنید یا دستور دلخواه خود را به برنامه اضافه نمایید."
            } else {
                "می‌توانید با دکمه زیر دستورات و اسکریپت‌های جدیدی با محیط اجرای دلخواه به این بخش اضافه کنید."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(18.dp))
        CloudPillButton(
            text = "افزودن دستور جدید",
            icon = Icons.Rounded.Add,
            onClick = onAddCommand
        )
    }
}

@Composable
private fun DeleteCategoryConfirmDialog(
    category: CommandCategoryEntity,
    commandCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val warningBody = buildString {
        if (commandCount > 0) {
            append("هشدار: این دسته‌بندی دارای $commandCount دستور است. با حذف «${category.titleFa}»، تمام دستورات داخل آن نیز حذف خواهند شد.")
        } else {
            append("آیا مطمئن هستید که می‌خواهید دسته‌بندی «${category.titleFa}» را حذف کنید؟")
        }
        if (!category.isCustom) {
            append("\n\nاین بخش جزو دسته‌بندی‌های پیش‌فرض برنامه است.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = if (category.isCustom) "حذف دسته‌بندی سفارشی" else "حذف دسته‌بندی کاتالوگ"
            )
        },
        text = { Text(text = warningBody) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_delete_category_btn")
            ) {
                Text("حذف دسته‌بندی", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_delete_category_btn")
            ) {
                Text("انصراف")
            }
        }
    )
}

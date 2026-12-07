package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.CommandItemEntity
import com.example.data.local.NavigationDisplayMode
import com.example.data.local.NoteEntity
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.ProjectTaskCalculator
import com.example.data.local.ProjectTaskEntity
import com.example.data.local.TodayDateBadgeInfo
import com.example.ui.components.DeveloperTelegramChip
import com.example.ui.components.HubSectionCard
import com.example.ui.components.rememberPressScaleState
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.Soft3DSectionStyle
import com.example.ui.theme.ThemeMode

private data class HubTileItem(
    val route: String,
    val titleFa: String,
    val subtitleFa: String,
    val badgeFa: String,
    val icon: ImageVector,
    val style: Soft3DSectionStyle,
    val testTag: String
)

private data class HubGroup(
    val titleFa: String,
    val items: List<HubTileItem>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HubDashboardScreen(
    catalogVersion: String,
    themeMode: ThemeMode,
    onNavigateToSection: (String) -> Unit,
    onCycleThemeMode: () -> Unit,
    modifier: Modifier = Modifier,
    todayDateInfo: TodayDateBadgeInfo = PersianCalendarUtils.getTodayDateBadgeInfo(),
    onOpenChangelog: () -> Unit = {},
    compactCardDensity: Boolean = false,
    onOpenGlobalSearch: (() -> Unit)? = null,
    navigationDisplayMode: NavigationDisplayMode = NavigationDisplayMode.HOME_GRID,
    onChangeNavigationDisplayMode: ((NavigationDisplayMode) -> Unit)? = null,
    recentCommands: List<CommandItemEntity> = emptyList(),
    pinnedNotes: List<NoteEntity> = emptyList(),
    activeTasks: List<ProjectTaskEntity> = emptyList(),
    projectNamesById: Map<String, String> = emptyMap(),
    onOpenRecentCommand: (CommandItemEntity) -> Unit = {},
    onOpenPinnedNote: (NoteEntity) -> Unit = {},
    onOpenProjectTask: (ProjectTaskEntity) -> Unit = {}
) {
    val cloudTokens = LocalCloudTokens.current
    val vaultTitle = stringResource(R.string.vault_header_title)
    val layoutDirection = LocalLayoutDirection.current
    var showAboutDialog by remember { mutableStateOf(false) }
    var showNavModeDialog by remember { mutableStateOf(false) }
    var showRecentPinned by remember { mutableStateOf(true) }

    val themeIcon = when (themeMode) {
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.DARK -> Icons.Rounded.DarkMode
        ThemeMode.SYSTEM -> Icons.Rounded.Brightness6
    }
    val themeLabel = when (themeMode) {
        ThemeMode.LIGHT -> "حالت روشن"
        ThemeMode.DARK -> "حالت تیره"
        ThemeMode.SYSTEM -> "خودکار سیستم"
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            icon = {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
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
                        text = "نسخه برنامه: ${BuildConfig.VERSION_NAME} (کد ${BuildConfig.VERSION_CODE}) • کاتالوگ: $catalogVersion",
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
                    DeveloperTelegramChip(
                        testTag = "hub_developer_telegram_chip"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedCard(
                        onClick = {
                            showAboutDialog = false
                            onNavigateToSection("menu")
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("hub_about_comprehensive_catalog_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "کاتالوگ جامع",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "ورود سریع به دستورات، دسته‌بندی‌ها و مرجع راهنما",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "ورود به کاتالوگ جامع",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("بستن")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAboutDialog = false
                        onOpenChangelog()
                    },
                    modifier = Modifier.testTag("hub_about_changelog_btn")
                ) {
                    Text("تغییرات نسخه‌ها")
                }
            }
        )
    }

    if (showNavModeDialog && onChangeNavigationDisplayMode != null) {
        AlertDialog(
            onDismissRequest = { showNavModeDialog = false },
            title = {
                Text(
                    text = "نحوه نمایش منوها و ناوبری",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("hub_nav_mode_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NavigationDisplayMode.entries.forEach { mode ->
                        val isSelected = navigationDisplayMode == mode
                        OutlinedCard(
                            onClick = {
                                onChangeNavigationDisplayMode(mode)
                                showNavModeDialog = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                }
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 1.2.dp else 0.8.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("hub_nav_mode_option_${mode.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        onChangeNavigationDisplayMode(mode)
                                        showNavModeDialog = false
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.labelFa,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.descriptionFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showNavModeDialog = false },
                    modifier = Modifier.testTag("hub_nav_mode_dialog_close")
                ) {
                    Text("بستن")
                }
            }
        )
    }

    val groups = remember(cloudTokens, vaultTitle) {
        listOf(
            HubGroup(
                titleFa = "دانش فنی و دستورات",
                items = listOf(
                    HubTileItem(
                        route = "menu",
                        titleFa = "کاتالوگ دستورات",
                        subtitleFa = "مرجع دستورات شبکه، سرور و ویندوز با پارامتردار کردن سریع",
                        badgeFa = "کاتالوگ",
                        icon = Icons.Rounded.Terminal,
                        style = cloudTokens.menuStyle,
                        testTag = "hub_card_catalog"
                    ),
                    HubTileItem(
                        route = "notes",
                        titleFa = "دفترچه یادداشت",
                        subtitleFa = "یادداشت‌های فنی پین‌شده، پیگیری‌ها، برچسب‌ها و اتصال به دستورات",
                        badgeFa = "یادداشت‌ها",
                        icon = Icons.Rounded.StickyNote2,
                        style = cloudTokens.notesStyle,
                        testTag = "hub_card_notes"
                    ),
                    HubTileItem(
                        route = "favorites",
                        titleFa = "علاقه‌مندی و پیوست‌ها",
                        subtitleFa = "دسترسی سریع به دستورات منتخب، اخیر و فایل‌های پیوست",
                        badgeFa = "دسترسی سریع",
                        icon = Icons.Rounded.Star,
                        style = cloudTokens.favoritesStyle,
                        testTag = "hub_card_favorites"
                    ),
                    HubTileItem(
                        route = "utilities",
                        titleFa = "ابزارهای کاربردی",
                        subtitleFa = "ماشین‌حساب، تولید رمز، مبدل مبنا و تاریخ، مقایسه‌گر متن و مرجع پورت و خطا",
                        badgeFa = "۶ ابزار آفلاین",
                        icon = Icons.Rounded.Build,
                        style = cloudTokens.utilitiesStyle,
                        testTag = "hub_card_utilities"
                    )
                )
            ),
            HubGroup(
                titleFa = "شبکه و دسترسی از راه دور",
                items = listOf(
                    HubTileItem(
                        route = "ip_tools",
                        titleFa = "IP Tools",
                        subtitleFa = "IP عمومی، Ping، DNS، Traceroute، WHOIS، بلک‌لیست و Subnet",
                        badgeFa = "شبکه",
                        icon = Icons.Rounded.Lan,
                        style = cloudTokens.ipToolsStyle,
                        testTag = "hub_card_ip_tools"
                    ),
                    HubTileItem(
                        route = "ssh_rdp",
                        titleFa = "SSH و Remote Desktop",
                        subtitleFa = "اجرای دستور SSH با تایید کلید میزبان و راه‌اندازی RDP",
                        badgeFa = "ریموت",
                        icon = Icons.Rounded.SettingsRemote,
                        style = cloudTokens.remoteStyle,
                        testTag = "hub_card_ssh_rdp"
                    ),
                    HubTileItem(
                        route = "topology",
                        titleFa = "توپولوژی شبکه",
                        subtitleFa = "مدیریت نقشه‌های شبکه، دیاگرام‌ها و فایل‌های PDF با زوم چندلمسی",
                        badgeFa = "توپولوژی",
                        icon = Icons.Rounded.Hub,
                        style = cloudTokens.topologyStyle,
                        testTag = "hub_card_topology"
                    )
                )
            ),
            HubGroup(
                titleFa = "مدیریت، امنیت و تنظیمات",
                items = listOf(
                    HubTileItem(
                        route = "contracts",
                        titleFa = "قراردادها و تمدیدها",
                        subtitleFa = "اولویت‌بندی سررسیدهای شمسی، تمدید ۱ ساله و هشدار انقضا",
                        badgeFa = "تمدیدها",
                        icon = Icons.AutoMirrored.Rounded.EventNote,
                        style = cloudTokens.contractsStyle,
                        testTag = "hub_card_contracts"
                    ),
                    HubTileItem(
                        route = "checklists",
                        titleFa = "چک‌لیست‌ها و راهنماها",
                        subtitleFa = "گام‌به‌گام عیب‌یابی و راه‌اندازی با نوار پیشرفت و بازنشانی مراحل",
                        badgeFa = "Runbook",
                        icon = Icons.Rounded.FactCheck,
                        style = cloudTokens.checklistsStyle,
                        testTag = "hub_card_checklists"
                    ),
                    HubTileItem(
                        route = "projects",
                        titleFa = "مدیریت پروژه و وظایف",
                        subtitleFa = "پروژه‌ها، وظایف اولویت‌دار، زیرکارها و پایش پیشرفت آفلاین",
                        badgeFa = "آفلاین",
                        icon = Icons.Rounded.AssignmentTurnedIn,
                        style = cloudTokens.projectsStyle,
                        testTag = "hub_card_projects"
                    ),
                    HubTileItem(
                        route = "contacts",
                        titleFa = "ارتباط با پشتیبان‌ها",
                        subtitleFa = "شماره ISP، دیتاسنتر و تیم‌های داخلی با تماس و کپی یک‌لمسی",
                        badgeFa = "پشتیبان‌ها",
                        icon = Icons.Rounded.ContactPhone,
                        style = cloudTokens.contactsStyle,
                        testTag = "hub_card_contacts"
                    ),
                    HubTileItem(
                        route = "vault",
                        titleFa = vaultTitle,
                        subtitleFa = "نگهداری امن رمزها با Keystore و ورود بیومتریک",
                        badgeFa = "قفل امن",
                        icon = Icons.Rounded.Lock,
                        style = cloudTokens.vaultStyle,
                        testTag = "hub_card_vault"
                    ),
                    HubTileItem(
                        route = "manage",
                        titleFa = "تنظیمات و همگام‌سازی",
                        subtitleFa = "بکاپ کامل محلی، همگام‌سازی دوطرفه GitHub، بروزرسانی و تم",
                        badgeFa = "سیستم",
                        icon = Icons.Rounded.CloudSync,
                        style = cloudTokens.manageStyle,
                        testTag = "hub_card_manage"
                    )
                )
            )
        )
    }

    val topPinnedNotes = remember(pinnedNotes) { pinnedNotes.take(3) }
    val topRecentCommands = remember(recentCommands) { recentCommands.take(3) }
    val topActiveTasks = remember(activeTasks) { activeTasks.take(3) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .padding(start = 12.dp, end = 4.dp)
                            .size(40.dp)
                            .testTag("hub_brand_logo")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_it_toolkit_brand),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }
                },
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "IT Toolkit",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ابزارهای یکپارچه پشتیبانی و شبکه",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = onCycleThemeMode,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hub_theme_toggle_btn")
                    ) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = "تغییر تم ($themeLabel)"
                        )
                    }
                    IconButton(
                        onClick = { showAboutDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hub_about_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.cd_about),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { scaffoldPadding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 900.dp -> 3
                maxWidth >= 300.dp -> 2
                else -> 1
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hub_dashboard_grid"),
                contentPadding = PaddingValues(
                    start = 16.dp + scaffoldPadding.calculateStartPadding(layoutDirection),
                    end = 16.dp + scaffoldPadding.calculateEndPadding(layoutDirection),
                    top = scaffoldPadding.calculateTopPadding() + if (compactCardDensity) 8.dp else 12.dp,
                    bottom = scaffoldPadding.calculateBottomPadding() + 84.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(if (compactCardDensity) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactCardDensity) 10.dp else 12.dp)
            ) {
                item(
                    span = { GridItemSpan(maxLineSpan) },
                    key = "_summary_card",
                    contentType = { "summary_card" }
                ) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            .testTag("hub_summary_card")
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
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "صفحه مرکزی IT Toolkit",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "نسخه ${BuildConfig.VERSION_NAME} • کاتالوگ $catalogVersion",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                            ) {
                                AssistChip(
                                    onClick = {},
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = "تاریخ امروز",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(AssistChipDefaults.IconSize)
                                        )
                                    },
                                    label = {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                                        ) {
                                            Text(
                                                text = "${todayDateInfo.weekdayFa} • ${todayDateInfo.jalaliDateFa}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.testTag("hub_today_jalali_text")
                                            )
                                            Text(
                                                text = "|",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = todayDateInfo.gregorianDateIso,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.testTag("hub_today_gregorian_text")
                                                )
                                            }
                                        }
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    border = BorderStroke(
                                        0.8.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_today_date_badge")
                                )

                                if (onChangeNavigationDisplayMode != null) {
                                    val navModeInteraction = remember { MutableInteractionSource() }
                                    val navModeScale = rememberPressScaleState(navModeInteraction)
                                    AssistChip(
                                        onClick = { showNavModeDialog = true },
                                        interactionSource = navModeInteraction,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "تغییر نحوه نمایش منوها",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(AssistChipDefaults.IconSize)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = "ناوبری: ${navigationDisplayMode.labelFa}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        border = BorderStroke(
                                            0.8.dp,
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .graphicsLayer {
                                                val s = navModeScale.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                            .testTag("hub_nav_mode_btn")
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = onOpenGlobalSearch != null,
                                enter = fadeIn(animationSpec = tween(200)),
                                exit = fadeOut(animationSpec = tween(150))
                            ) {
                                val searchInteraction = remember { MutableInteractionSource() }
                                val searchScale = rememberPressScaleState(searchInteraction)
                                FilledTonalButton(
                                    onClick = { onOpenGlobalSearch?.invoke() },
                                    interactionSource = searchInteraction,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .graphicsLayer {
                                            val s = searchScale.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .testTag("hub_global_search_trigger")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = "جستجوی سراسری",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "جستجوی سراسری در دستورات، یادداشت‌ها، ارتباط با پشتیبان‌ها و Password Manager...",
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

                item(
                    span = { GridItemSpan(maxLineSpan) },
                    key = "_recent_pinned",
                    contentType = { "recent_pinned_card" }
                ) {
                    OutlinedCard(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            .testTag("hub_recent_pinned_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "موارد پین‌شده و اخیر",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { showRecentPinned = !showRecentPinned },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_recent_pinned_toggle")
                                ) {
                                    Text(
                                        text = if (showRecentPinned) "بستن" else "نمایش",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = if (showRecentPinned) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (showRecentPinned) "بستن بخش پین‌شده و اخیر" else "نمایش بخش پین‌شده و اخیر",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = !showRecentPinned,
                                enter = fadeIn(animationSpec = tween(200)),
                                exit = fadeOut(animationSpec = tween(150))
                            ) {
                                Text(
                                    text = "${topPinnedNotes.size} یادداشت پین‌شده • ${topRecentCommands.size} دستور اخیر • ${topActiveTasks.size} وظیفه فعال",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("hub_recent_pinned_collapsed_status")
                                )
                            }

                            AnimatedVisibility(
                                visible = showRecentPinned,
                                enter = fadeIn(animationSpec = tween(200)),
                                exit = fadeOut(animationSpec = tween(150))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnimatedVisibility(
                                        visible = topPinnedNotes.isEmpty() && topRecentCommands.isEmpty() && topActiveTasks.isEmpty(),
                                        enter = fadeIn(animationSpec = tween(200)),
                                        exit = fadeOut(animationSpec = tween(150))
                                    ) {
                                        Text(
                                            text = "هنوز مورد پین‌شده یا اخیر ثبت نشده است؛ دسترسی سریع به یادداشت‌ها و دستورات منتخب:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("hub_recent_pinned_empty_status")
                                        )
                                    }

                                    if (topPinnedNotes.isNotEmpty() || topRecentCommands.isNotEmpty() || topActiveTasks.isNotEmpty()) {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            topActiveTasks.forEach { task ->
                                                val taskInteraction = remember { MutableInteractionSource() }
                                                val taskScale = rememberPressScaleState(taskInteraction)
                                                val isOverdue = ProjectTaskCalculator.isTaskOverdue(task)
                                                val isToday = ProjectTaskCalculator.isTaskDueToday(task)
                                                val projectPrefix = task.projectId?.let { projectNamesById[it] }
                                                val suffix = when {
                                                    isOverdue -> " (معوق)"
                                                    isToday -> " (امروز)"
                                                    projectPrefix != null -> " • $projectPrefix"
                                                    else -> ""
                                                }
                                                AssistChip(
                                                    onClick = { onOpenProjectTask(task) },
                                                    interactionSource = taskInteraction,
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.AssignmentTurnedIn,
                                                            contentDescription = null,
                                                            tint = when {
                                                                isOverdue -> MaterialTheme.colorScheme.error
                                                                isToday -> MaterialTheme.colorScheme.primary
                                                                else -> cloudTokens.navProjectsAccent
                                                            },
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = "${task.title}$suffix",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    colors = AssistChipDefaults.assistChipColors(
                                                        containerColor = if (isOverdue) {
                                                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                                        }
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .graphicsLayer {
                                                            val s = taskScale.value
                                                            scaleX = s
                                                            scaleY = s
                                                        }
                                                        .testTag("hub_active_task_${task.id}")
                                                )
                                            }
                                            topPinnedNotes.forEach { note ->
                                                val chipInteraction = remember { MutableInteractionSource() }
                                                val chipScale = rememberPressScaleState(chipInteraction)
                                                SuggestionChip(
                                                    onClick = { onOpenPinnedNote(note) },
                                                    interactionSource = chipInteraction,
                                                    icon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PushPin,
                                                            contentDescription = null,
                                                            tint = cloudTokens.notePinText,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = note.title.ifBlank { "یادداشت بدون عنوان" },
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .graphicsLayer {
                                                            val s = chipScale.value
                                                            scaleX = s
                                                            scaleY = s
                                                        }
                                                        .testTag("hub_pinned_note_${note.id}")
                                                )
                                            }
                                            topRecentCommands.forEach { cmd ->
                                                val cmdInteraction = remember { MutableInteractionSource() }
                                                val cmdScale = rememberPressScaleState(cmdInteraction)
                                                AssistChip(
                                                    onClick = { onOpenRecentCommand(cmd) },
                                                    interactionSource = cmdInteraction,
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.History,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = cmd.titleFa,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    colors = AssistChipDefaults.assistChipColors(
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .graphicsLayer {
                                                            val s = cmdScale.value
                                                            scaleX = s
                                                            scaleY = s
                                                        }
                                                        .testTag("hub_recent_cmd_${cmd.id}")
                                                )
                                            }
                                        }
                                    } else {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                                        ) {
                                            val notesBtnInteraction = remember { MutableInteractionSource() }
                                            val notesBtnScale = rememberPressScaleState(notesBtnInteraction)
                                            FilledTonalButton(
                                                onClick = { onNavigateToSection("notes") },
                                                interactionSource = notesBtnInteraction,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .graphicsLayer {
                                                        val s = notesBtnScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                                    .testTag("hub_quick_pinned_notes_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PushPin,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "یادداشت‌های پین‌شده",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }

                                            val favBtnInteraction = remember { MutableInteractionSource() }
                                            val favBtnScale = rememberPressScaleState(favBtnInteraction)
                                            FilledTonalButton(
                                                onClick = { onNavigateToSection("favorites") },
                                                interactionSource = favBtnInteraction,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .graphicsLayer {
                                                        val s = favBtnScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                                    .testTag("hub_quick_recent_favorites_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.History,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "دستورات اخیر و منتخب",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                groups.forEach { group ->
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "_header_${group.titleFa}",
                        contentType = { "section_header" }
                    ) {
                        Text(
                            text = group.titleFa,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp)
                        )
                    }

                    items(
                        items = group.items,
                        key = { it.route },
                        contentType = { "hub_section_tile" }
                    ) { tile ->
                        HubSectionCard(
                            titleFa = tile.titleFa,
                            subtitleFa = tile.subtitleFa,
                            icon = tile.icon,
                            style = tile.style,
                            badgeText = tile.badgeFa,
                            testTag = tile.testTag,
                            isCompact = compactCardDensity,
                            onClick = { onNavigateToSection(tile.route) }
                        )
                    }
                }
            }
        }
    }
}

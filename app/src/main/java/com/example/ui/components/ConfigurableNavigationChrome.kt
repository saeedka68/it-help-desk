package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.NavigationDisplayMode
import com.example.ui.theme.CloudThemeTokens
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.Soft3DSectionStyle

data class NavSectionMeta(
    val route: String,
    val shortTitleFa: String,
    val fullTitleFa: String,
    val icon: ImageVector,
    val style: Soft3DSectionStyle
)

@Composable
fun rememberAllAppSections(cloudTokens: CloudThemeTokens = LocalCloudTokens.current): List<NavSectionMeta> {
    val vaultTitle = stringResource(R.string.vault_header_title)
    return remember(cloudTokens, vaultTitle) {
        listOf(
            NavSectionMeta("hub", "خانه", "صفحه مرکزی", Icons.Rounded.Home, cloudTokens.menuStyle),
            NavSectionMeta("menu", "دستورات", "کاتالوگ دستورات", Icons.Rounded.Terminal, cloudTokens.menuStyle),
            NavSectionMeta("notes", "یادداشت", "دفترچه یادداشت", Icons.Rounded.StickyNote2, cloudTokens.notesStyle),
            NavSectionMeta("favorites", "منتخب", "علاقه‌مندی و پیوست‌ها", Icons.Rounded.Star, cloudTokens.favoritesStyle),
            NavSectionMeta("utilities", "ابزارها", "ابزارهای کاربردی", Icons.Rounded.Build, cloudTokens.utilitiesStyle),
            NavSectionMeta("ip_tools", "IP Tools", "IP Tools", Icons.Rounded.Lan, cloudTokens.ipToolsStyle),
            NavSectionMeta("ssh_rdp", "SSH/RDP", "SSH و Remote Desktop", Icons.Rounded.SettingsRemote, cloudTokens.remoteStyle),
            NavSectionMeta("topology", "توپولوژی", "توپولوژی شبکه", Icons.Rounded.Hub, cloudTokens.topologyStyle),
            NavSectionMeta("contracts", "قرارداد", "قراردادها و تمدیدها", Icons.AutoMirrored.Rounded.EventNote, cloudTokens.contractsStyle),
            NavSectionMeta("checklists", "چک‌لیست", "چک‌لیست‌ها و راهنماها", Icons.Rounded.FactCheck, cloudTokens.checklistsStyle),
            NavSectionMeta("contacts", "مخاطبین", "دفترچه تماس و پشتیبانی", Icons.Rounded.ContactPhone, cloudTokens.contactsStyle),
            NavSectionMeta("vault", vaultTitle, vaultTitle, Icons.Rounded.Lock, cloudTokens.vaultStyle),
            NavSectionMeta("manage", "تنظیمات", "تنظیمات و همگام‌سازی", Icons.Rounded.CloudSync, cloudTokens.manageStyle)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigurableTopNavigationChrome(
    navigationMode: NavigationDisplayMode,
    currentRoute: String?,
    onSelectRoute: (String) -> Unit,
    onBackToHub: () -> Unit,
    onOpenGlobalSearch: () -> Unit
) {
    if (currentRoute == "command_editor" || currentRoute == "note_editor") return

    val cloudTokens = LocalCloudTokens.current
    val sections = rememberAllAppSections(cloudTokens)
    val effectiveRoute = when {
        currentRoute.isNullOrBlank() -> "hub"
        currentRoute.startsWith("category_detail") -> "menu"
        else -> currentRoute
    }
    val activeSection = sections.find { it.route == effectiveRoute }

    var showQuickDrawerSheet by remember { mutableStateOf(false) }

    when (navigationMode) {
        NavigationDisplayMode.HOME_GRID, NavigationDisplayMode.COMPACT_BOTTOM_BAR -> {
            if (effectiveRoute != "hub" && activeSection != null) {
                HubReturnBar(
                    titleFa = activeSection.fullTitleFa,
                    icon = activeSection.icon,
                    style = activeSection.style,
                    onBackToHub = onBackToHub,
                    onOpenGlobalSearch = onOpenGlobalSearch
                )
            }
        }

        NavigationDisplayMode.TELEGRAM_TABS -> {
            val rowState = rememberLazyListState()
            val selectedIndex = sections.indexOfFirst { it.route == effectiveRoute }.coerceAtLeast(0)
            LaunchedEffect(selectedIndex) {
                rowState.animateScrollToItem(selectedIndex)
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("nav_telegram_tabs_bar"),
                    shape = RoundedCornerShape(20.dp),
                    color = cloudTokens.cloudSurface.copy(alpha = 0.96f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenGlobalSearch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("nav_telegram_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "جستجوی سراسری",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        LazyRow(
                            state = rowState,
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            items(sections, key = { it.route }) { section ->
                                val isSelected = section.route == effectiveRoute
                                val accent = section.style.accent
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) {
                                        accent.copy(alpha = if (cloudTokens.isDark) 0.28f else 0.16f)
                                    } else {
                                        Color.Transparent
                                    },
                                    border = if (isSelected) {
                                        BorderStroke(
                                            1.2.dp,
                                            accent.copy(alpha = if (cloudTokens.isDark) 0.72f else 0.58f)
                                        )
                                    } else null,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(16.dp))
                                        .semantics { selected = isSelected }
                                        .clickable {
                                            if (section.route == "hub") onBackToHub() else onSelectRoute(section.route)
                                        }
                                        .testTag("nav_telegram_tab_${section.route}")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = if (isSelected) 7.dp else 8.dp
                                            ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = section.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = section.shortTitleFa,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .width(28.dp)
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                                    .background(accent)
                                                    .testTag("nav_telegram_active_indicator_${section.route}")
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

        NavigationDisplayMode.TOP_FILTER_CHIPS -> {
            val rowState = rememberLazyListState()
            val selectedIndex = sections.indexOfFirst { it.route == effectiveRoute }.coerceAtLeast(0)
            LaunchedEffect(selectedIndex) {
                rowState.animateScrollToItem(selectedIndex)
            }

            LazyRow(
                state = rowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("nav_top_filter_chips_bar"),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "_global_search") {
                    FilterChip(
                        selected = false,
                        onClick = onOpenGlobalSearch,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "جستجوی سراسری",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("جستجو", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("nav_top_search_btn")
                    )
                }

                items(sections, key = { it.route }) { section ->
                    val selected = section.route == effectiveRoute
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (section.route == "hub") onBackToHub() else onSelectRoute(section.route)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = section.shortTitleFa,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = section.style.accent.copy(alpha = 0.2f),
                            selectedLabelColor = section.style.accent,
                            selectedLeadingIconColor = section.style.accent
                        ),
                        modifier = Modifier.testTag("nav_filter_chip_${section.route}")
                    )
                }
            }
        }

        NavigationDisplayMode.QUICK_DRAWER_SHEET -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("nav_quick_drawer_bar"),
                shape = RoundedCornerShape(18.dp),
                color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
                shadowElevation = 5.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = { showQuickDrawerSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("nav_open_quick_drawer_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "باز کردن منوی بخش‌ها",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (activeSection != null) {
                            Soft3DIconBadge(
                                icon = activeSection.icon,
                                contentDescription = null,
                                style = activeSection.style,
                                size = 32.dp,
                                iconSize = 16.dp,
                                cornerRadius = 10.dp
                            )
                            Text(
                                text = activeSection.fullTitleFa,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onOpenGlobalSearch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("nav_drawer_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "جستجوی سراسری",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (effectiveRoute != "hub") {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onBackToHub)
                            ) {
                                Text(
                                    text = "صفحه اصلی",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuickDrawerSheet) {
        AllSectionsNavigationSheet(
            sections = sections,
            effectiveRoute = effectiveRoute,
            onDismiss = { showQuickDrawerSheet = false },
            onSelectRoute = { route ->
                showQuickDrawerSheet = false
                if (route == "hub") onBackToHub() else onSelectRoute(route)
            },
            onOpenGlobalSearch = {
                showQuickDrawerSheet = false
                onOpenGlobalSearch()
            },
            sheetTag = "nav_quick_drawer_sheet"
        )
    }
}

@Composable
fun ConfigurableBottomNavigationBar(
    navigationMode: NavigationDisplayMode,
    currentRoute: String?,
    onSelectRoute: (String) -> Unit,
    onBackToHub: () -> Unit,
    onOpenGlobalSearch: () -> Unit
) {
    if (navigationMode != NavigationDisplayMode.COMPACT_BOTTOM_BAR) return
    if (currentRoute == "command_editor" || currentRoute == "note_editor") return

    val cloudTokens = LocalCloudTokens.current
    val sections = rememberAllAppSections(cloudTokens)
    val effectiveRoute = when {
        currentRoute.isNullOrBlank() -> "hub"
        currentRoute.startsWith("category_detail") -> "menu"
        else -> currentRoute
    }
    var showMoreSheet by remember { mutableStateOf(false) }

    val primaryRoutes = setOf("hub", "menu", "notes", "vault")
    val isInMore = effectiveRoute !in primaryRoutes

    NavigationBar(
        containerColor = cloudTokens.cloudSurface.copy(alpha = 0.96f),
        modifier = Modifier
            .shadow(8.dp)
            .testTag("nav_compact_bottom_bar")
    ) {
        NavigationBarItem(
            selected = effectiveRoute == "hub",
            onClick = onBackToHub,
            icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
            label = { Text("خانه", maxLines = 1) },
            modifier = Modifier.testTag("nav_bottom_hub")
        )
        NavigationBarItem(
            selected = effectiveRoute == "menu",
            onClick = { onSelectRoute("menu") },
            icon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
            label = { Text("دستورات", maxLines = 1) },
            modifier = Modifier.testTag("nav_bottom_menu")
        )
        NavigationBarItem(
            selected = effectiveRoute == "notes",
            onClick = { onSelectRoute("notes") },
            icon = { Icon(Icons.Rounded.StickyNote2, contentDescription = null) },
            label = { Text("یادداشت", maxLines = 1) },
            modifier = Modifier.testTag("nav_bottom_notes")
        )
        NavigationBarItem(
            selected = effectiveRoute == "vault",
            onClick = { onSelectRoute("vault") },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.vault_header_title)) },
            label = { Text("Passwords", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("nav_bottom_vault")
        )
        NavigationBarItem(
            selected = isInMore,
            onClick = { showMoreSheet = true },
            icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
            label = { Text("بیشتر", maxLines = 1) },
            modifier = Modifier.testTag("nav_bottom_more_btn")
        )
    }

    if (showMoreSheet) {
        AllSectionsNavigationSheet(
            sections = sections,
            effectiveRoute = effectiveRoute,
            onDismiss = { showMoreSheet = false },
            onSelectRoute = { route ->
                showMoreSheet = false
                if (route == "hub") onBackToHub() else onSelectRoute(route)
            },
            onOpenGlobalSearch = {
                showMoreSheet = false
                onOpenGlobalSearch()
            },
            sheetTag = "nav_more_sections_sheet"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllSectionsNavigationSheet(
    sections: List<NavSectionMeta>,
    effectiveRoute: String,
    onDismiss: () -> Unit,
    onSelectRoute: (String) -> Unit,
    onOpenGlobalSearch: () -> Unit,
    sheetTag: String
) {
    val cloudTokens = LocalCloudTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding()
                .testTag(sheetTag),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "دسترسی سریع به همه بخش‌ها",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "بستن")
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenGlobalSearch)
                    .testTag("nav_sheet_global_search_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "جستجوی سراسری در کل برنامه",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            sections.forEach { section ->
                val selected = section.route == effectiveRoute
                val accent = section.style.accent
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) {
                        accent.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.13f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    border = if (selected) BorderStroke(1.1.dp, accent.copy(alpha = 0.55f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectRoute(section.route) }
                        .testTag("nav_sheet_item_${section.route}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Soft3DIconBadge(
                            icon = section.icon,
                            contentDescription = null,
                            style = section.style,
                            size = 36.dp,
                            iconSize = 18.dp,
                            cornerRadius = 11.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = section.fullTitleFa,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

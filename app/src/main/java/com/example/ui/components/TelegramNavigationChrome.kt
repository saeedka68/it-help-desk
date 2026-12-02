package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.NavigationDisplayMode
import com.example.ui.theme.CloudThemeTokens
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.ThemeMode

private fun TelegramFolderTab.accentFor(tokens: CloudThemeTokens): Color = when (this) {
    TelegramFolderTab.ALL -> tokens.navMenuAccent
    TelegramFolderTab.COMMANDS -> tokens.navMenuAccent
    TelegramFolderTab.NOTES -> tokens.navNotesAccent
    TelegramFolderTab.CONTRACTS -> tokens.navContractsAccent
    TelegramFolderTab.CHECKLISTS -> tokens.navChecklistsAccent
    TelegramFolderTab.CONTACTS -> tokens.navContactsAccent
    TelegramFolderTab.VAULT -> tokens.navVaultAccent
    TelegramFolderTab.NETWORK -> tokens.navIpToolsAccent
}

private fun formatCounterCompact(count: Int): String = if (count > 999) "999+" else count.toString()

@Composable
fun TelegramTopNavigationBar(
    currentRoute: String?,
    selectedFolder: TelegramFolderTab,
    onSelectFolder: (TelegramFolderTab) -> Unit,
    folderCounts: TelegramFolderCounts,
    isVaultUnlocked: Boolean,
    onToggleVaultLock: () -> Unit,
    onOpenGlobalSearch: () -> Unit,
    themeMode: ThemeMode,
    onCycleThemeMode: () -> Unit,
    onOpenBackupAndSync: () -> Unit,
    onOpenUtilities: () -> Unit,
    onOpenChangelog: () -> Unit,
    onChangeNavigationDisplayMode: (NavigationDisplayMode) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val folders = TelegramFolderTab.entries
    val effectiveFolder = when {
        currentRoute.isNullOrBlank() || currentRoute == "hub" -> selectedFolder
        else -> TelegramFolderTab.fromRoute(currentRoute) ?: selectedFolder
    }
    val rowState = rememberLazyListState()
    val selectedIndex = folders.indexOf(effectiveFolder).coerceAtLeast(0)
    LaunchedEffect(selectedIndex) {
        rowState.animateScrollToItem(selectedIndex)
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNavModeDialog by remember { mutableStateOf(false) }

    val themeLabelFa = when (themeMode) {
        ThemeMode.SYSTEM -> "سیستم"
        ThemeMode.LIGHT -> "روشن"
        ThemeMode.DARK -> "تاریک"
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            shape = RoundedCornerShape(22.dp),
            color = cloudTokens.cloudSurface.copy(alpha = 0.96f),
            shadowElevation = 6.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)
            )
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Tier 1: Compact App Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 2.dp)
                        .testTag("nav_telegram_compact_topbar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isVaultUnlocked) Color(0xFF22C55E) else MaterialTheme.colorScheme.primary
                                )
                        )
                        Text(
                            text = "IT Toolkit",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("nav_telegram_app_title")
                        )
                        if (folderCounts.urgentContracts > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                            ) {
                                Text(
                                    text = "${folderCounts.urgentContracts} فوری",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Quick Lock/Unlock shortcut for Password Manager
                        IconButton(
                            onClick = onToggleVaultLock,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("nav_telegram_vault_lock_btn")
                        ) {
                            Icon(
                                imageVector = if (isVaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = if (isVaultUnlocked) {
                                    "قفل کردن Password Manager"
                                } else {
                                    "باز کردن قفل Password Manager"
                                },
                                tint = if (isVaultUnlocked) {
                                    Color(0xFF16A34A)
                                } else {
                                    cloudTokens.navVaultAccent
                                }
                            )
                        }

                        // Quick Search button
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

                        // 3-dot Overflow Menu
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("nav_telegram_overflow_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "منوی گزینه‌ها",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                modifier = Modifier.testTag("nav_telegram_overflow_menu")
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "تغییر تم ($themeLabelFa)",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.DarkMode, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onCycleThemeMode()
                                    },
                                    modifier = Modifier.testTag("nav_telegram_menu_theme")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "پشتیبان‌گیری و همگام‌سازی",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.CloudSync, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenBackupAndSync()
                                    },
                                    modifier = Modifier.testTag("nav_telegram_menu_backup_sync")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "ابزارهای کاربردی",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Build, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenUtilities()
                                    },
                                    modifier = Modifier.testTag("nav_telegram_menu_utilities")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "تغییر نحوه ناوبری",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Tune, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showNavModeDialog = true
                                    },
                                    modifier = Modifier.testTag("nav_telegram_menu_nav_mode")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "تغییرات نسخه‌ها",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.History, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenChangelog()
                                    },
                                    modifier = Modifier.testTag("nav_telegram_menu_changelog")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                    thickness = 0.8.dp
                )

                // Tier 2: Horizontal Telegram-Style Folder Tabs with Counters
                LazyRow(
                    state = rowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .testTag("nav_telegram_tabs_bar"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    items(folders, key = { it.route }) { folder ->
                        val isSelected = folder == effectiveFolder
                        val accent = folder.accentFor(cloudTokens)
                        val count = folderCounts.countFor(folder)

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) {
                                accent.copy(alpha = if (cloudTokens.isDark) 0.28f else 0.15f)
                            } else {
                                Color.Transparent
                            },
                            border = if (isSelected) {
                                BorderStroke(
                                    1.2.dp,
                                    accent.copy(alpha = if (cloudTokens.isDark) 0.72f else 0.56f)
                                )
                            } else null,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(16.dp))
                                .semantics { selected = isSelected }
                                .clickable { onSelectFolder(folder) }
                                .testTag("nav_telegram_tab_${folder.route}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = 11.dp,
                                        vertical = if (isSelected) 7.dp else 8.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = folder.icon,
                                        contentDescription = null,
                                        tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = folder.labelFa,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (count != null) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (isSelected) {
                                                accent
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                                    alpha = if (cloudTokens.isDark) 0.9f else 0.85f
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_telegram_badge_${folder.route}")
                                        ) {
                                            Text(
                                                text = formatCounterCompact(count),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) {
                                                    Color.White
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .width(28.dp)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(accent)
                                            .testTag("nav_telegram_active_indicator_${folder.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNavModeDialog) {
        NavigationDisplayModeDialog(
            currentMode = NavigationDisplayMode.TELEGRAM_TABS,
            onSelectMode = onChangeNavigationDisplayMode,
            onDismiss = { showNavModeDialog = false }
        )
    }
}

@Composable
fun TelegramBottomNavigationBar(
    currentRoute: String?,
    selectedFolder: TelegramFolderTab,
    onSelectFolder: (TelegramFolderTab) -> Unit,
    onOpenManage: () -> Unit,
    folderCounts: TelegramFolderCounts,
    isVaultUnlocked: Boolean
) {
    val cloudTokens = LocalCloudTokens.current
    val isManageRoute = currentRoute == "manage"
    val isHubRoute = currentRoute.isNullOrBlank() || currentRoute == "hub"
    val effectiveFolder = if (isHubRoute) {
        selectedFolder
    } else {
        TelegramFolderTab.fromRoute(currentRoute) ?: selectedFolder
    }

    val isHomeSelected = !isManageRoute &&
        effectiveFolder != TelegramFolderTab.CONTACTS &&
        effectiveFolder != TelegramFolderTab.VAULT
    val isContactsSelected = !isManageRoute && effectiveFolder == TelegramFolderTab.CONTACTS
    val isVaultSelected = !isManageRoute && effectiveFolder == TelegramFolderTab.VAULT

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NavigationBar(
            containerColor = cloudTokens.cloudSurface.copy(alpha = 0.96f),
            modifier = Modifier
                .shadow(8.dp)
                .testTag("nav_telegram_bottom_bar")
        ) {
            NavigationBarItem(
                selected = isHomeSelected,
                onClick = { onSelectFolder(TelegramFolderTab.ALL) },
                icon = {
                    if (folderCounts.urgentContracts > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(formatCounterCompact(folderCounts.urgentContracts))
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Home, contentDescription = "خانه")
                        }
                    } else {
                        Icon(Icons.Rounded.Home, contentDescription = "خانه")
                    }
                },
                label = { Text("خانه", maxLines = 1) },
                modifier = Modifier.testTag("nav_telegram_bottom_home")
            )

            NavigationBarItem(
                selected = isContactsSelected,
                onClick = { onSelectFolder(TelegramFolderTab.CONTACTS) },
                icon = {
                    if (folderCounts.contacts > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(formatCounterCompact(folderCounts.contacts))
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.ContactPhone, contentDescription = "مخاطبین")
                        }
                    } else {
                        Icon(Icons.Rounded.ContactPhone, contentDescription = "مخاطبین")
                    }
                },
                label = { Text("مخاطبین", maxLines = 1) },
                modifier = Modifier.testTag("nav_telegram_bottom_contacts")
            )

            NavigationBarItem(
                selected = isVaultSelected,
                onClick = { onSelectFolder(TelegramFolderTab.VAULT) },
                icon = {
                    val lockIcon = if (isVaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock
                    if (folderCounts.vault > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(formatCounterCompact(folderCounts.vault))
                                }
                            }
                        ) {
                            Icon(lockIcon, contentDescription = "Password Manager")
                        }
                    } else {
                        Icon(lockIcon, contentDescription = "Password Manager")
                    }
                },
                label = {
                    Text(
                        text = "Password Manager",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("nav_telegram_bottom_vault")
            )

            NavigationBarItem(
                selected = isManageRoute,
                onClick = onOpenManage,
                icon = {
                    if (folderCounts.hasPendingSync) {
                        BadgedBox(badge = { Badge() }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "تنظیمات")
                        }
                    } else {
                        Icon(Icons.Rounded.Settings, contentDescription = "تنظیمات")
                    }
                },
                label = { Text("تنظیمات", maxLines = 1) },
                modifier = Modifier.testTag("nav_telegram_bottom_manage")
            )
        }
    }
}

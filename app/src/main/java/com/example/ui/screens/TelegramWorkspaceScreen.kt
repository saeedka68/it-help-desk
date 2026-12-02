package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.components.TelegramFolderTab
import com.example.ui.components.TelegramNetworkSubTab
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun TelegramWorkspaceScreen(
    selectedFolder: TelegramFolderTab,
    onFolderSelected: (TelegramFolderTab) -> Unit,
    pageContent: @Composable (TelegramFolderTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val folders = TelegramFolderTab.entries
    val pagerState = rememberPagerState(
        initialPage = folders.indexOf(selectedFolder).coerceAtLeast(0),
        pageCount = { folders.size }
    )

    LaunchedEffect(selectedFolder) {
        val targetIndex = folders.indexOf(selectedFolder).coerceAtLeast(0)
        if (pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                folders.getOrNull(page)?.let { swipedTab ->
                    if (swipedTab != selectedFolder) {
                        onFolderSelected(swipedTab)
                    }
                }
            }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = modifier
                .fillMaxSize()
                .testTag("telegram_workspace_pager")
        ) { page ->
            pageContent(folders[page])
        }
    }
}

@Composable
fun TelegramNetworkToolsBarAndHost(
    selectedSubTab: TelegramNetworkSubTab,
    onSelectSubTab: (TelegramNetworkSubTab) -> Unit,
    content: @Composable (TelegramNetworkSubTab) -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("telegram_network_subtabs")
        ) {
            items(TelegramNetworkSubTab.entries, key = { it.name }) { subTab ->
                val isSelected = subTab == selectedSubTab
                val accent = when (subTab) {
                    TelegramNetworkSubTab.IP_TOOLS -> cloudTokens.navIpToolsAccent
                    TelegramNetworkSubTab.SSH_RDP -> cloudTokens.navRemoteAccent
                    TelegramNetworkSubTab.TOPOLOGY -> cloudTokens.navTopologyAccent
                    TelegramNetworkSubTab.UTILITIES -> cloudTokens.navUtilitiesAccent
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) {
                        accent.copy(alpha = if (cloudTokens.isDark) 0.24f else 0.14f)
                    } else {
                        cloudTokens.cloudSurface.copy(alpha = 0.85f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.2.dp else 0.8.dp,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectSubTab(subTab) }
                        .testTag("telegram_network_subtab_${subTab.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = subTab.icon,
                            contentDescription = null,
                            tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = subTab.labelFa,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            content(selectedSubTab)
        }
    }
}

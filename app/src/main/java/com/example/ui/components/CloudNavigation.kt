package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalCloudTokens

data class CloudNavDestination(
    val route: String,
    val labelFa: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val accentColor: Color,
    val testTag: String,
    val badgeCount: Int = 0
)

/**
 * 3D elevated bottom navigation bar styled after the app's Sky & Cloud language.
 * Uses layered shadow, top highlight rim, subtle vertical gradient, icon depth capsule,
 * and smooth spring transitions for selection and press states.
 */
@Composable
fun CloudBottomNavigationBar(
    items: List<CloudNavDestination>,
    isSelected: (CloudNavDestination) -> Boolean,
    onSelect: (CloudNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val barShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 16.dp,
                shape = barShape,
                ambientColor = cloudTokens.cloudShadow,
                spotColor = cloudTokens.cloudShadow
            )
            .clip(barShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudSurface.copy(alpha = 0.98f),
                        cloudTokens.cloudSurfaceElevated.copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudHighlightRim,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )
                ),
                shape = barShape
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = if (items.size >= 6) 4.dp else if (items.size >= 5) 5.dp else 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (items.size >= 6) 2.dp else if (items.size >= 5) 3.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val compactMode = items.size >= 5
            val extraCompact = items.size >= 6
            items.forEach { item ->
                val selected = isSelected(item)
                CloudBottomNavTab(
                    item = item,
                    selected = selected,
                    compactMode = compactMode,
                    extraCompact = extraCompact,
                    onClick = { onSelect(item) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CloudBottomNavTab(
    item: CloudNavDestination,
    selected: Boolean,
    compactMode: Boolean = false,
    extraCompact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.94f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_tab_scale"
    )
    val elevation by animateDpAsState(
        targetValue = when {
            isPressed -> 2.dp
            selected -> 8.dp
            else -> 0.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_tab_elevation"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) item.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "nav_label_color"
    )

    val pillShape = RoundedCornerShape(18.dp)
    val pillGradient = if (selected) {
        Brush.verticalGradient(
            colors = listOf(
                item.accentColor.copy(alpha = if (cloudTokens.isDark) 0.28f else 0.16f),
                item.accentColor.copy(alpha = if (cloudTokens.isDark) 0.14f else 0.08f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Transparent)
        )
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = elevation,
                shape = pillShape,
                ambientColor = item.accentColor.copy(alpha = 0.35f),
                spotColor = item.accentColor.copy(alpha = 0.45f)
            )
            .clip(pillShape)
            .background(brush = pillGradient)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                cloudTokens.cloudHighlightRim.copy(alpha = if (cloudTokens.isDark) 0.35f else 0.9f),
                                item.accentColor.copy(alpha = 0.35f)
                            )
                        ),
                        shape = pillShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = item.accentColor),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = if (extraCompact) 1.dp else if (compactMode) 2.dp else 4.dp, vertical = 6.dp)
            .testTag(item.testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            DepthNavIconBadge(
                icon = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.labelFa,
                accentColor = item.accentColor,
                selected = selected,
                badgeCount = item.badgeCount,
                compact = extraCompact
            )
            Text(
                text = item.labelFa,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = when {
                        extraCompact -> 9.5.sp
                        compactMode -> 10.sp
                        else -> 11.sp
                    }
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 3D Navigation Rail for tablets, foldables, and landscape/desktop windows.
 */
@Composable
fun CloudNavigationRail(
    items: List<CloudNavDestination>,
    isSelected: (CloudNavDestination) -> Boolean,
    onSelect: (CloudNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val railShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(92.dp)
            .shadow(
                elevation = 12.dp,
                shape = railShape,
                ambientColor = cloudTokens.cloudShadow,
                spotColor = cloudTokens.cloudShadow
            )
            .clip(railShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudSurface.copy(alpha = 0.96f),
                        cloudTokens.cloudSurfaceElevated.copy(alpha = 0.96f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = railShape
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { item ->
            val selected = isSelected(item)
            CloudBottomNavTab(
                item = item,
                selected = selected,
                onClick = { onSelect(item) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DepthNavIconBadge(
    icon: ImageVector,
    contentDescription: String,
    accentColor: Color,
    selected: Boolean,
    badgeCount: Int,
    compact: Boolean = false
) {
    val cloudTokens = LocalCloudTokens.current
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "nav_icon_scale"
    )
    val iconElevation by animateDpAsState(
        targetValue = if (selected) 5.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "nav_icon_elev"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            if (cloudTokens.isDark) Color.White else accentColor
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "nav_icon_tint"
    )

    Box(contentAlignment = Alignment.TopEnd) {
        Box(
            modifier = Modifier
                .size(width = if (compact) 36.dp else 42.dp, height = if (compact) 28.dp else 30.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
                .shadow(
                    elevation = iconElevation,
                    shape = RoundedCornerShape(12.dp),
                    ambientColor = accentColor.copy(alpha = 0.4f),
                    spotColor = accentColor.copy(alpha = 0.5f)
                )
                .clip(RoundedCornerShape(12.dp))
                .background(
                    brush = if (selected) {
                        Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (cloudTokens.isDark) 0.45f else 0.22f),
                                accentColor.copy(alpha = if (cloudTokens.isDark) 0.28f else 0.12f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    }
                )
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 0.8.dp,
                            color = accentColor.copy(alpha = if (cloudTokens.isDark) 0.65f else 0.35f),
                            shape = RoundedCornerShape(12.dp)
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(if (compact) 19.dp else 21.dp)
            )
        }

        if (badgeCount > 0) {
            Surface(
                shape = CircleShape,
                color = accentColor,
                border = BorderStroke(1.dp, cloudTokens.cloudSurface),
                modifier = Modifier.padding(start = 2.dp)
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp)
                )
            }
        }
    }
}

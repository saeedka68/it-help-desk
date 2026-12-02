package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.Soft3DSectionStyle

object Soft3DDefaults {
    val IconCornerRadius = 18.dp
    val CardCornerRadius = 24.dp
}

/**
 * Unified Soft 3D & Soft Shadow icon tile used across the Central Dashboard,
 * section headers, and top return bars for consistent tactile depth.
 */
@Composable
fun Soft3DIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    style: Soft3DSectionStyle,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
    iconSize: Dp = 27.dp,
    cornerRadius: Dp = Soft3DDefaults.IconCornerRadius,
    isPressed: Boolean = false
) {
    val cloudTokens = LocalCloudTokens.current
    val shape = RoundedCornerShape(cornerRadius)
    val shadowElev by animateDpAsState(
        targetValue = if (isPressed) 3.dp else 9.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "soft3d_icon_shadow"
    )

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = shadowElev,
                shape = shape,
                ambientColor = style.gradientEnd.copy(alpha = if (cloudTokens.isDark) 0.55f else 0.36f),
                spotColor = style.gradientEnd.copy(alpha = if (cloudTokens.isDark) 0.65f else 0.45f)
            )
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        style.gradientStart,
                        style.gradientEnd
                    )
                )
            )
            // Delicate top-edge specular rim & soft bottom shading border
            .border(
                width = 1.1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (cloudTokens.isDark) 0.45f else 0.72f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        // Subtle top-half inner glass highlight
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.20f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.10f)
                        )
                    )
                )
        )
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Tactile Soft 3D section card for the Central Dashboard.
 */
@Composable
fun HubSectionCard(
    titleFa: String,
    subtitleFa: String,
    icon: ImageVector,
    style: Soft3DSectionStyle,
    badgeText: String? = null,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false
) {
    val cloudTokens = LocalCloudTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "hub_card_scale"
    )
    val cardElevation by animateDpAsState(
        targetValue = if (isPressed) 4.dp else if (isCompact) 8.dp else 11.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "hub_card_elev"
    )

    val cardShape = RoundedCornerShape(if (isCompact) 20.dp else Soft3DDefaults.CardCornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = cardElevation,
                shape = cardShape,
                ambientColor = style.accent.copy(alpha = if (cloudTokens.isDark) 0.30f else 0.18f),
                spotColor = style.accent.copy(alpha = if (cloudTokens.isDark) 0.38f else 0.24f)
            )
            .clip(cardShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudSurface,
                        cloudTokens.cloudSurfaceElevated
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudHighlightRim,
                        style.accent.copy(alpha = if (cloudTokens.isDark) 0.34f else 0.20f)
                    )
                ),
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = style.accent),
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .padding(if (isCompact) 11.dp else 16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Soft3DIconBadge(
                    icon = icon,
                    contentDescription = titleFa,
                    style = style,
                    size = if (isCompact) 44.dp else 56.dp,
                    iconSize = if (isCompact) 22.dp else 28.dp,
                    cornerRadius = if (isCompact) 14.dp else Soft3DDefaults.IconCornerRadius,
                    isPressed = isPressed
                )

                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = style.accent.copy(alpha = if (cloudTokens.isDark) 0.20f else 0.11f),
                        border = BorderStroke(0.8.dp, style.accent.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = style.accent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(
                                horizontal = if (isCompact) 7.dp else 9.dp,
                                vertical = if (isCompact) 3.dp else 4.dp
                            )
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 2.dp else 4.dp)) {
                Text(
                    text = titleFa,
                    style = if (isCompact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (isCompact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Slim Soft-3D top navigation return bar shown on internal feature screens
 * so users can always step cleanly back to the Central Dashboard.
 */
@Composable
fun HubReturnBar(
    titleFa: String,
    icon: ImageVector,
    style: Soft3DSectionStyle,
    onBackToHub: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenGlobalSearch: (() -> Unit)? = null
) {
    val cloudTokens = LocalCloudTokens.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    cloudTokens.cloudHighlightRim,
                    style.accent.copy(alpha = if (cloudTokens.isDark) 0.30f else 0.16f)
                )
            )
        ),
        shadowElevation = 5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBackToHub,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_back_to_hub")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "بازگشت به صفحه مرکزی",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Soft3DIconBadge(
                    icon = icon,
                    contentDescription = null,
                    style = style,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 11.dp
                )

                Text(
                    text = titleFa,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onOpenGlobalSearch != null) {
                    IconButton(
                        onClick = onOpenGlobalSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("return_bar_global_search_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "جستجوی سراسری",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onBackToHub)
                ) {
                    Text(
                        text = "صفحه مرکزی",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

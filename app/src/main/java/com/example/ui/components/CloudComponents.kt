package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import com.example.data.local.CommandCategoryEntity
import com.example.ui.theme.LocalCloudTokens

/**
 * Sky gradient backdrop with subtle decorative floating cloud puffs.
 */
@Composable
fun SkyCloudBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.backgroundTop,
                        cloudTokens.backgroundBottom
                    )
                )
            )
            .drawBehind {
                val puffColor = if (cloudTokens.isDark) {
                    primary.copy(alpha = 0.06f)
                } else {
                    Color.White.copy(alpha = 0.65f)
                }
                drawCircle(
                    color = puffColor,
                    radius = size.width * 0.36f,
                    center = Offset(size.width * 0.14f, size.height * 0.08f)
                )
                drawCircle(
                    color = puffColor,
                    radius = size.width * 0.28f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f)
                )
                drawCircle(
                    color = puffColor.copy(alpha = puffColor.alpha * 0.6f),
                    radius = size.width * 0.42f,
                    center = Offset(size.width * 0.78f, size.height * 0.88f)
                )
            }
    ) {
        content()
    }
}

/**
 * Signature Cloud Shadowed Pill Button ("دکمه ابری و سایه‌دار").
 * Renders a pillowy cloud surface with layered soft shadow, top highlight rim,
 * spring press animation, and ripple feedback.
 */
@Composable
fun CloudPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    shadowTint: Color = containerColor,
    enabled: Boolean = true,
    isCompact: Boolean = false,
    contentPadding: PaddingValues = if (isCompact) {
        PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    } else {
        PaddingValues(horizontal = 20.dp, vertical = 14.dp)
    }
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cloud_btn_scale"
    )
    val elevation by animateDpAsState(
        targetValue = if (isPressed && enabled) 3.dp else 10.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cloud_btn_elevation"
    )

    val shape = RoundedCornerShape(50)
    val effectiveBg = if (enabled) containerColor else containerColor.copy(alpha = 0.42f)
    val effectiveFg = if (enabled) contentColor else contentColor.copy(alpha = 0.65f)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) elevation else 0.dp,
                shape = shape,
                ambientColor = shadowTint.copy(alpha = 0.45f),
                spotColor = shadowTint.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        effectiveBg,
                        effectiveBg.copy(
                            red = (effectiveBg.red * 0.94f).coerceIn(0f, 1f),
                            green = (effectiveBg.green * 0.94f).coerceIn(0f, 1f),
                            blue = (effectiveBg.blue * 0.98f).coerceIn(0f, 1f)
                        )
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = effectiveFg),
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = effectiveFg,
                    modifier = Modifier.size(if (isCompact) 18.dp else 20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = effectiveFg,
                style = if (isCompact) {
                    MaterialTheme.typography.labelMedium
                } else {
                    MaterialTheme.typography.labelLarge
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Pillowy Cloud Menu Button for each IT Command Category in the Persian menu.
 */
@Composable
fun CloudCategoryButton(
    category: CommandCategoryEntity,
    commandCount: Int,
    orderBadge: Int,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val accentColor = Color(category.accentHex)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var menuExpanded by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cat_cloud_scale"
    )
    val elevation by animateDpAsState(
        targetValue = if (isPressed) 4.dp else 12.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cat_cloud_elev"
    )

    val shape = RoundedCornerShape(
        topStart = 28.dp,
        topEnd = 34.dp,
        bottomStart = 26.dp,
        bottomEnd = 26.dp
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = accentColor.copy(alpha = 0.25f),
                spotColor = accentColor.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudSurface,
                        cloudTokens.cloudSurfaceElevated
                    )
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        cloudTokens.cloudHighlightRim,
                        accentColor.copy(alpha = if (cloudTokens.isDark) 0.32f else 0.16f)
                    )
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = accentColor),
                role = Role.Button,
                onClick = onClick
            )
    ) {
        // Soft decorative cloud lobes drawn subtly inside the button card
        Canvas(modifier = Modifier.matchParentSize()) {
            val puffAlpha = if (cloudTokens.isDark) 0.10f else 0.08f
            drawCircle(
                color = accentColor.copy(alpha = puffAlpha),
                radius = 52.dp.toPx(),
                center = Offset(x = 18.dp.toPx(), y = 18.dp.toPx())
            )
            drawCircle(
                color = accentColor.copy(alpha = puffAlpha * 0.7f),
                radius = 34.dp.toPx(),
                center = Offset(x = 58.dp.toPx(), y = 8.dp.toPx())
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.14f),
                topLeft = Offset(size.width - 10.dp.toPx(), 16.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height - 32.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Unified Soft 3D Icon Badge
                    val iconShape = RoundedCornerShape(15.dp)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .shadow(
                                elevation = 7.dp,
                                shape = iconShape,
                                ambientColor = accentColor.copy(alpha = 0.35f),
                                spotColor = accentColor.copy(alpha = 0.45f)
                            )
                            .clip(iconShape)
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        accentColor.copy(
                                            red = (accentColor.red * 1.15f).coerceIn(0f, 1f),
                                            green = (accentColor.green * 1.15f).coerceIn(0f, 1f),
                                            blue = (accentColor.blue * 1.15f).coerceIn(0f, 1f)
                                        ),
                                        accentColor
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (cloudTokens.isDark) 0.45f else 0.70f),
                                        Color.White.copy(alpha = 0.08f)
                                    )
                                ),
                                shape = iconShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = iconForCategoryKey(category.iconKey),
                            contentDescription = category.titleFa,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Order / Custom badge
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.11f),
                        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = if (category.isCustom) "سفارشی" else "بخش $orderBadge",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                // Command count cloud chip + section action menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 1.dp
                    ) {
                        Text(
                            text = "$commandCount دستور",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    if (onDeleteClick != null) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("category_menu_btn_${category.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "گزینه‌های بخش ${category.titleFa}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("باز کردن بخش") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = accentColor
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "حذف دسته‌بندی",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteClick()
                                    },
                                    modifier = Modifier.testTag("category_delete_menu_item_${category.id}")
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = category.titleFa,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (category.subtitleFa.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = category.subtitleFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Elevated Soft Cloud Container Card for sections, banners, and forms.
 */
@Composable
fun CloudSurfaceCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    elevation: Dp = 10.dp,
    accentBorderColor: Color? = null,
    content: @Composable () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = accentBorderColor ?: MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = cloudTokens.cloudShadow,
                spotColor = cloudTokens.cloudShadow
            )
            .clip(shape)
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
                        borderColor
                    )
                ),
                shape = shape
            )
    ) {
        content()
    }
}

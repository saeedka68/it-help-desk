package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AttachmentEntity
import com.example.data.local.CommandItemEntity
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.TerminalAccent
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText

private val placeholderRegex = Regex("<([A-Za-z0-9_]+)>")

fun extractCommandPlaceholders(command: String): List<String> {
    return placeholderRegex.findAll(command)
        .map { it.groupValues[1] }
        .distinct()
        .toList()
}

fun shellPromptPrefix(shellType: String): String {
    return when (shellType.trim().lowercase()) {
        "powershell", "pwsh" -> "PS>"
        "cmd", "command prompt" -> "CMD>"
        "bash", "bash / linux", "linux", "sh", "zsh", "ssh" -> "$"
        "python" -> ">>>"
        "sql", "sql / db" -> "SQL>"
        "terminal", "cli", "" -> ">"
        else -> "${shellType.trim().take(10)}>"
    }
}

@Composable
fun CommandCard(
    item: CommandItemEntity,
    categoryTitle: String?,
    attachments: List<AttachmentEntity> = emptyList(),
    onCopy: (CommandItemEntity) -> Unit,
    onShare: (CommandItemEntity) -> Unit,
    onToggleFavorite: (CommandItemEntity) -> Unit,
    onEdit: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit = {},
    onViewAttachment: (AttachmentEntity) -> Unit = {},
    onDeleteAttachment: ((AttachmentEntity) -> Unit)? = null,
    onDelete: ((CommandItemEntity) -> Unit)? = null,
    onAddNote: ((CommandItemEntity) -> Unit)? = null,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    val placeholders = extractCommandPlaceholders(item.command)

    CloudSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("command_card_${item.id}"),
        cornerRadius = 26.dp,
        elevation = if (isHighlighted) 14.dp else 8.dp,
        accentBorderColor = if (isHighlighted) cloudTokens.navNotesAccent.copy(alpha = 0.8f) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header row: Title + Badges + Favorite/Attach/Edit/Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!categoryTitle.isNullOrBlank()) {
                        Text(
                            text = categoryTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Text(
                        text = item.titleFa,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onAddNote != null) {
                        IconButton(
                            onClick = { onAddNote(item) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("add_note_cmd_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StickyNote2,
                                contentDescription = "یادداشت برای این دستور",
                                tint = cloudTokens.navNotesAccent
                            )
                        }
                    }

                    IconButton(
                        onClick = { onAttachMedia(item) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attach_btn_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = "پیوست عکس یا فایل",
                            tint = if (attachments.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = { onToggleFavorite(item) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("favorite_btn_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (item.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { onEdit(item) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("edit_btn_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (item.isCustom && onDelete != null) {
                        IconButton(
                            onClick = { onDelete(item) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_btn_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Badges row (Execution Environment / Admin required / Custom)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val displayShell = item.shellType.trim().ifBlank { "Terminal" }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = displayShell,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                if (item.requiresAdmin) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = cloudTokens.adminBadgeBg,
                        border = BorderStroke(0.7.dp, cloudTokens.adminBadgeText.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = cloudTokens.adminBadgeText,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "نیاز به Administrator",
                                style = MaterialTheme.typography.labelSmall,
                                color = cloudTokens.adminBadgeText
                            )
                        }
                    }
                }
                if (item.isCustom) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "دستور سفارشی",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = item.descriptionFa,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Command Terminal Box (Always LTR)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(TerminalBg)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = shellPromptPrefix(item.shellType),
                            style = CodeTextStyle,
                            color = TerminalAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = item.command,
                            style = CodeTextStyle,
                            color = TerminalText
                        )
                    }
                }
            }

            AnimatedVisibility(visible = item.notesFa.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = item.notesFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (attachments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                AttachmentPreviewGallery(
                    attachments = attachments,
                    onViewAttachment = onViewAttachment,
                    onDeleteAttachment = onDeleteAttachment
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Cloud Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CloudPillButton(
                    text = "کپی دستور",
                    icon = Icons.Rounded.ContentCopy,
                    onClick = { onCopy(item) },
                    isCompact = true,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_btn_${item.id}")
                )

                if (placeholders.isNotEmpty()) {
                    CloudPillButton(
                        text = "مقداردهی",
                        icon = Icons.Rounded.Tune,
                        onClick = { onCustomizeParams(item, placeholders) },
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.testTag("customize_btn_${item.id}")
                    )
                }

                CloudPillButton(
                    text = "ارسال",
                    icon = Icons.Rounded.Share,
                    onClick = { onShare(item) },
                    isCompact = true,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shadowTint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("share_btn_${item.id}")
                )
            }
        }
    }
}

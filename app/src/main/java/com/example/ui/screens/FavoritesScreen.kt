package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AttachmentEntity
import com.example.data.local.CommandItemEntity
import com.example.ui.MainUiState
import com.example.ui.components.AttachmentPreviewGallery
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.components.CommandCard

private enum class QuickAccessTab {
    FAVORITES,
    RECENT,
    MEDIA_FILES
}

@Composable
fun FavoritesAndRecentScreen(
    uiState: MainUiState,
    onCopyCommand: (CommandItemEntity) -> Unit,
    onShareCommand: (CommandItemEntity) -> Unit,
    onToggleFavorite: (CommandItemEntity) -> Unit,
    onEditCommand: (CommandItemEntity) -> Unit,
    onDeleteCommand: (CommandItemEntity) -> Unit,
    onCustomizeParams: (CommandItemEntity, List<String>) -> Unit,
    onAttachMedia: (CommandItemEntity) -> Unit = {},
    onUploadGeneralPhoto: () -> Unit = {},
    onUploadGeneralFile: () -> Unit = {},
    onViewAttachment: (AttachmentEntity) -> Unit = {},
    onDeleteAttachment: (AttachmentEntity) -> Unit = {},
    onAddNoteForCommand: (CommandItemEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(QuickAccessTab.FAVORITES) }
    val categoryTitleById = remember(uiState.allCategoriesRaw) {
        uiState.allCategoriesRaw.associate { it.id to it.titleFa }
    }
    val commandTitleById = remember(uiState.allCommands) {
        uiState.allCommands.associate { it.id to it.titleFa }
    }

    Column(modifier = modifier.fillMaxSize()) {
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 26.dp,
            elevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "دسترسی سریع، عکس‌ها و فایل‌ها",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudPillButton(
                        text = "ستاره (${uiState.favoriteCommands.size})",
                        icon = Icons.Rounded.Star,
                        isCompact = true,
                        containerColor = if (selectedTab == QuickAccessTab.FAVORITES) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selectedTab == QuickAccessTab.FAVORITES) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { selectedTab = QuickAccessTab.FAVORITES },
                        modifier = Modifier.weight(1f)
                    )
                    CloudPillButton(
                        text = "اخیر (${uiState.recentCommands.size})",
                        icon = Icons.Rounded.History,
                        isCompact = true,
                        containerColor = if (selectedTab == QuickAccessTab.RECENT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selectedTab == QuickAccessTab.RECENT) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { selectedTab = QuickAccessTab.RECENT },
                        modifier = Modifier.weight(1f)
                    )
                    CloudPillButton(
                        text = "فایل‌ها (${uiState.allAttachments.size})",
                        icon = Icons.Rounded.AttachFile,
                        isCompact = true,
                        containerColor = if (selectedTab == QuickAccessTab.MEDIA_FILES) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selectedTab == QuickAccessTab.MEDIA_FILES) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { selectedTab = QuickAccessTab.MEDIA_FILES },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_media_files_btn")
                    )
                }
            }
        }

        if (selectedTab == QuickAccessTab.MEDIA_FILES) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    CloudSurfaceCard(
                        cornerRadius = 24.dp,
                        elevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "آپلود عکس و فایل جدید",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "می‌توانید اسکرین‌شات‌ها، دیاگرام‌های شبکه، اسکریپت‌ها (ps1، bat، sh) و فایل‌های راهنما را آپلود کرده و مستقیماً در برنامه مشاهده کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CloudPillButton(
                                    text = "آپلود عکس",
                                    icon = Icons.Rounded.Image,
                                    isCompact = true,
                                    onClick = onUploadGeneralPhoto,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("upload_general_photo_btn")
                                )
                                CloudPillButton(
                                    text = "آپلود فایل",
                                    icon = Icons.Rounded.UploadFile,
                                    isCompact = true,
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    onClick = onUploadGeneralFile,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("upload_general_file_btn")
                                )
                            }
                        }
                    }
                }

                if (uiState.allAttachments.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = "هنوز عکس یا فایلی آپلود نشده است",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "از دکمه‌های بالا یا آیکون سنجاق در کارت هر دستور برای آپلود استفاده کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    val grouped = uiState.allAttachments.groupBy { it.commandId }
                    grouped.forEach { (cmdId, itemsList) ->
                        item(key = "group_$cmdId") {
                            CloudSurfaceCard(
                                cornerRadius = 24.dp,
                                elevation = 6.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (cmdId == AttachmentEntity.GENERAL_LIBRARY_ID) {
                                            "فایل‌ها و تصاویر عمومی"
                                        } else {
                                            "مرتبط با دستور: ${commandTitleById[cmdId] ?: "سفارشی"}"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    AttachmentPreviewGallery(
                                        attachments = itemsList,
                                        onViewAttachment = onViewAttachment,
                                        onDeleteAttachment = onDeleteAttachment
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val list = if (selectedTab == QuickAccessTab.RECENT) uiState.recentCommands else uiState.favoriteCommands
            if (list.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (selectedTab == QuickAccessTab.RECENT) Icons.Rounded.History else Icons.Rounded.Star,
                        contentDescription = null,
                        tint = if (selectedTab == QuickAccessTab.RECENT) MaterialTheme.colorScheme.primary else Color(0xFFF59E0B),
                        modifier = Modifier.size(60.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (selectedTab == QuickAccessTab.RECENT) "هنوز دستوری کپی نکرده‌اید" else "فهرست علاقه‌مندی‌ها خالی است",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (selectedTab == QuickAccessTab.RECENT) {
                            "هر دستوری را که کپی کنید، برای دسترسی سریع در اینجا نمایش داده می‌شود."
                        } else {
                            "روی آیکون ستاره در کنار هر دستور بزنید تا همیشه در دسترس شما باشد."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = list,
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

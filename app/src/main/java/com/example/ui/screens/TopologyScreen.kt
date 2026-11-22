package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.AttachmentStorage
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import com.example.ui.TopologyTypeFilter
import com.example.ui.TopologyUiState
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.LocalCloudTokens
import java.io.File

@Composable
fun TopologyScreen(
    uiState: TopologyUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectTypeFilter: (TopologyTypeFilter) -> Unit,
    onSelectCategoryFilter: (String) -> Unit,
    onAddTopology: () -> Unit,
    onOpenViewer: (TopologyMapEntity) -> Unit,
    onEditTopology: (TopologyMapEntity) -> Unit,
    onShareTopology: (TopologyMapEntity) -> Unit,
    onDeleteTopology: (TopologyMapEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    var deleteTarget by remember { mutableStateOf<TopologyMapEntity?>(null) }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف نقشه توپولوژی") },
            text = { Text("آیا می‌خواهید نقشه «${target.title}» و فایل ذخیره‌شده آن برای همیشه حذف شود؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTopology(target)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("topology_delete_confirm_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("topology_lazy_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Header Banner
        item(key = "topology_summary_header") {
            val imageCount = remember(uiState.allMaps) {
                uiState.allMaps.count { it.fileType.equals(TopologyMapEntity.FILE_TYPE_IMAGE, ignoreCase = true) }
            }
            val pdfCount = remember(uiState.allMaps) {
                uiState.allMaps.count { it.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true) }
            }
            CloudSurfaceCard(
                cornerRadius = 22.dp,
                elevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            cloudTokens.topologyStyle.gradientStart,
                                            cloudTokens.topologyStyle.gradientEnd
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "مخزن آفلاین نقشه‌های شبکه",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "کل: ${uiState.allMaps.size}  •  تصویر: $imageCount  •  PDF: $pdfCount",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Search & Filter Controls
        item(key = "topology_search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("جستجو در عنوان، دسته‌بندی یا توضیحات نقشه...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = "جستجوی نقشه")
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(imageVector = Icons.Rounded.Clear, contentDescription = "پاک کردن جستجو")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topology_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopologyTypeFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = uiState.selectedTypeFilter == filter,
                            onClick = { onSelectTypeFilter(filter) },
                            label = { Text(filter.labelFa) },
                            modifier = Modifier.testTag("topology_type_${filter.name.lowercase()}")
                        )
                    }
                }

                if (uiState.availableCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.availableCategories.forEach { cat ->
                            FilterChip(
                                selected = uiState.selectedCategoryFilter.equals(cat, ignoreCase = true),
                                onClick = { onSelectCategoryFilter(cat) },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.visibleMaps.isEmpty()) {
            item(key = "topology_empty_state") {
                CloudSurfaceCard(
                    cornerRadius = 24.dp,
                    elevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = null,
                            tint = cloudTokens.navTopologyAccent,
                            modifier = Modifier.size(46.dp)
                        )
                        Text(
                            text = if (uiState.allMaps.isEmpty()) {
                                "هنوز نقشه توپولوژی ثبت نشده است"
                            } else {
                                "نقشه‌ای با فیلتر فعلی یافت نشد"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (uiState.allMaps.isEmpty()) {
                                "تصاویر دیاگرام شبکه (PNG، JPG، WEBP) یا اسناد PDF را اضافه کنید تا به‌صورت دائمی در حافظه امن برنامه ذخیره و با زوم بالا نمایش داده شوند."
                            } else {
                                "عبارت جستجو یا دسته‌بندی را تغییر دهید."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.allMaps.isEmpty()) {
                            Button(
                                onClick = onAddTopology,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("افزودن اولین نقشه")
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = uiState.visibleMaps,
                key = { it.id }
            ) { map ->
                TopologyMapCard(
                    map = map,
                    onClick = { onOpenViewer(map) },
                    onEdit = { onEditTopology(map) },
                    onShare = { onShareTopology(map) },
                    onDelete = { deleteTarget = map },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun TopologyMapCard(
    map: TopologyMapEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    var showMenu by remember { mutableStateOf(false) }
    val isPdf = map.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true)
    val fileExists = remember(map.filePath) { TopologyStorage.fileExists(map.filePath) }
    val fileSizeText = remember(map.filePath) {
        val bytes = TopologyStorage.fileSizeBytes(map.filePath)
        if (bytes > 0L) AttachmentStorage.formatFileSize(bytes) else "ناموجود"
    }
    val updatedJalali = remember(map.updatedAt) {
        PersianCalendarUtils.formatJalaliNumeric(map.updatedAt)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("topology_card_${map.id}"),
        shape = RoundedCornerShape(22.dp),
        color = cloudTokens.cloudSurface,
        border = BorderStroke(
            width = 1.dp,
            color = cloudTokens.navTopologyAccent.copy(alpha = if (cloudTokens.isDark) 0.42f else 0.28f)
        ),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail Preview (Image or PDF emblem)
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isPdf) {
                            Brush.linearGradient(
                                listOf(
                                    cloudTokens.topologyStyle.gradientStart,
                                    cloudTokens.topologyStyle.gradientEnd
                                )
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!isPdf && fileExists) {
                    val context = LocalContext.current
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(map.filePath))
                            .size(256)
                            .crossfade(true)
                            .build(),
                        contentDescription = map.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                            contentDescription = null,
                            tint = if (isPdf) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = if (isPdf) "PDF" else "تصویر",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isPdf) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Map Metadata
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = map.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = cloudTokens.navTopologyAccent.copy(alpha = if (cloudTokens.isDark) 0.20f else 0.12f)
                    ) {
                        Text(
                            text = if (isPdf) "سند PDF" else "تصویر نقشه",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cloudTokens.navTopologyAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    if (map.category.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = map.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (map.description.isNotBlank()) {
                    Text(
                        text = map.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "$fileSizeText  •  به‌روزرسانی: $updatedJalali",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (fileExists) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            }

            // Overflow Action Menu
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("topology_menu_btn_${map.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "گزینه‌های نقشه ${map.title}"
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("مشاهده تمام‌صفحه") },
                        leadingIcon = { Icon(Icons.Rounded.ZoomIn, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("ویرایش مشخصات") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("اشتراک‌گذاری فایل") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("حذف نقشه", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.ContractAttachmentStorage
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.LocalCloudTokens
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContractAttachmentsSection(
    attachments: List<ContractAttachmentItem>,
    allowAddControls: Boolean,
    isPickingAttachment: Boolean = false,
    onPickDocuments: (() -> Unit)? = null,
    onPickGalleryImages: (() -> Unit)? = null,
    onCaptureCamera: (() -> Unit)? = null,
    onOpenAttachment: (ContractAttachmentItem) -> Unit,
    onRemoveAttachment: ((ContractAttachmentItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cloudTokens = LocalCloudTokens.current
    val accent = cloudTokens.navContractsAccent
    val images = remember(attachments) { attachments.filter { it.isImage } }
    val documents = remember(attachments) { attachments.filter { !it.isImage } }
    var pendingDeleteTarget by remember { mutableStateOf<ContractAttachmentItem?>(null) }

    pendingDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTarget = null },
            title = { Text("حذف ضمیمه قرارداد") },
            text = {
                Text("آیا مطمئن هستید که می‌خواهید فایل «${target.displayName}» را از ضمائم این قرارداد حذف کنید؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTarget = null
                        onRemoveAttachment?.invoke(target)
                    },
                    modifier = Modifier.testTag("contract_attachment_delete_confirm_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (allowAddControls) "contract_editor_attachments_section" else "contract_details_attachments_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AttachFile,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "ضمیمه فایل / تصویر قرارداد (${attachments.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (allowAddControls) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onPickDocuments != null) {
                    OutlinedButton(
                        onClick = onPickDocuments,
                        enabled = !isPickingAttachment,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_add_doc_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF / سند", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (onPickGalleryImages != null) {
                    OutlinedButton(
                        onClick = onPickGalleryImages,
                        enabled = !isPickingAttachment,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_add_gallery_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تصویر از گالری", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (onCaptureCamera != null) {
                    OutlinedButton(
                        onClick = onCaptureCamera,
                        enabled = !isPickingAttachment,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_capture_camera_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("عکس با دوربین", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (isPickingAttachment) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accent
                        )
                        Text(
                            text = "در حال کپی امن فایل در حافظه داخلی برنامه...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (attachments.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cloudTokens.cloudSurfaceElevated.copy(alpha = 0.7f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Text(
                    text = if (allowAddControls) {
                        "می‌توانید فایل PDF قرارداد، تصویر اسکن‌شده، عکس با دوربین یا اسناد تکمیلی را به‌صورت کاملاً آفلاین پیوست کنید."
                    } else {
                        "هیچ فایل یا تصویری به این قرارداد پیوست نشده است."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }
        }

        if (images.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                images.forEach { img ->
                    val resolvedFile = remember(img.id, img.fileName) {
                        ContractAttachmentStorage.resolveAttachmentFile(context, img)
                    }
                    val fileExists = remember(resolvedFile) {
                        resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cloudTokens.cloudSurfaceElevated,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(width = 110.dp, height = 100.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenAttachment(img) }
                            .testTag("contract_attachment_image_${img.id}")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (fileExists && resolvedFile != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(resolvedFile)
                                        .size(256)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = img.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BrokenImage,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Text(
                                        text = img.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ZoomIn,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = ContractAttachmentStorage.formatFileSize(img.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }

                            if (onRemoveAttachment != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .clickable { pendingDeleteTarget = img }
                                        .testTag("contract_remove_attachment_${img.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "حذف ضمیمه ${img.displayName}",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (documents.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                documents.forEach { doc ->
                    val fileExists = remember(doc.id, doc.fileName) {
                        ContractAttachmentStorage.fileExists(context, doc)
                    }
                    val icon = when {
                        doc.isPdf -> Icons.Rounded.PictureAsPdf
                        doc.isTextPreviewable -> Icons.Rounded.Terminal
                        else -> Icons.Rounded.Description
                    }
                    val badgeColor = when {
                        doc.isPdf -> MaterialTheme.colorScheme.error
                        doc.isTextPreviewable -> accent
                        else -> MaterialTheme.colorScheme.secondary
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cloudTokens.cloudSurfaceElevated,
                        border = BorderStroke(
                            width = 0.9.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                        ),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenAttachment(doc) }
                            .testTag("contract_attachment_doc_${doc.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = badgeColor.copy(alpha = if (cloudTokens.isDark) 0.22f else 0.12f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = doc.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = doc.typeBadgeFa,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = ContractAttachmentStorage.formatFileSize(doc.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!fileExists) {
                                        Text(
                                            text = "• ناموجود",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { onOpenAttachment(doc) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (doc.isPdf || doc.isTextPreviewable) {
                                        Icons.Rounded.Visibility
                                    } else {
                                        Icons.AutoMirrored.Rounded.OpenInNew
                                    },
                                    contentDescription = "مشاهده ضمیمه ${doc.displayName}",
                                    tint = accent
                                )
                            }

                            if (onRemoveAttachment != null) {
                                IconButton(
                                    onClick = { pendingDeleteTarget = doc },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("contract_remove_attachment_${doc.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "حذف ضمیمه ${doc.displayName}",
                                        tint = MaterialTheme.colorScheme.error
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

private class ContractPdfHolder(
    val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer,
    val mutex: Mutex = Mutex()
) {
    val pageCount: Int get() = renderer.pageCount

    fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
fun ContractAttachmentPreviewDialog(
    attachment: ContractAttachmentItem,
    onDismiss: () -> Unit,
    onOpenExternal: (ContractAttachmentItem) -> Unit,
    onShare: (ContractAttachmentItem) -> Unit,
    onCopyText: (String) -> Unit
) {
    val context = LocalContext.current
    val resolvedFile = remember(attachment.id, attachment.fileName) {
        ContractAttachmentStorage.resolveAttachmentFile(context, attachment)
    }

    when {
        attachment.isImage -> {
            ContractImagePreviewDialog(
                attachment = attachment,
                resolvedFile = resolvedFile,
                onDismiss = onDismiss,
                onOpenExternal = { onOpenExternal(attachment) },
                onShare = { onShare(attachment) }
            )
        }
        attachment.isPdf -> {
            ContractPdfPreviewDialog(
                attachment = attachment,
                resolvedFile = resolvedFile,
                onDismiss = onDismiss,
                onOpenExternal = { onOpenExternal(attachment) },
                onShare = { onShare(attachment) }
            )
        }
        attachment.isTextPreviewable -> {
            ContractTextPreviewDialog(
                attachment = attachment,
                onDismiss = onDismiss,
                onCopyText = onCopyText,
                onOpenExternal = { onOpenExternal(attachment) },
                onShare = { onShare(attachment) }
            )
        }
        else -> {
            LaunchedEffect(attachment.id) {
                onOpenExternal(attachment)
                onDismiss()
            }
        }
    }
}

@Composable
private fun ContractImagePreviewDialog(
    attachment: ContractAttachmentItem,
    resolvedFile: File?,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    var scale by remember(attachment.id) { mutableFloatStateOf(1f) }
    var offset by remember(attachment.id) { mutableStateOf(Offset.Zero) }
    val exists = remember(resolvedFile) {
        resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (cloudTokens.isDark) Color(0xFF060B14) else Color(0xFF0F172A))
                .testTag("contract_attachment_image_preview")
        ) {
            if (!exists || resolvedFile == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFF8A80),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "فایل تصویر قرارداد در حافظه داخلی یافت نشد.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                AsyncImage(
                    model = resolvedFile,
                    contentDescription = attachment.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(attachment.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 8f)
                                scale = nextScale
                                offset = if (nextScale > 1.01f) {
                                    Offset(offset.x + pan.x, offset.y + pan.y)
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                        .pointerInput(attachment.id) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale < 2.2f) {
                                        scale = 2.8f
                                    } else {
                                        scale = 1f
                                        offset = Offset.Zero
                                    }
                                }
                            )
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }

            Surface(
                color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attachment.displayName,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "تصویر قرارداد • ${ContractAttachmentStorage.formatFileSize(attachment.sizeBytes)} • ${(scale * 100f).roundToInt()}%",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenExternal,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "باز کردن خارجی",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "اشتراک‌گذاری",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("contract_preview_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "بستن پیش‌نمایش",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (exists) {
                Surface(
                    color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.cloudSurfaceElevated,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = (scale / 1.4f).coerceIn(1f, 8f)
                                        scale = next
                                        if (next <= 1.01f) offset = Offset.Zero
                                    },
                                    enabled = scale > 1.02f,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "کوچک‌نمایی")
                                }
                                Text(
                                    text = "${(scale * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    onClick = { scale = (scale * 1.4f).coerceIn(1f, 8f) },
                                    enabled = scale < 7.9f,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "بزرگ‌نمایی")
                                }
                            }
                        }

                        TextButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            },
                            enabled = scale > 1.02f || offset != Offset.Zero
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("بازنشانی نما")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContractPdfPreviewDialog(
    attachment: ContractAttachmentItem,
    resolvedFile: File?,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    val cloudTokens = LocalCloudTokens.current
    var scale by remember(attachment.id) { mutableFloatStateOf(1f) }
    var offset by remember(attachment.id) { mutableStateOf(Offset.Zero) }
    var currentPageIndex by remember(attachment.id) { mutableIntStateOf(0) }
    var pageCount by remember(attachment.id) { mutableIntStateOf(0) }
    var renderedBitmap by remember(attachment.id) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(attachment.id) { mutableStateOf(true) }
    var errorMsg by remember(attachment.id) { mutableStateOf<String?>(null) }
    var pdfHolder by remember(attachment.id) { mutableStateOf<ContractPdfHolder?>(null) }

    DisposableEffect(attachment.id) {
        onDispose {
            pdfHolder?.close()
            pdfHolder = null
            renderedBitmap = null
        }
    }

    LaunchedEffect(attachment.id, resolvedFile) {
        isLoading = true
        errorMsg = null
        if (resolvedFile == null || !resolvedFile.exists() || resolvedFile.length() <= 0L) {
            errorMsg = "فایل PDF قرارداد در حافظه داخلی یافت نشد."
            isLoading = false
            return@LaunchedEffect
        }
        val openResult = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(resolvedFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    pfd.close()
                    error("این سند PDF صفحه‌ای ندارد.")
                }
                ContractPdfHolder(pfd, renderer)
            }
        }
        openResult.onSuccess { holder ->
            pdfHolder?.close()
            pdfHolder = holder
            pageCount = holder.pageCount
            currentPageIndex = 0
        }.onFailure { err ->
            errorMsg = err.localizedMessage ?: "امکان پیش‌نمایش این فایل PDF وجود ندارد."
            isLoading = false
        }
    }

    LaunchedEffect(pdfHolder, currentPageIndex) {
        val holder = pdfHolder ?: return@LaunchedEffect
        isLoading = true
        errorMsg = null
        val renderResult = withContext(Dispatchers.IO) {
            holder.mutex.withLock {
                runCatching {
                    val safeIdx = currentPageIndex.coerceIn(0, (holder.pageCount - 1).coerceAtLeast(0))
                    val page = holder.renderer.openPage(safeIdx)
                    try {
                        val pageW = page.width.coerceAtLeast(1)
                        val pageH = page.height.coerceAtLeast(1)
                        val caps = listOf(2400, 1800, 1200)
                        var bitmapOut: Bitmap? = null
                        for (cap in caps) {
                            try {
                                val desiredW = (pageW * 2.5f).roundToInt()
                                val desiredH = (pageH * 2.5f).roundToInt()
                                val maxSide = maxOf(desiredW, desiredH).coerceAtLeast(1)
                                val down = if (maxSide > cap) cap.toFloat() / maxSide.toFloat() else 1f
                                val w = (desiredW * down).roundToInt().coerceIn(1, cap)
                                val h = (desiredH * down).roundToInt().coerceIn(1, cap)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(AndroidColor.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmapOut = bmp
                                break
                            } catch (_: OutOfMemoryError) {
                                System.gc()
                            }
                        }
                        bitmapOut ?: error("کمبود حافظه برای نمایش صفحه PDF")
                    } finally {
                        page.close()
                    }
                }
            }
        }
        renderResult.onSuccess { bmp ->
            renderedBitmap = bmp
            scale = 1f
            offset = Offset.Zero
        }.onFailure { err ->
            errorMsg = err.localizedMessage ?: "خطا در رندر صفحه PDF"
        }
        isLoading = false
    }

    val pageImageBitmap: ImageBitmap? = remember(renderedBitmap) {
        renderedBitmap?.asImageBitmap()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (cloudTokens.isDark) Color(0xFF060B14) else Color(0xFF0F172A))
                .testTag("contract_attachment_pdf_preview")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(attachment.id, currentPageIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 8f)
                            scale = nextScale
                            offset = if (nextScale > 1.01f) {
                                Offset(offset.x + pan.x, offset.y + pan.y)
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .pointerInput(attachment.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale < 2.2f) {
                                    scale = 2.8f
                                } else {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    errorMsg != null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF8A80),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = errorMsg.orEmpty(),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            CloudPillButton(
                                text = "باز کردن با برنامه خارجی",
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                onClick = onOpenExternal
                            )
                        }
                    }
                    pageImageBitmap != null -> {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val imgW = pageImageBitmap.width.toFloat().coerceAtLeast(1f)
                            val imgH = pageImageBitmap.height.toFloat().coerceAtLeast(1f)
                            val fitScale = minOf(size.width / imgW, size.height / imgH)
                            val dstW = imgW * fitScale * scale
                            val dstH = imgH * fitScale * scale
                            val dstLeft = size.width / 2f - dstW / 2f + offset.x
                            val dstTop = size.height / 2f - dstH / 2f + offset.y
                            drawImage(
                                image = pageImageBitmap,
                                dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                                dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1)),
                                filterQuality = FilterQuality.High
                            )
                        }
                    }
                }
                if (isLoading) {
                    CircularProgressIndicator(color = cloudTokens.navContractsAccent)
                }
            }

            Surface(
                color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attachment.displayName,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "سند PDF قرارداد • ${ContractAttachmentStorage.formatFileSize(attachment.sizeBytes)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenExternal,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "باز کردن در برنامه دیگر"
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری")
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("contract_preview_close_btn")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "بستن")
                        }
                    }
                }
            }

            Surface(
                color = cloudTokens.cloudSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pageCount > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "صفحه ${currentPageIndex + 1} از $pageCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { if (currentPageIndex > 0) currentPageIndex -= 1 },
                                    enabled = currentPageIndex > 0 && !isLoading,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("contract_pdf_prev_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "صفحه قبل")
                                }
                                IconButton(
                                    onClick = { if (currentPageIndex < pageCount - 1) currentPageIndex += 1 },
                                    enabled = currentPageIndex < pageCount - 1 && !isLoading,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("contract_pdf_next_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "صفحه بعد")
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.cloudSurfaceElevated,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = (scale / 1.4f).coerceIn(1f, 8f)
                                        scale = next
                                        if (next <= 1.01f) offset = Offset.Zero
                                    },
                                    enabled = scale > 1.02f,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "کوچک‌نمایی")
                                }
                                Text(
                                    text = "${(scale * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    onClick = { scale = (scale * 1.4f).coerceIn(1f, 8f) },
                                    enabled = scale < 7.9f,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "بزرگ‌نمایی")
                                }
                            }
                        }

                        TextButton(onClick = onOpenExternal) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("نمایشگر خارجی")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContractTextPreviewDialog(
    attachment: ContractAttachmentItem,
    onDismiss: () -> Unit,
    onCopyText: (String) -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    var isLoading by remember(attachment.id) { mutableStateOf(true) }
    var content by remember(attachment.id) { mutableStateOf<String?>(null) }
    var errorMsg by remember(attachment.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(attachment.id) {
        isLoading = true
        ContractAttachmentStorage.readTextPreview(context, attachment)
            .onSuccess { content = it }
            .onFailure { errorMsg = it.localizedMessage }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CloudSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("contract_attachment_text_preview"),
            cornerRadius = 26.dp,
            elevation = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = attachment.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ContractAttachmentStorage.formatFileSize(attachment.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contract_preview_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "بستن")
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    errorMsg != null -> {
                        Text(
                            text = "خطا در خواندن فایل: $errorMsg",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    else -> {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 360.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(TerminalBg)
                                    .border(1.dp, TerminalBorder, RoundedCornerShape(16.dp))
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = content.orEmpty(),
                                    style = CodeTextStyle,
                                    color = TerminalText
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!content.isNullOrBlank()) {
                        CloudPillButton(
                            text = "کپی متن",
                            icon = Icons.Rounded.ContentCopy,
                            isCompact = true,
                            onClick = { onCopyText(content.orEmpty()) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    CloudPillButton(
                        text = "باز کردن",
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.secondary,
                        onClick = onOpenExternal,
                        modifier = Modifier.weight(1f)
                    )
                    CloudPillButton(
                        text = "ارسال",
                        icon = Icons.Rounded.Share,
                        isCompact = true,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onShare
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.VaultPhotoAttachment
import com.example.data.local.VaultPhotoStorage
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

private class VaultPdfDocumentSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    val pageCount: Int get() = renderer.pageCount
    private val mutex = Mutex()

    suspend fun renderPage(index: Int, maxDimPx: Int = 1800): Bitmap? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (index !in 0 until renderer.pageCount) return@withContext null
            renderer.openPage(index).use { page ->
                val scale = (maxDimPx.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1))
                    .coerceIn(0.6f, 3f)
                val targetW = (page.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (page.height * scale).roundToInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(AndroidColor.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
internal fun VaultAttachmentDeleteConfirmDialog(
    attachment: VaultPhotoAttachment,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حذف پیوست") },
        text = { Text("آیا مطمئن هستید که می‌خواهید فایل «${attachment.displayName}» را حذف کنید؟") },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("vault_photo_confirm_delete_btn")
            ) {
                Text("حذف", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
fun VaultPhotoPreviewDialog(
    photo: VaultPhotoAttachment,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val resolvedFile = remember(photo.id, photo.fileName) {
        VaultPhotoStorage.resolvePhotoFile(context, photo)
    }

    val openExternal: () -> Unit = {
        VaultPhotoStorage.openExternalFile(context, photo).onFailure { err ->
            Toast.makeText(
                context,
                err.localizedMessage ?: "خطا در باز کردن فایل",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val shareFile: () -> Unit = {
        VaultPhotoStorage.shareAttachmentFile(context, photo).onFailure { err ->
            Toast.makeText(
                context,
                err.localizedMessage ?: "خطا در اشتراک‌گذاری فایل",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    when {
        photo.isImage -> VaultImageAttachmentPreviewDialog(
            attachment = photo,
            resolvedFile = resolvedFile,
            onDismiss = onDismiss,
            onOpenExternal = openExternal,
            onShare = shareFile,
            onDelete = onDelete
        )
        photo.isPdf -> VaultPdfAttachmentPreviewDialog(
            attachment = photo,
            resolvedFile = resolvedFile,
            onDismiss = onDismiss,
            onOpenExternal = openExternal,
            onShare = shareFile,
            onDelete = onDelete
        )
        photo.isTextPreviewable -> VaultTextAttachmentPreviewDialog(
            attachment = photo,
            onDismiss = onDismiss,
            onCopyText = { text ->
                clipboard.setText(AnnotatedString(text))
                Toast.makeText(context, "متن فایل کپی شد", Toast.LENGTH_SHORT).show()
            },
            onOpenExternal = openExternal,
            onShare = shareFile,
            onDelete = onDelete
        )
        else -> VaultGenericAttachmentPreviewDialog(
            attachment = photo,
            resolvedFile = resolvedFile,
            onDismiss = onDismiss,
            onOpenExternal = openExternal,
            onShare = shareFile,
            onDelete = onDelete
        )
    }
}

@Composable
private fun VaultPreviewTopBar(
    attachment: VaultPhotoAttachment,
    subtitle: String = VaultPhotoStorage.formatFileSize(attachment.sizeBytes),
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onRequestDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cloudTokens = LocalCloudTokens.current
    Surface(
        color = cloudTokens.cloudSurface.copy(alpha = 0.96f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${attachment.typeBadgeFa} • $subtitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenExternal,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_attachment_open_external_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "باز کردن با برنامه دیگر",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_attachment_share_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "اشتراک‌گذاری فایل"
                    )
                }
                if (onRequestDelete != null) {
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("vault_photo_preview_delete_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف پیوست",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_photo_preview_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "بستن پیش‌نمایش"
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultImageAttachmentPreviewDialog(
    attachment: VaultPhotoAttachment,
    resolvedFile: File?,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val cloudTokens = LocalCloudTokens.current
    val exists = remember(resolvedFile) {
        resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L
    }
    var scale by remember(attachment.id) { mutableFloatStateOf(1f) }
    var offset by remember(attachment.id) { mutableStateOf(Offset.Zero) }
    var showDeleteConfirm by remember(attachment.id) { mutableStateOf(false) }

    if (showDeleteConfirm && onDelete != null) {
        VaultAttachmentDeleteConfirmDialog(
            attachment = attachment,
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false }
        )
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
                .testTag("vault_photo_preview_dialog")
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
                        text = "فایل تصویر در حافظه داخلی یافت نشد.",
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

            VaultPreviewTopBar(
                attachment = attachment,
                onOpenExternal = onOpenExternal,
                onShare = onShare,
                onRequestDelete = onDelete?.let { { showDeleteConfirm = true } },
                onDismiss = onDismiss,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable
private fun VaultPdfAttachmentPreviewDialog(
    attachment: VaultPhotoAttachment,
    resolvedFile: File?,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val cloudTokens = LocalCloudTokens.current
    var showDeleteConfirm by remember(attachment.id) { mutableStateOf(false) }
    var session by remember(attachment.id, resolvedFile) { mutableStateOf<VaultPdfDocumentSession?>(null) }
    var loadError by remember(attachment.id, resolvedFile) { mutableStateOf<String?>(null) }
    var isOpening by remember(attachment.id, resolvedFile) { mutableStateOf(true) }
    var pageIndex by remember(attachment.id) { mutableIntStateOf(0) }
    var pageBitmap by remember(attachment.id) { mutableStateOf<ImageBitmap?>(null) }
    var isRenderingPage by remember(attachment.id) { mutableStateOf(false) }
    var zoom by remember(attachment.id) { mutableFloatStateOf(1f) }
    var pan by remember(attachment.id) { mutableStateOf(Offset.Zero) }

    if (showDeleteConfirm && onDelete != null) {
        VaultAttachmentDeleteConfirmDialog(
            attachment = attachment,
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    LaunchedEffect(attachment.id, resolvedFile) {
        isOpening = true
        loadError = null
        val file = resolvedFile
        if (file == null || !file.exists() || file.length() <= 0L) {
            loadError = "فایل PDF در حافظه داخلی یافت نشد."
            isOpening = false
            return@LaunchedEffect
        }
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    pfd.close()
                    error("فایل PDF خالی است.")
                }
                VaultPdfDocumentSession(pfd, renderer)
            }
        }
        opened.onSuccess {
            session = it
            pageIndex = 0
            zoom = 1f
            pan = Offset.Zero
        }.onFailure { err ->
            loadError = err.localizedMessage ?: "نمایش مستقیم این PDF امکان‌پذیر نیست."
        }
        isOpening = false
    }

    DisposableEffect(session) {
        val current = session
        onDispose { current?.close() }
    }

    LaunchedEffect(session, pageIndex) {
        val current = session ?: return@LaunchedEffect
        isRenderingPage = true
        val bmp = current.renderPage(pageIndex)
        pageBitmap = bmp?.asImageBitmap()
        zoom = 1f
        pan = Offset.Zero
        isRenderingPage = false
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
                .testTag("vault_pdf_preview_dialog")
        ) {
            when {
                isOpening -> {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                loadError != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = Color(0xFFFF8A80),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = loadError.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onOpenExternal) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("باز کردن با برنامه PDF")
                        }
                    }
                }
                else -> {
                    val bmp = pageBitmap
                    if (isRenderingPage || bmp == null) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 80.dp, bottom = 76.dp)
                                .pointerInput(attachment.id, pageIndex) {
                                    detectTransformGestures { _, delta, scaleChange, _ ->
                                        val nextZoom = (zoom * scaleChange).coerceIn(1f, 5f)
                                        zoom = nextZoom
                                        pan = if (nextZoom > 1.01f) {
                                            Offset(pan.x + delta.x, pan.y + delta.y)
                                        } else {
                                            Offset.Zero
                                        }
                                    }
                                }
                                .graphicsLayer(
                                    scaleX = zoom,
                                    scaleY = zoom,
                                    translationX = pan.x,
                                    translationY = pan.y
                                )
                        ) {
                            val ratio = minOf(
                                size.width / bmp.width.toFloat(),
                                size.height / bmp.height.toFloat()
                            )
                            val drawW = (bmp.width * ratio).roundToInt()
                            val drawH = (bmp.height * ratio).roundToInt()
                            val offsetX = ((size.width - drawW) / 2f).roundToInt()
                            val offsetY = ((size.height - drawH) / 2f).roundToInt()
                            drawImage(
                                image = bmp,
                                dstOffset = IntOffset(offsetX, offsetY),
                                dstSize = IntSize(drawW, drawH),
                                filterQuality = FilterQuality.Medium
                            )
                        }
                    }
                }
            }

            VaultPreviewTopBar(
                attachment = attachment,
                subtitle = session?.let { "صفحه ${pageIndex + 1} از ${it.pageCount} • ${VaultPhotoStorage.formatFileSize(attachment.sizeBytes)}" }
                    ?: VaultPhotoStorage.formatFileSize(attachment.sizeBytes),
                onOpenExternal = onOpenExternal,
                onShare = onShare,
                onRequestDelete = onDelete?.let { { showDeleteConfirm = true } },
                onDismiss = onDismiss,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            session?.let { activeSession ->
                Surface(
                    color = cloudTokens.cloudSurface.copy(alpha = 0.95f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (pageIndex > 0) pageIndex-- },
                                enabled = pageIndex > 0,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "صفحه قبل")
                            }
                            Text(
                                text = "${pageIndex + 1} / ${activeSession.pageCount}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { if (pageIndex < activeSession.pageCount - 1) pageIndex++ },
                                enabled = pageIndex < activeSession.pageCount - 1,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "صفحه بعد")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    zoom = (zoom - 0.5f).coerceAtLeast(1f)
                                    if (zoom <= 1.01f) pan = Offset.Zero
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "کوچک‌نمایی")
                            }
                            IconButton(
                                onClick = { zoom = (zoom + 0.5f).coerceAtMost(5f) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "بزرگ‌نمایی")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultTextAttachmentPreviewDialog(
    attachment: VaultPhotoAttachment,
    onDismiss: () -> Unit,
    onCopyText: (String) -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    var showDeleteConfirm by remember(attachment.id) { mutableStateOf(false) }
    var textContent by remember(attachment.id) { mutableStateOf<String?>(null) }
    var loadError by remember(attachment.id) { mutableStateOf<String?>(null) }

    if (showDeleteConfirm && onDelete != null) {
        VaultAttachmentDeleteConfirmDialog(
            attachment = attachment,
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    LaunchedEffect(attachment.id) {
        val res = VaultPhotoStorage.readTextPreview(context, attachment)
        res.onSuccess { textContent = it }
            .onFailure { loadError = it.localizedMessage ?: "خطا در خواندن فایل متنی" }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .testTag("vault_text_preview_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                VaultPreviewTopBar(
                    attachment = attachment,
                    onOpenExternal = onOpenExternal,
                    onShare = onShare,
                    onRequestDelete = onDelete?.let { { showDeleteConfirm = true } },
                    onDismiss = onDismiss
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        loadError != null -> {
                            Text(
                                text = loadError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        textContent == null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Terminal,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "پیش‌نمایش متن / کانفیگ",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onCopyText(textContent.orEmpty()) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("کپی متن")
                                }
                            }

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .background(TerminalBg, RoundedCornerShape(14.dp))
                                        .border(1.dp, TerminalBorder, RoundedCornerShape(14.dp))
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = textContent.orEmpty(),
                                        style = CodeTextStyle,
                                        color = TerminalText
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

@Composable
private fun VaultGenericAttachmentPreviewDialog(
    attachment: VaultPhotoAttachment,
    resolvedFile: File?,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val cloudTokens = LocalCloudTokens.current
    val exists = remember(resolvedFile) {
        resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L
    }
    var showDeleteConfirm by remember(attachment.id) { mutableStateOf(false) }

    if (showDeleteConfirm && onDelete != null) {
        VaultAttachmentDeleteConfirmDialog(
            attachment = attachment,
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp)
                .testTag("vault_generic_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cloudTokens.navVaultAccent.copy(alpha = 0.14f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (attachment.isPdf) Icons.Rounded.PictureAsPdf else if (attachment.isTextPreviewable) Icons.Rounded.Description else Icons.Rounded.AttachFile,
                            contentDescription = null,
                            tint = cloudTokens.navVaultAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${attachment.typeBadgeFa} • ${VaultPhotoStorage.formatFileSize(attachment.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!exists) {
                    Text(
                        text = "این فایل در حافظه داخلی یافت نشد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenExternal,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("باز کردن")
                        }
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اشتراک")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onDelete != null) {
                        TextButton(onClick = { showDeleteConfirm = true }) {
                            Text("حذف فایل", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    TextButton(onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }
        }
    }
}

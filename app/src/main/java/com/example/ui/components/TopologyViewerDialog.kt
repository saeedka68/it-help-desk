package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DecodedTopologyBitmap
import com.example.data.local.DecodedTopologyRegion
import com.example.data.local.TopologyImageLoader
import com.example.data.local.TopologyMapEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 6f // >= 5x required zoom
private const val DOUBLE_TAP_ZOOM = 3f
private const val REGION_REFINE_ZOOM_THRESHOLD = 1.6f

private class PdfDocumentHolder(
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
fun TopologyViewerDialog(
    topologyMap: TopologyMapEntity,
    onDismiss: () -> Unit,
    onEdit: (TopologyMapEntity) -> Unit,
    onShare: (TopologyMapEntity) -> Unit,
    onDelete: (TopologyMapEntity) -> Unit
) {
    val isPdf = topologyMap.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true)
    val density = LocalDensity.current
    val verticalOverlayAllowancePx = remember(density) { with(density) { 150.dp.toPx() } }

    var scale by remember(topologyMap.id) { mutableFloatStateOf(1f) }
    var offset by remember(topologyMap.id) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // High-resolution image state
    var decodedImage by remember(topologyMap.id, topologyMap.filePath) {
        mutableStateOf<DecodedTopologyBitmap?>(null)
    }
    var detailRegion by remember(topologyMap.id, topologyMap.filePath) {
        mutableStateOf<DecodedTopologyRegion?>(null)
    }
    var isImageLoading by remember(topologyMap.id, topologyMap.filePath) {
        mutableStateOf(!isPdf)
    }

    // PDF state
    var currentPageIndex by remember(topologyMap.id) { mutableIntStateOf(0) }
    var pageCount by remember(topologyMap.id) { mutableIntStateOf(0) }
    var renderedPdfBitmap by remember(topologyMap.id) { mutableStateOf<Bitmap?>(null) }
    var isPdfLoading by remember(topologyMap.id) { mutableStateOf(isPdf) }
    var viewerError by remember(topologyMap.id) { mutableStateOf<String?>(null) }
    var pdfHolder by remember(topologyMap.id, topologyMap.filePath) { mutableStateOf<PdfDocumentHolder?>(null) }

    val activeContentWidth = if (isPdf) {
        renderedPdfBitmap?.width ?: 0
    } else {
        decodedImage?.bitmap?.width ?: 0
    }
    val activeContentHeight = if (isPdf) {
        renderedPdfBitmap?.height ?: 0
    } else {
        decodedImage?.bitmap?.height ?: 0
    }

    fun computeFittedSize(): Pair<Float, Float> {
        val vw = viewportSize.width.toFloat()
        val vh = viewportSize.height.toFloat()
        if (vw <= 0f || vh <= 0f) return 0f to 0f
        if (activeContentWidth <= 0 || activeContentHeight <= 0) return vw to vh
        val fitScale = minOf(vw / activeContentWidth.toFloat(), vh / activeContentHeight.toFloat())
        return (activeContentWidth * fitScale) to (activeContentHeight * fitScale)
    }

    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
        if (targetScale <= 1.01f || viewportSize.width == 0 || viewportSize.height == 0) {
            return Offset.Zero
        }
        val (fittedW, fittedH) = computeFittedSize()
        val scaledW = fittedW * targetScale
        val scaledH = fittedH * targetScale
        val maxX = ((scaledW - viewportSize.width.toFloat()) / 2f).coerceAtLeast(0f)
        val effectiveVisibleH = (viewportSize.height.toFloat() - verticalOverlayAllowancePx).coerceAtLeast(1f)
        val maxY = ((scaledH - effectiveVisibleH) / 2f).coerceAtLeast(0f)
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY)
        )
    }

    fun resetZoom() {
        scale = 1f
        offset = Offset.Zero
    }

    // Release heavy bitmap / renderer references cleanly on close or map switch
    DisposableEffect(topologyMap.id, topologyMap.filePath, isPdf) {
        if (pdfHolder != null) {
            pdfHolder?.close()
            pdfHolder = null
        }
        onDispose {
            pdfHolder?.close()
            pdfHolder = null
            renderedPdfBitmap = null
            decodedImage = null
            detailRegion = null
        }
    }

    // Load full-resolution (or OOM/texture-safe high-res) image or open native PdfRenderer
    LaunchedEffect(topologyMap.id, topologyMap.filePath, isPdf) {
        val file = File(topologyMap.filePath)
        if (!file.exists() || file.length() <= 0L) {
            viewerError = "فایل نقشه در حافظه داخلی یافت نشد یا خالی است."
            isImageLoading = false
            isPdfLoading = false
            return@LaunchedEffect
        }

        if (!isPdf) {
            isImageLoading = true
            isPdfLoading = false
            viewerError = null
            detailRegion = null
            val decodeResult = TopologyImageLoader.decodeHighResTopologyBitmap(file)
            decodeResult.onSuccess { decoded ->
                decodedImage = decoded
                resetZoom()
            }.onFailure { err ->
                decodedImage = null
                viewerError = when (err) {
                    is OutOfMemoryError -> "حافظه دستگاه برای نمایش این تصویر با کیفیت بالا کافی نیست."
                    else -> err.localizedMessage ?: "امکان نمایش تصویر نقشه وجود ندارد. ممکن است فایل آسیب دیده باشد."
                }
            }
            isImageLoading = false
            return@LaunchedEffect
        }

        isImageLoading = false
        isPdfLoading = true
        viewerError = null
        val openResult = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    pfd.close()
                    error("این فایل PDF هیچ صفحه‌ای ندارد.")
                }
                PdfDocumentHolder(pfd = pfd, renderer = renderer)
            }
        }
        openResult.onSuccess { holder ->
            pdfHolder?.close()
            pdfHolder = holder
            pageCount = holder.pageCount
            currentPageIndex = 0
        }.onFailure { err ->
            viewerError = "خطا در باز کردن فایل PDF: ${err.localizedMessage ?: "فایل نامعتبر یا آسیب‌دیده است."}"
            isPdfLoading = false
        }
    }

    // Progressive native-resolution region refinement for ultra-large (>4096px) topology images on deep zoom
    LaunchedEffect(decodedImage, scale, offset, viewportSize) {
        val img = decodedImage
        if (isPdf || img == null || !img.isDownsampled || !img.supportsRegionRefinement ||
            scale < REGION_REFINE_ZOOM_THRESHOLD || viewportSize.width <= 0 || viewportSize.height <= 0
        ) {
            if (detailRegion != null) detailRegion = null
            return@LaunchedEffect
        }

        delay(120L)
        val viewW = viewportSize.width.toFloat()
        val viewH = viewportSize.height.toFloat()
        val (fittedW, fittedH) = computeFittedSize()
        if (fittedW <= 0f || fittedH <= 0f) return@LaunchedEffect

        val scaledW = fittedW * scale
        val scaledH = fittedH * scale
        val rawLeft = ((0f - viewW / 2f - offset.x) / scaledW + 0.5f).coerceIn(0f, 1f)
        val rawRight = ((viewW - viewW / 2f - offset.x) / scaledW + 0.5f).coerceIn(0f, 1f)
        val rawTop = ((0f - viewH / 2f - offset.y) / scaledH + 0.5f).coerceIn(0f, 1f)
        val rawBottom = ((viewH - viewH / 2f - offset.y) / scaledH + 0.5f).coerceIn(0f, 1f)

        val padU = (rawRight - rawLeft) * 0.08f
        val padV = (rawBottom - rawTop) * 0.08f
        val region = TopologyImageLoader.decodeHighResRegion(
            file = File(topologyMap.filePath),
            originalWidth = img.originalWidth,
            originalHeight = img.originalHeight,
            leftFraction = (rawLeft - padU).coerceIn(0f, 1f),
            topFraction = (rawTop - padV).coerceIn(0f, 1f),
            rightFraction = (rawRight + padU).coerceIn(0f, 1f),
            bottomFraction = (rawBottom + padV).coerceIn(0f, 1f)
        )
        if (region != null) {
            detailRegion = region
        }
    }

    // Render active PDF page safely off UI thread with high-detail caps + OOM fallback
    LaunchedEffect(pdfHolder, currentPageIndex) {
        val holder = pdfHolder ?: return@LaunchedEffect
        isPdfLoading = true
        viewerError = null
        val renderResult = withContext(Dispatchers.IO) {
            holder.mutex.withLock {
                runCatching {
                    val safeIndex = currentPageIndex.coerceIn(0, (holder.pageCount - 1).coerceAtLeast(0))
                    val page = holder.renderer.openPage(safeIndex)
                    try {
                        val pageW = page.width.coerceAtLeast(1)
                        val pageH = page.height.coerceAtLeast(1)
                        val capCandidates = listOf(3400, 2600, 2000, 1500)
                        var rendered: Bitmap? = null
                        var lastOom: OutOfMemoryError? = null

                        for (maxDimCap in capCandidates) {
                            try {
                                val baseScale = 3.0f
                                val desiredW = (pageW * baseScale).roundToInt()
                                val desiredH = (pageH * baseScale).roundToInt()
                                val maxSide = maxOf(desiredW, desiredH)
                                val downscale = if (maxSide > maxDimCap) {
                                    maxDimCap.toFloat() / maxSide.toFloat()
                                } else {
                                    1f
                                }
                                val outW = (desiredW * downscale).roundToInt().coerceIn(1, maxDimCap)
                                val outH = (desiredH * downscale).roundToInt().coerceIn(1, maxDimCap)

                                val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(AndroidColor.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                rendered = bmp
                                break
                            } catch (oom: OutOfMemoryError) {
                                lastOom = oom
                                System.gc()
                            }
                        }
                        rendered ?: throw (lastOom ?: OutOfMemoryError("کمبود حافظه برای رندر PDF"))
                    } finally {
                        page.close()
                    }
                }
            }
        }
        renderResult.onSuccess { bmp ->
            renderedPdfBitmap = bmp
            resetZoom()
        }.onFailure { err ->
            viewerError = when (err) {
                is OutOfMemoryError -> "حافظه دستگاه برای رندر باکیفیت این صفحه PDF کافی نیست."
                else -> "خطا در نمایش صفحه PDF: ${err.localizedMessage ?: "نامشخص"}"
            }
        }
        isPdfLoading = false
    }

    val baseImageBitmap: ImageBitmap? = remember(isPdf, decodedImage, renderedPdfBitmap) {
        val rawBmp = if (isPdf) renderedPdfBitmap else decodedImage?.bitmap
        rawBmp?.asImageBitmap()
    }
    val regionImageBitmap: ImageBitmap? = remember(detailRegion) {
        detailRegion?.bitmap?.asImageBitmap()
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("حذف نقشه توپولوژی") },
            text = { Text("آیا مطمئن هستید که می‌خواهید نقشه «${topologyMap.title}» را حذف کنید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(topologyMap)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("topology_viewer_delete_confirm_btn")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("انصراف")
                }
            }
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
                .background(Color(0xFF060B14))
                .onSizeChanged { viewportSize = it }
        ) {
            // 1. High-Resolution Focal-Point Zoomable & Pannable Viewport
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(topologyMap.id, currentPageIndex) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val oldScale = scale
                            val newScale = (oldScale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            if (newScale <= MIN_ZOOM + 0.005f) {
                                scale = MIN_ZOOM
                                offset = Offset.Zero
                            } else {
                                val zoomFactor = if (oldScale > 0f) newScale / oldScale else 1f
                                val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                                val pivot = centroid - center
                                val focalOffset = (offset - pivot) * zoomFactor + pivot + pan
                                scale = newScale
                                offset = clampOffset(focalOffset, newScale)
                            }
                        }
                    }
                    .pointerInput(topologyMap.id) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                if (scale > 1.25f) {
                                    resetZoom()
                                } else {
                                    val oldScale = scale
                                    val targetScale = DOUBLE_TAP_ZOOM
                                    val zoomFactor = if (oldScale > 0f) targetScale / oldScale else targetScale
                                    val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                                    val pivot = tapOffset - center
                                    val focalOffset = (offset - pivot) * zoomFactor + pivot
                                    scale = targetScale
                                    offset = clampOffset(focalOffset, targetScale)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    viewerError != null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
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
                                text = viewerError.orEmpty(),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    baseImageBitmap != null -> {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .semantics { contentDescription = topologyMap.title }
                                .testTag("topology_viewer_canvas")
                        ) {
                            val imgW = baseImageBitmap.width.toFloat().coerceAtLeast(1f)
                            val imgH = baseImageBitmap.height.toFloat().coerceAtLeast(1f)
                            val fitScale = minOf(size.width / imgW, size.height / imgH)
                            val fittedW = imgW * fitScale
                            val fittedH = imgH * fitScale

                            val dstW = fittedW * scale
                            val dstH = fittedH * scale
                            val dstLeft = size.width / 2f - dstW / 2f + offset.x
                            val dstTop = size.height / 2f - dstH / 2f + offset.y

                            drawImage(
                                image = baseImageBitmap,
                                dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                                dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1)),
                                filterQuality = FilterQuality.High
                            )

                            val activeRegion = detailRegion
                            val activeRegionBmp = regionImageBitmap
                            if (!isPdf && activeRegion != null && activeRegionBmp != null &&
                                scale >= REGION_REFINE_ZOOM_THRESHOLD
                            ) {
                                val tileLeft = dstLeft + activeRegion.leftFraction * dstW
                                val tileTop = dstTop + activeRegion.topFraction * dstH
                                val tileW = (activeRegion.rightFraction - activeRegion.leftFraction) * dstW
                                val tileH = (activeRegion.bottomFraction - activeRegion.topFraction) * dstH
                                if (tileW >= 2f && tileH >= 2f) {
                                    drawImage(
                                        image = activeRegionBmp,
                                        dstOffset = IntOffset(tileLeft.roundToInt(), tileTop.roundToInt()),
                                        dstSize = IntSize(tileW.roundToInt().coerceAtLeast(1), tileH.roundToInt().coerceAtLeast(1)),
                                        filterQuality = FilterQuality.High
                                    )
                                }
                            }
                        }
                    }
                }

                if ((isPdf && isPdfLoading) || (!isPdf && isImageLoading)) {
                    CircularProgressIndicator(
                        color = Color(0xFF22D3EE),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // 2. Top Overlay Header Bar (Title + Edit / Share / Delete / Close)
            Surface(
                color = Color(0xCC0A1322),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = topologyMap.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            if (topologyMap.category.isNotBlank()) add(topologyMap.category)
                            val imgInfo = decodedImage
                            if (!isPdf && imgInfo != null) {
                                add("تصویر ${imgInfo.originalWidth}×${imgInfo.originalHeight}")
                            } else {
                                add(if (isPdf) "PDF" else "تصویر")
                            }
                            add("بزرگ‌نمایی ${(scale * 10).roundToInt() / 10f}×")
                        }.joinToString("  •  ")
                        Text(
                            text = meta,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onEdit(topologyMap) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topology_viewer_edit_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "ویرایش مشخصات نقشه",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = { onShare(topologyMap) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topology_viewer_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "اشتراک‌گذاری فایل نقشه",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topology_viewer_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف نقشه",
                                tint = Color(0xFFFF8A80)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topology_viewer_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "بستن نمایشگر",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // 3. Bottom Floating Controls (Reset Zoom + Multi-Page PDF Navigation)
            Surface(
                color = Color(0xCC0A1322),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledTonalButton(
                        onClick = { resetZoom() },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF0E7490),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("topology_viewer_reset_zoom_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "بازنشانی زوم",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isPdf && pageCount > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentPageIndex > 0) currentPageIndex -= 1
                                },
                                enabled = currentPageIndex > 0 && !isPdfLoading,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topology_pdf_prev_page_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "صفحه قبل",
                                    tint = if (currentPageIndex > 0) Color.White else Color.White.copy(alpha = 0.35f)
                                )
                            }
                            Text(
                                text = "صفحه ${currentPageIndex + 1} از $pageCount",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = {
                                    if (currentPageIndex < pageCount - 1) currentPageIndex += 1
                                },
                                enabled = currentPageIndex < pageCount - 1 && !isPdfLoading,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topology_pdf_next_page_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "صفحه بعد",
                                    tint = if (currentPageIndex < pageCount - 1) Color.White else Color.White.copy(alpha = 0.35f)
                                )
                            }
                        }
                    } else if (topologyMap.description.isNotBlank()) {
                        Text(
                            text = topologyMap.description,
                            color = Color.White.copy(alpha = 0.80f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DecodedTopologyBitmap
import com.example.data.local.DecodedTopologyRegion
import com.example.data.local.TopologyImageLoader
import com.example.data.local.TopologyMapEntity
import com.example.ui.theme.LocalCloudTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val TOPOLOGY_MIN_ZOOM = 1f
internal const val TOPOLOGY_MAX_ZOOM = 15f
private const val TOPOLOGY_MAX_DYNAMIC_ZOOM = 30f
private const val REGION_REFINE_ZOOM_THRESHOLD = 1.25f

internal fun nextDoubleTapZoomScale(currentScale: Float): Float {
    return when {
        currentScale < 2.8f -> 4f
        currentScale < 7.5f -> 10f
        else -> TOPOLOGY_MIN_ZOOM
    }
}

internal fun computeEffectiveMaxZoom(
    originalWidth: Int,
    originalHeight: Int,
    fittedWidth: Float,
    fittedHeight: Float
): Float {
    if (originalWidth <= 0 || originalHeight <= 0 || fittedWidth <= 0f || fittedHeight <= 0f) {
        return TOPOLOGY_MAX_ZOOM
    }
    val ratioW = originalWidth.toFloat() / fittedWidth
    val ratioH = originalHeight.toFloat() / fittedHeight
    val nativeScaleNeededForOneToOne = maxOf(ratioW, ratioH)
    return maxOf(TOPOLOGY_MAX_ZOOM, (nativeScaleNeededForOneToOne * 3.5f).coerceAtMost(TOPOLOGY_MAX_DYNAMIC_ZOOM))
}

internal fun computeFocalOffset(
    currentOffset: Offset,
    currentScale: Float,
    targetScale: Float,
    focalPoint: Offset,
    viewportSize: IntSize,
    pan: Offset = Offset.Zero
): Offset {
    if (targetScale <= TOPOLOGY_MIN_ZOOM + 0.005f) return Offset.Zero
    val safeOldScale = currentScale.coerceAtLeast(TOPOLOGY_MIN_ZOOM)
    val zoomFactor = targetScale / safeOldScale
    val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
    val pivot = focalPoint - center
    return (currentOffset - pivot) * zoomFactor + pivot + pan
}

internal fun clampPanOffset(
    candidate: Offset,
    targetScale: Float,
    fittedWidth: Float,
    fittedHeight: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    topBarHeightPx: Float,
    bottomBarHeightPx: Float
): Offset {
    if (targetScale <= TOPOLOGY_MIN_ZOOM + 0.005f || viewportWidth <= 0f || viewportHeight <= 0f) {
        return Offset.Zero
    }
    val scaledW = fittedWidth * targetScale
    val scaledH = fittedHeight * targetScale

    val maxX = ((scaledW - viewportWidth) / 2f).coerceAtLeast(0f)
    val clampedX = candidate.x.coerceIn(-maxX, maxX)

    val clearHeight = (viewportHeight - topBarHeightPx - bottomBarHeightPx).coerceAtLeast(1f)
    val clampedY = if (scaledH > clearHeight) {
        val minY = minOf(0f, viewportHeight / 2f - bottomBarHeightPx - scaledH / 2f)
        val maxY = maxOf(0f, topBarHeightPx + scaledH / 2f - viewportHeight / 2f)
        candidate.y.coerceIn(minY, maxY)
    } else {
        0f
    }

    return Offset(x = clampedX, y = clampedY)
}

internal fun formatZoomPercentage(scale: Float): String {
    return "${(scale * 100f).roundToInt()}%"
}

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
    val cloudTokens = LocalCloudTokens.current
    val isPdf = topologyMap.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true)
    val coroutineScope = rememberCoroutineScope()

    var scale by remember(topologyMap.id) { mutableFloatStateOf(TOPOLOGY_MIN_ZOOM) }
    var offset by remember(topologyMap.id) { mutableStateOf(Offset.Zero) }
    var zoomAnimationJob by remember(topologyMap.id) { mutableStateOf<Job?>(null) }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var topBarHeightPx by remember { mutableFloatStateOf(0f) }
    var bottomBarHeightPx by remember { mutableFloatStateOf(0f) }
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
    var pdfRegion by remember(topologyMap.id, currentPageIndex) {
        mutableStateOf<DecodedTopologyRegion?>(null)
    }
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

    val maxAllowedZoom = remember(decodedImage, activeContentWidth, activeContentHeight, viewportSize) {
        val (fittedW, fittedH) = computeFittedSize()
        val origW = if (isPdf) activeContentWidth else (decodedImage?.originalWidth ?: activeContentWidth)
        val origH = if (isPdf) activeContentHeight else (decodedImage?.originalHeight ?: activeContentHeight)
        computeEffectiveMaxZoom(origW, origH, fittedW, fittedH)
    }

    fun clampOffsetForViewport(candidate: Offset, targetScale: Float): Offset {
        val (fittedW, fittedH) = computeFittedSize()
        return clampPanOffset(
            candidate = candidate,
            targetScale = targetScale,
            fittedWidth = fittedW,
            fittedHeight = fittedH,
            viewportWidth = viewportSize.width.toFloat(),
            viewportHeight = viewportSize.height.toFloat(),
            topBarHeightPx = topBarHeightPx,
            bottomBarHeightPx = bottomBarHeightPx
        )
    }

    fun setZoomImmediate(targetScale: Float, targetOffset: Offset) {
        zoomAnimationJob?.cancel()
        zoomAnimationJob = null
        val clampedScale = targetScale.coerceIn(TOPOLOGY_MIN_ZOOM, maxAllowedZoom)
        scale = clampedScale
        offset = clampOffsetForViewport(targetOffset, clampedScale)
    }

    fun animateZoomTo(targetScale: Float, targetOffset: Offset) {
        zoomAnimationJob?.cancel()
        val startScale = scale
        val startOffset = offset
        val endScale = targetScale.coerceIn(TOPOLOGY_MIN_ZOOM, maxAllowedZoom)
        val endOffset = clampOffsetForViewport(targetOffset, endScale)

        zoomAnimationJob = coroutineScope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            ) { progress, _ ->
                scale = lerp(startScale, endScale, progress)
                offset = lerp(startOffset, endOffset, progress)
            }
            scale = endScale
            offset = endOffset
        }
    }

    fun stepZoomBy(multiplier: Float) {
        val targetScale = (scale * multiplier).coerceIn(TOPOLOGY_MIN_ZOOM, maxAllowedZoom)
        if (targetScale <= TOPOLOGY_MIN_ZOOM + 0.02f) {
            animateZoomTo(TOPOLOGY_MIN_ZOOM, Offset.Zero)
        } else {
            val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
            val targetOffset = computeFocalOffset(
                currentOffset = offset,
                currentScale = scale,
                targetScale = targetScale,
                focalPoint = center,
                viewportSize = viewportSize
            )
            animateZoomTo(targetScale, targetOffset)
        }
    }

    fun resetZoom(animated: Boolean = true) {
        if (animated) {
            animateZoomTo(TOPOLOGY_MIN_ZOOM, Offset.Zero)
        } else {
            setZoomImmediate(TOPOLOGY_MIN_ZOOM, Offset.Zero)
        }
    }

    // Release heavy bitmap / renderer references cleanly on close or map switch
    DisposableEffect(topologyMap.id, topologyMap.filePath, isPdf) {
        if (pdfHolder != null) {
            pdfHolder?.close()
            pdfHolder = null
        }
        onDispose {
            zoomAnimationJob?.cancel()
            pdfHolder?.close()
            pdfHolder = null
            renderedPdfBitmap = null
            pdfRegion = null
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
                resetZoom(animated = false)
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

    // Progressive native-resolution BitmapRegionDecoder refinement for large raster images
    LaunchedEffect(decodedImage, scale, offset, viewportSize) {
        val img = decodedImage
        if (isPdf || img == null || !img.isDownsampled || !img.supportsRegionRefinement ||
            scale < REGION_REFINE_ZOOM_THRESHOLD || viewportSize.width <= 0 || viewportSize.height <= 0
        ) {
            if (detailRegion != null) detailRegion = null
            return@LaunchedEffect
        }

        delay(60L)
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
            bottomFraction = (rawBottom + padV).coerceIn(0f, 1f),
            rotationDegrees = img.rotationDegrees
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
        pdfRegion = null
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
            resetZoom(animated = false)
        }.onFailure { err ->
            viewerError = when (err) {
                is OutOfMemoryError -> "حافظه دستگاه برای رندر باکیفیت این صفحه PDF کافی نیست."
                else -> "خطا در نمایش صفحه PDF: ${err.localizedMessage ?: "نامشخص"}"
            }
        }
        isPdfLoading = false
    }

    // Dynamic vector PDF region re-render when zoomed in past 1.8x so labels stay crisp up to 15x+
    LaunchedEffect(pdfHolder, currentPageIndex, renderedPdfBitmap, scale, offset, viewportSize) {
        val holder = pdfHolder
        if (!isPdf || holder == null || renderedPdfBitmap == null ||
            scale < 1.8f || viewportSize.width <= 0 || viewportSize.height <= 0
        ) {
            if (pdfRegion != null) pdfRegion = null
            return@LaunchedEffect
        }

        delay(70L)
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
        val lFrac = (rawLeft - padU).coerceIn(0f, 1f)
        val tFrac = (rawTop - padV).coerceIn(0f, 1f)
        val rFrac = (rawRight + padU).coerceIn(lFrac, 1f)
        val bFrac = (rawBottom + padV).coerceIn(tFrac, 1f)
        if (rFrac - lFrac < 0.005f || bFrac - tFrac < 0.005f) return@LaunchedEffect

        val tile = withContext(Dispatchers.IO) {
            holder.mutex.withLock {
                runCatching {
                    val safeIndex = currentPageIndex.coerceIn(0, (holder.pageCount - 1).coerceAtLeast(0))
                    val page = holder.renderer.openPage(safeIndex)
                    try {
                        val pageW = page.width.coerceAtLeast(1).toFloat()
                        val pageH = page.height.coerceAtLeast(1).toFloat()
                        val regionPdfW = ((rFrac - lFrac) * pageW).coerceAtLeast(1f)
                        val regionPdfH = ((bFrac - tFrac) * pageH).coerceAtLeast(1f)
                        val desiredW = ((rFrac - lFrac) * scaledW * 1.5f).roundToInt().coerceIn(64, 2400)
                        val desiredH = ((bFrac - tFrac) * scaledH * 1.5f).roundToInt().coerceIn(64, 2400)

                        val bmp = Bitmap.createBitmap(desiredW, desiredH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        val matrix = Matrix().apply {
                            setTranslate(-lFrac * pageW, -tFrac * pageH)
                            postScale(desiredW.toFloat() / regionPdfW, desiredH.toFloat() / regionPdfH)
                        }
                        page.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        DecodedTopologyRegion(
                            bitmap = bmp,
                            leftFraction = lFrac,
                            topFraction = tFrac,
                            rightFraction = rFrac,
                            bottomFraction = bFrac
                        )
                    } finally {
                        page.close()
                    }
                }.getOrNull()
            }
        }
        if (tile != null) {
            pdfRegion = tile
        }
    }

    val baseImageBitmap: ImageBitmap? = remember(isPdf, decodedImage, renderedPdfBitmap) {
        val rawBmp = if (isPdf) renderedPdfBitmap else decodedImage?.bitmap
        rawBmp?.asImageBitmap()
    }
    val activeDetailRegion = if (isPdf) pdfRegion else detailRegion
    val regionImageBitmap: ImageBitmap? = remember(activeDetailRegion) {
        activeDetailRegion?.bitmap?.asImageBitmap()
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
        val overlayBg = cloudTokens.cloudSurface.copy(alpha = 0.94f)
        val overlayBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        val overlayContent = MaterialTheme.colorScheme.onSurface
        val overlayMuted = MaterialTheme.colorScheme.onSurfaceVariant

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (cloudTokens.isDark) Color(0xFF060B14) else Color(0xFF0F172A))
                .onSizeChanged { viewportSize = it }
        ) {
            // 1. High-Resolution Focal-Point Zoomable (1x..15x+) & Edge-to-Edge Pannable Viewport
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(topologyMap.id, currentPageIndex, maxAllowedZoom) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val oldScale = scale
                            val newScale = (oldScale * zoom).coerceIn(TOPOLOGY_MIN_ZOOM, maxAllowedZoom)
                            if (newScale <= TOPOLOGY_MIN_ZOOM + 0.005f) {
                                setZoomImmediate(TOPOLOGY_MIN_ZOOM, Offset.Zero)
                            } else {
                                val focalOffset = computeFocalOffset(
                                    currentOffset = offset,
                                    currentScale = oldScale,
                                    targetScale = newScale,
                                    focalPoint = centroid,
                                    viewportSize = viewportSize,
                                    pan = pan
                                )
                                setZoomImmediate(newScale, focalOffset)
                            }
                        }
                    }
                    .pointerInput(topologyMap.id, maxAllowedZoom) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                val oldScale = scale
                                val nextScale = nextDoubleTapZoomScale(oldScale).coerceAtMost(maxAllowedZoom)
                                if (nextScale <= TOPOLOGY_MIN_ZOOM + 0.005f) {
                                    animateZoomTo(TOPOLOGY_MIN_ZOOM, Offset.Zero)
                                } else {
                                    val targetOffset = computeFocalOffset(
                                        currentOffset = offset,
                                        currentScale = oldScale,
                                        targetScale = nextScale,
                                        focalPoint = tapOffset,
                                        viewportSize = viewportSize
                                    )
                                    animateZoomTo(nextScale, targetOffset)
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

                            val region = activeDetailRegion
                            val regionBmp = regionImageBitmap
                            if (region != null && regionBmp != null && scale >= REGION_REFINE_ZOOM_THRESHOLD) {
                                val tileLeft = dstLeft + region.leftFraction * dstW
                                val tileTop = dstTop + region.topFraction * dstH
                                val tileW = (region.rightFraction - region.leftFraction) * dstW
                                val tileH = (region.bottomFraction - region.topFraction) * dstH
                                if (tileW >= 2f && tileH >= 2f) {
                                    drawImage(
                                        image = regionBmp,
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
                        color = cloudTokens.navTopologyAccent,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // 2. Top Overlay Header Bar (Title + Metadata + Actions)
            Surface(
                color = overlayBg,
                border = BorderStroke(0.75.dp, overlayBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .onSizeChanged { topBarHeightPx = it.height.toFloat() }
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
                            color = overlayContent,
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
                            add("بزرگ‌نمایی ${formatZoomPercentage(scale)}")
                        }.joinToString("  •  ")
                        Text(
                            text = meta,
                            color = overlayMuted,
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
                                tint = overlayContent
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
                                tint = overlayContent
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
                                tint = MaterialTheme.colorScheme.error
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
                                tint = overlayContent
                            )
                        }
                    }
                }
            }

            // 3. Bottom Overlay Control Dock (PDF Pages/Description + Compact Persian Zoom Controls)
            Surface(
                color = overlayBg,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                border = BorderStroke(0.75.dp, overlayBorder),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { bottomBarHeightPx = it.height.toFloat() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isPdf && pageCount > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "صفحه ${currentPageIndex + 1} از $pageCount",
                                color = overlayContent,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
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
                                        tint = if (currentPageIndex > 0) overlayContent else overlayMuted.copy(alpha = 0.4f)
                                    )
                                }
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
                                        tint = if (currentPageIndex < pageCount - 1) overlayContent else overlayMuted.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = overlayBorder.copy(alpha = 0.5f))
                    } else if (topologyMap.description.isNotBlank()) {
                        Text(
                            text = topologyMap.description,
                            color = overlayMuted,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val isZoomed = scale > TOPOLOGY_MIN_ZOOM + 0.03f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Compact (- | 100% | +) stepper pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cloudTokens.cloudSurfaceElevated,
                            border = BorderStroke(1.dp, overlayBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { stepZoomBy(1f / 1.5f) },
                                    enabled = scale > TOPOLOGY_MIN_ZOOM + 0.03f,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topology_viewer_zoom_out_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = "کاهش بزرگ‌نمایی",
                                        tint = if (scale > TOPOLOGY_MIN_ZOOM + 0.03f) {
                                            overlayContent
                                        } else {
                                            overlayMuted.copy(alpha = 0.4f)
                                        }
                                    )
                                }

                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isZoomed) {
                                            cloudTokens.navTopologyAccent.copy(alpha = 0.16f)
                                        } else {
                                            Color.Transparent
                                        }
                                    ) {
                                        Text(
                                            text = formatZoomPercentage(scale),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isZoomed) cloudTokens.navTopologyAccent else overlayContent,
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                .testTag("topology_viewer_zoom_badge")
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { stepZoomBy(1.5f) },
                                    enabled = scale < maxAllowedZoom - 0.05f,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topology_viewer_zoom_in_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "افزایش بزرگ‌نمایی",
                                        tint = if (scale < maxAllowedZoom - 0.05f) {
                                            overlayContent
                                        } else {
                                            overlayMuted.copy(alpha = 0.4f)
                                        }
                                    )
                                }
                            }
                        }

                        // Compact Persian "ریست" button
                        FilledTonalButton(
                            onClick = { resetZoom(animated = true) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isZoomed) {
                                    cloudTokens.navTopologyAccent
                                } else {
                                    cloudTokens.cloudSurfaceElevated
                                },
                                contentColor = if (isZoomed) Color.White else overlayContent
                            ),
                            border = if (isZoomed) null else BorderStroke(1.dp, overlayBorder),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topology_viewer_reset_zoom_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ریست",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

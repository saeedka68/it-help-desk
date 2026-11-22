package com.example.data.local

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class DecodedTopologyBitmap(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val rotationDegrees: Int,
    val supportsRegionRefinement: Boolean
) {
    val isDownsampled: Boolean
        get() = bitmap.width < originalWidth || bitmap.height < originalHeight
}

data class DecodedTopologyRegion(
    val bitmap: Bitmap,
    val leftFraction: Float,
    val topFraction: Float,
    val rightFraction: Float,
    val bottomFraction: Float
)

object TopologyImageLoader {

    // Safe across virtually all Android GPU texture limits (typically 4096px+)
    // while retaining razor-sharp detail for network topology diagrams.
    const val DEFAULT_MAX_TEXTURE_DIM = 4096
    private const val MAX_REGION_OUTPUT_DIM = 2048

    private data class ExifOrientationTransform(
        val rotationDegrees: Int,
        val flipHorizontal: Boolean,
        val flipVertical: Boolean
    ) {
        val isIdentity: Boolean
            get() = rotationDegrees == 0 && !flipHorizontal && !flipVertical

        val swapsDimensions: Boolean
            get() = rotationDegrees == 90 || rotationDegrees == 270
    }

    suspend fun decodeHighResTopologyBitmap(
        file: File,
        maxDimensionCap: Int = DEFAULT_MAX_TEXTURE_DIM
    ): Result<DecodedTopologyBitmap> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || file.length() <= 0L) {
                error("فایل تصویر نقشه در حافظه داخلی یافت نشد یا خالی است.")
            }

            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) {
                error("امکان خواندن ابعاد تصویر وجود ندارد. ممکن است فایل آسیب‌دیده باشد.")
            }

            val exifTransform = readExifTransform(file)
            val orientedOrigW = if (exifTransform.swapsDimensions) rawH else rawW
            val orientedOrigH = if (exifTransform.swapsDimensions) rawW else rawH

            val safeCap = maxDimensionCap.coerceAtLeast(512)
            val capCandidates = listOf(
                safeCap,
                (safeCap * 3) / 4,
                safeCap / 2,
                1536,
                1024
            ).distinct().filter { it in 1..safeCap }.sortedDescending()

            var decodedBitmap: Bitmap? = null
            var lastOom: OutOfMemoryError? = null

            for ((attemptIndex, cap) in capCandidates.withIndex()) {
                try {
                    val sampleSize = computeInitialSampleSize(
                        width = rawW,
                        height = rawH,
                        maxCap = cap,
                        forceExtraSubsampling = attemptIndex > 0
                    )
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = if (attemptIndex >= 3) {
                            Bitmap.Config.RGB_565
                        } else {
                            Bitmap.Config.ARGB_8888
                        }
                    }
                    val rawBmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                        ?: error("فایل تصویری قابل رمزگشایی نیست.")

                    val orientedBmp = applyExifTransformIfNeeded(rawBmp, exifTransform)
                    val boundedBmp = downscaleToMaxDimIfNeeded(orientedBmp, cap)
                    decodedBitmap = boundedBmp
                    break
                } catch (oom: OutOfMemoryError) {
                    lastOom = oom
                    System.gc()
                }
            }

            val finalBitmap = decodedBitmap ?: throw (lastOom ?: OutOfMemoryError("کمبود حافظه برای بارگذاری تصویر"))

            DecodedTopologyBitmap(
                bitmap = finalBitmap,
                originalWidth = orientedOrigW,
                originalHeight = orientedOrigH,
                rotationDegrees = exifTransform.rotationDegrees,
                supportsRegionRefinement = exifTransform.isIdentity
            )
        }
    }

    suspend fun decodeHighResRegion(
        file: File,
        originalWidth: Int,
        originalHeight: Int,
        leftFraction: Float,
        topFraction: Float,
        rightFraction: Float,
        bottomFraction: Float,
        maxRegionDim: Int = MAX_REGION_OUTPUT_DIM
    ): DecodedTopologyRegion? = withContext(Dispatchers.IO) {
        if (!file.exists() || originalWidth <= 0 || originalHeight <= 0) return@withContext null

        val lFrac = leftFraction.coerceIn(0f, 1f)
        val tFrac = topFraction.coerceIn(0f, 1f)
        val rFrac = rightFraction.coerceIn(lFrac, 1f)
        val bFrac = bottomFraction.coerceIn(tFrac, 1f)
        if (rFrac - lFrac < 0.002f || bFrac - tFrac < 0.002f) return@withContext null

        val pixelLeft = floor(lFrac * originalWidth).toInt().coerceIn(0, originalWidth - 1)
        val pixelTop = floor(tFrac * originalHeight).toInt().coerceIn(0, originalHeight - 1)
        val pixelRight = ceil(rFrac * originalWidth).toInt().coerceIn(pixelLeft + 1, originalWidth)
        val pixelBottom = ceil(bFrac * originalHeight).toInt().coerceIn(pixelTop + 1, originalHeight)

        val rect = Rect(pixelLeft, pixelTop, pixelRight, pixelBottom)
        val regionW = rect.width()
        val regionH = rect.height()
        if (regionW <= 0 || regionH <= 0) return@withContext null

        var decoder: BitmapRegionDecoder? = null
        try {
            decoder = openRegionDecoder(file) ?: return@withContext null
            val sampleSize = computeRegionSampleSize(regionW, regionH, maxRegionDim)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawTile = decoder.decodeRegion(rect, opts) ?: return@withContext null
            val boundedTile = downscaleToMaxDimIfNeeded(rawTile, maxRegionDim)
            DecodedTopologyRegion(
                bitmap = boundedTile,
                leftFraction = pixelLeft.toFloat() / originalWidth.toFloat(),
                topFraction = pixelTop.toFloat() / originalHeight.toFloat(),
                rightFraction = pixelRight.toFloat() / originalWidth.toFloat(),
                bottomFraction = pixelBottom.toFloat() / originalHeight.toFloat()
            )
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { decoder?.recycle() }
        }
    }

    internal fun computeInitialSampleSize(
        width: Int,
        height: Int,
        maxCap: Int,
        forceExtraSubsampling: Boolean = false
    ): Int {
        val maxSide = maxOf(width, height)
        if (maxSide <= maxCap && !forceExtraSubsampling) return 1

        var sample = 1
        // Keep decoded dimension >= maxCap when possible so we downscale smoothly to exact maxCap
        // instead of dropping straight to ~50% resolution (e.g., 5000px stays sample=1 -> 4096px).
        while ((maxSide / (sample * 2)) >= maxCap) {
            sample *= 2
        }
        if (forceExtraSubsampling && (maxSide / sample) > maxCap) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun computeRegionSampleSize(width: Int, height: Int, maxDim: Int): Int {
        val maxSide = maxOf(width, height)
        var sample = 1
        while ((maxSide / sample) > maxDim) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun downscaleToMaxDimIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDim) return source

        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (w * ratio).roundToInt().coerceIn(1, maxDim)
        val targetH = (h * ratio).roundToInt().coerceIn(1, maxDim)
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        if (scaled !== source) {
            source.recycle()
        }
        return scaled
    }

    private fun applyExifTransformIfNeeded(
        source: Bitmap,
        transform: ExifOrientationTransform
    ): Bitmap {
        if (transform.isIdentity) return source
        val matrix = Matrix().apply {
            if (transform.flipHorizontal) postScale(-1f, 1f)
            if (transform.flipVertical) postScale(1f, -1f)
            if (transform.rotationDegrees != 0) postRotate(transform.rotationDegrees.toFloat())
        }
        val transformed = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
        if (transformed !== source) {
            source.recycle()
        }
        return transformed
    }

    private fun readExifTransform(file: File): ExifOrientationTransform {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> ExifOrientationTransform(0, flipHorizontal = true, flipVertical = false)
                ExifInterface.ORIENTATION_ROTATE_180 -> ExifOrientationTransform(180, flipHorizontal = false, flipVertical = false)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> ExifOrientationTransform(0, flipHorizontal = false, flipVertical = true)
                ExifInterface.ORIENTATION_TRANSPOSE -> ExifOrientationTransform(90, flipHorizontal = true, flipVertical = false)
                ExifInterface.ORIENTATION_ROTATE_90 -> ExifOrientationTransform(90, flipHorizontal = false, flipVertical = false)
                ExifInterface.ORIENTATION_TRANSVERSE -> ExifOrientationTransform(270, flipHorizontal = true, flipVertical = false)
                ExifInterface.ORIENTATION_ROTATE_270 -> ExifOrientationTransform(270, flipHorizontal = false, flipVertical = false)
                else -> ExifOrientationTransform(0, flipHorizontal = false, flipVertical = false)
            }
        }.getOrElse {
            ExifOrientationTransform(0, flipHorizontal = false, flipVertical = false)
        }
    }

    private fun openRegionDecoder(file: File): BitmapRegionDecoder? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(file.absolutePath)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(file.absolutePath, false)
            }
        }.getOrNull()
    }
}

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

internal data class ExifOrientationTransform(
    val rotationDegrees: Int,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean
) {
    val isIdentity: Boolean
        get() = rotationDegrees == 0 && !flipHorizontal && !flipVertical

    val swapsDimensions: Boolean
        get() = rotationDegrees == 90 || rotationDegrees == 270
}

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

    // Safe across Android GPU hardware texture limits (typically >= 4096px)
    // while region decoding delivers full Size.ORIGINAL native sharpness for larger diagrams.
    const val DEFAULT_MAX_TEXTURE_DIM = 4096
    private const val MAX_REGION_OUTPUT_DIM = 3072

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
                        inScaled = false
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
                supportsRegionRefinement = !exifTransform.flipHorizontal && !exifTransform.flipVertical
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
        rotationDegrees: Int = 0,
        maxRegionDim: Int = MAX_REGION_OUTPUT_DIM
    ): DecodedTopologyRegion? = withContext(Dispatchers.IO) {
        if (!file.exists() || originalWidth <= 0 || originalHeight <= 0) return@withContext null

        val lFrac = leftFraction.coerceIn(0f, 1f)
        val tFrac = topFraction.coerceIn(0f, 1f)
        val rFrac = rightFraction.coerceIn(lFrac, 1f)
        val bFrac = bottomFraction.coerceIn(tFrac, 1f)
        if (rFrac - lFrac < 0.002f || bFrac - tFrac < 0.002f) return@withContext null

        val rawW = if (rotationDegrees == 90 || rotationDegrees == 270) originalHeight else originalWidth
        val rawH = if (rotationDegrees == 90 || rotationDegrees == 270) originalWidth else originalHeight

        val (rawL, rawT, rawR, rawB) = mapOrientedRectToRawFractions(
            left = lFrac,
            top = tFrac,
            right = rFrac,
            bottom = bFrac,
            rotationDegrees = rotationDegrees
        )

        val pixelLeft = floor(rawL * rawW).toInt().coerceIn(0, rawW - 1)
        val pixelTop = floor(rawT * rawH).toInt().coerceIn(0, rawH - 1)
        val pixelRight = ceil(rawR * rawW).toInt().coerceIn(pixelLeft + 1, rawW)
        val pixelBottom = ceil(rawB * rawH).toInt().coerceIn(pixelTop + 1, rawH)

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
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawTile = decoder.decodeRegion(rect, opts) ?: return@withContext null
            val orientedTile = if (rotationDegrees != 0) {
                applyExifTransformIfNeeded(
                    rawTile,
                    ExifOrientationTransform(rotationDegrees, flipHorizontal = false, flipVertical = false)
                )
            } else {
                rawTile
            }
            val boundedTile = downscaleToMaxDimIfNeeded(orientedTile, maxRegionDim)
            val (outL, outT, outR, outB) = mapRawRectToOrientedFractions(
                left = pixelLeft.toFloat() / rawW.toFloat(),
                top = pixelTop.toFloat() / rawH.toFloat(),
                right = pixelRight.toFloat() / rawW.toFloat(),
                bottom = pixelBottom.toFloat() / rawH.toFloat(),
                rotationDegrees = rotationDegrees
            )
            DecodedTopologyRegion(
                bitmap = boundedTile,
                leftFraction = outL,
                topFraction = outT,
                rightFraction = outR,
                bottomFraction = outB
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

    internal fun mapOrientedRectToRawFractions(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        rotationDegrees: Int
    ): FloatArray {
        return when (((rotationDegrees % 360) + 360) % 360) {
            90 -> floatArrayOf(top, 1f - right, bottom, 1f - left)
            180 -> floatArrayOf(1f - right, 1f - bottom, 1f - left, 1f - top)
            270 -> floatArrayOf(1f - bottom, left, 1f - top, right)
            else -> floatArrayOf(left, top, right, bottom)
        }
    }

    internal fun mapRawRectToOrientedFractions(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        rotationDegrees: Int
    ): FloatArray {
        return when (((rotationDegrees % 360) + 360) % 360) {
            90 -> floatArrayOf(1f - bottom, left, 1f - top, right)
            180 -> floatArrayOf(1f - right, 1f - bottom, 1f - left, 1f - top)
            270 -> floatArrayOf(top, 1f - right, bottom, 1f - left)
            else -> floatArrayOf(left, top, right, bottom)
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

package com.example.data.local

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class CopiedTopologyFile(
    val fileName: String,
    val filePath: String,
    val fileType: String,
    val mimeType: String,
    val sizeBytes: Long
)

object TopologyStorage {
    const val TOPOLOGIES_DIR_NAME = "topologies"
    const val MAX_TOPOLOGY_FILE_BYTES = 35L * 1024L * 1024L // 35 MB safety limit

    private val allowedImageExtensions = setOf("png", "jpg", "jpeg", "webp")
    private val allowedImageMimes = setOf(
        "image/png",
        "image/jpeg",
        "image/jpg",
        "image/webp"
    )

    fun getTopologiesDir(context: Context): File {
        return File(context.filesDir, TOPOLOGIES_DIR_NAME).apply { mkdirs() }
    }

    suspend fun copyUriToInternalStorage(
        context: Context,
        sourceUri: Uri
    ): Result<CopiedTopologyFile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val originalName = resolveDisplayName(context, sourceUri)
            val ext = originalName.substringAfterLast('.', "").lowercase()
            val rawMime = resolver.getType(sourceUri)?.lowercase()
                ?: guessMimeFromName(originalName)?.lowercase()
                ?: ""

            val detectedType = detectFileType(ext, rawMime)
                ?: error("فرمت فایل پشتیبانی نمی‌شود. لطفاً تصویر (PNG، JPG، WEBP) یا فایل PDF انتخاب کنید.")

            val topologiesDir = getTopologiesDir(context)
            val safeName = originalName.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_")
            val fileId = "topo_${UUID.randomUUID().toString().take(12)}"
            val destFile = File(topologiesDir, "${fileId}_$safeName")

            var totalCopied = 0L
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalCopied += read
                            if (totalCopied > MAX_TOPOLOGY_FILE_BYTES) {
                                error("حجم فایل بیشتر از سقف مجاز (۳۵ مگابایت) است.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: error("دسترسی به فایل انتخاب‌شده امکان‌پذیر نیست.")

                if (totalCopied <= 0L || !destFile.exists()) {
                    error("فایل انتخاب‌شده خالی یا غیرقابل خواندن است.")
                }

                validateCopiedContent(destFile, detectedType)

                val normalizedMime = if (detectedType == TopologyMapEntity.FILE_TYPE_PDF) {
                    "application/pdf"
                } else {
                    rawMime.takeIf { it in allowedImageMimes } ?: when (ext) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                }

                CopiedTopologyFile(
                    fileName = originalName,
                    filePath = destFile.absolutePath,
                    fileType = detectedType,
                    mimeType = normalizedMime,
                    sizeBytes = destFile.length()
                )
            } catch (t: Throwable) {
                runCatching { if (destFile.exists()) destFile.delete() }
                throw t
            }
        }
    }

    internal fun detectFileType(ext: String, mimeType: String): String? {
        val cleanMime = mimeType.trim().lowercase()
        val cleanExt = ext.trim().lowercase()
        return when {
            cleanMime == "application/pdf" || cleanExt == "pdf" -> TopologyMapEntity.FILE_TYPE_PDF
            cleanMime in allowedImageMimes || cleanExt in allowedImageExtensions -> TopologyMapEntity.FILE_TYPE_IMAGE
            else -> null
        }
    }

    private fun validateCopiedContent(file: File, fileType: String) {
        if (fileType == TopologyMapEntity.FILE_TYPE_PDF) {
            val header = ByteArray(5)
            val read = file.inputStream().use { it.read(header) }
            val sig = if (read > 0) String(header, 0, read, Charsets.US_ASCII) else ""
            if (!sig.startsWith("%PDF")) {
                error("فایل PDF انتخاب‌شده معتبر نیست یا آسیب دیده است.")
            }
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.isSuccess
            val hasBounds = decoded && opts.outWidth > 0 && opts.outHeight > 0
            if (!hasBounds && !hasValidImageHeader(file)) {
                error("فایل تصویری انتخاب‌شده معتبر نیست یا آسیب دیده است.")
            }
        }
    }

    private fun hasValidImageHeader(file: File): Boolean {
        val buf = ByteArray(12)
        val n = file.inputStream().use { it.read(buf) }
        if (n < 4) return false
        val isPng = n >= 8 &&
            buf[0] == 0x89.toByte() && buf[1] == 0x50.toByte() &&
            buf[2] == 0x4E.toByte() && buf[3] == 0x47.toByte()
        val isJpg = buf[0] == 0xFF.toByte() && buf[1] == 0xD8.toByte() && buf[2] == 0xFF.toByte()
        val isWebp = n >= 12 &&
            buf[0] == 'R'.code.toByte() && buf[1] == 'I'.code.toByte() &&
            buf[2] == 'F'.code.toByte() && buf[3] == 'F'.code.toByte() &&
            buf[8] == 'W'.code.toByte() && buf[9] == 'E'.code.toByte() &&
            buf[10] == 'B'.code.toByte() && buf[11] == 'P'.code.toByte()
        return isPng || isJpg || isWebp
    }

    fun deleteFileSafely(filePath: String) {
        if (filePath.isBlank()) return
        runCatching {
            val file = File(filePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun fileExists(filePath: String): Boolean {
        if (filePath.isBlank()) return false
        val file = File(filePath)
        return file.exists() && file.length() > 0L
    }

    fun fileSizeBytes(filePath: String): Long {
        if (filePath.isBlank()) return 0L
        val file = File(filePath)
        return if (file.exists()) file.length() else 0L
    }

    fun mimeTypeFor(map: TopologyMapEntity): String {
        if (map.fileType.equals(TopologyMapEntity.FILE_TYPE_PDF, ignoreCase = true)) {
            return "application/pdf"
        }
        val ext = map.filePath.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "image/*"
        }
    }

    fun shareTopologyFile(context: Context, map: TopologyMapEntity): Result<Unit> {
        return runCatching {
            val file = File(map.filePath)
            if (!file.exists()) error("فایل نقشه در حافظه داخلی اپلیکیشن یافت نشد.")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeTypeFor(map)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, map.title)
                putExtra(Intent.EXTRA_TEXT, map.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری نقشه «${map.title}»"))
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        val fallback = uri.lastPathSegment?.substringAfterLast('/')
        return if (!fallback.isNullOrBlank()) fallback else "topology_${System.currentTimeMillis()}"
    }

    private fun guessMimeFromName(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}

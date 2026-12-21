package com.example.data.local

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

@JsonClass(generateAdapter = true)
data class VaultPhotoAttachment(
    val id: String,
    val displayName: String,
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long = 0L,
    val addedAtMillis: Long = System.currentTimeMillis(),
    val relativePath: String = ""
) {
    val effectiveRelativePath: String
        get() {
            val clean = relativePath.trim().replace('\\', '/')
            return if (clean.isNotBlank()) clean else "${VaultPhotoStorage.DIR_NAME}/$fileName"
        }

    val isImage: Boolean
        get() = VaultPhotoStorage.isImageAttachment(displayName, mimeType)

    val isPdf: Boolean
        get() = VaultPhotoStorage.isPdfAttachment(displayName, mimeType)

    val isTextPreviewable: Boolean
        get() = VaultPhotoStorage.isTextPreviewable(displayName, mimeType)

    val typeBadgeFa: String
        get() = when {
            isImage -> "تصویر"
            isPdf -> "PDF"
            isTextPreviewable -> "متن / کانفیگ"
            else -> displayName.substringAfterLast('.', "").uppercase(Locale.ROOT).ifBlank { "فایل" }
        }
}

object VaultPhotoAttachmentCodec {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val listType = Types.newParameterizedType(
        List::class.java,
        VaultPhotoAttachment::class.java
    )

    private val listAdapter by lazy {
        moshi.adapter<List<VaultPhotoAttachment>>(listType)
    }

    fun decode(rawJson: String?): List<VaultPhotoAttachment> {
        if (rawJson.isNullOrBlank() || rawJson.trim() == "[]") return emptyList()
        return runCatching {
            listAdapter.fromJson(rawJson)
                ?.filter { it.id.isNotBlank() && it.fileName.isNotBlank() }
                ?.map { item -> sanitizeItem(item) }
                ?.filter { it.fileName.isNotBlank() }
                ?.distinctBy { it.id }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<VaultPhotoAttachment>): String {
        if (items.isEmpty()) return "[]"
        return runCatching {
            val sanitized = items
                .filter { it.id.isNotBlank() && it.fileName.isNotBlank() }
                .distinctBy { it.id }
                .map { item -> sanitizeItem(item) }
                .filter { it.fileName.isNotBlank() }
            if (sanitized.isEmpty()) "[]" else listAdapter.toJson(sanitized)
        }.getOrDefault("[]")
    }

    fun extractAttachments(entry: VaultEntryEntity): List<VaultPhotoAttachment> {
        return decode(entry.attachmentsJson)
    }

    private fun sanitizeItem(item: VaultPhotoAttachment): VaultPhotoAttachment {
        val safeLeaf = VaultPhotoStorage.sanitizeLeafFileName(item.fileName)
        val safeName = item.displayName.trim().ifBlank { safeLeaf }
        val fallbackMime = when {
            VaultPhotoStorage.isPdfAttachment(safeName, "") -> "application/pdf"
            VaultPhotoStorage.isImageAttachment(safeName, "") -> "image/jpeg"
            VaultPhotoStorage.isTextPreviewable(safeName, "") -> "text/plain"
            else -> "application/octet-stream"
        }
        return item.copy(
            displayName = safeName,
            fileName = safeLeaf,
            relativePath = "${VaultPhotoStorage.DIR_NAME}/$safeLeaf",
            mimeType = item.mimeType.trim().ifBlank { fallbackMime }
        )
    }
}

object VaultPhotoStorage {
    const val DIR_NAME = "vault_photos"
    const val MAX_FILE_BYTES = 50L * 1024L * 1024L // 50 MB safety limit per attachment
    const val MAX_PHOTO_BYTES = MAX_FILE_BYTES

    private val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")
    private val textExtensions = setOf(
        "txt", "log", "json", "xml", "csv", "md", "ini", "conf", "cfg",
        "yaml", "yml", "sh", "bat", "ps1", "env", "rsc", "properties", "sql", "toml"
    )

    fun getPhotosDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply { mkdirs() }
    }

    fun getCameraCapturesDir(context: Context): File {
        return File(context.cacheDir, "camera_captures").apply { mkdirs() }
    }

    fun isSupportedImage(displayName: String, mimeType: String?): Boolean {
        return isImageAttachment(displayName, mimeType.orEmpty())
    }

    fun isImageAttachment(displayName: String, mimeType: String): Boolean {
        val cleanMime = mimeType.trim().lowercase(Locale.ROOT)
        val ext = displayName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        return cleanMime.startsWith("image/") || ext in imageExtensions
    }

    fun isPdfAttachment(displayName: String, mimeType: String): Boolean {
        val cleanMime = mimeType.trim().lowercase(Locale.ROOT)
        val ext = displayName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        return cleanMime == "application/pdf" || ext == "pdf"
    }

    fun isTextPreviewable(displayName: String, mimeType: String): Boolean {
        val cleanMime = mimeType.trim().lowercase(Locale.ROOT)
        val ext = displayName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        return cleanMime.startsWith("text/") ||
            cleanMime.contains("json") ||
            cleanMime.contains("xml") ||
            cleanMime.contains("yaml") ||
            cleanMime.contains("toml") ||
            ext in textExtensions
    }

    suspend fun copyUriToInternalStorage(
        context: Context,
        sourceUri: Uri
    ): Result<VaultPhotoAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val originalName = resolveDisplayName(context, sourceUri)
            val ext = originalName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
            val detectedMime = resolver.getType(sourceUri)?.trim()?.lowercase(Locale.ROOT)
                ?: guessMimeFromExtension(ext)
                ?: if (ext in textExtensions) "text/plain" else "application/octet-stream"

            val prefix = if (isImageAttachment(originalName, detectedMime)) "vimg" else "vatt"
            val attachmentId = "${prefix}_${UUID.randomUUID().toString().take(12)}"
            val safeName = sanitizeLeafFileName(originalName).ifBlank {
                if (prefix == "vimg") "vault_photo.jpg" else "vault_file"
            }
            val storedLeaf = sanitizeLeafFileName("${attachmentId}_$safeName")
            val dir = getPhotosDir(context)
            val destFile = File(dir, storedLeaf)

            var totalCopied = 0L
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalCopied += read
                            if (totalCopied > MAX_FILE_BYTES) {
                                error("حجم فایل انتخاب‌شده بیشتر از سقف مجاز (۵۰ مگابایت) است.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: error("دسترسی به فایل انتخاب‌شده امکان‌پذیر نیست.")

                if (totalCopied <= 0L || !destFile.exists()) {
                    error("فایل انتخاب‌شده خالی یا غیرقابل خواندن است.")
                }

                VaultPhotoAttachment(
                    id = attachmentId,
                    displayName = originalName,
                    fileName = storedLeaf,
                    mimeType = detectedMime,
                    sizeBytes = destFile.length(),
                    addedAtMillis = System.currentTimeMillis(),
                    relativePath = "$DIR_NAME/$storedLeaf"
                )
            } catch (t: Throwable) {
                runCatching { if (destFile.exists()) destFile.delete() }
                throw t
            }
        }
    }

    suspend fun createTempCameraCapture(context: Context): Result<Pair<File, Uri>> = withContext(Dispatchers.IO) {
        runCatching {
            val capturesDir = getCameraCapturesDir(context)
            val tempFile = File(capturesDir, "vault_cam_${System.currentTimeMillis()}.jpg")
            if (tempFile.exists()) tempFile.delete()
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
            tempFile to uri
        }
    }

    suspend fun importCapturedCameraFile(
        context: Context,
        tempFile: File
    ): Result<VaultPhotoAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                error("تصویر گرفته‌شده از دوربین معتبر نیست.")
            }
            val attachmentId = "vimg_${UUID.randomUUID().toString().take(12)}"
            val originalName = "VaultCapture_${System.currentTimeMillis()}.jpg"
            val storedLeaf = sanitizeLeafFileName("${attachmentId}_$originalName")
            val dir = getPhotosDir(context)
            val destFile = File(dir, storedLeaf)

            try {
                tempFile.copyTo(destFile, overwrite = true)
                runCatching { tempFile.delete() }

                if (!destFile.exists() || destFile.length() <= 0L) {
                    error("ذخیره تصویر دوربین در حافظه داخلی ناموفق بود.")
                }

                VaultPhotoAttachment(
                    id = attachmentId,
                    displayName = originalName,
                    fileName = storedLeaf,
                    mimeType = "image/jpeg",
                    sizeBytes = destFile.length(),
                    addedAtMillis = System.currentTimeMillis(),
                    relativePath = "$DIR_NAME/$storedLeaf"
                )
            } catch (t: Throwable) {
                runCatching { if (destFile.exists()) destFile.delete() }
                throw t
            }
        }
    }

    fun resolvePhotoFile(context: Context, item: VaultPhotoAttachment): File? {
        val baseDir = getPhotosDir(context)
        val leaf = sanitizeLeafFileName(item.fileName.ifBlank { File(item.effectiveRelativePath).name })
        if (leaf.isBlank()) return null
        val candidate = File(baseDir, leaf)
        val baseCanonical = runCatching { baseDir.canonicalPath }.getOrNull() ?: return null
        val fileCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!fileCanonical.startsWith(baseCanonical + File.separator)) return null
        return candidate
    }

    fun fileExists(context: Context, item: VaultPhotoAttachment): Boolean {
        val file = resolvePhotoFile(context, item) ?: return false
        return file.exists() && file.isFile && file.length() > 0L
    }

    fun deletePhotoFile(context: Context, item: VaultPhotoAttachment) {
        val file = resolvePhotoFile(context, item) ?: return
        runCatching {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun deletePhotoFiles(context: Context, items: List<VaultPhotoAttachment>) {
        items.forEach { deletePhotoFile(context, it) }
    }

    fun deleteAllVaultPhotoFiles(context: Context) {
        val dir = getPhotosDir(context)
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.delete()
                }
            }
        }
    }

    fun openExternalFile(context: Context, item: VaultPhotoAttachment): Result<Unit> {
        return runCatching {
            val file = resolvePhotoFile(context, item)
                ?: error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            if (!file.exists() || file.length() <= 0L) {
                error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val mime = item.mimeType.ifBlank {
                guessMimeFromExtension(item.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT))
                    ?: "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(intent, "باز کردن فایل با..."))
            } catch (_: ActivityNotFoundException) {
                error("برنامه‌ای برای باز کردن این نوع فایل روی دستگاه نصب نیست.")
            }
        }
    }

    fun shareAttachmentFile(context: Context, item: VaultPhotoAttachment): Result<Unit> {
        return runCatching {
            val file = resolvePhotoFile(context, item)
                ?: error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            if (!file.exists() || file.length() <= 0L) {
                error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val mime = item.mimeType.ifBlank { "*/*" }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, item.displayName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری ${item.displayName}"))
            } catch (_: ActivityNotFoundException) {
                error("برنامه‌ای برای اشتراک‌گذاری این فایل روی دستگاه یافت نشد.")
            }
        }
    }

    suspend fun readTextPreview(
        context: Context,
        item: VaultPhotoAttachment,
        maxChars: Int = 32_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolvePhotoFile(context, item)
                ?: error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            if (!file.exists() || !file.isFile) {
                error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            }
            val bytes = file.inputStream().use { input ->
                val cap = (maxChars * 4).coerceAtMost(256 * 1024)
                val buf = ByteArray(cap)
                val read = input.read(buf)
                if (read <= 0) ByteArray(0) else buf.copyOf(read)
            }
            val text = bytes.toString(Charsets.UTF_8)
            if (text.length > maxChars) {
                text.take(maxChars) + "\n\n... (ادامه فایل خلاصه شد)"
            } else {
                text
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        return AttachmentStorage.formatFileSize(bytes.coerceAtLeast(0L))
    }

    fun sanitizeLeafFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base == "." || base == ".." || base.isBlank()) return ""
        return base.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_")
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
        return if (!fallback.isNullOrBlank()) fallback else "vault_file_${System.currentTimeMillis()}"
    }

    private fun guessMimeFromExtension(ext: String): String? {
        if (ext.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}

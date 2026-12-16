package com.example.data.local

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object ContractAttachmentStorage {
    const val DIR_NAME = "contract_attachments"
    const val MAX_ATTACHMENT_BYTES = 50L * 1024L * 1024L // 50 MB safety limit

    private val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic")
    private val imageMimes = setOf(
        "image/png",
        "image/jpeg",
        "image/jpg",
        "image/webp",
        "image/gif",
        "image/bmp",
        "image/heic"
    )
    private val textExtensions = setOf(
        "txt", "log", "json", "xml", "csv", "md", "ini", "conf", "cfg"
    )

    fun getContractAttachmentsDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply { mkdirs() }
    }

    fun getCameraCapturesDir(context: Context): File {
        return File(context.cacheDir, "camera_captures").apply { mkdirs() }
    }

    fun isImageAttachment(displayName: String, mimeType: String): Boolean {
        val cleanMime = mimeType.trim().lowercase()
        val ext = displayName.substringAfterLast('.', "").trim().lowercase()
        return cleanMime.startsWith("image/") || cleanMime in imageMimes || ext in imageExtensions
    }

    fun isPdfAttachment(displayName: String, mimeType: String): Boolean {
        val cleanMime = mimeType.trim().lowercase()
        val ext = displayName.substringAfterLast('.', "").trim().lowercase()
        return cleanMime == "application/pdf" || ext == "pdf"
    }

    fun isTextPreviewable(displayName: String, mimeType: String): Boolean {
        val cleanMime = mimeType.trim().lowercase()
        val ext = displayName.substringAfterLast('.', "").trim().lowercase()
        return cleanMime.startsWith("text/") ||
            cleanMime.contains("json") ||
            cleanMime.contains("xml") ||
            ext in textExtensions
    }

    suspend fun copyUriToInternalStorage(
        context: Context,
        sourceUri: Uri
    ): Result<ContractAttachmentItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val originalName = resolveDisplayName(context, sourceUri)
            val ext = originalName.substringAfterLast('.', "").trim().lowercase()
            val resolvedMime = resolver.getType(sourceUri)?.trim()?.lowercase()
                ?: guessMimeFromExtension(ext)
                ?: "application/octet-stream"

            val attachmentId = "cnta_${UUID.randomUUID().toString().take(12)}"
            val safeName = sanitizeLeafFileName(originalName).ifBlank { "contract_file" }
            val storedLeaf = sanitizeLeafFileName("${attachmentId}_$safeName")
            val attachmentsDir = getContractAttachmentsDir(context)
            val destFile = File(attachmentsDir, storedLeaf)

            var totalCopied = 0L
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalCopied += read
                            if (totalCopied > MAX_ATTACHMENT_BYTES) {
                                error("حجم فایل انتخاب‌شده بیشتر از سقف مجاز (۵۰ مگابایت) است.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: error("دسترسی به فایل انتخاب‌شده امکان‌پذیر نیست.")

                if (totalCopied <= 0L || !destFile.exists()) {
                    error("فایل انتخاب‌شده خالی یا غیرقابل خواندن است.")
                }

                ContractAttachmentItem(
                    id = attachmentId,
                    displayName = originalName,
                    fileName = storedLeaf,
                    relativePath = "$DIR_NAME/$storedLeaf",
                    mimeType = resolvedMime,
                    sizeBytes = destFile.length(),
                    addedAtMillis = System.currentTimeMillis()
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
            val tempFile = File(capturesDir, "contract_cam_${System.currentTimeMillis()}.jpg")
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
    ): Result<ContractAttachmentItem> = withContext(Dispatchers.IO) {
        runCatching {
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                error("تصویر گرفته‌شده از دوربین معتبر نیست.")
            }
            val attachmentId = "cnta_${UUID.randomUUID().toString().take(12)}"
            val originalName = "ContractCapture_${System.currentTimeMillis()}.jpg"
            val storedLeaf = sanitizeLeafFileName("${attachmentId}_$originalName")
            val attachmentsDir = getContractAttachmentsDir(context)
            val destFile = File(attachmentsDir, storedLeaf)

            tempFile.copyTo(destFile, overwrite = true)
            runCatching { tempFile.delete() }

            if (!destFile.exists() || destFile.length() <= 0L) {
                error("ذخیره تصویر دوربین در حافظه داخلی ناموفق بود.")
            }

            ContractAttachmentItem(
                id = attachmentId,
                displayName = originalName,
                fileName = storedLeaf,
                relativePath = "$DIR_NAME/$storedLeaf",
                mimeType = "image/jpeg",
                sizeBytes = destFile.length(),
                addedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun resolveAttachmentFile(context: Context, item: ContractAttachmentItem): File? {
        val baseDir = getContractAttachmentsDir(context)
        val leaf = sanitizeLeafFileName(item.fileName.ifBlank { File(item.effectiveRelativePath).name })
        if (leaf.isBlank()) return null
        val candidate = File(baseDir, leaf)
        val baseCanonical = runCatching { baseDir.canonicalPath }.getOrNull() ?: return null
        val fileCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!fileCanonical.startsWith(baseCanonical + File.separator)) return null
        return candidate
    }

    fun fileExists(context: Context, item: ContractAttachmentItem): Boolean {
        val file = resolveAttachmentFile(context, item) ?: return false
        return file.exists() && file.isFile && file.length() > 0L
    }

    fun deleteAttachmentFile(context: Context, item: ContractAttachmentItem) {
        val file = resolveAttachmentFile(context, item) ?: return
        runCatching {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun deleteAttachmentFiles(context: Context, items: List<ContractAttachmentItem>) {
        items.forEach { deleteAttachmentFile(context, it) }
    }

    fun openExternalFile(context: Context, item: ContractAttachmentItem): Result<Unit> {
        return runCatching {
            val file = resolveAttachmentFile(context, item)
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
                guessMimeFromExtension(item.displayName.substringAfterLast('.', "").lowercase())
                    ?: "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(intent, "باز کردن سند با..."))
            } catch (_: ActivityNotFoundException) {
                error("برنامه‌ای برای باز کردن این نوع فایل روی دستگاه نصب نیست.")
            }
        }
    }

    fun shareAttachmentFile(context: Context, item: ContractAttachmentItem): Result<Unit> {
        return runCatching {
            val file = resolveAttachmentFile(context, item)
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
        item: ContractAttachmentItem,
        maxChars: Int = 32_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveAttachmentFile(context, item)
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
        return ChecklistAttachmentStorage.formatFileSize(bytes)
    }

    fun sanitizeLeafFileName(raw: String): String {
        return ChecklistAttachmentStorage.sanitizeLeafFileName(raw)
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
        return if (!fallback.isNullOrBlank()) fallback else "contract_file_${System.currentTimeMillis()}"
    }

    private fun guessMimeFromExtension(ext: String): String? {
        if (ext.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}

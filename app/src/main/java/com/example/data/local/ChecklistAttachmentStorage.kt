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

object ChecklistAttachmentStorage {
    const val DIR_NAME = "checklist_attachments"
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
        "ps1", "psm1", "psd1", "txt", "log", "json", "xml",
        "csv", "md", "ini", "conf", "cfg", "bat", "cmd", "sh", "yaml", "yml"
    )

    fun getChecklistAttachmentsDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply { mkdirs() }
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
    ): Result<ChecklistAttachmentItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val originalName = resolveDisplayName(context, sourceUri)
            val ext = originalName.substringAfterLast('.', "").trim().lowercase()
            val resolvedMime = resolver.getType(sourceUri)?.trim()?.lowercase()
                ?: guessMimeFromExtension(ext)
                ?: "application/octet-stream"

            val attachmentId = "chka_${UUID.randomUUID().toString().take(12)}"
            val safeName = sanitizeLeafFileName(originalName).ifBlank { "file" }
            val storedLeaf = sanitizeLeafFileName("${attachmentId}_$safeName")
            val attachmentsDir = getChecklistAttachmentsDir(context)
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

                ChecklistAttachmentItem(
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

    fun resolveAttachmentFile(context: Context, item: ChecklistAttachmentItem): File? {
        val baseDir = getChecklistAttachmentsDir(context)
        val leaf = sanitizeLeafFileName(item.fileName.ifBlank { File(item.effectiveRelativePath).name })
        if (leaf.isBlank()) return null
        val candidate = File(baseDir, leaf)
        val baseCanonical = runCatching { baseDir.canonicalPath }.getOrNull() ?: return null
        val fileCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!fileCanonical.startsWith(baseCanonical + File.separator)) return null
        return candidate
    }

    fun fileExists(context: Context, item: ChecklistAttachmentItem): Boolean {
        val file = resolveAttachmentFile(context, item) ?: return false
        return file.exists() && file.isFile && file.length() > 0L
    }

    fun deleteAttachmentFile(context: Context, item: ChecklistAttachmentItem) {
        val file = resolveAttachmentFile(context, item) ?: return
        runCatching {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun deleteAttachmentFiles(context: Context, items: List<ChecklistAttachmentItem>) {
        items.forEach { deleteAttachmentFile(context, it) }
    }

    suspend fun readTextPreview(
        context: Context,
        item: ChecklistAttachmentItem,
        maxBytes: Int = 150_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveAttachmentFile(context, item)
                ?: error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            if (!file.exists()) error("فایل ضمیمه در حافظه داخلی یافت نشد.")
            val bytes = file.inputStream().use { input ->
                val buffer = ByteArray(minOf(file.length().toInt().coerceAtLeast(0), maxBytes))
                val read = input.read(buffer)
                if (read <= 0) ByteArray(0) else buffer.copyOf(read)
            }
            val content = String(bytes, Charsets.UTF_8)
            if (file.length() > maxBytes) {
                "$content\n\n... (ادامه فایل به دلیل حجم بالا نمایش داده نشد)"
            } else {
                content
            }
        }
    }

    fun openExternalFile(context: Context, item: ChecklistAttachmentItem): Result<Unit> {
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
                context.startActivity(Intent.createChooser(intent, "باز کردن فایل با..."))
            } catch (_: ActivityNotFoundException) {
                error("برنامه‌ای برای باز کردن این نوع فایل روی دستگاه نصب نیست.")
            }
        }
    }

    fun shareAttachmentFile(context: Context, item: ChecklistAttachmentItem): Result<Unit> {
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
        return if (!fallback.isNullOrBlank()) fallback else "checklist_file_${System.currentTimeMillis()}"
    }

    private fun guessMimeFromExtension(ext: String): String? {
        if (ext.isBlank()) return null
        if (ext in setOf("ps1", "psm1", "psd1", "conf", "cfg", "yaml", "yml", "log", "md")) {
            return "text/plain"
        }
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}

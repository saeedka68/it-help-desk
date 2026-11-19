package com.example.data.local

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

data class SavedAttachmentFile(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long,
    val isImage: Boolean
)

object AttachmentStorage {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
    private val textExtensions = setOf(
        "ps1", "psm1", "psd1", "txt", "log", "json", "xml",
        "csv", "md", "ini", "conf", "cfg", "bat", "cmd", "sh", "yaml", "yml"
    )

    suspend fun copyUriToInternalStorage(
        context: Context,
        sourceUri: Uri,
        forceIsImage: Boolean = false
    ): Result<SavedAttachmentFile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val originalName = resolveDisplayName(context, sourceUri)
            val resolvedMime = resolver.getType(sourceUri)
                ?: guessMimeFromName(originalName)
                ?: if (forceIsImage) "image/jpeg" else "application/octet-stream"

            val ext = originalName.substringAfterLast('.', "").lowercase()
            val isImage = forceIsImage ||
                resolvedMime.startsWith("image/", ignoreCase = true) ||
                ext in imageExtensions

            val attachmentId = "att_${UUID.randomUUID().toString().take(10)}"
            val safeName = originalName.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_")
            val attachmentsDir = File(context.filesDir, "attachments").apply { mkdirs() }
            val destFile = File(attachmentsDir, "${attachmentId}_$safeName")

            resolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("دسترسی به فایل انتخاب‌شده امکان‌پذیر نیست.")

            SavedAttachmentFile(
                id = attachmentId,
                fileName = originalName,
                mimeType = resolvedMime,
                localPath = destFile.absolutePath,
                sizeBytes = destFile.length(),
                isImage = isImage
            )
        }
    }

    fun deleteLocalFile(localPath: String) {
        runCatching {
            val file = File(localPath)
            if (file.exists()) file.delete()
        }
    }

    fun isTextPreviewable(fileName: String, mimeType: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return mimeType.startsWith("text/", ignoreCase = true) ||
            mimeType.contains("json", ignoreCase = true) ||
            mimeType.contains("xml", ignoreCase = true) ||
            ext in textExtensions
    }

    suspend fun readTextPreview(localPath: String, maxBytes: Int = 150_000): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(localPath)
                if (!file.exists()) error("فایل در حافظه یافت نشد.")
                val bytes = file.inputStream().use { input ->
                    val buffer = ByteArray(minOf(file.length().toInt(), maxBytes))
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

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes بایت"
            bytes < 1024 * 1024 -> "${(bytes / 1024.0).let { String.format("%.1f", it) }} کیلوبایت"
            else -> "${(bytes / (1024.0 * 1024.0)).let { String.format("%.2f", it) }} مگابایت"
        }
    }

    fun openExternalFile(context: Context, attachment: AttachmentEntity): Result<Unit> {
        return runCatching {
            val file = File(attachment.localPath)
            if (!file.exists()) error("فایل پیوست یافت نشد.")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, attachment.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "باز کردن فایل با..."))
        }
    }

    fun shareAttachmentFile(context: Context, attachment: AttachmentEntity): Result<Unit> {
        return runCatching {
            val file = File(attachment.localPath)
            if (!file.exists()) error("فایل پیوست یافت نشد.")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = attachment.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, attachment.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری ${attachment.fileName}"))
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
        return if (!fallback.isNullOrBlank()) fallback else "attachment_${System.currentTimeMillis()}"
    }

    private fun guessMimeFromName(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == "ps1" || ext == "psm1" || ext == "psd1") return "text/plain"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}

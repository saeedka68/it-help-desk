package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@JsonClass(generateAdapter = true)
data class VaultPhotoAttachment(
    val id: String,
    val displayName: String,
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long = 0L,
    val addedAtMillis: Long = System.currentTimeMillis()
)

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
                ?.map { item ->
                    val safeLeaf = VaultPhotoStorage.sanitizeLeafFileName(item.fileName)
                    val safeName = item.displayName.trim().ifBlank { safeLeaf }
                    item.copy(
                        displayName = safeName,
                        fileName = safeLeaf,
                        mimeType = item.mimeType.trim().ifBlank { "image/jpeg" }
                    )
                }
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
                .map { item ->
                    val safeLeaf = VaultPhotoStorage.sanitizeLeafFileName(item.fileName)
                    item.copy(
                        displayName = item.displayName.trim().ifBlank { safeLeaf },
                        fileName = safeLeaf,
                        mimeType = item.mimeType.trim().ifBlank { "image/jpeg" }
                    )
                }
                .filter { it.fileName.isNotBlank() }
            if (sanitized.isEmpty()) "[]" else listAdapter.toJson(sanitized)
        }.getOrDefault("[]")
    }

    fun extractAttachments(entry: VaultEntryEntity): List<VaultPhotoAttachment> {
        return decode(entry.attachmentsJson)
    }
}

object VaultPhotoStorage {
    const val DIR_NAME = "vault_photos"
    const val MAX_PHOTO_BYTES = 25L * 1024L * 1024L // 25 MB safety limit per image

    private val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")

    fun getPhotosDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply { mkdirs() }
    }

    fun isSupportedImage(displayName: String, mimeType: String?): Boolean {
        val cleanMime = mimeType.orEmpty().trim().lowercase()
        val ext = displayName.substringAfterLast('.', "").trim().lowercase()
        return cleanMime.startsWith("image/") || ext in imageExtensions
    }

    suspend fun copyUriToInternalStorage(
        context: Context,
        sourceUri: Uri
    ): Result<VaultPhotoAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val originalName = resolveDisplayName(context, sourceUri)
            val ext = originalName.substringAfterLast('.', "").trim().lowercase()
            val detectedMime = resolver.getType(sourceUri)?.trim()?.lowercase()
                ?: guessMimeFromExtension(ext)
                ?: "image/jpeg"

            if (!isSupportedImage(originalName, detectedMime)) {
                error("لطفاً فقط یک فایل تصویر معتبر (JPG، PNG یا WEBP) انتخاب کنید.")
            }

            val photoId = "vimg_${UUID.randomUUID().toString().take(12)}"
            val safeName = sanitizeLeafFileName(originalName).ifBlank { "vault_photo.jpg" }
            val storedLeaf = sanitizeLeafFileName("${photoId}_$safeName")
            val photosDir = getPhotosDir(context)
            val destFile = File(photosDir, storedLeaf)

            var totalCopied = 0L
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalCopied += read
                            if (totalCopied > MAX_PHOTO_BYTES) {
                                error("حجم تصویر انتخاب‌شده بیشتر از سقف مجاز (۲۵ مگابایت) است.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: error("دسترسی به تصویر انتخاب‌شده امکان‌پذیر نیست.")

                if (totalCopied <= 0L || !destFile.exists()) {
                    error("فایل تصویر خالی یا غیرقابل خواندن است.")
                }

                VaultPhotoAttachment(
                    id = photoId,
                    displayName = originalName,
                    fileName = storedLeaf,
                    mimeType = detectedMime,
                    sizeBytes = destFile.length(),
                    addedAtMillis = System.currentTimeMillis()
                )
            } catch (t: Throwable) {
                runCatching { if (destFile.exists()) destFile.delete() }
                throw t
            }
        }
    }

    fun resolvePhotoFile(context: Context, item: VaultPhotoAttachment): File? {
        val baseDir = getPhotosDir(context)
        val leaf = sanitizeLeafFileName(item.fileName)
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
        return if (!fallback.isNullOrBlank()) fallback else "vault_photo_${System.currentTimeMillis()}.jpg"
    }

    private fun guessMimeFromExtension(ext: String): String? {
        if (ext.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}

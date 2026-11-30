package com.example.data.local

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class ChecklistAttachmentItem(
    val id: String,
    val displayName: String,
    val fileName: String,
    val relativePath: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    val effectiveRelativePath: String
        get() {
            val clean = relativePath.trim().replace('\\', '/')
            return if (clean.isNotBlank()) clean else "${ChecklistAttachmentStorage.DIR_NAME}/$fileName"
        }

    val isImage: Boolean
        get() = ChecklistAttachmentStorage.isImageAttachment(displayName, mimeType)

    val isPdf: Boolean
        get() = ChecklistAttachmentStorage.isPdfAttachment(displayName, mimeType)

    val isTextPreviewable: Boolean
        get() = ChecklistAttachmentStorage.isTextPreviewable(displayName, mimeType)

    val typeBadgeFa: String
        get() = when {
            isImage -> "تصویر"
            isPdf -> "PDF"
            isTextPreviewable -> "متن / اسکریپت"
            else -> displayName.substringAfterLast('.', "").uppercase().ifBlank { "فایل" }
        }
}

object ChecklistAttachmentCodec {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val listType = Types.newParameterizedType(
        List::class.java,
        ChecklistAttachmentItem::class.java
    )

    private val listAdapter by lazy {
        moshi.adapter<List<ChecklistAttachmentItem>>(listType)
    }

    fun decode(rawJson: String?): List<ChecklistAttachmentItem> {
        if (rawJson.isNullOrBlank() || rawJson.trim() == "[]") return emptyList()
        return runCatching {
            listAdapter.fromJson(rawJson)
                ?.filter { it.id.isNotBlank() && it.fileName.isNotBlank() }
                ?.map { item ->
                    val safeLeaf = ChecklistAttachmentStorage.sanitizeLeafFileName(item.fileName)
                    val safeName = item.displayName.trim().ifBlank { safeLeaf }
                    item.copy(
                        displayName = safeName,
                        fileName = safeLeaf,
                        relativePath = "${ChecklistAttachmentStorage.DIR_NAME}/$safeLeaf",
                        mimeType = item.mimeType.trim().ifBlank { "application/octet-stream" }
                    )
                }
                ?.distinctBy { it.id }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<ChecklistAttachmentItem>): String {
        if (items.isEmpty()) return "[]"
        return runCatching {
            val sanitized = items
                .filter { it.id.isNotBlank() && it.fileName.isNotBlank() }
                .distinctBy { it.id }
                .map { item ->
                    val safeLeaf = ChecklistAttachmentStorage.sanitizeLeafFileName(item.fileName)
                    item.copy(
                        displayName = item.displayName.trim().ifBlank { safeLeaf },
                        fileName = safeLeaf,
                        relativePath = "${ChecklistAttachmentStorage.DIR_NAME}/$safeLeaf",
                        mimeType = item.mimeType.trim().ifBlank { "application/octet-stream" }
                    )
                }
            if (sanitized.isEmpty()) "[]" else listAdapter.toJson(sanitized)
        }.getOrDefault("[]")
    }
}

package com.example.data.local

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class ContractAttachmentItem(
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
            return if (clean.isNotBlank()) clean else "${ContractAttachmentStorage.DIR_NAME}/$fileName"
        }

    val isImage: Boolean
        get() = ContractAttachmentStorage.isImageAttachment(displayName, mimeType)

    val isPdf: Boolean
        get() = ContractAttachmentStorage.isPdfAttachment(displayName, mimeType)

    val isTextPreviewable: Boolean
        get() = ContractAttachmentStorage.isTextPreviewable(displayName, mimeType)

    val typeBadgeFa: String
        get() = when {
            isImage -> "تصویر"
            isPdf -> "PDF"
            isTextPreviewable -> "متن / سند"
            else -> displayName.substringAfterLast('.', "").uppercase().ifBlank { "فایل" }
        }
}

object ContractAttachmentCodec {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val listType = Types.newParameterizedType(
        List::class.java,
        ContractAttachmentItem::class.java
    )

    private val listAdapter by lazy {
        moshi.adapter<List<ContractAttachmentItem>>(listType)
    }

    fun decode(rawJson: String?): List<ContractAttachmentItem> {
        if (rawJson.isNullOrBlank() || rawJson.trim() == "[]") return emptyList()
        return runCatching {
            listAdapter.fromJson(rawJson)
                ?.filter { it.id.isNotBlank() && it.fileName.isNotBlank() }
                ?.map { item ->
                    val safeLeaf = ContractAttachmentStorage.sanitizeLeafFileName(item.fileName)
                    val safeName = item.displayName.trim().ifBlank { safeLeaf }
                    item.copy(
                        displayName = safeName,
                        fileName = safeLeaf,
                        relativePath = "${ContractAttachmentStorage.DIR_NAME}/$safeLeaf",
                        mimeType = item.mimeType.trim().ifBlank { "application/octet-stream" }
                    )
                }
                ?.filter { it.fileName.isNotBlank() }
                ?.distinctBy { it.id }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<ContractAttachmentItem>): String {
        if (items.isEmpty()) return "[]"
        return runCatching {
            val sanitized = items
                .filter { it.id.isNotBlank() && it.fileName.isNotBlank() }
                .distinctBy { it.id }
                .map { item ->
                    val safeLeaf = ContractAttachmentStorage.sanitizeLeafFileName(item.fileName)
                    item.copy(
                        displayName = item.displayName.trim().ifBlank { safeLeaf },
                        fileName = safeLeaf,
                        relativePath = "${ContractAttachmentStorage.DIR_NAME}/$safeLeaf",
                        mimeType = item.mimeType.trim().ifBlank { "application/octet-stream" }
                    )
                }
                .filter { it.fileName.isNotBlank() }
            if (sanitized.isEmpty()) "[]" else listAdapter.toJson(sanitized)
        }.getOrDefault("[]")
    }
}

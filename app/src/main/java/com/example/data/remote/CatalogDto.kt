package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RemoteManifestDto(
    val catalogVersion: String = "1.0.0",
    val minAppVersionCode: Int = 1,
    val latestAppVersionCode: Int = 1,
    val latestAppVersionName: String = "1.0",
    val apkDownloadUrl: String? = null,
    val changelogFa: String = "",
    val categories: List<RemoteCategoryDto> = emptyList(),
    val commands: List<RemoteCommandDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteCategoryDto(
    val id: String,
    val titleFa: String,
    val subtitleFa: String = "",
    val iconKey: String = "custom",
    val accentHex: Long = 0xFF1565C0L,
    val sortOrder: Int = 100
)

@JsonClass(generateAdapter = true)
data class RemoteCommandDto(
    val id: String,
    val categoryId: String,
    val command: String,
    val titleFa: String,
    val descriptionFa: String,
    val notesFa: String = "",
    val shellType: String = "PowerShell",
    val requiresAdmin: Boolean = true,
    val sortOrder: Int = 100
)

@JsonClass(generateAdapter = true)
data class CatalogExportBundleDto(
    val formatVersion: Int = 1,
    val catalogVersion: String,
    val exportedAt: Long,
    val categories: List<RemoteCategoryDto>,
    val commands: List<RemoteCommandDto>
)

@JsonClass(generateAdapter = true)
data class GitHubContentFileDto(
    val name: String = "",
    val path: String = "",
    val sha: String = "",
    val content: String? = null,
    val encoding: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubPutContentRequestDto(
    val message: String,
    val content: String,
    val branch: String,
    val sha: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubPutContentResponseDto(
    val content: GitHubContentFileDto? = null
)

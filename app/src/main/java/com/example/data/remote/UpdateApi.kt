package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Converter
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.EOFException
import java.lang.reflect.Type
import java.util.concurrent.TimeUnit

object RemoteManifestJsonParser {
    fun parse(rawJson: String, moshi: Moshi = UpdateApi.createMoshi()): RemoteManifestDto {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            throw EOFException("Empty manifest JSON")
        }
        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)
        val root = mapAdapter.fromJson(cleaned)
            ?: throw EOFException("Invalid manifest JSON object")

        val catalogVersion = parseString(root["catalogVersion"], "1.0.0").ifBlank { "1.0.0" }
        val minAppVersionCode = parseInt(root["minAppVersionCode"], 1)
        val latestAppVersionCode = parseInt(
            root["latestAppVersionCode"]
                ?: root["appVersionCode"]
                ?: root["versionCode"],
            1
        )
        val latestAppVersionName = parseString(
            root["latestAppVersionName"]
                ?: root["appVersionName"]
                ?: root["versionName"],
            "1.0"
        ).ifBlank { "1.0" }
        val apkDownloadUrl = (root["apkDownloadUrl"] ?: root["downloadUrl"] ?: root["apkUrl"])
            ?.toString()
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        val changelogFa = parseString(
            root["changelogFa"] ?: root["changelog"] ?: root["releaseNotes"],
            ""
        )

        val categories = parseCategories(root["categories"], moshi)
        val commands = parseCommands(root["commands"], moshi)

        return RemoteManifestDto(
            catalogVersion = catalogVersion,
            minAppVersionCode = minAppVersionCode,
            latestAppVersionCode = latestAppVersionCode,
            latestAppVersionName = latestAppVersionName,
            apkDownloadUrl = apkDownloadUrl,
            changelogFa = changelogFa,
            categories = categories,
            commands = commands
        )
    }

    private fun parseString(raw: Any?, default: String): String {
        if (raw == null) return default
        return when (raw) {
            is String -> raw.trim()
            else -> raw.toString().trim().takeIf { !it.equals("null", ignoreCase = true) } ?: default
        }
    }

    private fun parseInt(raw: Any?, default: Int): Int {
        if (raw == null) return default
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: default
            else -> default
        }
    }

    private fun parseCategories(raw: Any?, moshi: Moshi): List<RemoteCategoryDto> {
        val list = raw as? List<*> ?: return emptyList()
        if (list.isEmpty()) return emptyList()
        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)
        val catAdapter = moshi.adapter(RemoteCategoryDto::class.java)
        return list.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            runCatching {
                @Suppress("UNCHECKED_CAST")
                val typed = map as Map<String, Any?>
                catAdapter.fromJson(mapAdapter.toJson(typed))
            }.getOrNull()
        }
    }

    private fun parseCommands(raw: Any?, moshi: Moshi): List<RemoteCommandDto> {
        val list = raw as? List<*> ?: return emptyList()
        if (list.isEmpty()) return emptyList()
        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)
        val cmdAdapter = moshi.adapter(RemoteCommandDto::class.java)
        return list.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            runCatching {
                @Suppress("UNCHECKED_CAST")
                val typed = map as Map<String, Any?>
                cmdAdapter.fromJson(mapAdapter.toJson(typed))
            }.getOrNull()
        }
    }
}

interface UpdateApi {
    @GET
    suspend fun fetchManifest(@Url manifestUrl: String): RemoteManifestDto

    companion object {
        fun createMoshi(): Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        fun create(moshi: Moshi = createMoshi()): UpdateApi {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.NONE
            }
            val client = OkHttpClient.Builder()
                .cache(null)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .header("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate")
                        .header("Pragma", "no-cache")
                        .header("Expires", "0")
                        .header("Accept", "application/json, text/plain, */*")
                        .build()
                    chain.proceed(request)
                }
                .addInterceptor(logging)
                .build()

            val manifestConverterFactory = object : Converter.Factory() {
                override fun responseBodyConverter(
                    type: Type,
                    annotations: Array<out Annotation>,
                    retrofit: Retrofit
                ): Converter<ResponseBody, *>? {
                    if (type == RemoteManifestDto::class.java) {
                        return Converter<ResponseBody, RemoteManifestDto> { body ->
                            body.use { RemoteManifestJsonParser.parse(it.string(), moshi) }
                        }
                    }
                    return null
                }
            }

            return Retrofit.Builder()
                .baseUrl("https://localhost/")
                .client(client)
                .addConverterFactory(manifestConverterFactory)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(UpdateApi::class.java)
        }
    }
}

interface GitHubSyncApi {
    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getFileContent(
        @Header("Authorization") authHeader: String? = null,
        @Header("Accept") accept: String = "application/vnd.github+json",
        @Header("X-GitHub-Api-Version") apiVersion: String = "2022-11-28",
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "path", encoded = true) path: String,
        @Query("ref") branch: String
    ): Response<GitHubContentFileDto>

    @PUT("repos/{owner}/{repo}/contents/{path}")
    suspend fun putFileContent(
        @Header("Authorization") authHeader: String,
        @Header("Accept") accept: String = "application/vnd.github+json",
        @Header("X-GitHub-Api-Version") apiVersion: String = "2022-11-28",
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "path", encoded = true) path: String,
        @Body body: GitHubPutContentRequestDto
    ): Response<GitHubPutContentResponseDto>

    companion object {
        fun create(moshi: Moshi = UpdateApi.createMoshi()): GitHubSyncApi {
            // Never log Authorization headers or token payloads.
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.NONE
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()

            return Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GitHubSyncApi::class.java)
        }
    }
}

package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CommandRepository
import com.example.data.GitHubPullResult
import com.example.data.GitHubPushResult
import com.example.data.GitHubTwoWaySyncResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.remote.GitHubContentFileDto
import com.example.data.remote.GitHubPutContentRequestDto
import com.example.data.remote.GitHubPutContentResponseDto
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.RemoteCategoryDto
import com.example.data.remote.RemoteCommandDto
import com.example.data.remote.RemoteManifestDto
import com.example.data.remote.UpdateApi
import com.example.ui.components.shellPromptPrefix
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommandRepositorySyncTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: AppPreferences
    private lateinit var snapshotStorage: CatalogSnapshotStorage

    private val moshi = UpdateApi.createMoshi()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPreferences(context)
        snapshotStorage = CatalogSnapshotStorage(context, moshi)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private class FakeUpdateApi : UpdateApi {
        override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
            return RemoteManifestDto(catalogVersion = "1.0.0")
        }
    }

    private class FakeGitHubSyncApi(
        var getResponder: (authHeader: String?, owner: String, repo: String, path: String, branch: String) -> Response<GitHubContentFileDto>,
        var putResponder: (authHeader: String, owner: String, repo: String, path: String, body: GitHubPutContentRequestDto) -> Response<GitHubPutContentResponseDto> = { _, _, _, _, _ ->
            error("Unexpected PUT call")
        }
    ) : GitHubSyncApi {
        var getCalls = 0
        var putCalls = 0
        var lastPutBody: GitHubPutContentRequestDto? = null

        override suspend fun getFileContent(
            authHeader: String?,
            accept: String,
            apiVersion: String,
            owner: String,
            repo: String,
            path: String,
            branch: String
        ): Response<GitHubContentFileDto> {
            getCalls++
            return getResponder(authHeader, owner, repo, path, branch)
        }

        override suspend fun putFileContent(
            authHeader: String,
            accept: String,
            apiVersion: String,
            owner: String,
            repo: String,
            path: String,
            body: GitHubPutContentRequestDto
        ): Response<GitHubPutContentResponseDto> {
            putCalls++
            lastPutBody = body
            return putResponder(authHeader, owner, repo, path, body)
        }
    }

    private fun encodeManifest(manifest: RemoteManifestDto): String {
        val json = moshi.adapter(RemoteManifestDto::class.java).toJson(manifest)
        return Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    @Test
    fun `twoWaySync skips pull and push when remote SHA matches local SHA and no pending local edits`() = runBlocking {
        prefs.recordGitHubPull(
            newCatalogVersion = "1.0.0",
            newFileSha = "sha_abc_123",
            keepPendingLocalChanges = false,
            message = "init"
        )
        val fakeApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                // Even if content were broken, equal SHA should skip parsing & DB writes
                Response.success(
                    GitHubContentFileDto(
                        name = "update.json",
                        path = "update.json",
                        sha = "sha_abc_123",
                        content = "not_even_needed"
                    )
                )
            }
        )
        val repo = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = fakeApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )
        repo.ensureSeeded()
        val initialCount = db.commandDao().getCommandCount()

        val result = repo.twoWaySyncWithGitHub()
        assertTrue(result is GitHubTwoWaySyncResult.AlreadySynced)
        assertEquals("sha_abc_123", (result as GitHubTwoWaySyncResult.AlreadySynced).sha)
        assertEquals(1, fakeApi.getCalls)
        assertEquals(0, fakeApi.putCalls)
        assertEquals(initialCount, db.commandDao().getCommandCount())
    }

    @Test
    fun `pullFromGitHub merges remote changes safely and preserves local custom commands and favorites`() = runBlocking {
        val dao = db.commandDao()
        val seedCat = CommandCategoryEntity(
            id = "cat_1",
            titleFa = "شبکه",
            subtitleFa = "تست",
            iconKey = "network",
            accentHex = 0xFF1565C0L,
            sortOrder = 1,
            isCustom = false
        )
        val existingCmd = CommandItemEntity(
            id = "cmd_1",
            categoryId = "cat_1",
            command = "Get-NetIPAddress",
            titleFa = "آدرس IP قدیمی",
            descriptionFa = "قدیمی",
            isFavorite = true,
            isCustom = false,
            copyCount = 5
        )
        val customCmd = CommandItemEntity(
            id = "custom_cmd_local",
            categoryId = "cat_1",
            command = "Get-Process",
            titleFa = "سفارشی کاربر",
            descriptionFa = "محلی",
            isCustom = true
        )
        dao.upsertCategories(listOf(seedCat))
        dao.upsertCommands(listOf(existingCmd, customCmd))
        prefs.recordGitHubPull(
            newCatalogVersion = "1.0.0",
            newFileSha = "old_sha",
            keepPendingLocalChanges = false,
            message = "init"
        )

        val remoteManifest = RemoteManifestDto(
            catalogVersion = "1.2.0",
            categories = listOf(
                RemoteCategoryDto(id = "cat_1", titleFa = "شبکه و DNS", subtitleFa = "به‌روز")
            ),
            commands = listOf(
                RemoteCommandDto(
                    id = "cmd_1",
                    categoryId = "cat_1",
                    command = "Get-NetIPAddress -AddressFamily IPv4",
                    titleFa = "آدرس IP جدید",
                    descriptionFa = "نسخه جدید"
                ),
                RemoteCommandDto(
                    id = "cmd_remote_new",
                    categoryId = "cat_1",
                    command = "Resolve-DnsName example.com",
                    titleFa = "بررسی DNS",
                    descriptionFa = "جدید از مخزن"
                )
            )
        )

        val fakeApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                Response.success(
                    GitHubContentFileDto(
                        name = "update.json",
                        path = "update.json",
                        sha = "new_sha_999",
                        content = encodeManifest(remoteManifest)
                    )
                )
            }
        )
        val repo = CommandRepository(
            dao = dao,
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = fakeApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )

        val result = repo.pullFromGitHub()
        assertTrue(result is GitHubPullResult.Updated)
        assertEquals("new_sha_999", (result as GitHubPullResult.Updated).sha)

        val settings = prefs.settingsFlow.first()
        assertEquals("new_sha_999", settings.lastGitHubFileSha)
        assertEquals("1.2.0", settings.catalogVersion)
        assertTrue(repo.hasPreSyncSnapshot())

        val updatedCmd = dao.getCommandById("cmd_1")
        assertNotNull(updatedCmd)
        assertEquals("آدرس IP جدید", updatedCmd!!.titleFa)
        assertTrue(updatedCmd.isFavorite)
        assertEquals(5, updatedCmd.copyCount)

        assertNotNull(dao.getCommandById("custom_cmd_local"))
        assertNotNull(dao.getCommandById("cmd_remote_new"))
    }

    @Test
    fun `pushCatalogToGitHub sends SHA and reports Conflict when remote SHA mismatches or returns 409`() = runBlocking {
        prefs.recordGitHubPull(
            newCatalogVersion = "1.0.0",
            newFileSha = "local_known_sha",
            keepPendingLocalChanges = true,
            message = "local edit"
        )
        val mismatchApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                Response.success(
                    GitHubContentFileDto(
                        sha = "different_remote_sha",
                        content = encodeManifest(RemoteManifestDto(catalogVersion = "1.0.1"))
                    )
                )
            }
        )
        val repoMismatch = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = mismatchApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "github_pat_SUPERSECRET12345" }
        )
        repoMismatch.ensureSeeded()

        val preflightConflict = repoMismatch.pushCatalogToGitHub()
        assertTrue(preflightConflict is GitHubPushResult.Conflict)
        assertEquals(0, mismatchApi.putCalls)

        // Now simulate matching SHA on GET, but 409 Conflict on PUT
        val conflict409Api = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                Response.success(
                    GitHubContentFileDto(
                        sha = "local_known_sha",
                        content = encodeManifest(RemoteManifestDto(catalogVersion = "1.0.0"))
                    )
                )
            },
            putResponder = { _, _, _, _, body ->
                assertEquals("local_known_sha", body.sha)
                Response.error(409, """{"message":"conflict"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            }
        )
        val repo409 = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = conflict409Api,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "github_pat_SUPERSECRET12345" }
        )
        val putConflict = repo409.pushCatalogToGitHub()
        assertTrue(putConflict is GitHubPushResult.Conflict)
        val msg = (putConflict as GitHubPushResult.Conflict).messageFa
        assertTrue(msg.contains("409"))
        assertFalse(msg.contains("SUPERSECRET12345"))
    }

    @Test
    fun `corrupted remote JSON triggers automatic Pre-Sync Snapshot rollback and preserves SHA and catalog`() = runBlocking {
        val dao = db.commandDao()
        dao.upsertCategories(
            listOf(
                CommandCategoryEntity(
                    id = "cat_safe",
                    titleFa = "دسته سالم",
                    subtitleFa = "",
                    iconKey = "network",
                    accentHex = 0xFF1565C0L,
                    sortOrder = 1
                )
            )
        )
        dao.upsertCommands(
            listOf(
                CommandItemEntity(
                    id = "cmd_safe",
                    categoryId = "cat_safe",
                    command = "Get-Service",
                    titleFa = "دستور سالم",
                    descriptionFa = "توضیح"
                )
            )
        )
        prefs.recordGitHubPull(
            newCatalogVersion = "1.0.5",
            newFileSha = "healthy_sha",
            keepPendingLocalChanges = false,
            message = "healthy"
        )

        val brokenBase64 = Base64.encodeToString("{broken json!!!".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val fakeApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                Response.success(
                    GitHubContentFileDto(
                        sha = "broken_commit_sha",
                        content = brokenBase64
                    )
                )
            }
        )
        val repo = CommandRepository(
            dao = dao,
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = fakeApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )

        val res = repo.pullFromGitHub()
        assertTrue(res is GitHubPullResult.Error)
        val err = res as GitHubPullResult.Error
        assertTrue(err.rolledBack)

        val settings = prefs.settingsFlow.first()
        assertEquals("healthy_sha", settings.lastGitHubFileSha)
        assertEquals("1.0.5", settings.catalogVersion)
        assertNotNull(dao.getCommandById("cmd_safe"))
    }

    @Test
    fun `token is never leaked in offline or exception error messages`() = runBlocking {
        val secretPat = "github_pat_11AAAABBBBCCCC99999"
        val throwingApi = FakeGitHubSyncApi(
            getResponder = { authHeader, _, _, _, _ ->
                throw IllegalStateException("Failed request with header $authHeader and token $secretPat")
            }
        )
        val repo = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = throwingApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { secretPat }
        )
        val result = repo.twoWaySyncWithGitHub()
        assertTrue(result is GitHubTwoWaySyncResult.Error)
        val msg = (result as GitHubTwoWaySyncResult.Error).messageFa
        assertFalse(msg.contains(secretPat))
        assertFalse(msg.contains("Bearer $secretPat"))

        val offlineApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ -> throw UnknownHostException("api.github.com") }
        )
        val offlineRepo = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = offlineApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { secretPat }
        )
        val offlineRes = offlineRepo.twoWaySyncWithGitHub()
        assertTrue(offlineRes is GitHubTwoWaySyncResult.Error)
        val offlineMsg = (offlineRes as GitHubTwoWaySyncResult.Error).messageFa
        assertTrue(offlineMsg.contains("آفلاین"))
        assertFalse(offlineMsg.contains(secretPat))
    }

    @Test
    fun `shellType persists across Room, JSON export import, legacy manifest fallback, and prompt prefix helper`() = runBlocking {
        val dao = db.commandDao()
        dao.upsertCategories(
            listOf(
                CommandCategoryEntity(
                    id = "cat_shells",
                    titleFa = "ابزارها",
                    subtitleFa = "",
                    iconKey = "terminal",
                    accentHex = 0xFF1565C0L,
                    sortOrder = 1
                )
            )
        )
        val repo = CommandRepository(
            dao = dao,
            preferences = prefs,
            updateApi = FakeUpdateApi(),
            moshi = moshi,
            gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )

        val cmdId = repo.saveCommand(
            existingId = null,
            categoryId = "cat_shells",
            titleFa = "پاکسازی DNS",
            command = "ipconfig /flushdns",
            descriptionFa = "اجرا در CMD",
            notesFa = "",
            requiresAdmin = true,
            shellType = "CMD"
        )
        val dockerId = repo.saveCommand(
            existingId = null,
            categoryId = "cat_shells",
            titleFa = "لیست کانتینرها",
            command = "docker ps -a",
            descriptionFa = "بررسی داکر",
            notesFa = "",
            requiresAdmin = false,
            shellType = "Docker"
        )

        assertEquals("CMD", dao.getCommandById(cmdId)?.shellType)
        assertEquals("Docker", dao.getCommandById(dockerId)?.shellType)

        // Round-trip through JSON export & import
        val exportedJson = repo.exportCatalogJson(catalogVersion = "1.0.0", onlyCustom = false)
        dao.deleteCommandById(cmdId)
        dao.deleteCommandById(dockerId)

        val importResult = repo.importCatalogJson(exportedJson)
        assertTrue(importResult.isSuccess)
        assertEquals("CMD", dao.getCommandById(cmdId)?.shellType)
        assertEquals("Docker", dao.getCommandById(dockerId)?.shellType)

        // Legacy remote JSON without shellType defaults to "PowerShell"
        val legacyJson = """
            {
              "catalogVersion": "1.0.0",
              "categories": [{"id": "cat_shells", "titleFa": "ابزارها"}],
              "commands": [{
                "id": "legacy_cmd",
                "categoryId": "cat_shells",
                "command": "Get-Host",
                "titleFa": "نسخه",
                "descriptionFa": "قدیمی"
              }]
            }
        """.trimIndent()
        val legacyManifest = moshi.adapter(RemoteManifestDto::class.java).fromJson(legacyJson)
        assertNotNull(legacyManifest)
        assertEquals("PowerShell", legacyManifest!!.commands.first().shellType)

        // Verify shellPromptPrefix mapping
        assertEquals("PS>", shellPromptPrefix("PowerShell"))
        assertEquals("CMD>", shellPromptPrefix("CMD"))
        assertEquals("$", shellPromptPrefix("Bash / Linux"))
        assertEquals(">>>", shellPromptPrefix("Python"))
        assertEquals("SQL>", shellPromptPrefix("SQL"))
        assertEquals(">", shellPromptPrefix("Terminal"))
        assertEquals("Docker>", shellPromptPrefix("Docker"))
    }

    @Test
    fun `checkOnlineUpdate compares numeric versionCode, busts raw GitHub cache, and handles errors cleanly`() = runBlocking {
        var requestedUrl = ""
        val dynamicUpdateApi = object : UpdateApi {
            override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                requestedUrl = manifestUrl
                return RemoteManifestDto(
                    catalogVersion = "1.0.0",
                    minAppVersionCode = 1,
                    latestAppVersionCode = BuildConfig.VERSION_CODE + 100,
                    latestAppVersionName = "1.0.102",
                    apkDownloadUrl = "https://github.com/saeedka68/it-help-desk/releases/download/v1.0.102/IT-Toolkit-v1.0.102.apk",
                    changelogFa = "نسخه جدید"
                )
            }
        }
        val repo = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = dynamicUpdateApi,
            moshi = moshi,
            gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )

        val rawUrl = "https://raw.githubusercontent.com/saeedka68/it-help-desk/main/update.json"
        val availableRes = repo.checkOnlineUpdate(rawUrl, "1.0.0")
        assertTrue(availableRes is com.example.data.OnlineUpdateResult.UpdateAvailable)
        val avail = availableRes as com.example.data.OnlineUpdateResult.UpdateAvailable
        assertTrue(avail.hasNewAppBinary)
        assertFalse(avail.hasNewCatalog)
        assertTrue(requestedUrl.startsWith("$rawUrl?cb="))

        // When remote versionCode <= BuildConfig.VERSION_CODE and catalog is unchanged -> UpToDate
        val upToDateApi = object : UpdateApi {
            override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                return RemoteManifestDto(
                    catalogVersion = "1.0.0",
                    latestAppVersionCode = BuildConfig.VERSION_CODE,
                    latestAppVersionName = BuildConfig.VERSION_NAME
                )
            }
        }
        val repoUpToDate = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = upToDateApi,
            moshi = moshi,
            gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )
        val upToDateRes = repoUpToDate.checkOnlineUpdate(rawUrl, "1.0.0")
        assertTrue(upToDateRes is com.example.data.OnlineUpdateResult.UpToDate)

        // When remote catalog is older (e.g. 1.0.5 vs local 1.0.9) or commit-hash-only -> UpToDate (never prompt downgrade)
        val olderCatalogApi = object : UpdateApi {
            override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                return RemoteManifestDto(
                    catalogVersion = "1.0.5",
                    latestAppVersionCode = BuildConfig.VERSION_CODE,
                    latestAppVersionName = BuildConfig.VERSION_NAME,
                    categories = listOf(RemoteCategoryDto("c1", "Cat", "", "router", 0xFF0000FF, 0))
                )
            }
        }
        val repoOlderCatalog = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = olderCatalogApi,
            moshi = moshi,
            gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )
        val olderCatalogRes = repoOlderCatalog.checkOnlineUpdate(rawUrl, "1.0.9")
        assertTrue(olderCatalogRes is com.example.data.OnlineUpdateResult.UpToDate)

        val hashCatalogApi = object : UpdateApi {
            override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                return RemoteManifestDto(
                    catalogVersion = "aededa9",
                    latestAppVersionCode = BuildConfig.VERSION_CODE,
                    latestAppVersionName = BuildConfig.VERSION_NAME,
                    categories = listOf(RemoteCategoryDto("c1", "Cat", "", "router", 0xFF0000FF, 0))
                )
            }
        }
        val repoHashCatalog = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = hashCatalogApi,
            moshi = moshi,
            gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )
        assertTrue(repoHashCatalog.checkOnlineUpdate(rawUrl, "1.0.0") is com.example.data.OnlineUpdateResult.UpToDate)

        // When server returns HTTP 404 -> friendly Persian Error without crash
        val notFoundApi = object : UpdateApi {
            override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                throw retrofit2.HttpException(
                    Response.error<RemoteManifestDto>(
                        404,
                        """{"message":"Not Found"}""".toResponseBody("application/json".toMediaTypeOrNull())
                    )
                )
            }
        }
        val repo404 = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = notFoundApi,
            moshi = moshi,
            gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "" }
        )
        val errRes = repo404.checkOnlineUpdate(rawUrl, "1.0.0")
        assertTrue(errRes is com.example.data.OnlineUpdateResult.Error)
        assertTrue((errRes as com.example.data.OnlineUpdateResult.Error).messageFa.contains("404"))
    }

    @Test
    fun `manifest URL defaults to releases repo, stays independent of private GitHub sync edits, and errors never leak tokens`() {
        runBlocking {
            val initialSettings = prefs.settingsFlow.first()
            assertEquals(com.example.data.local.RELEASES_MANIFEST_URL, initialSettings.remoteManifestUrl)

            val customManifest = "https://example.com/custom/update.json"
            prefs.setRemoteManifestUrl(customManifest)

            // Updating private GitHub sync repo, branch, path, PAT, or clearing PAT must NOT overwrite manifest URL
            prefs.saveGitHubSyncConfig(
                repo = "private-org/private-sync-repo",
                branch = "private-branch",
                filePath = "custom/sync.json",
                plainToken = "github_pat_secret_abc_999",
                autoPushEnabled = true
            )
            assertEquals(customManifest, prefs.settingsFlow.first().remoteManifestUrl)

            prefs.clearGitHubToken()
            assertEquals(customManifest, prefs.settingsFlow.first().remoteManifestUrl)

            // Blank manifest input must not overwrite saved manifest URL
            prefs.setRemoteManifestUrl("   ")
            assertEquals(customManifest, prefs.settingsFlow.first().remoteManifestUrl)

            // JSON/network error during checkOnlineUpdate produces Persian message without leaking any token/secret
            val leakingApi = object : UpdateApi {
                override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                    throw IllegalStateException("Failed Bearer secret_bearer_val github_pat_leak999 token=topsecret123")
                }
            }
            val repo = CommandRepository(
                dao = db.commandDao(),
                preferences = prefs,
                updateApi = leakingApi,
                moshi = moshi,
                gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
                snapshotStorage = snapshotStorage,
                tokenDecryptor = { "" }
            )
            val err = repo.checkOnlineUpdate(com.example.data.local.RELEASES_MANIFEST_URL, "1.0.0")
            assertTrue(err is com.example.data.OnlineUpdateResult.Error)
            val msg = (err as com.example.data.OnlineUpdateResult.Error).messageFa
            assertFalse(msg.contains("secret_bearer_val"))
            assertFalse(msg.contains("github_pat_leak999"))
            assertFalse(msg.contains("topsecret123"))

            // Malformed JSON / EOF error maps cleanly to Persian error
            val eofApi = object : UpdateApi {
                override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                    throw java.io.EOFException("End of input")
                }
            }
            val eofRepo = CommandRepository(
                dao = db.commandDao(),
                preferences = prefs,
                updateApi = eofApi,
                moshi = moshi,
                gitHubSyncApi = FakeGitHubSyncApi({ _, _, _, _, _ -> error("unused") }),
                snapshotStorage = snapshotStorage,
                tokenDecryptor = { "" }
            )
            val eofErr = eofRepo.checkOnlineUpdate(com.example.data.local.RELEASES_MANIFEST_URL, "1.0.0")
            assertTrue(eofErr is com.example.data.OnlineUpdateResult.Error)
            assertTrue((eofErr as com.example.data.OnlineUpdateResult.Error).messageFa.contains("JSON"))
        }
    }

    @Test
    fun `pushCatalogToGitHub without incrementing versionCode does not bump latestAppVersionCode or trigger update download prompt`() = runBlocking {
        prefs.saveGitHubSyncConfig(
            repo = "saeedka68/it-help-desk",
            branch = "main",
            filePath = "update.json",
            plainToken = "github_pat_test_token_123",
            autoPushEnabled = false
        )
        prefs.recordGitHubPull(
            newCatalogVersion = "1.0.9",
            newFileSha = "sha_current",
            keepPendingLocalChanges = true,
            message = "ready"
        )

        // Simulate remote update.json with stale 117 and no apkDownloadUrl
        val staleRemoteManifest = RemoteManifestDto(
            catalogVersion = "1.0.9",
            minAppVersionCode = 1,
            latestAppVersionCode = 117,
            latestAppVersionName = "1.0.17",
            apkDownloadUrl = null
        )
        var pushedManifest: RemoteManifestDto? = null
        val syncApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                Response.success(
                    GitHubContentFileDto(
                        name = "update.json",
                        path = "update.json",
                        sha = "sha_current",
                        content = encodeManifest(staleRemoteManifest)
                    )
                )
            },
            putResponder = { _, _, _, _, body ->
                val decoded = String(Base64.decode(body.content, Base64.DEFAULT), Charsets.UTF_8)
                pushedManifest = moshi.adapter(RemoteManifestDto::class.java).fromJson(decoded)
                Response.success(
                    GitHubPutContentResponseDto(
                        content = GitHubContentFileDto(sha = "sha_after_push")
                    )
                )
            }
        )

        val updateCheckApi = object : UpdateApi {
            override suspend fun fetchManifest(manifestUrl: String): RemoteManifestDto {
                return pushedManifest ?: staleRemoteManifest
            }
        }

        val repo = CommandRepository(
            dao = db.commandDao(),
            preferences = prefs,
            updateApi = updateCheckApi,
            moshi = moshi,
            gitHubSyncApi = syncApi,
            snapshotStorage = snapshotStorage,
            tokenDecryptor = { "github_pat_test_token_123" }
        )
        repo.ensureSeeded()

        val pushResult = repo.pushCatalogToGitHub(changelogFa = "تغییر دستور محلی")
        assertTrue(pushResult is GitHubPushResult.Success)
        assertNotNull(pushedManifest)
        assertEquals(BuildConfig.VERSION_CODE, pushedManifest!!.latestAppVersionCode)
        assertEquals(BuildConfig.VERSION_NAME, pushedManifest!!.latestAppVersionName)

        // After push, local catalogVersion matches pushed catalogVersion and latestAppVersionCode == BuildConfig.VERSION_CODE
        val updatedSettings = prefs.settingsFlow.first()
        val updateCheck = repo.checkOnlineUpdate(
            "https://raw.githubusercontent.com/saeedka68/it-help-desk/main/update.json",
            updatedSettings.catalogVersion
        )
        assertTrue(updateCheck is com.example.data.OnlineUpdateResult.UpToDate)
    }
}


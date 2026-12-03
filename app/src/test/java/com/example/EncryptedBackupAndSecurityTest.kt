package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.SelectiveGitHubSyncRepository
import com.example.data.SelectiveGitHubSyncResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AttachmentEntity
import com.example.data.local.BackupContainerKind
import com.example.data.local.BackupCrypto
import com.example.data.local.BackupPassphraseRequiredException
import com.example.data.local.ChecklistEntity
import com.example.data.local.ChecklistStepEntity
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.ContractEntity
import com.example.data.local.CustomReferenceEntryEntity
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.FullBackupManager
import com.example.data.local.NavigationDisplayMode
import com.example.data.local.NoteEntity
import com.example.data.local.ParameterProfileEntity
import com.example.data.local.RemoteProfileEntity
import com.example.data.local.SelectiveSyncSnapshotStorage
import com.example.data.local.SshKnownHostEntity
import com.example.data.local.TokenCrypto
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryEntity
import com.example.data.remote.GitHubContentFileDto
import com.example.data.remote.GitHubPutContentRequestDto
import com.example.data.remote.GitHubPutContentResponseDto
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.SelectiveSyncAppSettingsDto
import com.example.data.remote.SelectiveSyncCategoryDto
import com.example.data.remote.SelectiveSyncChecklistDto
import com.example.data.remote.SelectiveSyncChecklistStepDto
import com.example.data.remote.SelectiveSyncCommandDto
import com.example.data.remote.SelectiveSyncContractDto
import com.example.data.remote.SelectiveSyncCustomReferenceEntryDto
import com.example.data.remote.SelectiveSyncDirectoryContactDto
import com.example.data.remote.SelectiveSyncNoteDto
import com.example.data.remote.SelectiveSyncParameterProfileDto
import com.example.data.remote.SelectiveWorkspaceBundleDto
import com.example.data.remote.UpdateApi
import com.example.data.remote.VaultEncryptedEnvelopeDto
import com.example.data.worker.BackupReminderScheduler
import com.example.data.worker.BackupReminderWorker
import com.example.data.worker.ContractReminderWorker
import com.example.ui.AppLockHelper
import com.example.ui.AppLockScreenOverlay
import com.example.ui.MainUiState
import com.example.ui.screens.SecurityAndRemindersCard
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.File
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EncryptedBackupAndSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var preferences: AppPreferences
    private val moshi = UpdateApi.createMoshi()
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 13).toByte() }, "AES")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = AppPreferences(context)
        VaultCrypto.localKeyProviderOverride = { testLocalAesKey }
        TokenCrypto.localKeyProviderOverride = { testLocalAesKey }
        AppLockHelper.keystoreCheckOverride = { true }
        TopologyStorage.getTopologiesDir(context).listFiles()?.forEach { it.delete() }
        File(context.filesDir, "attachments").apply { mkdirs() }.listFiles()?.forEach { it.delete() }
    }

    @After
    fun tearDown() {
        VaultCrypto.localKeyProviderOverride = null
        TokenCrypto.localKeyProviderOverride = null
        AppLockHelper.keystoreCheckOverride = null
        db.close()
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

    @Test
    fun `encrypted full backup roundtrips all 13 tables, settings, attachments, and topology files while protecting against tampering and wrong passphrase`() {
        runBlocking {
        val dao = db.commandDao()
        val topologiesDir = TopologyStorage.getTopologiesDir(context)
        val topoFile = File(topologiesDir, "core_network_diagram.png")
        val topoBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4, 5)
        topoFile.writeBytes(topoBytes)

        val attachmentsDir = File(context.filesDir, "attachments").apply { mkdirs() }
        val attachmentFile = File(attachmentsDir, "switch_cfg.txt")
        val attachmentBytes = "vlan 10\nname MGMT".toByteArray(Charsets.UTF_8)
        attachmentFile.writeBytes(attachmentBytes)

        val encryptedVaultPass = VaultCrypto.encryptLocal("SuperSecretVault!99").getOrThrow()
        val encryptedSshPass = VaultCrypto.encryptLocal("SshPass#2026").getOrThrow()

        dao.upsertCategories(
            listOf(
                CommandCategoryEntity("cat_net", "شبکه", "ابزارهای شبکه", "network", 0xFF1565C0L, 1, true, 1000L)
            )
        )
        dao.upsertCommands(
            listOf(
                CommandItemEntity("cmd_fav_1", "cat_net", "ping <HOST> -c <COUNT>", "تست پینگ", "بررسی اتصال", "", "Bash", false, isFavorite = true, isCustom = true, 0L, 3, 1, 1200L)
            )
        )
        dao.upsertAttachment(
            AttachmentEntity("att_1", "cmd_fav_1", "switch_cfg.txt", "text/plain", attachmentFile.absolutePath, attachmentBytes.size.toLong(), false, "کانفیگ سوئیچ", 1250L)
        )
        dao.upsertNote(
            NoteEntity("note_1", "گزارش دیتاسنتر", "رک شماره ۱ بررسی شد", "دیتاسنتر", "cat_net", "شبکه", "cmd_fav_1", "تست پینگ", isPinned = true, 1300L)
        )
        dao.upsertVaultEntry(
            VaultEntryEntity("vault_1", "فایروال اصلی", "فایروال", "10.0.0.1", "secadmin", encryptedVaultPass, "دسترسی داخلی", 1350L, 1360L)
        )
        dao.upsertRemoteProfile(
            RemoteProfileEntity("rem_1", "SSH", "Core Linux", "10.0.0.2", 22, "root", "", "PASSWORD", true, encryptedSshPass, "", "", true, 1920, 1080, "SSH main", 1370L, 1380L)
        )
        dao.upsertKnownHost(
            SshKnownHostEntity("10.0.0.2:22", "10.0.0.2", 22, "ssh-ed25519", "SHA256:testfp", "AAAAC3NzaC1lZDI1NTE5AAAA", 1390L, 1400L)
        )
        dao.upsertContract(
            ContractEntity("ctr_1", "پشتیبانی فیبر", "شرکت الف", "اینترنت", "FBR-101", 1000L, 9000000L, 30, true, "قرارداد سالانه", 1410L, 1420L)
        )
        dao.upsertTopologyMap(
            TopologyMapEntity("topo_1", "نقشه رک هسته", "دیتاسنتر", topoFile.absolutePath, "IMAGE", "توپولوژی لایه ۳", 1430L, 1440L)
        )
        dao.saveChecklistWithSteps(
            ChecklistEntity("chk_1", "چک‌لیست ارتقا", "نگهداری", "گام‌های قبل از آپدیت", 1450L, 1460L),
            listOf(ChecklistStepEntity("step_1", "chk_1", "گرفتن بکاپ", true, 1))
        )
        dao.upsertDirectoryContact(
            DirectoryContactEntity("cnt_1", "پشتیبان NOC", "اپراتور", "021-8888", "ext 101", "۲۴ ساعته", "NOC", true, 1470L, 1480L)
        )
        dao.upsertParameterProfile(
            ParameterProfileEntity("prof_1", "پینگ DNS گوگل", "cmd_fav_1", """{"HOST":"8.8.8.8","COUNT":"4"}""", "تست سریع", 1490L, 1500L)
        )

        preferences.saveGitHubSyncConfig(
            repo = "owner/toolkit-backup-test",
            branch = "main",
            filePath = "update.json",
            plainToken = "github_pat_keep_me_secret_9876",
            autoPushEnabled = true
        )
        preferences.setThemeMode(ThemeMode.DARK)
        preferences.setWeeklyBackupReminderEnabled(true)
        preferences.setAppBiometricLockEnabled(true)

        val backupOutFile = File(context.cacheDir, "full_encrypted_backup_test.itbak")
        val backupUri = Uri.fromFile(backupOutFile)

        // Weak non-alphanumeric passphrase must fail cleanly
        assertTrue(BackupCrypto.validateCreationPassphrase("123456").isFailure)
        assertTrue(BackupCrypto.validateCreationPassphrase("abcdef").isFailure)
        assertTrue(BackupCrypto.validateCreationPassphrase("a1b2").isFailure)

        val strongPass = "NetAdmin2026!"
        val exportSummary = FullBackupManager.exportEncryptedBackupToUri(
            context = context,
            dao = dao,
            preferences = preferences,
            outputUri = backupUri,
            passphrase = strongPass
        ).getOrThrow()

        assertTrue(exportSummary.isEncrypted)
        assertEquals(13, exportSummary.totalRecords)
        assertEquals(1, exportSummary.topologyFileCount)
        assertEquals(1, exportSummary.attachmentFileCount)
        assertEquals(BackupContainerKind.ENCRYPTED_V2, FullBackupManager.detectBackupContainerKind(context, backupUri).getOrThrow())

        // Ciphertext file must NOT expose plaintext vault secrets, PAT token, or JSON markers
        val rawEncryptedBytes = backupOutFile.readBytes()
        val rawLatin1 = String(rawEncryptedBytes, Charsets.ISO_8859_1)
        assertTrue(rawLatin1.startsWith("ITBAK002"))
        assertFalse(rawLatin1.contains("SuperSecretVault!99"))
        assertFalse(rawLatin1.contains("SshPass#2026"))
        assertFalse(rawLatin1.contains("github_pat_keep_me_secret_9876"))
        assertFalse(rawLatin1.contains("backup_data.json"))

        // Inspect without passphrase fails with BackupPassphraseRequiredException
        val noPassRes = FullBackupManager.inspectBackupUri(context, backupUri, passphrase = null)
        assertTrue(noPassRes.exceptionOrNull() is BackupPassphraseRequiredException)

        // Inspect with wrong passphrase fails safely without leaking passphrase
        val wrongPassRes = FullBackupManager.inspectBackupUri(context, backupUri, passphrase = "WrongPass999")
        assertTrue(wrongPassRes.isFailure)
        val wrongMsg = wrongPassRes.exceptionOrNull()?.localizedMessage.orEmpty()
        assertTrue(wrongMsg.contains("اشتباه"))
        assertFalse(wrongMsg.contains("WrongPass999"))
        assertFalse(wrongMsg.contains(strongPass))

        // Tampered ciphertext fails GCM tag verification cleanly
        val tamperedFile = File(context.cacheDir, "tampered_backup.itbak")
        val tamperedBytes = rawEncryptedBytes.copyOf()
        tamperedBytes[tamperedBytes.size - 10] = (tamperedBytes[tamperedBytes.size - 10].toInt() xor 0xFF).toByte()
        tamperedFile.writeBytes(tamperedBytes)
        assertTrue(FullBackupManager.inspectBackupUri(context, Uri.fromFile(tamperedFile), strongPass).isFailure)

        // Valid inspect returns complete summary
        val preview = FullBackupManager.inspectBackupUri(context, backupUri, strongPass).getOrThrow()
        assertTrue(preview.isEncrypted)
        assertTrue(preview.includesAppSettings)
        assertEquals(1, preview.categoryCount)
        assertEquals(1, preview.commandCount)
        assertEquals(1, preview.noteCount)
        assertEquals(1, preview.contractCount)
        assertEquals(1, preview.topologyCount)
        assertEquals(1, preview.topologyFileCount)
        assertEquals(1, preview.checklistCount)
        assertEquals(1, preview.contactCount)
        assertEquals(1, preview.vaultCount)
        assertEquals(1, preview.remoteProfileCount)
        assertEquals(1, preview.parameterProfileCount)
        assertEquals(1, preview.attachmentFileCount)

        // Wipe local DB, files, and settings (simulating fresh device), preserving only device PAT
        dao.restoreFullDatabaseBackup(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList()
        )
        topoFile.delete()
        attachmentFile.delete()
        preferences.setThemeMode(ThemeMode.LIGHT)
        preferences.setWeeklyBackupReminderEnabled(false)
        preferences.setAppBiometricLockEnabled(false)

        // Restore encrypted backup
        val restoreSummary = FullBackupManager.restoreBackupFromUri(
            context = context,
            dao = dao,
            inputUri = backupUri,
            passphrase = strongPass,
            preferences = preferences
        ).getOrThrow()

        assertTrue(restoreSummary.isEncrypted)
        assertEquals(13, restoreSummary.totalRecords)
        assertEquals(1, restoreSummary.restoredTopologyFiles)
        assertEquals(1, restoreSummary.restoredAttachmentFiles)

        // Verify all 13 tables & portable Keystore re-encryption & internal binary files & settings
        assertEquals(1, dao.getAllCategoriesOnce().size)
        val restoredCmd = dao.getAllCommandsOnce().single()
        assertTrue(restoredCmd.isFavorite)
        assertEquals("تست پینگ", restoredCmd.titleFa)

        val restoredNote = dao.getAllNotesOnce().single()
        assertEquals("گزارش دیتاسنتر", restoredNote.title)
        assertTrue(restoredNote.isPinned)

        val restoredVault = dao.getAllVaultEntriesOnce().single()
        assertEquals("SuperSecretVault!99", VaultCrypto.decryptLocal(restoredVault.encryptedPassword).getOrThrow())

        val restoredRemote = dao.getAllRemoteProfilesOnce().single()
        assertEquals("SshPass#2026", VaultCrypto.decryptLocal(restoredRemote.encryptedPassword).getOrThrow())

        assertEquals(1, dao.getAllKnownHostsOnce().size)
        assertEquals(1, dao.getAllContractsOnce().size)
        assertEquals(1, dao.getAllChecklistsOnce().size)
        assertEquals(1, dao.getAllChecklistStepsOnce().size)
        assertEquals(1, dao.getAllDirectoryContactsOnce().size)
        val restoredParam = dao.getAllParameterProfilesOnce().single()
        assertEquals("پینگ DNS گوگل", restoredParam.name)

        val restoredTopo = dao.getAllTopologyMapsOnce().single()
        assertArrayEquals(topoBytes, File(restoredTopo.filePath).readBytes())

        val restoredAtt = dao.getAllAttachmentsOnce().single()
        assertArrayEquals(attachmentBytes, File(restoredAtt.localPath).readBytes())

        val restoredSettings = preferences.settingsFlow.first()
        assertEquals(ThemeMode.DARK, restoredSettings.themeMode)
        assertTrue(restoredSettings.weeklyBackupReminderEnabled)
        assertTrue(restoredSettings.appBiometricLockEnabled)
        // PAT must never be overwritten or wiped during backup/restore
        assertTrue(restoredSettings.hasGitHubToken)

        // Pre-restore rollback check: corrupt restore failure must not wipe existing DB or files
        val badZipFile = File(context.cacheDir, "corrupt_zip.itbak").apply {
            writeBytes(BackupCrypto.encryptLocalBackupArchive("not a zip".toByteArray(), strongPass).getOrThrow())
        }
        val badRestore = FullBackupManager.restoreBackupFromUri(
            context = context,
            dao = dao,
            inputUri = Uri.fromFile(badZipFile),
            passphrase = strongPass,
            preferences = preferences
        )
        assertTrue(badRestore.isFailure)
        assertEquals(1, dao.getAllCommandsOnce().size)
        assertTrue(File(restoredTopo.filePath).exists())
        }
    }

    @Test
    fun `selective GitHub sync pushes and pulls commands, categories, favorites, checklists, notes, contracts, and parameter profiles while strictly excluding vault and topology`() {
        runBlocking {
        val dao = db.commandDao()
        val topologiesDir = TopologyStorage.getTopologiesDir(context)
        val localTopoFile = File(topologiesDir, "local_rack.png").apply {
            writeBytes(byteArrayOf(10, 20, 30, 40))
        }
        val localSecretEnc = VaultCrypto.encryptLocal("LocalOnlyVaultSecret#1").getOrThrow()
        val localSshEnc = VaultCrypto.encryptLocal("LocalOnlySshSecret#2").getOrThrow()

        dao.upsertCategories(
            listOf(CommandCategoryEntity("cat_sync", "سیستم", "دستورات سیستم", "terminal", 0xFF00796BL, 1, true, 100L))
        )
        dao.upsertCommands(
            listOf(CommandItemEntity("cmd_local", "cat_sync", "uptime", "آپتایم سرور", "نمایش زمان روشنایی", "", "Bash", false, isFavorite = true, isCustom = true, 0L, 1, 1, 200L))
        )
        dao.upsertNote(
            NoteEntity("note_local", "یادداشت همگام", "متن یادداشت", "سیستم", null, "", null, "", true, 200L)
        )
        dao.upsertContract(
            ContractEntity("ctr_local", "قرارداد کلود", "آروان", "ابر", "CLD-1", 100L, 500000L, 15, true, "", 100L, 200L)
        )
        dao.saveChecklistWithSteps(
            ChecklistEntity("chk_local", "چک‌لیست دیپلوی", "سیستم", "بررسی سرویس‌ها", 100L, 200L),
            listOf(ChecklistStepEntity("stp_1", "chk_local", "بررسی لاگ", false, 1))
        )
        dao.upsertParameterProfile(
            ParameterProfileEntity("prf_local", "پروفایل اصلی", "cmd_local", """{"IP":"192.168.1.1"}""", "", 100L, 200L)
        )
        dao.upsertDirectoryContact(
            DirectoryContactEntity("cnt_local", "پشتیبان شبکه", "ادمین", "021-5555", "101", "۲۴ ساعته", "شبکه", true, 100L, 200L)
        )
        dao.upsertCustomReferenceEntry(
            CustomReferenceEntryEntity("ref_local", "PORT", "8443", "TCP", "پورت اختصاصی", "مدیریت", "سفارشی", true, 100L, 200L)
        )
        preferences.setThemeMode(ThemeMode.DARK)
        preferences.setNavigationDisplayMode(NavigationDisplayMode.TELEGRAM_TABS)
        preferences.setCompactCardDensity(true)
        // Sensitive items that MUST NEVER be synced or overwritten
        dao.upsertVaultEntry(
            VaultEntryEntity("v_keep", "رمز خزانه محلی", "حساب", "192.168.1.10", "admin", localSecretEnc, "نباید ارسال شود", 100L, 200L)
        )
        dao.upsertRemoteProfile(
            RemoteProfileEntity("r_keep", "SSH", "سرور محلی", "192.168.1.10", 22, "root", "", "PASSWORD", true, localSshEnc, "", "", true, 1920, 1080, "", 100L, 200L)
        )
        dao.upsertTopologyMap(
            TopologyMapEntity("topo_keep", "نقشه اختصاصی دفتر", "دفتر", localTopoFile.absolutePath, "IMAGE", "فقط محلی", 100L, 200L)
        )

        preferences.saveGitHubSyncConfig(
            repo = "org/workspace-repo",
            branch = "main",
            filePath = "update.json",
            plainToken = "github_pat_fake_123456789",
            autoPushEnabled = false
        )
        preferences.setSelectiveSyncGitHubFilePath("data/workspace_sync.enc.json")

        val pass = "CloudSyncPass2026!"
        var storedEnvelopeBase64: String? = null
        var remoteSha = "sha_v1"

        val fakeApi = FakeGitHubSyncApi(
            getResponder = { _, _, _, _, _ ->
                if (storedEnvelopeBase64 == null) {
                    Response.error(404, "Not found".toResponseBody("application/json".toMediaType()))
                } else {
                    Response.success(
                        GitHubContentFileDto(
                            name = "workspace_sync.enc.json",
                            path = "data/workspace_sync.enc.json",
                            sha = remoteSha,
                            content = storedEnvelopeBase64
                        )
                    )
                }
            },
            putResponder = { _, _, _, _, body ->
                storedEnvelopeBase64 = body.content
                remoteSha = "sha_v2"
                Response.success(
                    GitHubPutContentResponseDto(
                        content = GitHubContentFileDto(
                            name = "workspace_sync.enc.json",
                            path = "data/workspace_sync.enc.json",
                            sha = remoteSha
                        )
                    )
                )
            }
        )

        val repo = SelectiveGitHubSyncRepository(
            dao = dao,
            preferences = preferences,
            moshi = moshi,
            gitHubSyncApi = fakeApi,
            snapshotStorage = SelectiveSyncSnapshotStorage(context, moshi),
            tokenDecryptor = { TokenCrypto.decrypt(it) }
        )

        // 1. Push encrypted selective bundle
        val pushRes = repo.pushToGitHub(pass)
        assertTrue(pushRes is SelectiveGitHubSyncResult.Synced)
        assertEquals(1, fakeApi.putCalls)

        // Verify pushed GitHub content is AES-256-GCM encrypted AND decrypted JSON has NO passwords/topologies
        val pushedEnvelopeJson = String(Base64.decode(fakeApi.lastPutBody!!.content, Base64.DEFAULT), Charsets.UTF_8)
        assertFalse(pushedEnvelopeJson.contains("LocalOnlyVaultSecret#1"))
        assertFalse(pushedEnvelopeJson.contains("نقشه اختصاصی دفتر"))
        assertFalse(pushedEnvelopeJson.contains("یادداشت همگام"))

        val envelopeDto = moshi.adapter(VaultEncryptedEnvelopeDto::class.java).fromJson(pushedEnvelopeJson)!!
        val decryptedJson = BackupCrypto.decryptSelectiveSyncPayload(envelopeDto, pass).getOrThrow()
        assertFalse(decryptedJson.contains("LocalOnlyVaultSecret#1"))
        assertFalse(decryptedJson.contains("LocalOnlySshSecret#2"))
        assertFalse(decryptedJson.contains("v_keep"))
        assertFalse(decryptedJson.contains("r_keep"))
        assertFalse(decryptedJson.contains("topo_keep"))
        assertFalse(decryptedJson.contains("local_rack.png"))
        assertTrue(decryptedJson.contains("cmd_local"))
        assertTrue(decryptedJson.contains("note_local"))
        assertTrue(decryptedJson.contains("ctr_local"))
        assertTrue(decryptedJson.contains("chk_local"))
        assertTrue(decryptedJson.contains("prf_local"))
        assertTrue(decryptedJson.contains("cnt_local"))
        assertTrue(decryptedJson.contains("ref_local"))
        assertTrue(decryptedJson.contains("TELEGRAM_TABS"))

        // 2. Wrong passphrase on Pull fails cleanly & leaves local data + vault + topology intact
        val badPull = repo.pullFromGitHub("WrongCloud99")
        assertTrue(badPull is SelectiveGitHubSyncResult.Error)
        assertEquals(1, dao.getAllVaultEntriesOnce().size)
        assertEquals(1, dao.getAllTopologyMapsOnce().size)

        // 3. Simulate another device pushing newer selective bundle (remoteSha = sha_v3)
        val incomingBundle = SelectiveWorkspaceBundleDto(
            schemaVersion = 2,
            updatedAt = 5000L,
            categories = listOf(SelectiveSyncCategoryDto("cat_sync", "سیستم", "به‌روز", "terminal", 0xFF00796BL, 1, true, 5000L)),
            commands = listOf(SelectiveSyncCommandDto("cmd_remote", "cat_sync", "ss -tulpn", "پورت‌های باز", "لیست پورت", "", "Bash", false, isFavorite = true, isCustom = true, 0L, 0, 2, 5000L)),
            favoriteCommandIds = listOf("cmd_local", "cmd_remote"),
            checklists = listOf(SelectiveSyncChecklistDto("chk_remote", "چک‌لیست امنیتی", "امنیت", "", 5000L, 5000L)),
            checklistSteps = listOf(SelectiveSyncChecklistStepDto("stp_r1", "chk_remote", "بررسی فایروال", false, 1)),
            notes = listOf(SelectiveSyncNoteDto("note_remote", "یادداشت ابری", "همگام‌سازی موفق", "ابر", null, "", null, "", false, 5000L)),
            contracts = listOf(SelectiveSyncContractDto("ctr_remote", "لایسنس جدید", "شرکت ب", "لایسنس", "LIC-9", 1000L, 900000L, 30, true, "", 5000L, 5000L)),
            parameterProfiles = listOf(SelectiveSyncParameterProfileDto("prf_remote", "پروفایل جدید", "cmd_remote", """{"PORT":"443"}""", "", 5000L, 5000L)),
            directoryContacts = listOf(SelectiveSyncDirectoryContactDto("cnt_remote", "پشتیبان ابری", "پشتیبانی فنی", "021-7777", "202", "اداری", "ابر", false, 5000L, 5000L)),
            customReferenceEntries = listOf(SelectiveSyncCustomReferenceEntryDto("ref_remote", "ERROR", "ERR_502", "HTTP", "خطای گیت‌وی", "شبکه", "", true, 5000L, 5000L)),
            appSettings = SelectiveSyncAppSettingsDto(themeMode = ThemeMode.LIGHT.name, navigationDisplayMode = NavigationDisplayMode.COMPACT_BOTTOM_BAR.name, compactCardDensity = false)
        )
        val remoteEnvelope = BackupCrypto.encryptSelectiveSyncPayload(
            moshi.adapter(SelectiveWorkspaceBundleDto::class.java).toJson(incomingBundle),
            pass
        ).getOrThrow()
        storedEnvelopeBase64 = Base64.encodeToString(
            moshi.adapter(VaultEncryptedEnvelopeDto::class.java).toJson(remoteEnvelope).toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        remoteSha = "sha_v3"

        // Conflict check: Push while remoteSha != saved lastSelectiveSyncGitHubFileSha returns Conflict
        val conflictPush = repo.pushToGitHub(pass)
        assertTrue(conflictPush is SelectiveGitHubSyncResult.Conflict)

        // Pull merges remote selective records while strictly preserving local vault, remote profiles & topology!
        val pullRes = repo.pullFromGitHub(pass)
        assertTrue(pullRes is SelectiveGitHubSyncResult.Synced)

        val allCommands = dao.getAllCommandsOnce()
        assertTrue(allCommands.any { it.id == "cmd_remote" && it.isFavorite })
        assertTrue(dao.getAllNotesOnce().any { it.id == "note_remote" })
        assertTrue(dao.getAllContractsOnce().any { it.id == "ctr_remote" })
        assertTrue(dao.getAllChecklistsOnce().any { it.id == "chk_remote" })
        assertTrue(dao.getAllParameterProfilesOnce().any { it.id == "prf_remote" })
        assertTrue(dao.getAllDirectoryContactsOnce().any { it.id == "cnt_remote" })
        assertTrue(dao.getAllCustomReferenceEntriesOnce().any { it.id == "ref_remote" })
        assertEquals(NavigationDisplayMode.COMPACT_BOTTOM_BAR, preferences.settingsFlow.first().navigationDisplayMode)

        // Verify local vault, remote profile, and topology map/file were NEVER wiped or modified
        val keptVault = dao.getAllVaultEntriesOnce().single()
        assertEquals("LocalOnlyVaultSecret#1", VaultCrypto.decryptLocal(keptVault.encryptedPassword).getOrThrow())
        assertEquals("r_keep", dao.getAllRemoteProfilesOnce().single().id)
        val keptTopo = dao.getAllTopologyMapsOnce().single()
        assertEquals("topo_keep", keptTopo.id)
        assertTrue(File(keptTopo.filePath).exists())

        // Rollback pre-sync snapshot also restores selective items without touching vault/topology
        assertTrue(repo.hasSnapshot())
        assertTrue(repo.restoreLastSnapshot().isSuccess)
        assertFalse(dao.getAllNotesOnce().any { it.id == "note_remote" })
        assertEquals("v_keep", dao.getAllVaultEntriesOnce().single().id)
        assertEquals("topo_keep", dao.getAllTopologyMapsOnce().single().id)

        // 4. Tokenless sync: clear token and confirm twoWaySync succeeds without PAT
        preferences.clearGitHubToken()
        assertFalse(preferences.settingsFlow.first().hasGitHubToken)
        val tokenlessSyncRes = repo.twoWaySync(pass)
        assertTrue(tokenlessSyncRes is SelectiveGitHubSyncResult.Synced)
        assertTrue(dao.getAllNotesOnce().any { it.id == "note_remote" })
        }
    }

    @Test
    fun `weekly backup reminder scheduler, notification worker, biometric preferences, and Persian UI render cleanly in light and dark mode`() {
        runBlocking {
        try {
            WorkManager.initialize(context, Configuration.Builder().build())
        } catch (_: IllegalStateException) {
            // Already initialized in test process
        }

        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifications = Shadows.shadowOf(notificationManager)
        notificationManager.cancelAll()

        // Worker skips notification when disabled
        preferences.setWeeklyBackupReminderEnabled(false)
        BackupReminderWorker.executeReminderWork(context)
        assertEquals(0, shadowNotifications.allNotifications.size)

        // Enable weekly reminder + schedule 7-day WorkManager task
        preferences.setWeeklyBackupReminderEnabled(true)
        preferences.setAppBiometricLockEnabled(true)
        BackupReminderScheduler.scheduleWeekly(context)

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(BackupReminderScheduler.PERIODIC_WORK_NAME)
            .get()
        assertFalse(workInfos.isEmpty())
        assertTrue(
            workInfos.any {
                it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
            }
        )

        // Worker posts Persian notification targeting ROUTE_MANAGE ("manage")
        BackupReminderWorker.executeReminderWork(context)
        assertEquals(1, shadowNotifications.allNotifications.size)
        val posted = shadowNotifications.allNotifications.single()
        val shadowNotification = Shadows.shadowOf(posted)
        assertTrue(shadowNotification.contentTitle.toString().contains("یادآوری هفتگی بکاپ"))
        val pendingIntent = Shadows.shadowOf(posted.contentIntent)
        assertEquals(
            BackupReminderWorker.ROUTE_MANAGE_TARGET,
            pendingIntent.savedIntent.getStringExtra(ContractReminderWorker.EXTRA_TARGET_ROUTE)
        )

        // Cancel scheduled work
        BackupReminderScheduler.cancelWeekly(context)
        val afterCancel = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(BackupReminderScheduler.PERIODIC_WORK_NAME)
            .get()
        assertTrue(afterCancel.all { it.state == WorkInfo.State.CANCELLED })

        // Verify AppLockHelper Keystore check
        assertTrue(AppLockHelper.ensureKeystoreKeyInitialized().isSuccess)

        // Verify SecurityAndRemindersCard + AppLockScreenOverlay UI in Light & Dark themes
        var reminderEnabled by mutableStateOf(true)
        var biometricEnabled by mutableStateOf(false)
        var themeMode by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeMode) {
                SecurityAndRemindersCard(
                    uiState = MainUiState(
                        settings = AppSettings(
                            weeklyBackupReminderEnabled = reminderEnabled,
                            appBiometricLockEnabled = biometricEnabled
                        )
                    ),
                    onToggleWeeklyBackupReminder = { reminderEnabled = it },
                    onSetAppBiometricLockEnabled = { biometricEnabled = it },
                    onSetAwaitingExternalPicker = {},
                    onShowMessage = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("یادآوری هفتگی بکاپ").assertIsDisplayed()
        composeRule.onNodeWithTag("weekly_backup_reminder_switch").assertIsOn()
        composeRule.onNodeWithTag("app_biometric_lock_switch").assertIsOff()
        composeRule.onNodeWithTag("weekly_backup_reminder_switch").performClick()
        composeRule.waitForIdle()
        assertFalse(reminderEnabled)

        themeMode = ThemeMode.DARK
        composeRule.waitForIdle()
        composeRule.onNodeWithText("قفل بیومتریک ورود به برنامه").assertIsDisplayed()
        }
    }

    @Test
    fun `app biometric lock screen overlay displays Persian controls and triggers unlock callback in dark theme`() {
        var unlockedRequested = false
        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                AppLockScreenOverlay(
                    authErrorMessage = "احراز هویت لغو شد.",
                    needsDeviceSetup = false,
                    onRequestUnlock = { unlockedRequested = true },
                    onOpenDeviceSecuritySettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_biometric_lock_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("برنامه قفل شده است").assertIsDisplayed()
        composeRule.onNodeWithTag("app_lock_unlock_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(unlockedRequested)
    }

    @Test
    fun `online update card provides one-tap quick-fill for releases raw manifest URL in light and dark themes`() {
        var savedManifestUrl = ""
        var toastMessage = ""
        var themeMode by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            ITCommandsTheme(themeMode = themeMode) {
                com.example.ui.screens.UpdateAndManageScreen(
                    uiState = MainUiState(
                        settings = AppSettings(
                            remoteManifestUrl = "https://example.com/old.json",
                            githubRepo = "private/sync-repo"
                        )
                    ),
                    updateState = com.example.ui.UpdateUiState.Idle,
                    sampleManifestJson = "{}",
                    onCheckOnlineUpdate = {},
                    onApplyUpdate = {},
                    onClearUpdateState = {},
                    onOpenAddCommand = {},
                    onOpenAddCategory = {},
                    onExportJson = { _, _ -> },
                    onImportJson = { _, _ -> },
                    onChangeTheme = {},
                    onResetDefaults = {},
                    onCopyText = { _, _ -> },
                    onShowMessage = { toastMessage = it },
                    onSaveManifestUrl = { savedManifestUrl = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manifest_quick_fill_releases_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(com.example.data.local.RELEASES_MANIFEST_URL, savedManifestUrl)
        assertTrue(toastMessage.contains("Releases"))
        composeRule.onNodeWithTag("manifest_url_input").assertIsDisplayed()
        composeRule.onNodeWithTag("github_token_input").assertDoesNotExist()
        composeRule.onNodeWithTag("github_auto_push_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("selective_sync_push_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("github_repo_input").assertDoesNotExist()
        composeRule.onNodeWithTag("github_branch_input").assertDoesNotExist()
        composeRule.onNodeWithTag("save_github_repo_btn").assertDoesNotExist()

        themeMode = ThemeMode.DARK
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manifest_quick_fill_releases_btn").assertIsDisplayed()
    }
}

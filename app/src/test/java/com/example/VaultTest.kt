package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.VaultSyncResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CsvVaultParser
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultSnapshotStorage
import com.example.data.remote.GitHubContentFileDto
import com.example.data.remote.GitHubPutContentRequestDto
import com.example.data.remote.GitHubPutContentResponseDto
import com.example.data.remote.GitHubSyncApi
import com.example.data.remote.UpdateApi
import com.example.data.remote.VaultEncryptedEnvelopeDto
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultTest {

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 7).toByte() }, "AES")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        VaultCrypto.localKeyProviderOverride = { testLocalAesKey }
    }

    @After
    fun tearDown() {
        VaultCrypto.localKeyProviderOverride = null
    }

    @Test
    fun `local AES-256-GCM encryption hides plaintext and decrypts accurately`() {
        val secret = "P@ssw0rd!2026#Admin"
        val enc1 = VaultCrypto.encryptLocal(secret).getOrThrow()
        val enc2 = VaultCrypto.encryptLocal(secret).getOrThrow()

        assertTrue(enc1.startsWith("vk1:"))
        assertFalse(enc1.contains(secret))
        // Random IV ensures two encryptions of the same secret produce different ciphertexts
        assertNotEquals(enc1, enc2)
        assertEquals(secret, VaultCrypto.decryptLocal(enc1).getOrThrow())
        assertEquals(secret, VaultCrypto.decryptLocal(enc2).getOrThrow())
    }

    @Test
    fun `PBKDF2 plus AES-256-GCM cloud encryption roundtrips and rejects wrong master password cleanly`() {
        val plainJson = """{"schemaVersion":1,"entries":[{"title":"Core Router","password":"MySecretValue99"}]}"""
        val masterPwd = "Master!Key#1405"

        val envelope = VaultCrypto.encryptPayloadWithMasterPassword(
            plainJson = plainJson,
            masterPassword = masterPwd,
            iterations = 20_000
        ).getOrThrow()

        assertEquals("PBKDF2WithHmacSHA256", envelope.kdf)
        assertEquals("AES-256-GCM", envelope.cipher)
        assertFalse(envelope.ciphertextBase64.contains("MySecretValue99"))
        assertFalse(envelope.ciphertextBase64.contains("Core Router"))

        val decrypted = VaultCrypto.decryptPayloadWithMasterPassword(envelope, masterPwd).getOrThrow()
        assertEquals(plainJson, decrypted)

        val wrongResult = VaultCrypto.decryptPayloadWithMasterPassword(envelope, "WrongPassword123")
        assertTrue(wrongResult.isFailure)
        val errMsg = wrongResult.exceptionOrNull()?.localizedMessage.orEmpty()
        assertTrue(errMsg.contains("اشتباه"))
        assertFalse(errMsg.contains("WrongPassword123"))
        assertFalse(errMsg.contains(masterPwd))
    }

    @Test
    fun `CSV parser handles BOM, semicolon Excel format, quoted commas, and Persian headers`() {
        val csv = "\uFEFFعنوان;دسته;آدرس;نام کاربری;رمز عبور;توضیحات\n" +
            "\"فایروال اصلی\";\"فایروال\";10.10.0.1;admin;\"Pass,with;comma\";\"خط اول\nخط دوم\"\n" +
            "سرور ایمیل;سرورها;mail.corp.local;postmaster;Mail#2026;\"توضیح ساده\"\n"

        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        assertEquals(';', parsed.detectedDelimiter)
        assertEquals(2, parsed.rows.size)
        assertEquals(0, parsed.suggestedMapping.titleCol)
        assertEquals(1, parsed.suggestedMapping.categoryCol)
        assertEquals(2, parsed.suggestedMapping.hostCol)
        assertEquals(3, parsed.suggestedMapping.usernameCol)
        assertEquals(4, parsed.suggestedMapping.passwordCol)
        assertEquals(5, parsed.suggestedMapping.notesCol)

        val mapped = CsvVaultParser.applyMapping(parsed.rows, parsed.suggestedMapping)
        assertEquals(2, mapped.size)
        assertEquals("فایروال اصلی", mapped[0].title)
        assertEquals("Pass,with;comma", mapped[0].password)
        assertTrue(mapped[0].notes.contains("خط دوم"))
        assertEquals("mail.corp.local", mapped[1].host)
    }

    @Test
    fun `migration 4 to 5 preserves v4 notes and creates vault_entries table`() = runBlocking {
        val dbName = "migration_4_5_vault_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL DEFAULT 'PowerShell', `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL("CREATE TABLE `attachments` (`id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")
                        db.execSQL("CREATE TABLE `notes` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT, `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '', `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)")
                        db.execSQL("CREATE INDEX `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)")
                        db.execSQL("CREATE INDEX `index_notes_isPinned` ON `notes` (`isPinned`)")
                        db.execSQL("INSERT INTO `notes` (`id`, `title`, `content`, `tag`, `isPinned`, `updatedAt`) VALUES ('n1', 'نکته مهم', 'متن', 'امنیت', 1, 1234)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12,
                AppDatabase.MIGRATION_12_13,
                AppDatabase.MIGRATION_13_14,
                AppDatabase.MIGRATION_14_15,
                AppDatabase.MIGRATION_15_16
            )
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migratedDb.commandDao()
            val note = dao.getNoteById("n1")
            assertNotNull(note)
            assertEquals("نکته مهم", note!!.title)

            val repo = VaultRepository(
                dao = dao,
                preferences = AppPreferences(context),
                snapshotStorage = VaultSnapshotStorage(context)
            )
            val id = repo.saveVaultEntry(
                existingId = null,
                title = "ادمین سوئیچ",
                category = "تجهیزات شبکه",
                host = "192.168.1.254",
                username = "netadmin",
                plainPassword = "Switch#Password!",
                notes = "پورت مدیریت"
            ).getOrThrow()

            val stored = dao.getVaultEntryById(id)
            assertNotNull(stored)
            assertFalse(stored!!.encryptedPassword.contains("Switch#Password!"))
            assertEquals("Switch#Password!", repo.decryptEntryPassword(stored).getOrThrow())
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `encrypted GitHub two-way sync uploads encrypted JSON and rolls back cleanly on wrong master password`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = AppPreferences(context)
        val moshi = UpdateApi.createMoshi()
        val secretPat = "github_pat_FAKE_TEST_VAULT_TOKEN_999"

        prefs.saveGitHubSyncConfig(
            repo = "saeedka68/it-help-desk",
            branch = "main",
            filePath = "update.json",
            plainToken = null,
            autoPushEnabled = false
        )

        var remotePathCalled: String? = null
        var remoteContentBase64: String? = null
        var remoteSha = "sha_v1"

        val fakeApi = object : GitHubSyncApi {
            override suspend fun getFileContent(
                authHeader: String?,
                accept: String,
                apiVersion: String,
                owner: String,
                repo: String,
                path: String,
                branch: String
            ): Response<GitHubContentFileDto> {
                remotePathCalled = path
                val content = remoteContentBase64
                    ?: return Response.error(404, """{"message":"Not Found"}""".toResponseBody("application/json".toMediaType()))
                return Response.success(
                    GitHubContentFileDto(
                        name = "vault_sync.enc.json",
                        path = path,
                        sha = remoteSha,
                        content = content,
                        encoding = "base64"
                    )
                )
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
                remotePathCalled = path
                remoteContentBase64 = body.content
                remoteSha = "sha_v2"
                return Response.success(
                    GitHubPutContentResponseDto(
                        content = GitHubContentFileDto(
                            name = "vault_sync.enc.json",
                            path = path,
                            sha = remoteSha
                        )
                    )
                )
            }
        }

        try {
            val repo = VaultRepository(
                dao = db.commandDao(),
                preferences = prefs,
                moshi = moshi,
                gitHubSyncApi = fakeApi,
                snapshotStorage = VaultSnapshotStorage(context, moshi),
                tokenDecryptor = { secretPat }
            )

            repo.saveVaultEntry(
                existingId = null,
                title = "سرور بک‌آپ",
                category = "سرورها",
                host = "10.0.0.50",
                username = "root",
                plainPassword = "Backup#SuperSecret!",
                notes = ""
            ).getOrThrow()

            // Initial Push via Two-Way Sync (remote is 404 initially)
            val sync1 = repo.twoWaySyncWithGitHub(masterPassword = "StrongMaster#Password1")
            assertTrue(sync1 is VaultSyncResult.Synced)
            assertEquals("data/vault_sync.enc.json", remotePathCalled)
            assertNotNull(remoteContentBase64)

            // Verify raw remote JSON on GitHub contains zero plaintext credentials
            val uploadedJson = String(Base64.decode(remoteContentBase64, Base64.DEFAULT), Charsets.UTF_8)
            assertFalse(uploadedJson.contains("Backup#SuperSecret!"))
            assertFalse(uploadedJson.contains("سرور بک‌آپ"))
            val env = moshi.adapter(VaultEncryptedEnvelopeDto::class.java).fromJson(uploadedJson)
            assertNotNull(env)
            assertEquals("PBKDF2WithHmacSHA256", env!!.kdf)

            // Simulate remote change on another device by bumping SHA, then pull with WRONG master password
            remoteSha = "sha_v3_changed"
            val failedPull = repo.pullVaultFromGitHub(masterPassword = "WrongMasterPassword")
            assertTrue(failedPull is VaultSyncResult.Error)
            val err = failedPull as VaultSyncResult.Error
            assertTrue(err.rolledBack)
            assertFalse(err.messageFa.contains(secretPat))
            assertFalse(err.messageFa.contains("WrongMasterPassword"))

            // Local entry must still be intact after rollback
            val remaining = db.commandDao().getAllVaultEntriesOnce()
            assertEquals(1, remaining.size)
            assertEquals("سرور بک‌آپ", remaining.first().title)
        } finally {
            db.close()
        }
    }
}

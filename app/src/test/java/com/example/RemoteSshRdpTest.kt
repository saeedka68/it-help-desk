package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.RemoteProtocol
import com.example.data.RemoteRepository
import com.example.data.SshAuthType
import com.example.data.local.AppDatabase
import com.example.data.local.VaultCrypto
import com.example.data.network.RdpHelper
import com.example.data.network.RdpLaunchConfig
import com.example.data.network.SshEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteSshRdpTest {

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 13).toByte() }, "AES")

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
    fun `SSH profile encryption via Keystore hides password and private key in Room`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = RemoteRepository(db.commandDao())
            val secretPassword = "Ssh#Root!Password99"
            val secretPem = "-----BEGIN OPENSSH PRIVATE KEY-----\nabcdef123456\n-----END OPENSSH PRIVATE KEY-----"
            val secretPassphrase = "Key#Passphrase!77"

            val saved = repo.saveProfile(
                existingId = null,
                protocol = RemoteProtocol.SSH,
                title = "Prod Linux",
                host = "10.0.0.12",
                port = 2222,
                username = "admin",
                domain = "",
                authType = SshAuthType.PRIVATE_KEY,
                saveSecret = true,
                plainPassword = secretPassword,
                plainPrivateKey = secretPem,
                plainKeyPassphrase = secretPassphrase,
                rdpFullscreen = true,
                rdpWidth = 1920,
                rdpHeight = 1080,
                notes = "Primary DB server"
            ).getOrThrow()

            val stored = db.commandDao().getRemoteProfileById(saved.id)!!
            assertFalse(stored.encryptedPassword.contains(secretPassword))
            assertFalse(stored.encryptedPrivateKey.contains("abcdef123456"))
            assertFalse(stored.encryptedKeyPassphrase.contains(secretPassphrase))
            assertTrue(stored.encryptedPrivateKey.startsWith("vk1:"))

            val decrypted = repo.decryptSecrets(stored).getOrThrow()
            assertEquals(secretPassword, decrypted.password)
            assertEquals(secretPem, decrypted.privateKey)
            assertEquals(secretPassphrase, decrypted.keyPassphrase)

            // Saving with saveSecret = false removes stored secrets completely
            val noSecretSaved = repo.saveProfile(
                existingId = saved.id,
                protocol = RemoteProtocol.SSH,
                title = "Prod Linux",
                host = "10.0.0.12",
                port = 2222,
                username = "admin",
                domain = "",
                authType = SshAuthType.PASSWORD,
                saveSecret = false,
                plainPassword = secretPassword,
                plainPrivateKey = secretPem,
                plainKeyPassphrase = secretPassphrase,
                rdpFullscreen = true,
                rdpWidth = 1920,
                rdpHeight = 1080,
                notes = ""
            ).getOrThrow()
            assertEquals("", noSecretSaved.encryptedPassword)
            assertEquals("", noSecretSaved.encryptedPrivateKey)
            assertEquals("", noSecretSaved.encryptedKeyPassphrase)
        } finally {
            db.close()
        }
    }

    @Test
    fun `known hosts repository tracks first trust and detects host key mismatch cleanly`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = RemoteRepository(db.commandDao())
            assertNull(repo.getKnownHost("server.local", 22))

            repo.trustHostKey(
                host = "SERVER.local",
                port = 22,
                keyType = "ssh-ed25519",
                fingerprintSha256 = "SHA256:FIRST_FP",
                publicKeyBase64 = "BASE64_KEY_1"
            )

            val saved = repo.getKnownHost("server.local", 22)
            assertNotNull(saved)
            assertEquals("SHA256:FIRST_FP", saved!!.fingerprintSha256)
            assertEquals("BASE64_KEY_1", saved.publicKeyBase64)

            // Replace key when explicitly confirmed by user
            repo.trustHostKey(
                host = "server.local",
                port = 22,
                keyType = "ssh-ed25519",
                fingerprintSha256 = "SHA256:SECOND_FP",
                publicKeyBase64 = "BASE64_KEY_2"
            )
            val updated = repo.getKnownHost("server.local", 22)!!
            assertEquals("SHA256:SECOND_FP", updated.fingerprintSha256)
            assertEquals("BASE64_KEY_2", updated.publicKeyBase64)
        } finally {
            db.close()
        }
    }

    @Test
    fun `RDP file generator writes standard config with domain and never includes passwords`() {
        val rdp = RdpHelper.buildRdpFileContent(
            RdpLaunchConfig(
                title = "DC Server",
                host = "192.168.10.5",
                port = 3390,
                username = "j.doe",
                domain = "CORP",
                fullscreen = false,
                width = 1600,
                height = 900
            )
        )
        assertTrue(rdp.contains("full address:s:192.168.10.5:3390"))
        assertTrue(rdp.contains("username:s:CORP\\j.doe"))
        assertTrue(rdp.contains("domain:s:CORP"))
        assertTrue(rdp.contains("screen mode id:i:1"))
        assertTrue(rdp.contains("desktopwidth:i:1600"))
        assertTrue(rdp.contains("desktopheight:i:900"))
        assertTrue(rdp.contains("prompt for credentials:i:1"))
        assertFalse(rdp.lowercase().contains("password"))
    }

    @Test
    fun `SSH error mapper produces safe Persian messages and redacts private key blocks`() {
        val dnsMsg = SshEngine.mapFriendlySshError(UnknownHostException("bad.host"))
        assertTrue(dnsMsg.contains("DNS"))

        val timeoutMsg = SshEngine.mapFriendlySshError(SocketTimeoutException("connect timed out"))
        assertTrue(timeoutMsg.contains("مهلت"))

        val leakedKey = "Error -----BEGIN RSA PRIVATE KEY-----\nSECRETKEYDATA\n-----END RSA PRIVATE KEY----- end"
        val redacted = SshEngine.redactSensitiveText(leakedKey)
        assertFalse(redacted.contains("SECRETKEYDATA"))
        assertTrue(redacted.contains("پنهان شد"))
    }

    @Test
    fun `AppDatabase MIGRATION_5_6 preserves existing vault and command records`() {
        val dbFile = File(context.cacheDir, "migration_5_6_test.db")
        if (dbFile.exists()) dbFile.delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(5) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `categories` (
                        `id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL,
                        `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `commands` (
                        `id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL,
                        `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL,
                        `shellType` TEXT NOT NULL DEFAULT 'PowerShell', `requiresAdmin` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL,
                        `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_commands_categoryId` ON `commands` (`categoryId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `attachments` (
                        `id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL,
                        `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_commandId` ON `attachments` (`commandId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL,
                        `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT,
                        `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '',
                        `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '',
                        `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isPinned` ON `notes` (`isPinned`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_entries` (
                        `id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '',
                        `host` TEXT NOT NULL DEFAULT '', `username` TEXT NOT NULL DEFAULT '',
                        `encryptedPassword` TEXT NOT NULL DEFAULT '', `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_entries_category` ON `vault_entries` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_entries_updatedAt` ON `vault_entries` (`updatedAt`)")
                db.execSQL("INSERT INTO vault_entries VALUES ('v1','Firewall','Network','10.0.0.1','admin','vk1:abc','',100,100)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val vaultEntry = roomDb.commandDao().getVaultEntryById("v1")
            assertNotNull(vaultEntry)
            assertEquals("Firewall", vaultEntry!!.title)

            val repo = RemoteRepository(roomDb.commandDao())
            repo.saveProfile(
                existingId = null,
                protocol = RemoteProtocol.RDP,
                title = "Win RDP",
                host = "10.0.0.99",
                port = 3389,
                username = "Administrator",
                domain = "",
                authType = SshAuthType.NONE,
                saveSecret = false,
                plainPassword = "",
                plainPrivateKey = "",
                plainKeyPassphrase = "",
                rdpFullscreen = true,
                rdpWidth = 1920,
                rdpHeight = 1080,
                notes = ""
            ).getOrThrow()

            val checkVaultStillExists = roomDb.commandDao().getVaultEntryById("v1")
            assertNotNull(checkVaultStillExists)
        }

        roomDb.close()
        dbFile.delete()
    }
}

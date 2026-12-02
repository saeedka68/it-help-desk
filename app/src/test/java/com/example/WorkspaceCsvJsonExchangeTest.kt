package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.ChecklistEntity
import com.example.data.local.ChecklistStepEntity
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.CsvVaultParser
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.ExchangeFileFormat
import com.example.data.local.ImportConflictResolution
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUp
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteFollowUpStatus
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultSnapshotStorage
import com.example.data.local.WorkspaceCsvJsonExchange
import kotlinx.coroutines.runBlocking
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
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkspaceCsvJsonExchangeTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 71).toByte() }, "AES")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        VaultCrypto.localKeyProviderOverride = { testLocalAesKey }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        VaultCrypto.localKeyProviderOverride = null
    }

    @Test
    fun `CSV writer includes UTF-8 BOM quotes newlines and preserves Notes followUpsJson across round-trip`() = runBlocking {
        val dao = db.commandDao()
        val fuJson = NoteFollowUpCodec.encode(
            listOf(
                NoteFollowUp(
                    id = "fu_csv_1",
                    createdAtMillis = 1_700_000_000_000L,
                    dateLabelFa = "۱۴۰۵/۰۹/۰۲ • ۱۰:۳۰",
                    summary = "پیگیری با پیمانکار \"سروش\"، خط اول\nخط دوم",
                    status = NoteFollowUpStatus.FOLLOWED_UP
                )
            )
        )
        val notes = listOf(
            NoteEntity(
                id = "n_exp_1",
                title = "اختلال فایروال، شعبه یک",
                content = "خط ۱\nخط ۲ \"نقل قول\"",
                tag = "امنیت",
                isPinned = true,
                followUpsJson = fuJson
            )
        )

        val csv = WorkspaceCsvJsonExchange.exportNotesCsv(notes)
        assertTrue(csv.startsWith(CsvVaultParser.UTF8_BOM))

        val staged = WorkspaceCsvJsonExchange.stageNotesImport(
            rawText = csv,
            format = ExchangeFileFormat.CSV,
            existingNotes = emptyList()
        ).getOrThrow()

        assertEquals(1, staged.notes.size)
        val imported = staged.notes.first()
        assertEquals("اختلال فایروال، شعبه یک", imported.title)
        assertEquals("خط ۱\nخط ۲ \"نقل قول\"", imported.content)
        val decodedFollowUps = NoteFollowUpCodec.decode(imported.followUpsJson)
        assertEquals(1, decodedFollowUps.size)
        assertEquals(NoteFollowUpStatus.FOLLOWED_UP, decodedFollowUps.first().status)
        assertTrue(decodedFollowUps.first().summary.contains("\"سروش\""))

        val summary = WorkspaceCsvJsonExchange.applyNotesImport(dao, staged, emptyMap())
        assertEquals(1, summary.insertedCount)
        assertEquals(1, dao.getAllNotesOnce().size)
    }

    @Test
    fun `Commands Contacts and Checklists duplicate detection resolves Skip Replace and Merge cleanly`() = runBlocking {
        val dao = db.commandDao()

        // Existing data in DB
        val existingCat = CommandCategoryEntity("cat_1", "شبکه", "ابزار شبکه", "network", 0xFF0A84FF, 0, true, 1000L)
        dao.upsertCategories(listOf(existingCat))
        dao.upsertCommands(
            listOf(
                CommandItemEntity("cmd_a", "cat_1", "ping 8.8.8.8", "پینگ گوگل", "توضیح اولیه", "نکته اولیه", "CMD", false, false, true, 0L, 5, 0, 1000L),
                CommandItemEntity("cmd_b", "cat_1", "tracert 1.1.1.1", "مسیر یابی", "قدیمی", "", "CMD", false, false, true, 0L, 1, 1, 1000L)
            )
        )

        val incomingCommandsJson = WorkspaceCsvJsonExchange.exportCommandsJson(
            categories = listOf(existingCat),
            commands = listOf(
                // Duplicate by ID -> will MERGE
                CommandItemEntity("cmd_a", "cat_1", "ping 8.8.8.8", "پینگ گوگل", "توضیح تکمیلی", "نکته جدید", "CMD", false, true, true, 0L, 0, 0, 2000L),
                // Duplicate by command text -> will SKIP
                CommandItemEntity("cmd_new_dup", "cat_1", "tracert 1.1.1.1", "تریس جدید", "جایگزین نشود", "", "CMD", false, false, true, 0L, 0, 1, 2000L),
                // Brand new -> INSERT
                CommandItemEntity("cmd_c", "cat_1", "arp -a", "جدول ARP", "مشاهده MAC", "", "CMD", false, false, true, 0L, 0, 2, 2000L)
            )
        )

        val stagedCmds = WorkspaceCsvJsonExchange.stageCommandsImport(
            rawText = incomingCommandsJson,
            format = ExchangeFileFormat.JSON,
            existingCategories = dao.getAllCategoriesOnce(),
            existingCommands = dao.getAllCommandsOnce()
        ).getOrThrow()

        assertEquals(2, stagedCmds.duplicates.size)
        val mergeKey = stagedCmds.duplicates.first { it.incomingTitle == "پینگ گوگل" }.key
        val skipKey = stagedCmds.duplicates.first { it.incomingTitle == "تریس جدید" }.key
        val cmdRes = WorkspaceCsvJsonExchange.applyCommandsImport(
            dao = dao,
            staged = stagedCmds,
            resolutionsByKey = mapOf(
                mergeKey to ImportConflictResolution.MERGE,
                skipKey to ImportConflictResolution.SKIP
            )
        )
        assertEquals(1, cmdRes.insertedCount)
        assertEquals(1, cmdRes.mergedCount)
        assertEquals(1, cmdRes.skippedCount)

        val mergedCmd = dao.getCommandById("cmd_a")!!
        assertTrue(mergedCmd.descriptionFa.contains("توضیح اولیه"))
        assertTrue(mergedCmd.descriptionFa.contains("توضیح تکمیلی"))
        assertTrue(mergedCmd.isFavorite)
        assertEquals(5, mergedCmd.copyCount)
        assertEquals("قدیمی", dao.getCommandById("cmd_b")!!.descriptionFa)
        assertNotNull(dao.getCommandById("cmd_c"))

        // Checklists merge merges non-duplicate steps cleanly
        val existingChk = ChecklistEntity("chk_1", "بررسی سرور", "سرور", "توضیح اول", 1000L, 1000L)
        dao.saveChecklistWithSteps(existingChk, listOf(ChecklistStepEntity("st_1", "chk_1", "بررسی دیسک", true, 0)))
        val chkJson = WorkspaceCsvJsonExchange.exportChecklistsJson(
            checklists = listOf(ChecklistEntity("chk_incoming", "بررسی سرور", "سرور", "توضیح دوم", 2000L, 2000L)),
            steps = listOf(
                ChecklistStepEntity("st_in_1", "chk_incoming", "بررسی دیسک", false, 0),
                ChecklistStepEntity("st_in_2", "chk_incoming", "بررسی لاگ کرنل", false, 1)
            )
        )
        val stagedChks = WorkspaceCsvJsonExchange.stageChecklistsImport(
            rawText = chkJson,
            format = ExchangeFileFormat.JSON,
            existingChecklists = dao.getAllChecklistsOnce()
        ).getOrThrow()
        assertEquals(1, stagedChks.duplicates.size)
        val chkKey = stagedChks.duplicates.first().key
        val chkSummary = WorkspaceCsvJsonExchange.applyChecklistsImport(
            dao = dao,
            staged = stagedChks,
            resolutionsByKey = mapOf(chkKey to ImportConflictResolution.MERGE)
        )
        assertEquals(1, chkSummary.mergedCount)
        val mergedSteps = dao.getAllChecklistStepsOnce().filter { it.checklistId == "chk_1" }
        assertEquals(listOf("بررسی دیسک", "بررسی لاگ کرنل"), mergedSteps.map { it.title })

        // Contacts replace test
        dao.upsertDirectoryContact(DirectoryContactEntity("dir_1", "شرکت پارس", "پشتیبانی", "021-5555", "old@pars.ir", "قدیمی", "ISP", false, 1000L, 1000L))
        val contactCsv = WorkspaceCsvJsonExchange.exportContactsCsv(
            listOf(DirectoryContactEntity("dir_incoming", "شرکت پارس", "تیم فنی", "021-5555", "noc@pars.ir", "جدید", "ISP", true, 2000L, 2000L))
        )
        val stagedContacts = WorkspaceCsvJsonExchange.stageContactsImport(contactCsv, ExchangeFileFormat.CSV, dao.getAllDirectoryContactsOnce()).getOrThrow()
        assertEquals(1, stagedContacts.duplicates.size)
        val cSummary = WorkspaceCsvJsonExchange.applyContactsImport(
            dao = dao,
            staged = stagedContacts,
            resolutionsByKey = mapOf(stagedContacts.duplicates.first().key to ImportConflictResolution.REPLACE)
        )
        assertEquals(1, cSummary.replacedCount)
        assertEquals("noc@pars.ir", dao.getDirectoryContactById("dir_1")?.extensionOrEmail)
    }

    @Test
    fun `CsvVaultParser auto-detects Bitwarden 1Password Chrome and KeePass formats and ignores unknown fields`() {
        val bitwardenCsv = """
            folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
            شبکه,1,login,Core Router,"Main gateway",k:v,0,10.0.0.1,netadmin,BwSecret#1,JBSWY3DPEHPK3PXP
        """.trimIndent()
        val bwParsed = CsvVaultParser.parseText(bitwardenCsv).getOrThrow()
        assertEquals("Bitwarden", bwParsed.detectedPresetLabelFa)
        val bwMapped = CsvVaultParser.applyMapping(bwParsed.rows, bwParsed.suggestedMapping)
        assertEquals(1, bwMapped.size)
        assertEquals("Core Router", bwMapped[0].title)
        assertEquals("شبکه", bwMapped[0].category)
        assertEquals("10.0.0.1", bwMapped[0].host)
        assertEquals("netadmin", bwMapped[0].username)
        assertEquals("BwSecret#1", bwMapped[0].password)
        assertEquals("Main gateway", bwMapped[0].notes)

        val onePasswordCsv = """
            Title,Website,Username,Password,OTPAuth,Vault,Notes
            GitLab Server,https://git.local,ops_user,OnePass#9,otpauth://totp/x,سرورها,گیت داخلی
        """.trimIndent()
        val opParsed = CsvVaultParser.parseText(onePasswordCsv).getOrThrow()
        assertEquals("1Password", opParsed.detectedPresetLabelFa)
        val opMapped = CsvVaultParser.applyMapping(opParsed.rows, opParsed.suggestedMapping)
        assertEquals("ops_user", opMapped[0].username)
        assertEquals("OnePass#9", opMapped[0].password)

        val chromeCsv = """
            name,url,username,password,note
            MikroTik Office,192.168.88.1,admin,Chrome#88,دفتر مرکزی
        """.trimIndent()
        val chParsed = CsvVaultParser.parseText(chromeCsv).getOrThrow()
        assertEquals("Chrome Passwords", chParsed.detectedPresetLabelFa)

        val keepassCsv = """
            Group,Title,Username,Password,URL,Notes
            دیتاسنتر,ESXi Host,root,Kp#2026,172.16.1.10,میزبان اصلی
        """.trimIndent()
        val kpParsed = CsvVaultParser.parseText(keepassCsv).getOrThrow()
        assertEquals("KeePass", kpParsed.detectedPresetLabelFa)
        val kpMapped = CsvVaultParser.applyMapping(kpParsed.rows, kpParsed.suggestedMapping)
        assertEquals("دیتاسنتر", kpMapped[0].category)
        assertEquals("root", kpMapped[0].username)
    }

    @Test
    fun `Vault encrypted export round-trips with passphrase rejects wrong passphrase and resolves import duplicates`() = runBlocking {
        val dao = db.commandDao()
        val repo = VaultRepository(dao, AppPreferences(context), snapshotStorage = VaultSnapshotStorage(context))

        val existingId = repo.saveVaultEntry(
            existingId = null,
            title = "روتر شعبه غرب",
            category = "شبکه",
            ips = listOf("10.10.20.1"),
            credentialPairs = listOf(VaultCredentialPair("admin", "OldRouter#1")),
            notes = "یادداشت قبلی"
        ).getOrThrow()

        val allEntries = dao.getAllVaultEntriesOnce()
        val encryptedJson = WorkspaceCsvJsonExchange.buildVaultEncryptedExport(
            entries = allEntries,
            decryptPairs = { entry -> repo.decryptEntryCredentialPairs(entry) },
            passphrase = "StrongVaultExport#2026"
        ).getOrThrow()

        // Wrong passphrase fails
        assertTrue(WorkspaceCsvJsonExchange.decryptVaultEncryptedExport(encryptedJson, "WrongPass#999").isFailure)

        // Correct passphrase recovers plaintext JSON items
        val decrypted = WorkspaceCsvJsonExchange.decryptVaultEncryptedExport(encryptedJson, "StrongVaultExport#2026").getOrThrow()
        assertEquals(1, decrypted.items.size)
        assertEquals("روتر شعبه غرب", decrypted.items.first().title)
        assertEquals("OldRouter#1", decrypted.items.first().password)

        // Prepare duplicate import rows (1 merge onto existing, 1 brand-new)
        val prepared = WorkspaceCsvJsonExchange.prepareVaultRowsWithDuplicates(
            rows = listOf(
                com.example.data.local.MappedCsvVaultRow(
                    title = "روتر شعبه غرب",
                    category = "شبکه",
                    host = "10.10.20.1 | 10.10.20.2",
                    username = "noc_backup",
                    password = "NocBackup#2",
                    notes = "رمز پشتیبان اضافه شد"
                ),
                com.example.data.local.MappedCsvVaultRow(
                    title = "سرور فایل جدید",
                    category = "سرورها",
                    host = "192.168.50.10",
                    username = "filesrv",
                    password = "FilePass#3",
                    notes = ""
                )
            ),
            existingEntries = allEntries
        )

        assertNotNull(prepared[0].matchedExistingId)
        assertEquals(existingId, prepared[0].matchedExistingId)
        assertEquals(null, prepared[1].matchedExistingId)

        val resolvedRows = listOf(
            prepared[0].copy(resolution = ImportConflictResolution.MERGE),
            prepared[1]
        )
        val applySummary = repo.applyPreparedVaultImport(resolvedRows).getOrThrow()
        assertEquals(1, applySummary.insertedCount)
        assertEquals(1, applySummary.mergedCount)

        val mergedEntry = dao.getVaultEntryById(existingId)!!
        assertEquals(listOf("10.10.20.1", "10.10.20.2"), VaultEntryCodec.extractIps(mergedEntry))
        val mergedPairs = repo.decryptEntryCredentialPairs(mergedEntry).getOrThrow()
        assertEquals(2, mergedPairs.size)
        assertFalse(mergedEntry.encryptedCredentialsJson.contains("NocBackup#2"))
    }
}

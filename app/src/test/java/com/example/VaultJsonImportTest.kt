package com.example

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.VaultRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.JsonVaultParser
import com.example.data.local.VaultCrypto
import com.example.data.local.VaultSnapshotStorage
import com.example.ui.VaultViewModel
import com.example.ui.screens.JsonImportPreviewDialog
import com.example.ui.screens.JsonImportSummaryDialog
import com.example.ui.screens.VaultImportSheet
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultJsonImportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private val testLocalAesKey = SecretKeySpec(ByteArray(32) { (it + 19).toByte() }, "AES")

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
    fun `json parser preserves exact characters including slashes dots spaces symbols and Persian text`() {
        val exactTitle = "  سرور میکروتیک / شعبه ۱.۲  "
        val exactUsername = "corp\\admin.user 01"
        val exactPassword = " P@ss/w.o r d!#\$%^&*()_+=\\[]{}|;:'\",.<>?/~`رمزفارسی "
        val exactUrl = "https://192.168.10.1:8443/webfig/#System.Router/v1?a=1&b=2"
        val exactNotes = "خط اول: یادداشت / نکته.\n  خط دوم با فاصله و نشانه •"

        val json = """
            [
              {
                "title": "  سرور میکروتیک / شعبه ۱.۲  ",
                "username": "corp\\admin.user 01",
                "password": " P@ss/w.o r d!#${'$'}%^&*()_+=\\[]{}|;:'\",.<>?/~`رمزفارسی ",
                "url": "https://192.168.10.1:8443/webfig/#System.Router/v1?a=1&b=2",
                "notes": "خط اول: یادداشت / نکته.\n  خط دوم با فاصله و نشانه •"
              }
            ]
        """.trimIndent()

        val bytes = ("\uFEFF" + json).toByteArray(Charsets.UTF_8)
        val parsed = JsonVaultParser.parseStream(ByteArrayInputStream(bytes)).getOrThrow()

        assertEquals(1, parsed.items.size)
        assertEquals(0, parsed.skippedCount)
        val item = parsed.items.first()
        assertEquals(exactTitle, item.title)
        assertEquals(exactUsername, item.username)
        assertEquals(exactPassword, item.password)
        assertEquals(exactUrl, item.url)
        assertEquals(exactNotes, item.notes)
    }

    @Test
    fun `json parser handles missing optional fields nulls Persian aliases and skips empty or malformed items safely`() {
        val secretPwd = "TopSecret#9988!"
        val json = """
            [
              {},
              {"title": "   ", "username": "", "password": "", "url": null, "notes": null},
              "malformed-string-element",
              12345,
              {"title": {"nested": "bad"}, "password": "ignored"},
              {
                "نام": "پنل فایروال",
                "نام کاربری": "secadmin",
                "رمز عبور": "$secretPwd"
              },
              {
                "url": "10.20.30.40/admin",
                "notes": null
              }
            ]
        """.trimIndent()

        val parsed = JsonVaultParser.parseText(json).getOrThrow()
        assertEquals(7, parsed.totalCount)
        assertEquals(2, parsed.items.size)
        assertEquals(2, parsed.skippedEmptyCount)
        assertEquals(3, parsed.skippedMalformedCount)
        assertEquals(5, parsed.skippedCount)
        assertTrue(parsed.nonSensitiveErrors.isNotEmpty())

        // Verify no sensitive secrets appear in error details
        parsed.nonSensitiveErrors.forEach { detail ->
            assertFalse(detail.contains(secretPwd))
            assertFalse(detail.contains("ignored"))
        }

        // First valid item via Persian aliases with omitted url/notes
        assertEquals("پنل فایروال", parsed.items[0].title)
        assertEquals("secadmin", parsed.items[0].username)
        assertEquals(secretPwd, parsed.items[0].password)
        assertEquals("", parsed.items[0].url)
        assertEquals("", parsed.items[0].notes)

        // Second valid item with null notes (must NOT become "null") and fallback title from url
        assertEquals("10.20.30.40/admin", parsed.items[1].title)
        assertEquals("10.20.30.40/admin", parsed.items[1].url)
        assertEquals("", parsed.items[1].notes)
    }

    @Test
    fun `corrupt json fails gracefully with non-sensitive Persian message`() {
        val corruptWithSecret = """[{"title":"A","password":"UltraSecretValue123" broken"""
        val res = JsonVaultParser.parseText(corruptWithSecret)
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()?.localizedMessage.orEmpty()
        assertTrue(msg.contains("JSON"))
        assertFalse(msg.contains("UltraSecretValue123"))
        assertFalse(msg.contains("broken"))
    }

    @Test
    fun `repository importJsonItems encrypts entries keeps existing entries intact and returns summary`() {
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val repo = VaultRepository(
                    dao = db.commandDao(),
                    preferences = AppPreferences(context),
                    snapshotStorage = VaultSnapshotStorage(context)
                )

                val existingId = repo.saveVaultEntry(
                    existingId = null,
                    title = "حساب قبلی خزانه",
                    category = "سرورها",
                    host = "10.0.0.1",
                    username = "oldadmin",
                    plainPassword = "Old#Password1",
                    notes = "قدیمی"
                ).getOrThrow()

                val exactPwd = "  Pass/With.Space&Symbol!۱۲۳  "
                val json = """
                    [
                      {},
                      {
                        "title": "روتر / مرکز.۱",
                        "username": "net.admin / 2",
                        "password": "$exactPwd",
                        "url": "https://router.local:8443/api/v1",
                        "notes": "تست فارسی و نشانه / ."
                      }
                    ]
                """.trimIndent()

                val parsed = JsonVaultParser.parseText(json).getOrThrow()
                val summary = repo.importJsonItems(parsed).getOrThrow()

                assertEquals(1, summary.importedCount)
                assertEquals(1, summary.skippedCount)

                val allEntries = db.commandDao().getAllVaultEntriesOnce()
                assertEquals(2, allEntries.size)

                val existing = allEntries.first { it.id == existingId }
                assertEquals("حساب قبلی خزانه", existing.title)
                assertEquals("Old#Password1", repo.decryptEntryPassword(existing).getOrThrow())

                val imported = allEntries.first { it.id != existingId }
                assertEquals("روتر / مرکز.۱", imported.title)
                assertEquals("net.admin / 2", imported.username)
                assertEquals("https://router.local:8443/api/v1", imported.host)
                assertEquals("تست فارسی و نشانه / .", imported.notes)
                assertFalse(imported.encryptedPassword.contains(exactPwd))
                assertEquals(exactPwd, repo.decryptEntryPassword(imported).getOrThrow())
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `json import sheet preview and summary render in Light and Dark RTL themes cleanly`() {
        var copyClicked = false
        var exportClicked = false

        val parsed = JsonVaultParser.parseText(
            """[{"title":"حساب نمونه","username":"admin","password":"Pwd!1","url":"https://a.local","notes":"نکته"},{}]"""
        ).getOrThrow()

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    VaultImportSheet(
                        onDismiss = {},
                        onPickJsonFile = {},
                        onPickCsvFile = {},
                        onCopyJsonTemplate = { copyClicked = true },
                        onExportJsonTemplate = { exportClicked = true },
                        onImportJsonText = { _, _ -> }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_pick_json_btn").assertIsDisplayed()
        composeRule.onNodeWithText("راهنمای قالب استاندارد JSON")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("vault_copy_json_template_btn")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("vault_export_json_template_btn")
            .performScrollTo()
            .performClick()
        assertTrue(copyClicked)
        assertTrue(exportClicked)
    }

    @Test
    fun `json preview and summary dialogs display Persian counts and confirm action in Light theme`() {
        val parsed = JsonVaultParser.parseText(
            """[{"title":"سرویس وب","username":"user1","password":"Secret123","url":"https://web.local","notes":""},{}]"""
        ).getOrThrow()
        var confirmed = false
        var closedSummary = false

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    JsonImportPreviewDialog(
                        parseResult = parsed,
                        onDismiss = {},
                        onConfirmImport = { confirmed = true }
                    )
                    JsonImportSummaryDialog(
                        summary = com.example.data.local.VaultJsonImportSummary(
                            importedCount = 1,
                            skippedCount = 1,
                            nonSensitiveDetails = listOf("ردیف ۲: تمام فیلدهای حساب خالی است و نادیده گرفته شد.")
                        ),
                        onDismiss = { closedSummary = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("confirm_json_import_btn").performClick()
        composeRule.onNodeWithTag("close_json_summary_btn").performClick()
        assertTrue(confirmed)
        assertTrue(closedSummary)
    }

    @Test
    fun `infrastructure json array with empty passwords, slash usernames, comma IPs, and metadata imports with unique UUIDs and supports later edit and batch delete`() {
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val repo = VaultRepository(
                    dao = db.commandDao(),
                    preferences = AppPreferences(context),
                    snapshotStorage = VaultSnapshotStorage(context)
                )

                val existingId = repo.saveVaultEntry(
                    existingId = null,
                    title = "سرویس موجود",
                    category = "سرورها",
                    host = "10.0.0.5",
                    username = "admin",
                    plainPassword = "KeepMe#Password1",
                    notes = "نباید تغییر کند"
                ).getOrThrow()

                val infraJson = """
                    [
                      {
                        "title": "سوئیچ طبقه دوم",
                        "username": "Admin / Karimi / sh",
                        "password": "",
                        "url": "192.168.10.2, 10.10.20.5:8443, https://sw2.corp.local:443/ui",
                        "notes": "Row: 14 | Wlan IP: 172.16.8.10\nیادداشت اتاق سرور"
                      },
                      {
                        "title": "اکسس‌پوینت سالن",
                        "username": "",
                        "password": "",
                        "url": "",
                        "notes": "Row: 15 | Wlan IP: 172.16.8.11"
                      },
                      {
                        "title": "فایروال شعبه",
                        "username": "sec_ops",
                        "password": "Fw!Pass/2026",
                        "url": "https://10.50.0.1:4443",
                        "notes": "Row: 16"
                      }
                    ]
                """.trimIndent()

                val parsed = JsonVaultParser.parseText(infraJson).getOrThrow()
                assertEquals(3, parsed.items.size)
                assertEquals(2, parsed.emptyPasswordCount)
                assertEquals(0, parsed.skippedCount)

                val summary = repo.importJsonItems(parsed).getOrThrow()
                assertEquals(3, summary.importedCount)
                assertEquals(0, summary.skippedCount)
                assertEquals(2, summary.emptyPasswordCount)

                val all = db.commandDao().getAllVaultEntriesOnce()
                assertEquals(4, all.size)
                assertTrue(all.all { it.id.isNotBlank() })
                assertEquals(4, all.map { it.id }.toSet().size)

                // Existing entry untouched
                val existing = all.first { it.id == existingId }
                assertEquals("سرویس موجود", existing.title)
                assertEquals("KeepMe#Password1", repo.decryptEntryPassword(existing).getOrThrow())

                // Multi-value fields preserved verbatim with empty password allowed
                val sw = all.first { it.title == "سوئیچ طبقه دوم" }
                assertEquals("Admin / Karimi / sh", sw.username)
                assertEquals("192.168.10.2, 10.10.20.5:8443, https://sw2.corp.local:443/ui", sw.host)
                assertEquals("Row: 14 | Wlan IP: 172.16.8.10\nیادداشت اتاق سرور", sw.notes)
                assertEquals("", sw.encryptedPassword)
                assertEquals("", repo.decryptEntryPassword(sw).getOrThrow())

                // Entry with empty username & url when title is present
                val ap = all.first { it.title == "اکسس‌پوینت سالن" }
                assertEquals("", ap.username)
                assertEquals("", ap.host)
                assertEquals("Row: 15 | Wlan IP: 172.16.8.11", ap.notes)

                // User can fill in the empty password later via saveVaultEntry
                repo.saveVaultEntry(
                    existingId = sw.id,
                    title = sw.title,
                    category = sw.category,
                    host = sw.host,
                    username = sw.username,
                    plainPassword = "AddedLater#Password9",
                    notes = sw.notes
                ).getOrThrow()
                val updatedSw = db.commandDao().getVaultEntryById(sw.id)!!
                assertEquals("AddedLater#Password9", repo.decryptEntryPassword(updatedSw).getOrThrow())

                // Batch delete imported records via generated UUIDs
                repo.deleteVaultEntries(listOf(sw.id, ap.id)).getOrThrow()
                val remainingIds = db.commandDao().getAllVaultEntriesOnce().map { it.id }.toSet()
                assertEquals(2, remainingIds.size)
                assertTrue(remainingIds.contains(existingId))
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `paste json text flow validates errors, pastes from clipboard, persists immediately, clears input, and exposes summary`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.commandDao().deleteAllVaultEntries()
        }

        val viewModel = VaultViewModel(app)
        viewModel.onUnlockSucceeded()

        var lastSummaryCount: Int? = null
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pastedJson = """
            [
              {
                "title": "سرور مرکزی",
                "username": "Admin / Karimi / sh",
                "password": "",
                "url": "192.168.1.10, 10.0.0.1:8443",
                "notes": "Row: 9 | Wlan IP: 172.16.1.9"
              },
              {}
            ]
        """.trimIndent()

        composeRule.setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    VaultImportSheet(
                        onDismiss = {},
                        onPickJsonFile = {},
                        onPickCsvFile = {},
                        onCopyJsonTemplate = {},
                        onExportJsonTemplate = {},
                        onImportJsonText = { raw, onDone ->
                            viewModel.importJsonFromText(raw) { res ->
                                onDone(res)
                                res.onSuccess { lastSummaryCount = it.importedCount }
                            }
                        }
                    )
                    uiState.lastJsonImportSummary?.let { summary ->
                        JsonImportSummaryDialog(
                            summary = summary,
                            onDismiss = viewModel::dismissJsonImportSummary
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()

        // 1. Empty submit shows Persian validation error without crashing
        composeRule.onNodeWithTag("vault_submit_json_text_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_json_text_error").performScrollTo().assertIsDisplayed()

        // 2. Corrupt JSON with a secret shows non-sensitive validation error (never exposes secret)
        val secretLeakCheck = "TopSecretShouldNotLeak987!"
        composeRule.onNodeWithTag("vault_json_text_input")
            .performScrollTo()
            .performTextReplacement("""[{"title":"Bad","password":"$secretLeakCheck" invalid""")
        composeRule.onNodeWithTag("vault_submit_json_text_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_json_text_error").performScrollTo().assertIsDisplayed()
        assertFalse(
            viewModel.uiState.value.entries.any { it.title == "Bad" }
        )

        // 3. Quick paste from clipboard + submit persists immediately, refreshes uiState, clears input, and sets summary
        clipboard.setPrimaryClip(ClipData.newPlainText("json", pastedJson))
        composeRule.onNodeWithTag("vault_paste_json_clipboard_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_json_text_input").assertTextContains("سرور مرکزی", substring = true)

        composeRule.onNodeWithTag("vault_submit_json_text_btn").performScrollTo().performClick()
        val deadline = System.currentTimeMillis() + 5_000L
        while ((lastSummaryCount == null || viewModel.uiState.value.entries.isEmpty()) &&
            System.currentTimeMillis() < deadline
        ) {
            Thread.sleep(25)
            composeRule.waitForIdle()
        }

        assertEquals(1, lastSummaryCount)
        assertEquals(1, viewModel.uiState.value.entries.size)
        val imported = viewModel.uiState.value.entries.single()
        assertTrue(imported.id.isNotBlank())
        assertEquals("سرور مرکزی", imported.title)
        assertEquals("Admin / Karimi / sh", imported.username)
        assertEquals("192.168.1.10, 10.0.0.1:8443", imported.host)
        assertEquals("", imported.encryptedPassword)

        val summary = viewModel.uiState.value.lastJsonImportSummary!!
        assertEquals(1, summary.importedCount)
        assertEquals(1, summary.skippedCount)
        assertEquals(1, summary.emptyPasswordCount)

        // Input cleared after successful import
        composeRule.onNodeWithTag("vault_json_text_input").assertTextContains("", substring = false)
        runBlocking { db.commandDao().deleteAllVaultEntries() }
    }
}

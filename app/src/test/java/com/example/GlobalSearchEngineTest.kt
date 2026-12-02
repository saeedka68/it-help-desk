package com.example

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.GlobalSearchEngine
import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUp
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.NoteFollowUpStatus
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import com.example.ui.screens.GlobalSearchDialog
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlobalSearchEngineTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleCategories = listOf(
        CommandCategoryEntity(
            id = "cat_net",
            titleFa = "شبکه و روتر",
            subtitleFa = "عیب‌یابی سوئیچ",
            iconKey = "network",
            accentHex = 0xFF0A84FF,
            sortOrder = 0,
            isCustom = false
        )
    )

    private val sampleCommands = listOf(
        CommandItemEntity(
            id = "cmd_1",
            categoryId = "cat_net",
            command = "ipconfig /flushdns",
            titleFa = "پاکسازی کش دی‌ان‌اس",
            descriptionFa = "رفع خطای DNS در ویندوز",
            notesFa = "",
            shellType = "CMD",
            requiresAdmin = true
        )
    )

    private val sampleNotes = listOf(
        NoteEntity(
            id = "note_1",
            title = "گزارش پینگ شعبه",
            content = "تست مسیر پشتیبان",
            tag = "شبکه",
            followUpsJson = NoteFollowUpCodec.encode(
                listOf(
                    NoteFollowUp(
                        id = "fu_g1",
                        createdAtMillis = 1_700_000_000_000L,
                        dateLabelFa = "۱۴۰۵/۰۹/۰۸",
                        summary = "پیگیری کد ۴۰۲ با تیم عملیات",
                        status = NoteFollowUpStatus.FOLLOWED_UP
                    )
                )
            )
        )
    )

    private val sampleContacts = listOf(
        DirectoryContactEntity(
            id = "cnt_1",
            name = "کریم ناصری",
            roleOrCompany = "پشتیبانی مخابرات",
            phone = "021-889900",
            extensionOrEmail = "noc@example.ir",
            tag = "ISP"
        )
    )

    private val sampleVaultEntries = listOf(
        VaultEntryEntity(
            id = "vault_1",
            title = "فایروال مرکزی شرکت",
            category = "فایروال / VPN",
            host = "192.168.50.1",
            username = "netadmin",
            encryptedPassword = "CIPHER_SECRET_SHOULD_NOT_MATCH",
            notes = "رمز پشتیبان محرمانه SUPER_SECRET_NOTE",
            ipsJson = VaultEntryCodec.encodeIps(listOf("192.168.50.1", "10.20.30.1")),
            credentialsMetaJson = VaultEntryCodec.encodeCredentialsMeta(
                listOf(
                    VaultCredentialPair("netadmin", "x"),
                    VaultCredentialPair("karimi_ops", "y")
                )
            )
        )
    )

    @Test
    fun `normalizeForSearch unifies Arabic-Persian letters digits ZWNJ Tashkeel and English case`() {
        assertEquals(
            GlobalSearchEngine.normalizeForSearch("پيگيري شبكه"),
            GlobalSearchEngine.normalizeForSearch("پیگیری شبکه")
        )
        assertEquals(
            GlobalSearchEngine.normalizeForSearch("دي‌ان‌اس"),
            GlobalSearchEngine.normalizeForSearch("دیاناس")
        )
        assertEquals(
            GlobalSearchEngine.normalizeForSearch("أحمد عَمَلیّات ؤ"),
            GlobalSearchEngine.normalizeForSearch("احمد عملیات و")
        )
        assertEquals("ping 192.168.10.25", GlobalSearchEngine.normalizeForSearch("PING ۱۹۲.۱۶۸.۱۰.۲۵"))
        assertEquals("402", GlobalSearchEngine.normalizeForSearch("٤٠٢"))
    }

    @Test
    fun `search groups results across domains respects Arabic variants and Persian digits and follow-ups`() {
        // Match command using Arabic ي / ك and case-insensitive English
        val cmdRes = GlobalSearchEngine.search(
            rawQuery = "FLUSHDNS کش",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertEquals(1, cmdRes.commands.size)
        assertEquals("cmd_1", cmdRes.commands.first().command.id)

        // Match note inside followUpsJson using Persian digits
        val noteRes = GlobalSearchEngine.search(
            rawQuery = "۴۰۲ عملیات",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertEquals(1, noteRes.notes.size)
        assertEquals("note_1", noteRes.notes.first().note.id)

        // Match contact with Arabic ي and phone digits converted
        val contactRes = GlobalSearchEngine.search(
            rawQuery = "كريم ۰۲۱",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertEquals(1, contactRes.contacts.size)
        assertEquals("cnt_1", contactRes.contacts.first().contact.id)
    }

    @Test
    fun `vault security gate hides entries when locked and never indexes passwords or notes when unlocked`() {
        // Locked -> ZERO vault hits regardless of query
        val lockedRes = GlobalSearchEngine.search(
            rawQuery = "فایروال",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = false
        )
        assertTrue(lockedRes.vaultEntries.isEmpty())
        assertTrue(lockedRes.vaultLockedExcluded)

        // Unlocked -> matches metadata (title, IP, username)
        val unlockedByIp = GlobalSearchEngine.search(
            rawQuery = "۱۰.۲۰.۳۰.۱",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertEquals(1, unlockedByIp.vaultEntries.size)
        assertEquals("vault_1", unlockedByIp.vaultEntries.first().entry.id)
        assertFalse(unlockedByIp.vaultLockedExcluded)

        val unlockedByMetaUser = GlobalSearchEngine.search(
            rawQuery = "karimi_ops",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertEquals(1, unlockedByMetaUser.vaultEntries.size)

        // Unlocked -> NEVER searches VaultEntryEntity.notes or encryptedPassword
        val secretNoteAttempt = GlobalSearchEngine.search(
            rawQuery = "SUPER_SECRET_NOTE",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertTrue(secretNoteAttempt.vaultEntries.isEmpty())

        val encryptedBlobAttempt = GlobalSearchEngine.search(
            rawQuery = "CIPHER_SECRET_SHOULD_NOT_MATCH",
            categories = sampleCategories,
            commands = sampleCommands,
            notes = sampleNotes,
            contacts = sampleContacts,
            vaultEntries = sampleVaultEntries,
            isVaultUnlocked = true
        )
        assertTrue(encryptedBlobAttempt.vaultEntries.isEmpty())
    }

    @Test
    fun `GlobalSearchDialog shows locked-vault notice when locked and navigates to tapped hit when unlocked`() {
        var tappedCommandId: String? = null
        var tappedVaultId: String? = null

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    GlobalSearchDialog(
                        categories = sampleCategories,
                        commands = sampleCommands,
                        notes = sampleNotes,
                        contacts = sampleContacts,
                        vaultEntries = sampleVaultEntries,
                        isVaultUnlocked = false,
                        onDismiss = {},
                        onSelectCommand = { tappedCommandId = it.id },
                        onSelectNote = {},
                        onSelectContact = {},
                        onSelectVaultEntry = { tappedVaultId = it.id },
                        onRequestOpenVault = {},
                        debounceMillis = 0L
                    )
                }
            }
        }

        composeRule.onNodeWithTag("global_search_vault_locked_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("global_search_input").performTextReplacement("flushdns")
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching {
                composeRule.onNodeWithTag("global_search_cmd_cmd_1").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        // Vault group must not be shown when locked
        composeRule.onNodeWithTag("global_search_group_vault").assertDoesNotExist()
        composeRule.onNodeWithTag("global_search_cmd_cmd_1").performClick()
        assertEquals("cmd_1", tappedCommandId)
    }

    @Test
    fun `GlobalSearchDialog shows vault hits when unlocked and triggers direct navigation`() {
        var tappedVaultId: String? = null

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    GlobalSearchDialog(
                        categories = sampleCategories,
                        commands = sampleCommands,
                        notes = sampleNotes,
                        contacts = sampleContacts,
                        vaultEntries = sampleVaultEntries,
                        isVaultUnlocked = true,
                        onDismiss = {},
                        onSelectCommand = {},
                        onSelectNote = {},
                        onSelectContact = {},
                        onSelectVaultEntry = { tappedVaultId = it.id },
                        onRequestOpenVault = {},
                        debounceMillis = 0L
                    )
                }
            }
        }

        composeRule.onNodeWithTag("global_search_vault_locked_notice").assertDoesNotExist()
        composeRule.onNodeWithTag("global_search_input").performTextReplacement("فایروال")
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching {
                composeRule.onNodeWithTag("global_search_vault_vault_1").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("global_search_group_vault").assertIsDisplayed()
        composeRule.onNodeWithTag("global_search_vault_vault_1").performClick()
        assertEquals("vault_1", tappedVaultId)
    }
}

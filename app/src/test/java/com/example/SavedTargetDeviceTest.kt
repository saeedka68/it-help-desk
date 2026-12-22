package com.example

import com.example.data.SavedTargetDeviceRepository
import com.example.data.VaultDeviceLinkOption
import com.example.data.VaultLinkStatus
import com.example.data.local.SavedTargetDeviceEntity
import com.example.data.local.VaultEntryEntity
import com.example.data.network.DevicePingState
import com.example.data.network.IpToolsEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedTargetDeviceTest {

    @Test
    fun toSafeVaultOptions_excludesAllSecretAndCredentialFields() {
        val declaredFieldNames = VaultDeviceLinkOption::class.java.declaredFields
            .filter { !it.isSynthetic && !it.name.startsWith("$") }
            .map { it.name }
            .toSet()
        assertFalse(declaredFieldNames.any { it.contains("password", ignoreCase = true) })
        assertFalse(declaredFieldNames.any { it.contains("username", ignoreCase = true) })
        assertFalse(declaredFieldNames.any { it.contains("secret", ignoreCase = true) })
        assertFalse(declaredFieldNames.any { it.contains("credential", ignoreCase = true) })
        assertEquals(setOf("id", "title", "category", "ips"), declaredFieldNames)

        val entries = listOf(
            VaultEntryEntity(
                id = "vault_1",
                title = "Core Router Tehran",
                category = "تجهیزات شبکه",
                host = "https://192.168.10.1:8443/admin",
                username = "netadmin",
                encryptedPassword = "CIPHERTEXT_PASSWORD_DO_NOT_LEAK",
                notes = "secret note",
                ipsJson = "[]",
                encryptedCredentialsJson = """{"user":"root","pass":"topsecret"}"""
            ),
            VaultEntryEntity(
                id = "",
                title = "Invalid Blank ID"
            )
        )

        val options = SavedTargetDeviceRepository.toSafeVaultOptions(entries)
        assertEquals(1, options.size)
        val option = options.single()
        assertEquals("vault_1", option.id)
        assertEquals("Core Router Tehran", option.title)
        assertEquals("تجهیزات شبکه", option.category)
        assertEquals(listOf("192.168.10.1"), option.ips)
        assertFalse(option.toString().contains("CIPHERTEXT_PASSWORD_DO_NOT_LEAK"))
        assertFalse(option.toString().contains("netadmin"))
        assertFalse(option.toString().contains("topsecret"))
    }

    @Test
    fun resolveDisplays_handlesNoneActiveEditedAndDeletedVaultEntriesSafely() {
        val vaultOptions = listOf(
            VaultDeviceLinkOption(
                id = "v_active",
                title = "MikroTik HQ",
                category = "روتر",
                ips = listOf("172.16.0.1", "10.0.0.1")
            ),
            VaultDeviceLinkOption(
                id = "v_edited",
                title = "Backup DNS (Updated)",
                category = "سرور",
                ips = listOf("10.99.88.77")
            )
        )

        val devices = listOf(
            SavedTargetDeviceEntity(
                id = "dev_unlinked",
                name = "Public DNS",
                hostOrIp = "8.8.8.8",
                note = "Google DNS",
                linkedVaultEntryId = null,
                linkedVaultTitleSnapshot = ""
            ),
            SavedTargetDeviceEntity(
                id = "dev_active",
                name = "HQ Router",
                hostOrIp = "172.16.0.1",
                linkedVaultEntryId = "v_active",
                linkedVaultTitleSnapshot = "MikroTik HQ"
            ),
            SavedTargetDeviceEntity(
                id = "dev_edited",
                name = "Internal DNS",
                hostOrIp = "10.11.12.13",
                linkedVaultEntryId = "v_edited",
                linkedVaultTitleSnapshot = "Old DNS Title"
            ),
            SavedTargetDeviceEntity(
                id = "dev_deleted",
                name = "Legacy Firewall",
                hostOrIp = "192.168.88.1",
                linkedVaultEntryId = "v_removed_from_vault",
                linkedVaultTitleSnapshot = "Firewall Office"
            )
        )

        val displays = SavedTargetDeviceRepository.resolveDisplays(devices, vaultOptions)
        assertEquals(4, displays.size)

        val unlinked = displays[0]
        assertEquals(VaultLinkStatus.NONE, unlinked.linkStatus)
        assertEquals("8.8.8.8", unlinked.effectiveHostOrIp)
        assertTrue(unlinked.linkedVaultTitle.isEmpty())

        val active = displays[1]
        assertEquals(VaultLinkStatus.ACTIVE, active.linkStatus)
        assertEquals("172.16.0.1", active.effectiveHostOrIp)
        assertEquals("MikroTik HQ", active.linkedVaultTitle)

        val edited = displays[2]
        assertEquals(VaultLinkStatus.HOST_DIFFERS, edited.linkStatus)
        assertEquals("10.11.12.13", edited.effectiveHostOrIp)
        assertEquals("Backup DNS (Updated)", edited.linkedVaultTitle)
        assertEquals(listOf("10.99.88.77"), edited.linkedVaultIps)

        val deleted = displays[3]
        assertEquals(VaultLinkStatus.MISSING_ENTRY, deleted.linkStatus)
        assertEquals("192.168.88.1", deleted.effectiveHostOrIp)
        assertEquals("Firewall Office", deleted.linkedVaultTitle)
        assertTrue(deleted.linkedVaultIps.isEmpty())
    }

    @Test
    fun extractCleanHostCandidate_stripsSchemesPortsPathsAndNormalizesPersianDigits() {
        assertEquals("192.168.1.10", SavedTargetDeviceRepository.extractCleanHostCandidate("https://۱۹۲.۱۶۸.۱.۱۰:8443/login"))
        assertEquals("core.example.ir", SavedTargetDeviceRepository.extractCleanHostCandidate("ssh://admin@core.example.ir:22"))
        assertEquals("2001:4860:4860::8888", SavedTargetDeviceRepository.extractCleanHostCandidate("[2001:4860:4860::8888]:443"))
        assertEquals("2001:db8::1", SavedTargetDeviceRepository.extractCleanHostCandidate("2001:db8::1"))
        assertEquals("", SavedTargetDeviceRepository.extractCleanHostCandidate("   \u200C  "))
    }

    @Test
    fun planBulkImportFromVault_addsMergesSkipsDuplicatesAndMissingHosts() {
        val existing = listOf(
            SavedTargetDeviceEntity(
                id = "existing_linked",
                name = "SW-Existing-Linked",
                hostOrIp = "10.0.0.10",
                linkedVaultEntryId = "v_already_linked",
                linkedVaultTitleSnapshot = "SW-Existing-Linked"
            ),
            SavedTargetDeviceEntity(
                id = "existing_unlinked",
                name = "Manual Switch",
                hostOrIp = "10.0.0.20",
                note = "",
                linkedVaultEntryId = null,
                linkedVaultTitleSnapshot = ""
            ),
            SavedTargetDeviceEntity(
                id = "existing_other_link",
                name = "Other Core",
                hostOrIp = "10.0.0.30",
                linkedVaultEntryId = "v_other",
                linkedVaultTitleSnapshot = "Other Core"
            )
        )

        val selected = listOf(
            VaultDeviceLinkOption(
                id = "v_new_1",
                title = "SW-PrivateServer-1",
                category = "سوئیچ",
                ips = listOf("10.0.0.101", "10.0.0.102")
            ),
            VaultDeviceLinkOption(
                id = "v_new_1_dup_in_batch",
                title = "SW-PrivateServer-1-Dup",
                category = "سوئیچ",
                ips = listOf("https://10.0.0.101:8443")
            ),
            VaultDeviceLinkOption(
                id = "v_already_linked",
                title = "SW-Existing-Linked",
                category = "سوئیچ",
                ips = listOf("10.0.0.10")
            ),
            VaultDeviceLinkOption(
                id = "v_merge_target",
                title = "SW-HamKaf-1",
                category = "سوئیچ همکف",
                ips = listOf("10.0.0.20")
            ),
            VaultDeviceLinkOption(
                id = "v_conflict_host",
                title = "Duplicate Host Entry",
                category = "سوئیچ",
                ips = listOf("10.0.0.30")
            ),
            VaultDeviceLinkOption(
                id = "v_no_host",
                title = "No IP Entry",
                category = "عمومی",
                ips = emptyList()
            ),
            VaultDeviceLinkOption(
                id = "v_new_2",
                title = "SW-PrivateServer-2",
                category = "سوئیچ",
                ips = listOf("10.0.0.105")
            )
        )

        val result = SavedTargetDeviceRepository.planBulkImportFromVault(
            selectedOptions = selected,
            existingDevices = existing,
            nowMillis = 1_700_000_000_000L
        )

        assertEquals(2, result.addedCount)
        assertEquals(1, result.mergedCount)
        assertEquals(3, result.skippedDuplicateCount)
        assertEquals(1, result.skippedNoHostCount)
        assertEquals(listOf("SW-PrivateServer-1", "SW-PrivateServer-2"), result.addedDevices.map { it.name })
        assertEquals(listOf("10.0.0.101", "10.0.0.105"), result.addedDevices.map { it.hostOrIp })

        val mergedEntity = result.entitiesToUpsert.single { it.id == "existing_unlinked" }
        assertEquals("v_merge_target", mergedEntity.linkedVaultEntryId)
        assertEquals("SW-HamKaf-1", mergedEntity.linkedVaultTitleSnapshot)
        assertEquals("سوئیچ همکف", mergedEntity.note)

        assertTrue(result.summaryFa.contains("۲ دستگاه افزوده شد"))
        assertTrue(result.summaryFa.contains("۱ مورد ادغام"))
        assertTrue(result.summaryFa.contains("۳ تکراری رد شد"))
        assertTrue(result.summaryFa.contains("۱ مورد بدون IP/Host معتبر رد شد"))
    }

    @Test
    fun runBulkPing_handlesEmptyTargetsAndInvalidHostUnreachable() = runBlocking {
        val emptyUpdates = mutableListOf<DevicePingState>()
        val emptyResults = IpToolsEngine.runBulkPing(
            targets = emptyList(),
            onDeviceUpdate = { emptyUpdates.add(it.state) }
        )
        assertTrue(emptyResults.isEmpty())
        assertTrue(emptyUpdates.isEmpty())

        val updates = mutableListOf<DevicePingState>()
        val results = IpToolsEngine.runBulkPing(
            targets = listOf("bad_1" to "not a valid host !!!"),
            timeoutSec = 1,
            maxConcurrency = 2,
            onDeviceUpdate = { updates.add(it.state) }
        )
        assertEquals(1, results.size)
        assertEquals(DevicePingState.UNREACHABLE, results.single().state)
        assertEquals(listOf(DevicePingState.CHECKING, DevicePingState.UNREACHABLE), updates)
    }
}

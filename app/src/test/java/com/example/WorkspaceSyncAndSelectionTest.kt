package com.example

import com.example.data.GlobalSearchGroupType
import com.example.data.local.AppPreferences
import com.example.data.local.BackupRestoreSelection
import com.example.data.local.NavigationDisplayMode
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceSyncAndSelectionTest {

    @Test
    fun backupRestoreSelection_tracksIndividualAndSelectAllCheckboxes() {
        val allTrue = BackupRestoreSelection.all(true)
        assertTrue(allTrue.allSelected)
        assertTrue(allTrue.hasAnySelected)

        val withoutPasswordsOrTopology = allTrue.copy(
            passwordManager = false,
            topologies = false
        )
        assertFalse(withoutPasswordsOrTopology.allSelected)
        assertTrue(withoutPasswordsOrTopology.hasAnySelected)
        assertTrue(withoutPasswordsOrTopology.contacts)
        assertTrue(withoutPasswordsOrTopology.commandsAndCatalog)

        val allFalse = BackupRestoreSelection.all(false)
        assertFalse(allFalse.allSelected)
        assertFalse(allFalse.hasAnySelected)

        val onlyContacts = allFalse.copy(contacts = true)
        assertFalse(onlyContacts.allSelected)
        assertTrue(onlyContacts.hasAnySelected)
    }

    @Test
    fun sectionTitles_preserveRenamedSupportAndPasswordManagerLabels() {
        assertEquals("ارتباط با پشتیبان‌ها", GlobalSearchGroupType.CONTACT.labelFa)
        assertEquals("Password Manager", GlobalSearchGroupType.VAULT.labelFa)
    }

    @Test
    fun autoBackupAndSyncIntervals_normalizeAndFormatInPersian() {
        assertEquals(24L, AppPreferences.normalizeAutoIntervalHours(0L))
        assertEquals(12L, AppPreferences.normalizeAutoIntervalHours(12L))
        assertEquals(72L, AppPreferences.normalizeAutoIntervalHours(72L))
        assertEquals(168L, AppPreferences.normalizeAutoIntervalHours(168L))
        assertEquals(24L, AppPreferences.normalizeAutoIntervalHours(999L))

        assertEquals("هر ۱۲ ساعت", AppPreferences.formatAutoIntervalFa(12L))
        assertEquals("روزانه (هر ۲۴ ساعت)", AppPreferences.formatAutoIntervalFa(24L))
        assertEquals("هر ۳ روز", AppPreferences.formatAutoIntervalFa(72L))
        assertEquals("هفتگی (هر ۷ روز)", AppPreferences.formatAutoIntervalFa(168L))
    }

    @Test
    fun selectiveWorkspaceBundleDto_roundtripsAllSyncedSectionsExcludingSecretsAndTopology() {
        val moshi = UpdateApi.createMoshi()
        val adapter = moshi.adapter(SelectiveWorkspaceBundleDto::class.java)

        val bundle = SelectiveWorkspaceBundleDto(
            schemaVersion = 2,
            updatedAt = 123456789L,
            categories = listOf(
                SelectiveSyncCategoryDto("c1", "شبکه", "ابزار شبکه", "network", 0xFF1565C0L, 1, false, 100L)
            ),
            commands = listOf(
                SelectiveSyncCommandDto("cmd1", "c1", "ipconfig /all", "نمایش IP", "توضیح", "", "CMD", false, true, false, 0L, 2, 1, 100L)
            ),
            favoriteCommandIds = listOf("cmd1"),
            checklists = listOf(
                SelectiveSyncChecklistDto("chk1", "چک سرور", "سرور", "", 100L, 200L)
            ),
            checklistSteps = listOf(
                SelectiveSyncChecklistStepDto("stp1", "chk1", "بررسی پینگ", true, 1)
            ),
            notes = listOf(
                SelectiveSyncNoteDto("n1", "یادداشت", "متن", "فوری", null, "", null, "", true, 200L)
            ),
            contracts = listOf(
                SelectiveSyncContractDto("ctr1", "اینترنت", "شاتل", "پهنای باند", "SH-1", 100L, 900L, 15, true, "", 100L, 200L)
            ),
            parameterProfiles = listOf(
                SelectiveSyncParameterProfileDto("p1", "DNS", "cmd1", "{}", "", 100L, 200L)
            ),
            directoryContacts = listOf(
                SelectiveSyncDirectoryContactDto("cnt1", "پشتیبان مرکز", "مهندس شبکه", "021-1234", "101", "۲۴ ساعته", "شبکه", true, 100L, 200L)
            ),
            customReferenceEntries = listOf(
                SelectiveSyncCustomReferenceEntryDto("ref1", "PORT", "8443", "TCP", "پورت اختصاصی", "مدیریت", "", true, 100L, 200L)
            ),
            appSettings = SelectiveSyncAppSettingsDto(
                themeMode = "DARK",
                weeklyBackupReminderEnabled = true,
                appBiometricLockEnabled = false,
                navigationDisplayMode = NavigationDisplayMode.TELEGRAM_TABS.name,
                compactCardDensity = true
            )
        )

        val json = adapter.toJson(bundle)
        assertFalse(json.contains("vaultEntries"))
        assertFalse(json.contains("remoteProfiles"))
        assertFalse(json.contains("sshKnownHosts"))
        assertFalse(json.contains("topologyMaps"))
        assertFalse(json.contains("encryptedPassword"))

        val decoded = adapter.fromJson(json)!!
        assertEquals(2, decoded.schemaVersion)
        assertEquals("cnt1", decoded.directoryContacts.single().id)
        assertEquals("ref1", decoded.customReferenceEntries.single().id)
        assertEquals(NavigationDisplayMode.TELEGRAM_TABS.name, decoded.appSettings?.navigationDisplayMode)
        assertTrue(decoded.appSettings?.compactCardDensity == true)
    }
}

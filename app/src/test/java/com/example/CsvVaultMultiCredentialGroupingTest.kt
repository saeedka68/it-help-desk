package com.example

import com.example.data.local.CsvVaultParser
import com.example.data.local.VaultCredentialPair
import com.example.data.local.VaultEntryEntity
import com.example.data.local.WorkspaceCsvJsonExchange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvVaultMultiCredentialGroupingTest {

    @Test
    fun `flat multi-row csv groups by trimmed case-insensitive device_name and preserves old pass and multiline notes`() {
        val csv = """
            device_name,category,ip,username,password,old pass,notes
            "  Core Switch 01 ",Network,10.0.0.1,admin,NewPass#1,OldPass#0,"Rack A
            Line 2 note"
            core   switch 01,Network,10.0.0.2,backup,Backup#2,OldBackup#1,"Second row note
            With ""quoted"" info"
            Edge Firewall,Security,192.168.1.1,fwadmin,Fw#99,,Standalone note
        """.trimIndent()

        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        val mapping = parsed.suggestedMapping
        assertNotNull(mapping.titleCol)
        assertNotNull(mapping.oldPasswordCol)
        assertNotNull(mapping.passwordCol)
        assertTrue(mapping.oldPasswordCol != mapping.passwordCol)

        val mapped = CsvVaultParser.applyMapping(parsed.rows, mapping)
        assertEquals(2, mapped.size)

        val sw = mapped[0]
        assertEquals("Core Switch 01", sw.title)
        assertEquals("Network", sw.category)
        assertEquals(listOf("10.0.0.1", "10.0.0.2"), sw.effectiveIps)
        assertEquals("10.0.0.1 | 10.0.0.2", sw.host)
        assertEquals(
            listOf(
                VaultCredentialPair("admin", "NewPass#1"),
                VaultCredentialPair("backup", "Backup#2")
            ),
            sw.effectiveCredentialPairs
        )
        assertEquals("admin", sw.username)
        assertEquals("NewPass#1", sw.password)
        assertTrue(sw.notes.contains("old pass (admin): OldPass#0"))
        assertTrue(sw.notes.contains("old pass (backup): OldBackup#1"))
        assertTrue(sw.notes.contains("Rack A"))
        assertTrue(sw.notes.contains("Line 2 note"))
        assertTrue(sw.notes.contains("Second row note"))
        assertTrue(sw.notes.contains("With \"quoted\" info"))

        val fw = mapped[1]
        assertEquals("Edge Firewall", fw.title)
        assertEquals(1, fw.effectiveCredentialPairs.size)
        assertEquals("Fw#99", fw.password)
        assertEquals("Standalone note", fw.notes)
    }

    @Test
    fun `device_id groups rows reliably and keeps distinct devices with same device_name separate`() {
        val csv = """
            device_id,device_name,host,username,password,old_password,notes
            " DEV-10 ",Branch Router,10.10.1.1,admin,PassA1,OldA0,Branch north
            dev-10,Branch Router,10.10.1.2,readonly,PassA2,,Readonly user
            DEV-20,Branch Router,10.20.1.1,admin,PassB1,,Branch south
        """.trimIndent()

        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        assertNotNull(parsed.suggestedMapping.deviceIdCol)
        val mapped = CsvVaultParser.applyMapping(parsed.rows, parsed.suggestedMapping)
        assertEquals(2, mapped.size)

        val dev10 = mapped[0]
        assertEquals("DEV-10", dev10.deviceId)
        assertEquals(listOf("10.10.1.1", "10.10.1.2"), dev10.effectiveIps)
        assertEquals(2, dev10.effectiveCredentialPairs.size)
        assertTrue(dev10.notes.contains("old pass (admin): OldA0"))
        assertTrue(dev10.notes.contains("Branch north"))
        assertTrue(dev10.notes.contains("Readonly user"))

        val dev20 = mapped[1]
        assertEquals("DEV-20", dev20.deviceId)
        assertEquals(listOf("10.20.1.1"), dev20.effectiveIps)
        assertEquals(1, dev20.effectiveCredentialPairs.size)
        assertEquals("PassB1", dev20.password)
    }

    @Test
    fun `credentials_json array and single object merge with flat columns and preserve old_pass`() {
        val csv = """
            device_name,ip,username,password,credentials_json,notes
            Core NAS,10.50.0.10,root,Root#1,"[{""username"":""ops"",""password"":""Ops#2"",""old_pass"":""OpsOld#1""},{""u"":""pinuser"",""p"":1234}]",Main storage
            Lab Host,10.50.0.20,,,"{""user"":""lab"",""pwd"":""Lab#3"",""previous_password"":""Lab#2""}",Single JSON object
        """.trimIndent()

        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        assertNotNull(parsed.suggestedMapping.credentialsJsonCol)
        val mapped = CsvVaultParser.applyMapping(parsed.rows, parsed.suggestedMapping)
        assertEquals(2, mapped.size)

        val nas = mapped[0]
        assertEquals(
            listOf(
                VaultCredentialPair("root", "Root#1"),
                VaultCredentialPair("ops", "Ops#2"),
                VaultCredentialPair("pinuser", "1234")
            ),
            nas.effectiveCredentialPairs
        )
        assertTrue(nas.notes.contains("old pass (ops): OpsOld#1"))
        assertTrue(nas.notes.contains("Main storage"))

        val lab = mapped[1]
        assertEquals(listOf(VaultCredentialPair("lab", "Lab#3")), lab.effectiveCredentialPairs)
        assertEquals("lab", lab.username)
        assertEquals("Lab#3", lab.password)
        assertTrue(lab.notes.contains("old pass (lab): Lab#2"))
        assertTrue(lab.notes.contains("Single JSON object"))
    }

    @Test
    fun `leading whitespace before quoted multiline field and notes-only rows are not lost`() {
        val csv = "device_name,ip,username,password,old pass,notes\n" +
            "Mail Server,172.16.0.5,postmaster,Mail#1, , \"first line\nsecond line\"\n" +
            "Archive Box,,,,OldOnly#7, \"line A\nline B\""

        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        assertEquals(2, parsed.rows.size)

        val mapped = CsvVaultParser.applyMapping(parsed.rows, parsed.suggestedMapping)
        assertEquals(2, mapped.size)
        assertEquals("first line\nsecond line", mapped[0].notes)
        assertEquals("Archive Box", mapped[1].title)
        assertTrue(mapped[1].notes.contains("old pass: OldOnly#7"))
        assertTrue(mapped[1].notes.contains("line A\nline B"))

        // Row with only notes/old pass (blank title, host, user, password) is retained.
        val notesOnlyCsv = "device_name,ip,username,password,old pass,notes\n,,,,OnlyOld#1,Remember rotation"
        val notesOnlyParsed = CsvVaultParser.parseText(notesOnlyCsv).getOrThrow()
        val notesOnlyMapped = CsvVaultParser.applyMapping(notesOnlyParsed.rows, notesOnlyParsed.suggestedMapping)
        assertEquals(1, notesOnlyMapped.size)
        assertTrue(notesOnlyMapped[0].notes.contains("old pass: OnlyOld#1"))
        assertTrue(notesOnlyMapped[0].notes.contains("Remember rotation"))
    }

    @Test
    fun `standard password manager headers remain detected and old pass never shadows password`() {
        val bwCsv = """
            folder,name,notes,login_uri,login_username,login_password
            Net,Router,"note",10.0.0.1,netadmin,Secret#1
        """.trimIndent()
        val bwParsed = CsvVaultParser.parseText(bwCsv).getOrThrow()
        assertEquals("Bitwarden", bwParsed.detectedPresetLabelFa)
        assertNull(bwParsed.suggestedMapping.oldPasswordCol)
        assertEquals("Secret#1", CsvVaultParser.applyMapping(bwParsed.rows, bwParsed.suggestedMapping).single().password)

        val customOldFirstCsv = """
            old pass,password,username,device_name
            Prev#1,Curr#2,alice,App Node
        """.trimIndent()
        val oldFirstParsed = CsvVaultParser.parseText(customOldFirstCsv).getOrThrow()
        assertEquals(0, oldFirstParsed.suggestedMapping.oldPasswordCol)
        assertEquals(1, oldFirstParsed.suggestedMapping.passwordCol)
        assertEquals(2, oldFirstParsed.suggestedMapping.usernameCol)
        assertEquals(3, oldFirstParsed.suggestedMapping.titleCol)
        val item = CsvVaultParser.applyMapping(oldFirstParsed.rows, oldFirstParsed.suggestedMapping).single()
        assertEquals("Curr#2", item.password)
        assertTrue(item.notes.contains("old pass (alice): Prev#1"))

        val persianNoExactName = """
            username,password,دستگاه,رمز قبلی,توضیحات
            u1,p1,سوئیچ طبقه دوم,p0,یادداشت فارسی
        """.trimIndent()
        val faParsed = CsvVaultParser.parseText(persianNoExactName).getOrThrow()
        assertEquals(0, faParsed.suggestedMapping.usernameCol)
        assertEquals(2, faParsed.suggestedMapping.titleCol)
        assertEquals(3, faParsed.suggestedMapping.oldPasswordCol)
        val faItem = CsvVaultParser.applyMapping(faParsed.rows, faParsed.suggestedMapping).single()
        assertEquals("سوئیچ طبقه دوم", faItem.title)
        assertEquals("u1", faItem.username)
        assertEquals("p1", faItem.password)
        assertTrue(faItem.notes.contains("old pass (u1): p0"))
    }

    @Test
    fun `prepareVaultRowsWithDuplicates preserves grouped credentials and matches secondary usernames`() {
        val csv = """
            device_id,device_name,ip,username,password,old pass
            id-1,Core Switch,10.0.0.10,admin,Pass#1,Old#0
            id-1,Core Switch,10.0.0.11,noc_secondary,Pass#2,
        """.trimIndent()
        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        val mapped = CsvVaultParser.applyMapping(parsed.rows, parsed.suggestedMapping)
        assertEquals(1, mapped.size)

        val existing = VaultEntryEntity(
            id = "existing_1",
            title = "Different Display Name",
            category = "Network",
            host = "10.0.0.11",
            username = "noc_secondary",
            encryptedPassword = "enc",
            notes = "",
            createdAt = 1L,
            updatedAt = 1L,
            ipsJson = "",
            credentialsMetaJson = ""
        )

        val prepared = WorkspaceCsvJsonExchange.prepareVaultRowsWithDuplicates(mapped, listOf(existing))
        assertEquals(1, prepared.size)
        val row = prepared[0]
        assertEquals("existing_1", row.matchedExistingId)
        assertEquals("آدرس و نام کاربری یکسان", row.duplicateReasonFa)
        assertEquals("id-1", row.deviceId)
        assertEquals(listOf("10.0.0.10", "10.0.0.11"), row.effectiveIps)
        assertEquals(
            listOf(
                VaultCredentialPair("admin", "Pass#1"),
                VaultCredentialPair("noc_secondary", "Pass#2")
            ),
            row.effectiveCredentialPairs
        )
    }

    @Test
    fun `bare sequential id column does not override device_name grouping`() {
        val csv = """
            id,device_name,ip,username,password,notes
            1,Core Router,10.1.0.1,admin,Pass#1,First user
            2,Core Router,10.1.0.2,monitor,Pass#2,Second user
            3,Edge Switch,10.1.0.3,netops,Pass#3,Standalone
        """.trimIndent()

        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        assertNull(parsed.suggestedMapping.deviceIdCol)

        val result = CsvVaultParser.applyMappingWithSummary(parsed.rows, parsed.suggestedMapping)
        assertEquals(3, result.totalDataRows)
        assertEquals(2, result.rows.size)
        assertEquals(3, result.totalCredentialsCount)
        assertEquals(1, result.mergedCredentialsCount)
        assertTrue(result.skippedRows.isEmpty())

        val router = result.rows[0]
        assertEquals("Core Router", router.title)
        assertEquals(listOf("10.1.0.1", "10.1.0.2"), router.effectiveIps)
        assertEquals(
            listOf(
                VaultCredentialPair("admin", "Pass#1"),
                VaultCredentialPair("monitor", "Pass#2")
            ),
            router.effectiveCredentialPairs
        )
    }

    @Test
    fun `blank device_id continuation row links to unambiguous matching group only`() {
        val unambiguousCsv = """
            device_id,device_name,ip,username,password
            SW-01,Core Switch,10.0.0.1,admin,P1
            ,Core Switch,10.0.0.2,backup,P2
        """.trimIndent()
        val parsed1 = CsvVaultParser.parseText(unambiguousCsv).getOrThrow()
        val result1 = CsvVaultParser.applyMappingWithSummary(parsed1.rows, parsed1.suggestedMapping)
        assertEquals(1, result1.rows.size)
        assertEquals("SW-01", result1.rows[0].deviceId)
        assertEquals(2, result1.rows[0].effectiveCredentialPairs.size)
        assertEquals(1, result1.mergedCredentialsCount)

        // When two different device_ids share the exact same device_name, a blank device_id row stays separate.
        val ambiguousCsv = """
            device_id,device_name,ip,username,password
            SW-A,Branch Switch,10.1.0.1,adminA,PA
            SW-B,Branch Switch,10.2.0.1,adminB,PB
            ,Branch Switch,10.3.0.1,adminC,PC
        """.trimIndent()
        val parsed2 = CsvVaultParser.parseText(ambiguousCsv).getOrThrow()
        val result2 = CsvVaultParser.applyMappingWithSummary(parsed2.rows, parsed2.suggestedMapping)
        assertEquals(3, result2.rows.size)
    }

    @Test
    fun `parseStream supports sep directive leading blank lines semicolon UTF-8 BOM and UTF-16LE BOM`() {
        val semicolonWithDirective = "\uFEFF\n\nsep=;\ndevice_name;user_name;pass_word;old-pass;notes\n\"SRV-1, Lab\";ops;Secret;Prev;\"line 1\nline 2\"\nsrv-1, lab;auditor;Audit2;;\"second\"\n"
        val utf8Bytes = semicolonWithDirective.toByteArray(Charsets.UTF_8)
        val parsedUtf8 = CsvVaultParser.parseStream(utf8Bytes.inputStream()).getOrThrow()
        assertEquals(';', parsedUtf8.detectedDelimiter)
        assertEquals(2, parsedUtf8.rows.size)
        val mappedUtf8 = CsvVaultParser.applyMappingWithSummary(parsedUtf8.rows, parsedUtf8.suggestedMapping)
        assertEquals(1, mappedUtf8.rows.size)
        assertEquals(2, mappedUtf8.rows[0].effectiveCredentialPairs.size)
        assertTrue(mappedUtf8.rows[0].notes.contains("old pass (ops): Prev"))
        assertTrue(mappedUtf8.rows[0].notes.contains("line 1\nline 2"))

        val utf16Content = "device_name;ip;username;password\nFW-Main;192.168.0.1;admin;Pass1\nfw-main;192.168.0.2;sec;Pass2\n"
        val utf16Bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + utf16Content.toByteArray(Charsets.UTF_16LE)
        val parsedUtf16 = CsvVaultParser.parseStream(utf16Bytes.inputStream()).getOrThrow()
        assertEquals(';', parsedUtf16.detectedDelimiter)
        val mappedUtf16 = CsvVaultParser.applyMapping(parsedUtf16.rows, parsedUtf16.suggestedMapping)
        assertEquals(1, mappedUtf16.size)
        assertEquals(2, mappedUtf16[0].effectiveCredentialPairs.size)
    }

    @Test
    fun `persian and arabic variants normalize for grouping and headers`() {
        val csv = "\u200Fنام دستگاه,نام\u200Cکاربری,رمز عبور,توضیحات\n" +
            "سوئيچ كف ١,admin,P1,row 1\n" +
            "سوئیچ‌ کف 1,backup,P2,row 2\n"
        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        val result = CsvVaultParser.applyMappingWithSummary(parsed.rows, parsed.suggestedMapping)
        assertEquals(1, result.rows.size)
        assertEquals(2, result.rows[0].effectiveCredentialPairs.size)
        assertEquals(1, result.mergedCredentialsCount)
    }

    @Test
    fun `applyMappingWithSummary reports skipped empty rows malformed credentials_json and expanded aliases`() {
        val csv = """
            server_name,user_name,pass_word,password_old,credentials_json
            App-01,root,Root#1,Root#0,{bad json}
            ,,,,
            app-01,appuser,App#2,,
        """.trimIndent()
        val parsed = CsvVaultParser.parseText(csv).getOrThrow()
        assertNotNull(parsed.suggestedMapping.titleCol)
        assertNotNull(parsed.suggestedMapping.usernameCol)
        assertNotNull(parsed.suggestedMapping.passwordCol)
        assertNotNull(parsed.suggestedMapping.oldPasswordCol)
        assertNotNull(parsed.suggestedMapping.credentialsJsonCol)

        val result = CsvVaultParser.applyMappingWithSummary(parsed.rows, parsed.suggestedMapping)
        assertEquals(3, result.totalDataRows)
        assertEquals(1, result.rows.size)
        assertEquals(2, result.totalCredentialsCount)
        assertEquals(1, result.mergedCredentialsCount)
        assertEquals(1, result.skippedRows.size)
        assertEquals(3, result.skippedRows[0].rowNumber)
        assertTrue(result.warnings.isNotEmpty())
        assertTrue(result.rows[0].notes.contains("old pass (root): Root#0"))

        val deviceAliasCsv = """
            device,user,pass,notes
            Proxy-1,admin,P1,First
            PROXY-1,ops,P2,Second
        """.trimIndent()
        val aliasParsed = CsvVaultParser.parseText(deviceAliasCsv).getOrThrow()
        val aliasResult = CsvVaultParser.applyMappingWithSummary(aliasParsed.rows, aliasParsed.suggestedMapping)
        assertEquals(1, aliasResult.rows.size)
        assertEquals(2, aliasResult.rows[0].effectiveCredentialPairs.size)
    }
}

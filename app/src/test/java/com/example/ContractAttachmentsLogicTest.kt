package com.example

import com.example.data.local.BackupContractDto
import com.example.data.local.ContractAttachmentCodec
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.ContractAttachmentStorage
import com.example.data.local.ContractEntity
import com.example.data.local.FullBackupArchiveDto
import com.example.data.remote.SelectiveSyncContractDto
import com.example.ui.ContractEditorFormState
import com.example.ui.ContractPriorityEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractAttachmentsLogicTest {

    @Test
    fun attachmentCodec_roundtripsAndSanitizesLeafPaths() {
        val raw = listOf(
            ContractAttachmentItem(
                id = "ctra_1",
                displayName = "قرارداد پشتیبانی.pdf",
                fileName = "../../evil/scan.pdf",
                relativePath = "wrong/path",
                mimeType = "application/pdf",
                sizeBytes = 2048L,
                addedAtMillis = 123456L
            ),
            ContractAttachmentItem(
                id = "ctra_2",
                displayName = "تصویر امضا.jpg",
                fileName = "ctra_2_photo.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 4096L,
                addedAtMillis = 123457L
            )
        )
        val encoded = ContractAttachmentCodec.encode(raw)
        val decoded = ContractAttachmentCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals("scan.pdf", decoded[0].fileName)
        assertEquals("${ContractAttachmentStorage.DIR_NAME}/scan.pdf", decoded[0].effectiveRelativePath)
        assertTrue(decoded[0].isPdf)
        assertFalse(decoded[0].isImage)
        assertEquals("PDF", decoded[0].typeBadgeFa)

        assertTrue(decoded[1].isImage)
        assertEquals("تصویر", decoded[1].typeBadgeFa)
        assertEquals("[]", ContractAttachmentCodec.encode(emptyList()))
        assertTrue(ContractAttachmentCodec.decode("invalid-json").isEmpty())
    }

    @Test
    fun sanitizeLeafFileName_rejectsTraversalAndPreservesPersian() {
        assertEquals("", ContractAttachmentStorage.sanitizeLeafFileName("."))
        assertEquals("", ContractAttachmentStorage.sanitizeLeafFileName(".."))
        assertEquals("", ContractAttachmentStorage.sanitizeLeafFileName("   "))
        assertEquals("اسکن قرارداد.pdf", ContractAttachmentStorage.sanitizeLeafFileName("/tmp/dir/اسکن قرارداد.pdf"))
        assertEquals("file_name.png", ContractAttachmentStorage.sanitizeLeafFileName("C:\\temp\\file:name.png"))
    }

    @Test
    fun editorFormState_tracksUnsavedChangesForAttachments() {
        val now = 1_750_000_000_000L
        val emptyForm = ContractEditorFormState.fromContract(null, nowMillis = now)
        assertFalse(emptyForm.hasUnsavedChanges)

        val item = ContractAttachmentItem(
            id = "ctra_abc",
            displayName = "contract.pdf",
            fileName = "ctra_abc_contract.pdf",
            mimeType = "application/pdf",
            sizeBytes = 512L
        )
        val withNewAttachment = emptyForm.copy(attachments = listOf(item))
        assertTrue(withNewAttachment.hasUnsavedChanges)

        val savedEntity = ContractEntity(
            id = "ctr_1",
            title = "پشتیبانی سرور",
            startDateMillis = now,
            endDateMillis = now + 86_400_000L,
            attachmentsJson = ContractAttachmentCodec.encode(listOf(item))
        )
        val editForm = ContractEditorFormState.fromContract(savedEntity, nowMillis = now)
        assertEquals(1, editForm.attachments.size)
        assertFalse(editForm.hasUnsavedChanges)

        val removedAttachmentForm = editForm.copy(attachments = emptyList())
        assertTrue(removedAttachmentForm.hasUnsavedChanges)
    }

    @Test
    fun priorityEngine_decodesAttachmentsOntoDisplayItems() {
        val now = 1_750_000_000_000L
        val item = ContractAttachmentItem(
            id = "ctra_99",
            displayName = "sla_2026.pdf",
            fileName = "ctra_99_sla_2026.pdf",
            mimeType = "application/pdf",
            sizeBytes = 1024L
        )
        val contract = ContractEntity(
            id = "ctr_99",
            title = "قرارداد SLA",
            startDateMillis = now,
            endDateMillis = now + 30L * 86_400_000L,
            attachmentsJson = ContractAttachmentCodec.encode(listOf(item))
        )
        val display = ContractPriorityEngine.toSortedDisplayItems(listOf(contract), nowMillis = now)
        assertEquals(1, display.size)
        assertEquals(1, display.first().attachments.size)
        assertEquals("sla_2026.pdf", display.first().attachments.first().displayName)
    }

    @Test
    fun backupDto_preservesAttachmentsAndGitHubSyncDtoRemainsIsolated() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val archiveAdapter = moshi.adapter(FullBackupArchiveDto::class.java)
        val syncAdapter = moshi.adapter(SelectiveSyncContractDto::class.java)

        val item = ContractAttachmentItem(
            id = "ctra_bak",
            displayName = "signed.pdf",
            fileName = "ctra_bak_signed.pdf",
            mimeType = "application/pdf",
            sizeBytes = 777L
        )
        val archive = FullBackupArchiveDto(
            contracts = listOf(
                BackupContractDto(
                    id = "ctr_bak",
                    title = "فایروال",
                    startDateMillis = 1000L,
                    endDateMillis = 2000L,
                    attachmentsJson = ContractAttachmentCodec.encode(listOf(item))
                )
            )
        )
        val json = archiveAdapter.toJson(archive)
        val decoded = archiveAdapter.fromJson(json)!!
        assertEquals(1, ContractAttachmentCodec.decode(decoded.contracts.first().attachmentsJson).size)

        val syncJson = syncAdapter.toJson(
            SelectiveSyncContractDto(
                id = "ctr_bak",
                title = "فایروال",
                startDateMillis = 1000L,
                endDateMillis = 2000L
            )
        )
        assertFalse(syncJson.contains("attachmentsJson"))
    }
}

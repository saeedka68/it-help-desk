package com.example

import com.example.data.local.BackupContractDto
import com.example.data.local.ContractAttachmentCodec
import com.example.data.local.ContractAttachmentItem
import com.example.data.local.ContractAttachmentStorage
import com.example.data.local.ContractEntity
import com.example.data.reminder.NotificationRouteParser
import com.example.ui.ContractEditorFormState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractAttachmentsAndNotificationRouterTest {

    @Test
    fun contractAttachmentCodec_roundTripAndSanitizesTraversal() {
        val items = listOf(
            ContractAttachmentItem(
                id = "att_1",
                displayName = "signed_sla.pdf",
                fileName = "../../evil_dir/att_1_signed_sla.pdf",
                relativePath = "wrong/dir/file.pdf",
                mimeType = "application/pdf",
                sizeBytes = 2048L,
                addedAtMillis = 1_700_000_000_000L
            ),
            ContractAttachmentItem(
                id = "att_2",
                displayName = "scan_page_1.jpg",
                fileName = "att_2_scan_page_1.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 4096L,
                addedAtMillis = 1_700_000_000_500L
            )
        )

        val encoded = ContractAttachmentCodec.encode(items)
        val decoded = ContractAttachmentCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals("att_1_signed_sla.pdf", decoded[0].fileName)
        assertEquals("${ContractAttachmentStorage.DIR_NAME}/att_1_signed_sla.pdf", decoded[0].effectiveRelativePath)
        assertTrue(decoded[0].isPdf)
        assertFalse(decoded[0].isImage)
        assertTrue(decoded[1].isImage)
        assertFalse(decoded[1].isPdf)
    }

    @Test
    fun contractEditorFormState_tracksUnsavedAttachmentChanges() {
        val now = 1_700_000_000_000L
        val blankForm = ContractEditorFormState.fromContract(null, now)
        assertFalse(blankForm.hasUnsavedChanges)

        val att = ContractAttachmentItem(
            id = "att_new",
            displayName = "contract.pdf",
            fileName = "att_new_contract.pdf",
            mimeType = "application/pdf",
            sizeBytes = 1024L,
            addedAtMillis = now
        )
        val withAttachment = blankForm.copy(attachments = listOf(att))
        assertTrue(withAttachment.hasUnsavedChanges)

        val savedContract = ContractEntity(
            id = "ctr_1",
            title = "پشتیبانی سالانه",
            startDateMillis = now,
            endDateMillis = now + 86_400_000L,
            attachmentsJson = ContractAttachmentCodec.encode(listOf(att))
        )
        val editForm = ContractEditorFormState.fromContract(savedContract, now)
        assertFalse(editForm.hasUnsavedChanges)
        assertEquals(1, editForm.attachments.size)
        assertTrue(editForm.copy(attachments = emptyList()).hasUnsavedChanges)
    }

    @Test
    fun backupContractDto_retainsAttachmentsJsonField() {
        val json = """[{"id":"a1","displayName":"sla.pdf","fileName":"a1_sla.pdf","relativePath":"contract_attachments/a1_sla.pdf","mimeType":"application/pdf","sizeBytes":512,"addedAtMillis":123}]"""
        val dto = BackupContractDto(
            id = "ctr_b1",
            title = "SLA",
            startDateMillis = 1000L,
            endDateMillis = 2000L,
            attachmentsJson = json
        )
        assertEquals(json, dto.attachmentsJson)
    }

    @Test
    fun notificationRouteParser_generatesDistinctNonZeroContractRequestCodes() {
        val codeA = NotificationRouteParser.requestCodeForContract("contract_alpha")
        val codeB = NotificationRouteParser.requestCodeForContract("contract_beta")
        assertNotEquals(codeA, codeB)
        assertTrue(codeA >= 0x40000000)
        assertTrue(codeB >= 0x40000000)
    }
}

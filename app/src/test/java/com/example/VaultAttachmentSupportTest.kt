package com.example

import com.example.data.local.VaultPhotoAttachment
import com.example.data.local.VaultPhotoAttachmentCodec
import com.example.data.local.VaultPhotoStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultAttachmentSupportTest {

    @Test
    fun `codec round-trips images pdf config and generic documents with relativePath`() {
        val items = listOf(
            VaultPhotoAttachment(
                id = "vimg_1",
                displayName = "rack-photo.jpg",
                fileName = "vimg_1_rack-photo.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 1024L,
                addedAtMillis = 100L,
                relativePath = "vault_photos/vimg_1_rack-photo.jpg"
            ),
            VaultPhotoAttachment(
                id = "vatt_2",
                displayName = "vpn-guide.pdf",
                fileName = "vatt_2_vpn-guide.pdf",
                mimeType = "application/pdf",
                sizeBytes = 2048L,
                addedAtMillis = 200L,
                relativePath = "vault_photos/vatt_2_vpn-guide.pdf"
            ),
            VaultPhotoAttachment(
                id = "vatt_3",
                displayName = "mikrotik.rsc",
                fileName = "vatt_3_mikrotik.rsc",
                mimeType = "text/plain",
                sizeBytes = 512L,
                addedAtMillis = 300L
            ),
            VaultPhotoAttachment(
                id = "vatt_4",
                displayName = "backup.bin",
                fileName = "vatt_4_backup.bin",
                mimeType = "application/octet-stream",
                sizeBytes = 4096L,
                addedAtMillis = 400L
            )
        )

        val json = VaultPhotoAttachmentCodec.encode(items)
        val decoded = VaultPhotoAttachmentCodec.decode(json)

        assertEquals(4, decoded.size)
        assertTrue(decoded[0].isImage)
        assertEquals("vault_photos/vimg_1_rack-photo.jpg", decoded[0].effectiveRelativePath)
        assertEquals("تصویر", decoded[0].typeBadgeFa)

        assertTrue(decoded[1].isPdf)
        assertFalse(decoded[1].isImage)
        assertEquals("vault_photos/vatt_2_vpn-guide.pdf", decoded[1].effectiveRelativePath)
        assertEquals("PDF", decoded[1].typeBadgeFa)

        assertTrue(decoded[2].isTextPreviewable)
        assertEquals("vault_photos/vatt_3_mikrotik.rsc", decoded[2].effectiveRelativePath)
        assertEquals("متن / کانفیگ", decoded[2].typeBadgeFa)

        assertFalse(decoded[3].isImage)
        assertFalse(decoded[3].isPdf)
        assertFalse(decoded[3].isTextPreviewable)
        assertEquals("BIN", decoded[3].typeBadgeFa)
    }

    @Test
    fun `codec decodes legacy json without relativePath and sanitizes traversal names`() {
        val legacyJson = """
            [
              {"id":"vimg_old","displayName":"card.png","fileName":"../secret/vimg_old_card.png","mimeType":"","sizeBytes":999,"addedAtMillis":123},
              {"id":"vatt_pdf","displayName":"manual.pdf","fileName":"subdir\\vatt_pdf_manual.pdf","mimeType":"","sizeBytes":500,"addedAtMillis":456}
            ]
        """.trimIndent()

        val decoded = VaultPhotoAttachmentCodec.decode(legacyJson)
        assertEquals(2, decoded.size)
        assertEquals("vimg_old_card.png", decoded[0].fileName)
        assertEquals("vault_photos/vimg_old_card.png", decoded[0].relativePath)
        assertEquals("image/jpeg", decoded[0].mimeType)

        assertEquals("vatt_pdf_manual.pdf", decoded[1].fileName)
        assertEquals("vault_photos/vatt_pdf_manual.pdf", decoded[1].relativePath)
        assertEquals("application/pdf", decoded[1].mimeType)
    }

    @Test
    fun `file classification and leaf sanitization handle config and document extensions`() {
        assertTrue(VaultPhotoStorage.isImageAttachment("shot.webp", ""))
        assertTrue(VaultPhotoStorage.isPdfAttachment("contract.PDF", "application/octet-stream"))
        assertTrue(VaultPhotoStorage.isTextPreviewable("router.conf", ""))
        assertTrue(VaultPhotoStorage.isTextPreviewable("docker-compose.yml", ""))
        assertTrue(VaultPhotoStorage.isTextPreviewable("keys.env", "application/octet-stream"))
        assertFalse(VaultPhotoStorage.isImageAttachment("archive.zip", "application/zip"))
        assertEquals("", VaultPhotoStorage.sanitizeLeafFileName(".."))
        assertEquals("safe_name.pdf", VaultPhotoStorage.sanitizeLeafFileName("../../safe:name.pdf"))
    }
}

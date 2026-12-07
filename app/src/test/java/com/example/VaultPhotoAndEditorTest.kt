package com.example

import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultPhotoAttachment
import com.example.data.local.VaultPhotoAttachmentCodec
import com.example.data.local.VaultPhotoStorage
import com.example.data.remote.SelectiveWorkspaceBundleDto
import com.example.data.remote.UpdateApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultPhotoAndEditorTest {

    @Test
    fun codec_roundTripsAndSanitizesVaultPhotoAttachments() {
        val photos = listOf(
            VaultPhotoAttachment(
                id = "vimg_1",
                displayName = "کارت بانکی ملی.jpg",
                fileName = "../../evil/vimg_1_card.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 123_456L,
                addedAtMillis = 1_700_000_000_000L
            ),
            VaultPhotoAttachment(
                id = "vimg_2",
                displayName = "پشت کارت.png",
                fileName = "vimg_2_back.png",
                mimeType = "image/png",
                sizeBytes = 65_432L,
                addedAtMillis = 1_700_000_001_000L
            ),
            VaultPhotoAttachment(
                id = "vimg_1",
                displayName = "duplicate",
                fileName = "dup.jpg",
                mimeType = "image/jpeg"
            )
        )

        val encoded = VaultPhotoAttachmentCodec.encode(photos)
        val decoded = VaultPhotoAttachmentCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals("vimg_1", decoded[0].id)
        assertEquals("vimg_1_card.jpg", decoded[0].fileName)
        assertEquals("کارت بانکی ملی.jpg", decoded[0].displayName)
        assertEquals("vimg_2", decoded[1].id)
        assertEquals("vimg_2_back.png", decoded[1].fileName)
    }

    @Test
    fun codec_handlesBlankInvalidJsonAndExtractsFromEntity() {
        assertEquals(emptyList<VaultPhotoAttachment>(), VaultPhotoAttachmentCodec.decode(null))
        assertEquals(emptyList<VaultPhotoAttachment>(), VaultPhotoAttachmentCodec.decode("[]"))
        assertEquals(emptyList<VaultPhotoAttachment>(), VaultPhotoAttachmentCodec.decode("{not-json"))
        assertEquals("[]", VaultPhotoAttachmentCodec.encode(emptyList()))

        val legacyEntry = VaultEntryEntity(
            id = "vault_legacy",
            title = "کارت شرکت"
        )
        assertEquals("[]", legacyEntry.attachmentsJson)
        assertTrue(VaultPhotoAttachmentCodec.extractAttachments(legacyEntry).isEmpty())

        val photoJson = VaultPhotoAttachmentCodec.encode(
            listOf(
                VaultPhotoAttachment(
                    id = "vimg_abc",
                    displayName = "bank_card.webp",
                    fileName = "vimg_abc_bank_card.webp",
                    mimeType = "image/webp",
                    sizeBytes = 42_000L
                )
            )
        )
        val entryWithPhoto = legacyEntry.copy(attachmentsJson = photoJson)
        val extracted = VaultPhotoAttachmentCodec.extractAttachments(entryWithPhoto)
        assertEquals(1, extracted.size)
        assertEquals("vimg_abc", extracted.first().id)
        assertEquals("bank_card.webp", extracted.first().displayName)
    }

    @Test
    fun storage_validatesImageTypesAndSanitizesLeafNames() {
        assertTrue(VaultPhotoStorage.isSupportedImage("card.jpg", "image/jpeg"))
        assertTrue(VaultPhotoStorage.isSupportedImage("card.png", null))
        assertTrue(VaultPhotoStorage.isSupportedImage("photo_without_ext", "image/webp"))
        assertFalse(VaultPhotoStorage.isSupportedImage("secret.pdf", "application/pdf"))
        assertFalse(VaultPhotoStorage.isSupportedImage("notes.txt", "text/plain"))

        assertEquals("", VaultPhotoStorage.sanitizeLeafFileName(".."))
        assertEquals("", VaultPhotoStorage.sanitizeLeafFileName("."))
        assertEquals("card_1.jpg", VaultPhotoStorage.sanitizeLeafFileName("/storage/emulated/0/DCIM/card_1.jpg"))
        assertEquals("کارت_بانکی.png", VaultPhotoStorage.sanitizeLeafFileName("..\\کارت:بانکی.png"))
    }

    @Test
    fun githubSelectiveSyncBundle_stillExcludesVaultAndVaultPhotos() {
        val moshi = UpdateApi.createMoshi()
        val adapter = moshi.adapter(SelectiveWorkspaceBundleDto::class.java)
        val json = adapter.toJson(SelectiveWorkspaceBundleDto())

        assertFalse(json.contains("vaultEntries"))
        assertFalse(json.contains("vault_photos"))
        assertFalse(json.contains("attachmentsJson"))
    }
}

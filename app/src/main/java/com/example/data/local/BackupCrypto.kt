package com.example.data.local

import android.util.Base64
import com.example.data.remote.VaultEncryptedEnvelopeDto
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupContainerKind {
    ENCRYPTED_V2,
    LEGACY_ZIP,
    UNKNOWN
}

data class DecryptedBackupContainer(
    val exportedAt: Long,
    val zipBytes: ByteArray
)

object BackupCrypto {
    private val MAGIC_BYTES = "ITBAK002".toByteArray(Charsets.US_ASCII) // 8 bytes
    private const val CONTAINER_VERSION = 2
    const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val AES_KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private val LOCAL_BACKUP_AAD = "IT_TOOLKIT_FULL_BACKUP_V2".toByteArray(Charsets.UTF_8)
    private val SELECTIVE_SYNC_AAD = "IT_TOOLKIT_SELECTIVE_SYNC_V1".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()

    fun validateCreationPassphrase(passphrase: String): Result<Unit> {
        if (passphrase.isBlank()) {
            return Result.failure(IllegalArgumentException("لطفاً رمز عبور بکاپ را وارد کنید."))
        }
        if (passphrase.length < 6) {
            return Result.failure(IllegalArgumentException("رمز عبور باید حداقل ۶ کاراکتر باشد."))
        }
        val hasLetter = passphrase.any { it.isLetter() }
        val hasDigit = passphrase.any { it.isDigit() }
        if (!hasLetter || !hasDigit) {
            return Result.failure(
                IllegalArgumentException("رمز عبور باید ترکیبی از حروف و عدد (Alphanumeric) باشد.")
            )
        }
        return Result.success(Unit)
    }

    fun peekContainerKind(stream: InputStream): BackupContainerKind {
        val header = ByteArray(MAGIC_BYTES.size)
        val read = stream.read(header)
        if (read >= MAGIC_BYTES.size && header.contentEquals(MAGIC_BYTES)) {
            return BackupContainerKind.ENCRYPTED_V2
        }
        if (read >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
            return BackupContainerKind.LEGACY_ZIP
        }
        return BackupContainerKind.UNKNOWN
    }

    fun peekBufferedContainerKind(buffered: BufferedInputStream): BackupContainerKind {
        buffered.mark(16)
        val header = ByteArray(MAGIC_BYTES.size)
        val read = buffered.read(header)
        buffered.reset()
        if (read >= MAGIC_BYTES.size && header.contentEquals(MAGIC_BYTES)) {
            return BackupContainerKind.ENCRYPTED_V2
        }
        if (read >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
            return BackupContainerKind.LEGACY_ZIP
        }
        return BackupContainerKind.UNKNOWN
    }

    fun encryptLocalBackupArchive(
        plainZipBytes: ByteArray,
        passphrase: String,
        exportedAt: Long = System.currentTimeMillis(),
        iterations: Int = PBKDF2_ITERATIONS
    ): Result<ByteArray> {
        validateCreationPassphrase(passphrase).onFailure { return Result.failure(it) }
        return runCatching {
            val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
            val key = deriveAesKey(passphrase, salt, iterations)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(LOCAL_BACKUP_AAD)
            val cipherBytes = cipher.doFinal(plainZipBytes)

            val out = ByteArrayOutputStream(64 + cipherBytes.size)
            DataOutputStream(out).use { dos ->
                dos.write(MAGIC_BYTES)
                dos.writeInt(CONTAINER_VERSION)
                dos.writeInt(iterations)
                dos.writeByte(salt.size)
                dos.write(salt)
                dos.writeByte(iv.size)
                dos.write(iv)
                dos.writeLong(exportedAt)
                dos.write(cipherBytes)
                dos.flush()
            }
            out.toByteArray()
        }
    }

    fun decryptLocalBackupArchive(
        encryptedBytes: ByteArray,
        passphrase: String
    ): Result<DecryptedBackupContainer> {
        if (passphrase.isBlank()) {
            return Result.failure(IllegalArgumentException("لطفاً رمز عبور فایل بکاپ را وارد کنید."))
        }
        if (encryptedBytes.size < 48) {
            return Result.failure(IllegalStateException("فایل بکاپ رمزنگاری‌شده ناقص یا خراب است."))
        }
        return try {
            val dis = DataInputStream(encryptedBytes.inputStream())
            val magic = ByteArray(MAGIC_BYTES.size)
            dis.readFully(magic)
            if (!magic.contentEquals(MAGIC_BYTES)) {
                return Result.failure(IllegalStateException("فرمت فایل بکاپ رمزنگاری‌شده معتبر نیست."))
            }
            val version = dis.readInt()
            if (version != CONTAINER_VERSION) {
                return Result.failure(IllegalStateException("نسخه رمزنگاری این بکاپ ($version) پشتیبانی نمی‌شود."))
            }
            val iterations = dis.readInt()
            if (iterations !in 10_000..1_000_000) {
                return Result.failure(IllegalStateException("پارامترهای کلیدسازی (PBKDF2) در فایل نامعتبر است."))
            }
            val saltLen = dis.readUnsignedByte()
            if (saltLen < 8 || saltLen > 64) {
                return Result.failure(IllegalStateException("طول Salt در فایل بکاپ نامعتبر است."))
            }
            val salt = ByteArray(saltLen).also { dis.readFully(it) }
            val ivLen = dis.readUnsignedByte()
            if (ivLen != IV_BYTES) {
                return Result.failure(IllegalStateException("طول Nonce/IV در فایل بکاپ نامعتبر است."))
            }
            val iv = ByteArray(ivLen).also { dis.readFully(it) }
            val exportedAt = dis.readLong()
            val ciphertext = dis.readBytes()
            if (ciphertext.size <= 16) {
                return Result.failure(IllegalStateException("داده رمزنگاری‌شده فایل بکاپ ناقص است."))
            }

            val key = deriveAesKey(passphrase, salt, iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(LOCAL_BACKUP_AAD)
            val zipBytes = cipher.doFinal(ciphertext)

            Result.success(DecryptedBackupContainer(exportedAt = exportedAt, zipBytes = zipBytes))
        } catch (_: AEADBadTagException) {
            Result.failure(
                IllegalArgumentException("رمز عبور اشتباه است یا فایل بکاپ دستکاری شده است.")
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("خطا در رمزگشایی بکاپ محلی: ساختار فایل معتبر نیست.")
            )
        }
    }

    fun encryptSelectiveSyncPayload(
        plainJson: String,
        passphrase: String,
        iterations: Int = PBKDF2_ITERATIONS
    ): Result<VaultEncryptedEnvelopeDto> {
        validateCreationPassphrase(passphrase).onFailure { return Result.failure(it) }
        return runCatching {
            val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
            val key = deriveAesKey(passphrase, salt, iterations)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(SELECTIVE_SYNC_AAD)
            val encryptedBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

            VaultEncryptedEnvelopeDto(
                formatVersion = 1,
                kdf = PBKDF2_ALGORITHM,
                cipher = "AES-256-GCM",
                iterations = iterations,
                saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
                ciphertextBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun decryptSelectiveSyncPayload(
        envelope: VaultEncryptedEnvelopeDto,
        passphrase: String
    ): Result<String> {
        if (passphrase.isBlank()) {
            return Result.failure(IllegalArgumentException("لطفاً رمز عبور همگام‌سازی ابری را وارد کنید."))
        }
        if (envelope.formatVersion != 1 || envelope.cipher != "AES-256-GCM") {
            return Result.failure(IllegalStateException("نسخه یا الگوریتم رمزنگاری فایل همگام‌سازی پشتیبانی نمی‌شود."))
        }
        if (envelope.iterations !in 10_000..1_000_000) {
            return Result.failure(IllegalStateException("تعداد تکرار PBKDF2 در فایل مخزن نامعتبر است."))
        }
        return try {
            val salt = Base64.decode(envelope.saltBase64, Base64.NO_WRAP)
            val iv = Base64.decode(envelope.ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(envelope.ciphertextBase64, Base64.NO_WRAP)
            if (salt.size < 8 || iv.size != IV_BYTES || ciphertext.size <= 16) {
                return Result.failure(IllegalStateException("ساختار داده رمزنگاری‌شده در مخزن ناقص یا نامعتبر است."))
            }

            val key = deriveAesKey(passphrase, salt, envelope.iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(SELECTIVE_SYNC_AAD)
            val plainBytes = cipher.doFinal(ciphertext)
            Result.success(String(plainBytes, Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            Result.failure(
                IllegalArgumentException("رمز عبور همگام‌سازی اشتباه است یا فایل رمزنگاری‌شده در گیت‌هاب دستکاری شده است.")
            )
        } catch (_: Exception) {
            Result.failure(IllegalStateException("خطا در رمزگشایی فایل همگام‌سازی گیت‌هاب."))
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, AES_KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}

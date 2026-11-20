package com.example.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.VisibleForTesting
import com.example.data.remote.VaultEncryptedEnvelopeDto
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val VAULT_KEY_ALIAS = "it_toolkit_vault_local_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val LOCAL_PREFIX = "vk1:"

    const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_SALT_BYTES = 16
    private const val AES_KEY_BITS = 256
    private val CLOUD_VAULT_AAD = "IT_TOOLKIT_VAULT_V1".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()

    @VisibleForTesting
    internal var localKeyProviderOverride: (() -> SecretKey)? = null

    private fun getOrCreateLocalKey(): SecretKey {
        localKeyProviderOverride?.let { return it() }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(VAULT_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            VAULT_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_BITS)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    /**
     * Encrypts a vault password using Android Keystore (AES-256-GCM) before saving to Room.
     * Never returns plaintext; returns empty string only if [plainPassword] is empty.
     */
    fun encryptLocal(plainPassword: String): Result<String> {
        if (plainPassword.isEmpty()) return Result.success("")
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateLocalKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainPassword.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            LOCAL_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }
    }

    /**
     * Decrypts a Keystore-encrypted vault password stored in Room.
     */
    fun decryptLocal(storedEncrypted: String): Result<String> {
        if (storedEncrypted.isBlank()) return Result.success("")
        if (!storedEncrypted.startsWith(LOCAL_PREFIX)) {
            return Result.failure(IllegalStateException("فرمت رمز ذخیره‌شده در خزانه نامعتبر است."))
        }
        return runCatching {
            val payload = Base64.decode(storedEncrypted.removePrefix(LOCAL_PREFIX), Base64.NO_WRAP)
            if (payload.size <= GCM_IV_BYTES) {
                throw IllegalStateException("داده رمزنگاری‌شده ناقص است.")
            }
            val iv = payload.copyOfRange(0, GCM_IV_BYTES)
            val cipherBytes = payload.copyOfRange(GCM_IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateLocalKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }
    }

    /**
     * Derives a 256-bit AES key from [masterPassword] using PBKDF2WithHmacSHA256
     * and encrypts [plainJson] with AES-256-GCM for GitHub storage (`data/vault_sync.enc.json`).
     */
    fun encryptPayloadWithMasterPassword(
        plainJson: String,
        masterPassword: String,
        iterations: Int = PBKDF2_ITERATIONS
    ): Result<VaultEncryptedEnvelopeDto> {
        if (masterPassword.isBlank()) {
            return Result.failure(IllegalArgumentException("رمز اصلی (Master Password) نمی‌تواند خالی باشد."))
        }
        return runCatching {
            val salt = ByteArray(PBKDF2_SALT_BYTES).also { secureRandom.nextBytes(it) }
            val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
            val derivedKey = deriveAesKey(masterPassword, salt, iterations)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, derivedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(CLOUD_VAULT_AAD)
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

    /**
     * Decrypts a remote [VaultEncryptedEnvelopeDto] using [masterPassword].
     * Returns clear Persian failure without exposing secrets on wrong password or tampering.
     */
    fun decryptPayloadWithMasterPassword(
        envelope: VaultEncryptedEnvelopeDto,
        masterPassword: String
    ): Result<String> {
        if (masterPassword.isBlank()) {
            return Result.failure(IllegalArgumentException("رمز اصلی (Master Password) را وارد کنید."))
        }
        if (envelope.formatVersion != 1 || envelope.cipher != "AES-256-GCM") {
            return Result.failure(IllegalStateException("نسخه یا الگوریتم رمزنگاری فایل مخزن پشتیبانی نمی‌شود."))
        }
        if (envelope.iterations !in 10_000..1_000_000) {
            return Result.failure(IllegalStateException("تعداد تکرار PBKDF2 در فایل مخزن نامعتبر است."))
        }
        return try {
            val salt = Base64.decode(envelope.saltBase64, Base64.NO_WRAP)
            val iv = Base64.decode(envelope.ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(envelope.ciphertextBase64, Base64.NO_WRAP)

            if (salt.size < 8 || iv.size != GCM_IV_BYTES || ciphertext.size <= 16) {
                return Result.failure(IllegalStateException("ساختار داده رمزنگاری‌شده در مخزن ناقص یا نامعتبر است."))
            }

            val derivedKey = deriveAesKey(masterPassword, salt, envelope.iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, derivedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(CLOUD_VAULT_AAD)
            val plainBytes = cipher.doFinal(ciphertext)
            Result.success(String(plainBytes, Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            Result.failure(IllegalArgumentException("رمز اصلی (Master Password) اشتباه است یا فایل رمزنگاری‌شده در مخزن دستکاری شده است."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException("خطا در رمزگشایی فایل خزانه: ساختار رمزنگاری معتبر نیست."))
        }
    }

    private fun deriveAesKey(masterPassword: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = masterPassword.toCharArray()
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

    fun generateStrongPassword(length: Int = 16): String {
        val safeLen = length.coerceIn(12, 32)
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghijkmnopqrstuvwxyz"
        val digits = "23456789"
        val symbols = "@#\$%^&*-_+=!"
        val all = upper + lower + digits + symbols

        val chars = mutableListOf(
            upper[secureRandom.nextInt(upper.length)],
            lower[secureRandom.nextInt(lower.length)],
            digits[secureRandom.nextInt(digits.length)],
            symbols[secureRandom.nextInt(symbols.length)]
        )
        while (chars.size < safeLen) {
            chars += all[secureRandom.nextInt(all.length)]
        }
        chars.shuffle(secureRandom)
        return chars.joinToString("")
    }
}

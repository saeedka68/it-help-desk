package com.example.data

import com.example.data.local.CommandDao
import com.example.data.local.RemoteProfileEntity
import com.example.data.local.SshKnownHostEntity
import com.example.data.local.VaultCrypto
import kotlinx.coroutines.flow.Flow
import java.util.UUID

enum class RemoteProtocol(val raw: String) {
    SSH("SSH"),
    RDP("RDP")
}

enum class SshAuthType(val raw: String) {
    PASSWORD("PASSWORD"),
    PRIVATE_KEY("PRIVATE_KEY"),
    NONE("NONE")
}

data class DecryptedRemoteSecrets(
    val password: String = "",
    val privateKey: String = "",
    val keyPassphrase: String = ""
)

class RemoteRepository(private val dao: CommandDao) {
    val allProfiles: Flow<List<RemoteProfileEntity>> = dao.observeAllRemoteProfiles()
    val allKnownHosts: Flow<List<SshKnownHostEntity>> = dao.observeAllKnownHosts()

    suspend fun saveProfile(
        existingId: String?,
        protocol: RemoteProtocol,
        title: String,
        host: String,
        port: Int,
        username: String,
        domain: String,
        authType: SshAuthType,
        saveSecret: Boolean,
        plainPassword: String,
        plainPrivateKey: String,
        plainKeyPassphrase: String,
        rdpFullscreen: Boolean,
        rdpWidth: Int,
        rdpHeight: Int,
        notes: String
    ): Result<RemoteProfileEntity> {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            return Result.failure(IllegalArgumentException("آدرس میزبان (Host یا IP) را وارد کنید."))
        }
        if (port !in 1..65535) {
            return Result.failure(IllegalArgumentException("شماره پورت باید بین ۱ تا ۶۵۵۳۵ باشد."))
        }

        val encPwd = if (saveSecret && plainPassword.isNotEmpty()) {
            VaultCrypto.encryptLocal(plainPassword).getOrElse {
                return Result.failure(IllegalStateException("خطا در رمزنگاری رمز عبور در Keystore."))
            }
        } else {
            ""
        }

        val encKey = if (saveSecret && authType == SshAuthType.PRIVATE_KEY && plainPrivateKey.isNotEmpty()) {
            VaultCrypto.encryptLocal(plainPrivateKey).getOrElse {
                return Result.failure(IllegalStateException("خطا در رمزنگاری کلید خصوصی در Keystore."))
            }
        } else {
            ""
        }

        val encPassphrase = if (saveSecret && authType == SshAuthType.PRIVATE_KEY && plainKeyPassphrase.isNotEmpty()) {
            VaultCrypto.encryptLocal(plainKeyPassphrase).getOrElse {
                return Result.failure(IllegalStateException("خطا در رمزنگاری Passphrase کلید در Keystore."))
            }
        } else {
            ""
        }

        val cleanTitle = title.trim().ifEmpty {
            if (username.isNotBlank()) "${username.trim()}@$cleanHost" else "$cleanHost:$port"
        }

        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getRemoteProfileById(it) }
        val entity = RemoteProfileEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            protocol = protocol.raw,
            title = cleanTitle,
            host = cleanHost,
            port = port,
            username = username.trim(),
            domain = domain.trim(),
            authType = authType.raw,
            saveSecret = saveSecret,
            encryptedPassword = encPwd,
            encryptedPrivateKey = encKey,
            encryptedKeyPassphrase = encPassphrase,
            rdpFullscreen = rdpFullscreen,
            rdpWidth = rdpWidth.coerceIn(640, 3840),
            rdpHeight = rdpHeight.coerceIn(480, 2160),
            notes = notes.trim(),
            lastConnectedAt = existing?.lastConnectedAt ?: 0L,
            updatedAt = now
        )
        dao.upsertRemoteProfile(entity)
        return Result.success(entity)
    }

    fun decryptSecrets(profile: RemoteProfileEntity): Result<DecryptedRemoteSecrets> {
        if (!profile.saveSecret) return Result.success(DecryptedRemoteSecrets())
        val pwd = if (profile.encryptedPassword.isNotBlank()) {
            VaultCrypto.decryptLocal(profile.encryptedPassword).getOrElse {
                return Result.failure(IllegalStateException("امکان رمزگشایی رمز ذخیره‌شده وجود ندارد."))
            }
        } else {
            ""
        }
        val privKey = if (profile.encryptedPrivateKey.isNotBlank()) {
            VaultCrypto.decryptLocal(profile.encryptedPrivateKey).getOrElse {
                return Result.failure(IllegalStateException("امکان رمزگشایی کلید خصوصی ذخیره‌شده وجود ندارد."))
            }
        } else {
            ""
        }
        val passphrase = if (profile.encryptedKeyPassphrase.isNotBlank()) {
            VaultCrypto.decryptLocal(profile.encryptedKeyPassphrase).getOrElse {
                return Result.failure(IllegalStateException("امکان رمزگشایی Passphrase ذخیره‌شده وجود ندارد."))
            }
        } else {
            ""
        }
        return Result.success(
            DecryptedRemoteSecrets(
                password = pwd,
                privateKey = privKey,
                keyPassphrase = passphrase
            )
        )
    }

    suspend fun deleteProfile(profileId: String) = dao.deleteRemoteProfileById(profileId)

    suspend fun markConnected(profileId: String) {
        dao.markRemoteProfileConnected(profileId, System.currentTimeMillis())
    }

    suspend fun getKnownHost(host: String, port: Int): SshKnownHostEntity? {
        return dao.getKnownHost(buildHostPortKey(host, port))
    }

    suspend fun trustHostKey(
        host: String,
        port: Int,
        keyType: String,
        fingerprintSha256: String,
        publicKeyBase64: String
    ) {
        val cleanHost = host.trim().lowercase()
        val key = buildHostPortKey(cleanHost, port)
        val now = System.currentTimeMillis()
        val existing = dao.getKnownHost(key)
        dao.upsertKnownHost(
            SshKnownHostEntity(
                hostPortKey = key,
                host = cleanHost,
                port = port,
                keyType = keyType,
                fingerprintSha256 = fingerprintSha256,
                publicKeyBase64 = publicKeyBase64,
                firstTrustedAt = existing?.firstTrustedAt ?: now,
                lastVerifiedAt = now
            )
        )
    }

    suspend fun removeKnownHost(hostPortKey: String) = dao.deleteKnownHost(hostPortKey)

    suspend fun clearAllKnownHosts() = dao.deleteAllKnownHosts()

    companion object {
        fun buildHostPortKey(host: String, port: Int): String {
            return "${host.trim().lowercase()}:$port"
        }
    }
}

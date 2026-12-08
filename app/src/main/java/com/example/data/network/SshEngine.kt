package com.example.data.network

import android.util.Base64
import com.example.data.SshAuthType
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Properties

data class SshHostKeyChallenge(
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
    val isChangedKey: Boolean,
    val previousFingerprintSha256: String? = null,
    val previousKeyType: String? = null
)

interface SshHostKeyHandler {
    fun lookupSavedHost(host: String, port: Int): SavedSshHostKey?
    fun requestUserApproval(challenge: SshHostKeyChallenge): Boolean
    fun onHostVerified(host: String, port: Int, keyType: String, fingerprintSha256: String, publicKeyBase64: String)
}

data class SavedSshHostKey(
    val keyType: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String
)

data class SshConnectConfig(
    val host: String,
    val port: Int = 22,
    val username: String,
    val authType: SshAuthType,
    val password: String = "",
    val privateKeyPem: String = "",
    val keyPassphrase: String = "",
    val connectTimeoutMs: Int = 12_000
)

data class SshCommandResult(
    val exitCode: Int,
    val wasCancelled: Boolean
)

class SshActiveSession(
    val host: String,
    val port: Int,
    val username: String,
    private val jschSession: Session
) {
    val isConnected: Boolean
        get() = jschSession.isConnected

    val isShellConnected: Boolean
        get() = shellChannel?.isConnected == true

    @Volatile
    private var activeChannel: ChannelExec? = null

    @Volatile
    private var shellChannel: ChannelShell? = null

    @Volatile
    private var shellStdin: OutputStream? = null

    private val shellWriteMutex = Mutex()

    /**
     * Opens and maintains a persistent interactive PTY shell (ChannelShell) on Dispatchers.IO.
     * Supports stateful sessions (`cd`, `sudo su`, `su -`), interactive prompts, and Ctrl+C.
     */
    suspend fun runInteractiveShell(
        onOutputBytes: suspend (bytes: ByteArray, length: Int) -> Unit,
        onShellClosed: suspend (exitStatus: Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (!jschSession.isConnected) {
            throw IllegalStateException("نشست SSH متصل نیست. ابتدا به سرور متصل شوید.")
        }
        closeInteractiveShell()

        val channel = jschSession.openChannel("shell") as ChannelShell
        channel.setPty(true)
        channel.setPtyType("xterm")
        channel.setPtySize(120, 40, 960, 640)

        val stdout = channel.inputStream
        val stdin = channel.outputStream
        shellChannel = channel
        shellStdin = stdin

        channel.connect(15_000)

        val buf = ByteArray(8192)
        var wasCancelled = false
        try {
            while (currentCoroutineContext().isActive && channel.isConnected) {
                val read = try {
                    stdout.read(buf)
                } catch (ioe: IOException) {
                    if (!currentCoroutineContext().isActive || !channel.isConnected || channel.isClosed) {
                        -1
                    } else {
                        throw ioe
                    }
                }
                if (read < 0) break
                if (read > 0) {
                    onOutputBytes(buf, read)
                }
            }
            currentCoroutineContext().ensureActive()
        } catch (ce: CancellationException) {
            wasCancelled = true
            throw ce
        } finally {
            val exitStatus = runCatching { channel.exitStatus }.getOrDefault(-1)
            shellChannel = null
            shellStdin = null
            runCatching { stdin.close() }
            runCatching { stdout.close() }
            runCatching { if (channel.isConnected) channel.disconnect() }
            buf.fill(0)
            if (!wasCancelled) {
                runCatching { onShellClosed(exitStatus) }
            }
        }
    }

    suspend fun sendShellBytes(bytes: ByteArray) = withContext(Dispatchers.IO) {
        if (!jschSession.isConnected) {
            throw IllegalStateException("نشست SSH قطع شده است.")
        }
        shellWriteMutex.withLock {
            val ch = shellChannel
            val stdin = shellStdin
            if (ch == null || !ch.isConnected || stdin == null) {
                throw IllegalStateException("پوسته تعاملی فعال نیست. از «شروع مجدد Shell» استفاده کنید.")
            }
            stdin.write(bytes)
            stdin.flush()
        }
    }

    suspend fun sendShellLine(line: String) {
        val payload = (line + "\n").toByteArray(Charsets.UTF_8)
        try {
            sendShellBytes(payload)
        } finally {
            payload.fill(0)
        }
    }

    suspend fun sendControlChar(ctrlByte: Byte) {
        sendShellBytes(byteArrayOf(ctrlByte))
    }

    fun closeInteractiveShell() {
        val stdin = shellStdin
        val ch = shellChannel
        shellStdin = null
        shellChannel = null
        runCatching { stdin?.close() }
        runCatching { ch?.disconnect() }
    }

    suspend fun executeCommand(
        command: String,
        timeoutMs: Int = 60_000,
        usePty: Boolean = false,
        onOutputChunk: suspend (text: String, isError: Boolean) -> Unit
    ): SshCommandResult = withContext(Dispatchers.IO) {
        val cleanCmd = command.trim()
        require(cleanCmd.isNotEmpty()) { "دستور برای اجرا خالی است." }
        if (!jschSession.isConnected) {
            throw IllegalStateException("نشست SSH متصل نیست. ابتدا به سرور متصل شوید.")
        }

        val channel = jschSession.openChannel("exec") as ChannelExec
        activeChannel = channel
        channel.setPty(usePty)
        if (usePty) {
            channel.setPtyType("xterm")
            channel.setPtySize(120, 40, 960, 640)
        }
        channel.setCommand(cleanCmd)
        channel.inputStream = null

        val stdout = channel.inputStream
        val stderr = channel.errStream
        channel.connect(minOf(timeoutMs, 15_000))

        val outBuf = ByteArray(4096)
        val errBuf = ByteArray(4096)
        val emitMutex = Mutex()
        var cancelled = false

        try {
            withTimeout(timeoutMs.toLong()) {
                coroutineScope {
                    val outJob = launch(Dispatchers.IO) {
                        while (isActive) {
                            val read = try {
                                stdout.read(outBuf)
                            } catch (_: IOException) {
                                -1
                            }
                            if (read < 0) break
                            if (read > 0) {
                                val text = String(outBuf, 0, read, Charsets.UTF_8)
                                emitMutex.withLock { onOutputChunk(text, false) }
                            }
                        }
                    }
                    val errJob = launch(Dispatchers.IO) {
                        while (isActive) {
                            val read = try {
                                stderr.read(errBuf)
                            } catch (_: IOException) {
                                -1
                            }
                            if (read < 0) break
                            if (read > 0) {
                                val text = String(errBuf, 0, read, Charsets.UTF_8)
                                emitMutex.withLock { onOutputChunk(text, true) }
                            }
                        }
                    }
                    outJob.join()
                    errJob.join()
                    while (isActive && !channel.isClosed) {
                        delay(15)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            SshCommandResult(exitCode = channel.exitStatus, wasCancelled = false)
        } catch (_: TimeoutCancellationException) {
            runCatching { channel.disconnect() }
            throw SocketTimeoutException("زمان اجرای دستور از حد مجاز (${timeoutMs / 1000} ثانیه) گذشت.")
        } catch (ce: CancellationException) {
            cancelled = true
            runCatching { channel.disconnect() }
            throw ce
        } finally {
            activeChannel = null
            runCatching { stdout.close() }
            runCatching { stderr.close() }
            runCatching { if (channel.isConnected) channel.disconnect() }
            if (cancelled) {
                runCatching { outBuf.fill(0) }
                runCatching { errBuf.fill(0) }
            }
        }
    }

    fun cancelRunningCommand() {
        runCatching { activeChannel?.disconnect() }
    }

    fun disconnect() {
        closeInteractiveShell()
        runCatching { activeChannel?.disconnect() }
        runCatching { jschSession.disconnect() }
    }
}

object SshEngine {

    suspend fun connect(
        config: SshConnectConfig,
        hostKeyHandler: SshHostKeyHandler
    ): SshActiveSession = withContext(Dispatchers.IO) {
        val cleanHost = config.host.trim()
        val cleanUser = config.username.trim()
        require(cleanHost.isNotEmpty()) { "آدرس میزبان (Host یا IP) نمی‌تواند خالی باشد." }
        require(config.port in 1..65535) { "شماره پورت SSH باید بین ۱ تا ۶۵۵۳۵ باشد." }
        require(cleanUser.isNotEmpty()) { "نام کاربری SSH را وارد کنید." }

        val jsch = JSch()
        var session: Session? = null
        val keyBytes = if (config.authType == SshAuthType.PRIVATE_KEY) {
            val cleanKey = config.privateKeyPem.trim()
            require(cleanKey.isNotEmpty()) { "متن یا فایل کلید خصوصی SSH را وارد کنید." }
            cleanKey.toByteArray(Charsets.UTF_8)
        } else {
            null
        }
        val passphraseBytes = if (config.authType == SshAuthType.PRIVATE_KEY && config.keyPassphrase.isNotEmpty()) {
            config.keyPassphrase.toByteArray(Charsets.UTF_8)
        } else {
            null
        }

        try {
            if (keyBytes != null) {
                jsch.addIdentity("ssh_key", keyBytes, null, passphraseBytes)
            }

            jsch.hostKeyRepository = object : HostKeyRepository {
                override fun check(host: String, key: ByteArray): Int {
                    val saved = hostKeyHandler.lookupSavedHost(cleanHost, config.port)
                    val base64 = Base64.encodeToString(key, Base64.NO_WRAP)
                    val fingerprint = computeSha256Fingerprint(key)
                    val keyType = parseSshKeyType(key)

                    if (saved != null && saved.publicKeyBase64 == base64) {
                        hostKeyHandler.onHostVerified(cleanHost, config.port, keyType, fingerprint, base64)
                        return HostKeyRepository.OK
                    }

                    val challenge = SshHostKeyChallenge(
                        host = cleanHost,
                        port = config.port,
                        keyType = keyType,
                        fingerprintSha256 = fingerprint,
                        publicKeyBase64 = base64,
                        isChangedKey = saved != null,
                        previousFingerprintSha256 = saved?.fingerprintSha256,
                        previousKeyType = saved?.keyType
                    )

                    val approved = hostKeyHandler.requestUserApproval(challenge)
                    return if (approved) {
                        hostKeyHandler.onHostVerified(cleanHost, config.port, keyType, fingerprint, base64)
                        HostKeyRepository.OK
                    } else {
                        if (saved != null) HostKeyRepository.CHANGED else HostKeyRepository.NOT_INCLUDED
                    }
                }

                override fun add(hostkey: HostKey, ui: UserInfo?) = Unit
                override fun remove(host: String, type: String?) = Unit
                override fun remove(host: String, type: String?, key: ByteArray?) = Unit
                override fun getKnownHostsRepositoryID(): String = "it_toolkit_room_known_hosts"
                override fun getHostKey(): Array<HostKey> = emptyArray()
                override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
            }

            val created = jsch.getSession(cleanUser, cleanHost, config.port)
            session = created

            if (config.authType == SshAuthType.PASSWORD) {
                created.setPassword(config.password)
            }

            val props = Properties().apply {
                put("StrictHostKeyChecking", "yes")
                put(
                    "PreferredAuthentications",
                    if (config.authType == SshAuthType.PRIVATE_KEY) {
                        "publickey,keyboard-interactive,password"
                    } else {
                        "password,keyboard-interactive,publickey"
                    }
                )
                put("MaxAuthTries", "2")
            }
            created.setConfig(props)
            created.setDaemonThread(true)
            created.setServerAliveInterval(15_000)
            created.setServerAliveCountMax(3)
            created.userInfo = object : UserInfo {
                override fun getPassphrase(): String? = null
                override fun getPassword(): String? =
                    if (config.authType == SshAuthType.PASSWORD) config.password else null
                override fun promptPassword(message: String?): Boolean = false
                override fun promptPassphrase(message: String?): Boolean = false
                override fun promptYesNo(message: String?): Boolean = false
                override fun showMessage(message: String?) = Unit
            }

            created.connect(config.connectTimeoutMs)
            currentCoroutineContext().ensureActive()
            SshActiveSession(
                host = cleanHost,
                port = config.port,
                username = cleanUser,
                jschSession = created
            )
        } catch (ce: CancellationException) {
            runCatching { session?.disconnect() }
            throw ce
        } catch (e: Exception) {
            runCatching { session?.disconnect() }
            throw IllegalStateException(mapFriendlySshError(e))
        } finally {
            keyBytes?.fill(0)
            passphraseBytes?.fill(0)
        }
    }

    fun computeSha256Fingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        val encoded = Base64.encodeToString(digest, Base64.NO_WRAP).trimEnd('=')
        return "SHA256:$encoded"
    }

    fun parseSshKeyType(keyBytes: ByteArray): String {
        if (keyBytes.size < 8) return "ssh-key"
        return runCatching {
            val len = ByteBuffer.wrap(keyBytes, 0, 4).int
            if (len in 3..64 && 4 + len <= keyBytes.size) {
                String(keyBytes, 4, len, Charsets.US_ASCII)
            } else {
                "ssh-key"
            }
        }.getOrDefault("ssh-key")
    }

    /**
     * Maps JSch / network exceptions to safe, readable Persian messages.
     * Never exposes passwords, private keys, or passphrases.
     */
    fun mapFriendlySshError(error: Throwable): String {
        if (error is IllegalArgumentException && !error.message.isNullOrBlank()) {
            return error.message!!
        }
        val msg = error.message.orEmpty().lowercase()
        val cause = error.cause

        return when {
            error is UnknownHostException || cause is UnknownHostException ->
                "آدرس سرور قابل شناسایی (DNS) نیست. اتصال اینترنت یا نام هاست را بررسی کنید."
            error is SocketTimeoutException || cause is SocketTimeoutException || msg.contains("timeout") ->
                "مهلت اتصال به سرور SSH به پایان رسید. دسترسی شبکه یا فایروال پورت را بررسی کنید."
            error is NoRouteToHostException || cause is NoRouteToHostException ->
                "مسیری به سرور مقصد یافت نشد (Network Unreachable)."
            error is ConnectException || cause is ConnectException || msg.contains("connection refused") ->
                "اتصال توسط سرور رد شد (Connection Refused). سرویس SSH یا شماره پورت را بررسی کنید."
            msg.contains("reject hostkey") || msg.contains("unknownhostkey") || msg.contains("hostkey has been changed") ->
                "اتصال به‌دلیل تایید نشدن یا تغییر کلید امنیتی میزبان (Host Key) متوقف شد."
            msg.contains("auth fail") || msg.contains("auth cancel") ->
                "احراز هویت ناموفق بود. نام کاربری، رمز عبور یا کلید خصوصی/Passphrase را بررسی کنید."
            msg.contains("invalid privatekey") || msg.contains("decryption failed") ->
                "فرمت کلید خصوصی نامعتبر است یا Passphrase آن اشتباه است."
            error is JSchException && msg.contains("socket") ->
                "خطای شبکه هنگام برقراری ارتباط با سرور SSH رخ داد."
            else ->
                "برقراری اتصال SSH ناموفق بود. تنظیمات سرور و اتصال شبکه را بررسی کنید."
        }
    }

    /**
     * Helper to redact anything resembling a credential block from accidental display.
     */
    fun redactSensitiveText(input: String): String {
        val out = ByteArrayOutputStream()
        val cleaned = input.replace(Regex("-----BEGIN [A-Z0-9 ]+-----[\\s\\S]*?-----END [A-Z0-9 ]+-----"), "[کلید خصوصی پنهان شد]")
        out.write(cleaned.toByteArray(Charsets.UTF_8))
        return out.toString("UTF-8")
    }
}

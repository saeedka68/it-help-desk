package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RemoteProtocol
import com.example.data.RemoteRepository
import com.example.data.SshAuthType
import com.example.data.local.AppDatabase
import com.example.data.local.RemoteProfileEntity
import com.example.data.local.SshKnownHostEntity
import com.example.data.network.RdpHelper
import com.example.data.network.RdpLaunchConfig
import com.example.data.network.RdpLaunchOutcome
import com.example.data.network.RdpPortCheckResult
import com.example.data.network.SavedSshHostKey
import com.example.data.network.SshActiveSession
import com.example.data.network.SshConnectConfig
import com.example.data.network.SshEngine
import com.example.data.network.SshHostKeyChallenge
import com.example.data.network.SshHostKeyHandler
import com.example.data.network.SshPromptKind
import com.example.data.network.SshTerminalBuffer
import com.example.data.network.SshTerminalLineKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RemoteTab {
    SSH,
    RDP
}

enum class SshConsoleWindowMode {
    COMPACT,
    STANDARD,
    MAXIMIZED
}

const val SSH_CONSOLE_MIN_HEIGHT_DP = 150f
const val SSH_CONSOLE_DEFAULT_HEIGHT_DP = 250f
const val SSH_CONSOLE_MAX_HEIGHT_DP = 540f

fun clampSshConsoleHeightDp(heightDp: Float): Float =
    heightDp.coerceIn(SSH_CONSOLE_MIN_HEIGHT_DP, SSH_CONSOLE_MAX_HEIGHT_DP)

enum class SshConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    AWAITING_HOST_KEY,
    CONNECTED
}

enum class TerminalLineKind {
    INFO,
    COMMAND,
    STDOUT,
    STDERR,
    ERROR
}

data class SshTerminalEntry(
    val text: String,
    val kind: TerminalLineKind,
    val timestamp: Long = System.currentTimeMillis(),
    val id: Long = 0L
)

data class RdpResolutionPreset(
    val label: String,
    val width: Int,
    val height: Int
) {
    companion object {
        val presets = listOf(
            RdpResolutionPreset("Full HD (1920×1080)", 1920, 1080),
            RdpResolutionPreset("HD+ (1600×900)", 1600, 900),
            RdpResolutionPreset("HD (1280×720)", 1280, 720),
            RdpResolutionPreset("XGA (1024×768)", 1024, 768)
        )
    }
}

data class RemoteUiState(
    val selectedTab: RemoteTab = RemoteTab.SSH,
    val sshProfiles: List<RemoteProfileEntity> = emptyList(),
    val rdpProfiles: List<RemoteProfileEntity> = emptyList(),
    val knownHosts: List<SshKnownHostEntity> = emptyList(),

    // SSH Form
    val sshSelectedProfileId: String? = null,
    val sshTitle: String = "",
    val sshHost: String = "",
    val sshPort: String = "22",
    val sshUsername: String = "",
    val sshAuthType: SshAuthType = SshAuthType.PASSWORD,
    val sshPassword: String = "",
    val sshPrivateKey: String = "",
    val sshKeyPassphrase: String = "",
    val sshSaveSecret: Boolean = false,
    val sshNotes: String = "",

    // SSH Session & Interactive Terminal
    val sshStatus: SshConnectionStatus = SshConnectionStatus.DISCONNECTED,
    val sshConnectedLabel: String = "",
    val sshCommandInput: String = "",
    val sshIsRunningCommand: Boolean = false,
    val sshShellActive: Boolean = false,
    val sshShellExited: Boolean = false,
    val sshPromptKind: SshPromptKind = SshPromptKind.NONE,
    val sshPromptHint: String? = null,
    val sshSecretInputMode: Boolean = false,
    val sshAutoScroll: Boolean = true,
    val sshConsoleWindowMode: SshConsoleWindowMode = SshConsoleWindowMode.STANDARD,
    val sshConsoleHeightDp: Float = SSH_CONSOLE_DEFAULT_HEIGHT_DP,
    val sshRecentCommands: List<String> = emptyList(),
    val sshTerminalEntries: List<SshTerminalEntry> = emptyList(),
    val sshStatusMessage: String? = null,
    val sshErrorMessage: String? = null,
    val pendingHostKeyChallenge: SshHostKeyChallenge? = null,

    // RDP Form & Status
    val rdpSelectedProfileId: String? = null,
    val rdpTitle: String = "",
    val rdpHost: String = "",
    val rdpPort: String = "3389",
    val rdpUsername: String = "",
    val rdpDomain: String = "",
    val rdpPassword: String = "",
    val rdpSaveSecret: Boolean = false,
    val rdpFullscreen: Boolean = true,
    val rdpWidth: Int = 1920,
    val rdpHeight: Int = 1080,
    val rdpNotes: String = "",
    val rdpIsCheckingPort: Boolean = false,
    val rdpPortCheckResult: RdpPortCheckResult? = null,
    val rdpStatusMessage: String? = null,
    val rdpErrorMessage: String? = null,
    val rdpNoClientInfo: RdpLaunchOutcome.NoClientInstalled? = null
) {
    val fullTerminalText: String
        get() {
            val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
            return sshTerminalEntries.joinToString("\n") { entry ->
                val time = fmt.format(Date(entry.timestamp))
                when (entry.kind) {
                    TerminalLineKind.COMMAND -> "[$time] $ ${entry.text}"
                    TerminalLineKind.STDERR -> "[$time] [stderr] ${entry.text}"
                    TerminalLineKind.ERROR -> "[$time] [خطا] ${entry.text}"
                    TerminalLineKind.INFO -> "[$time] [اطلاع] ${entry.text}"
                    TerminalLineKind.STDOUT -> entry.text
                }
            }
        }
}

private sealed interface TerminalStreamEvent {
    data class RawBytes(
        val bytes: ByteArray,
        val kind: SshTerminalLineKind = SshTerminalLineKind.STDOUT
    ) : TerminalStreamEvent

    data class SystemLine(
        val text: String,
        val kind: SshTerminalLineKind
    ) : TerminalStreamEvent

    data object Clear : TerminalStreamEvent
}

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).commandDao()
    private val repository = RemoteRepository(dao)

    private val localState = MutableStateFlow(RemoteUiState())

    val uiState: StateFlow<RemoteUiState> = combine(
        localState,
        repository.allProfiles,
        repository.allKnownHosts
    ) { state, profiles, knownHosts ->
        state.copy(
            sshProfiles = profiles.filter { it.protocol == RemoteProtocol.SSH.raw },
            rdpProfiles = profiles.filter { it.protocol == RemoteProtocol.RDP.raw },
            knownHosts = knownHosts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RemoteUiState()
    )

    private var activeSshSession: SshActiveSession? = null
    private var sshConnectJob: Job? = null
    private var sshShellJob: Job? = null
    private var sshCommandJob: Job? = null
    private var hostKeyApprovalDeferred: CompletableDeferred<Boolean>? = null
    private var rdpPortCheckJob: Job? = null

    private val terminalBuffer = SshTerminalBuffer(maxLines = 500, maxLineLength = 2000)
    private val terminalChannel = Channel<TerminalStreamEvent>(
        capacity = 512,
        onBufferOverflow = BufferOverflow.SUSPEND
    )
    private var terminalConsumerJob: Job? = null

    init {
        startTerminalConsumer()
    }

    private fun startTerminalConsumer() {
        terminalConsumerJob?.cancel()
        terminalConsumerJob = viewModelScope.launch(Dispatchers.Default) {
            var pendingFlush = false
            var batchStartNs = 0L
            while (isActive) {
                val event = if (!pendingFlush) {
                    terminalChannel.receive()
                } else {
                    val elapsedMs = (System.nanoTime() - batchStartNs) / 1_000_000L
                    val remainingMs = (28L - elapsedMs).coerceAtLeast(1L)
                    withTimeoutOrNull(remainingMs) { terminalChannel.receive() }
                }

                if (event == null) {
                    flushTerminalBufferToState()
                    pendingFlush = false
                } else {
                    if (!pendingFlush) {
                        batchStartNs = System.nanoTime()
                    }
                    applyTerminalEvent(event)
                    var drained = 0
                    while (drained < 64 && (System.nanoTime() - batchStartNs) < 28_000_000L) {
                        val next = terminalChannel.tryReceive().getOrNull() ?: break
                        applyTerminalEvent(next)
                        drained++
                    }
                    val forceImmediate = event is TerminalStreamEvent.SystemLine ||
                        event is TerminalStreamEvent.Clear ||
                        (System.nanoTime() - batchStartNs) >= 28_000_000L
                    if (forceImmediate) {
                        flushTerminalBufferToState()
                        pendingFlush = false
                    } else {
                        pendingFlush = true
                    }
                }
            }
        }
    }

    private fun applyTerminalEvent(event: TerminalStreamEvent) {
        when (event) {
            is TerminalStreamEvent.RawBytes -> {
                terminalBuffer.appendBytes(event.bytes, event.bytes.size, event.kind)
            }
            is TerminalStreamEvent.SystemLine -> {
                terminalBuffer.appendSystemLine(event.text, event.kind)
            }
            TerminalStreamEvent.Clear -> {
                terminalBuffer.clear()
            }
        }
    }

    private fun flushTerminalBufferToState() {
        val rawLines = terminalBuffer.snapshot()
        val entries = rawLines.map { line ->
            val safeText = if (line.text.contains("PRIVATE KEY")) {
                SshEngine.redactSensitiveText(line.text)
            } else {
                line.text
            }
            SshTerminalEntry(
                text = safeText,
                kind = when (line.kind) {
                    SshTerminalLineKind.INFO -> TerminalLineKind.INFO
                    SshTerminalLineKind.COMMAND -> TerminalLineKind.COMMAND
                    SshTerminalLineKind.STDOUT -> TerminalLineKind.STDOUT
                    SshTerminalLineKind.STDERR -> TerminalLineKind.STDERR
                    SshTerminalLineKind.ERROR -> TerminalLineKind.ERROR
                },
                timestamp = line.timestamp,
                id = line.id
            )
        }
        val promptState = terminalBuffer.detectPromptState()
        localState.update { state ->
            val nextSecretMode = when {
                promptState.kind == SshPromptKind.PASSWORD -> true
                state.sshPromptKind == SshPromptKind.PASSWORD && promptState.kind != SshPromptKind.PASSWORD -> false
                else -> state.sshSecretInputMode
            }
            state.copy(
                sshTerminalEntries = entries,
                sshPromptKind = promptState.kind,
                sshPromptHint = promptState.promptLine.takeIf { it.isNotBlank() },
                sshSecretInputMode = nextSecretMode
            )
        }
    }

    fun selectTab(tab: RemoteTab) {
        localState.update { it.copy(selectedTab = tab) }
    }

    // --- SSH Form Updates ---
    fun updateSshTitle(v: String) = localState.update { it.copy(sshTitle = v) }
    fun updateSshHost(v: String) = localState.update { it.copy(sshHost = v, sshErrorMessage = null) }
    fun updateSshPort(v: String) {
        if (v.length <= 5 && v.all { it.isDigit() }) {
            localState.update { it.copy(sshPort = v, sshErrorMessage = null) }
        }
    }
    fun updateSshUsername(v: String) = localState.update { it.copy(sshUsername = v, sshErrorMessage = null) }
    fun selectSshAuthType(type: SshAuthType) = localState.update { it.copy(sshAuthType = type, sshErrorMessage = null) }
    fun updateSshPassword(v: String) = localState.update { it.copy(sshPassword = v, sshErrorMessage = null) }
    fun updateSshPrivateKey(v: String) = localState.update { it.copy(sshPrivateKey = v, sshErrorMessage = null) }
    fun updateSshKeyPassphrase(v: String) = localState.update { it.copy(sshKeyPassphrase = v, sshErrorMessage = null) }
    fun toggleSshSaveSecret(save: Boolean) = localState.update { it.copy(sshSaveSecret = save) }
    fun updateSshNotes(v: String) = localState.update { it.copy(sshNotes = v) }
    fun updateSshCommandInput(v: String) = localState.update { it.copy(sshCommandInput = v, sshErrorMessage = null) }

    fun newSshProfileForm() {
        localState.update {
            it.copy(
                sshSelectedProfileId = null,
                sshTitle = "",
                sshHost = "",
                sshPort = "22",
                sshUsername = "",
                sshAuthType = SshAuthType.PASSWORD,
                sshPassword = "",
                sshPrivateKey = "",
                sshKeyPassphrase = "",
                sshSaveSecret = false,
                sshNotes = "",
                sshErrorMessage = null,
                sshStatusMessage = null
            )
        }
    }

    fun loadSshProfile(profile: RemoteProfileEntity) {
        val secrets = repository.decryptSecrets(profile).getOrElse { err ->
            localState.update {
                it.copy(sshErrorMessage = err.localizedMessage ?: "خطا در بازیابی اطلاعات رمزنگاری‌شده پروفایل.")
            }
            return
        }
        val auth = if (profile.authType == SshAuthType.PRIVATE_KEY.raw) {
            SshAuthType.PRIVATE_KEY
        } else {
            SshAuthType.PASSWORD
        }
        localState.update {
            it.copy(
                sshSelectedProfileId = profile.id,
                sshTitle = profile.title,
                sshHost = profile.host,
                sshPort = profile.port.toString(),
                sshUsername = profile.username,
                sshAuthType = auth,
                sshPassword = secrets.password,
                sshPrivateKey = secrets.privateKey,
                sshKeyPassphrase = secrets.keyPassphrase,
                sshSaveSecret = profile.saveSecret,
                sshNotes = profile.notes,
                sshErrorMessage = null,
                sshStatusMessage = "پروفایل «${profile.title}» بارگذاری شد."
            )
        }
    }

    fun saveCurrentSshProfile(onSaved: (String) -> Unit = {}) {
        val state = localState.value
        val port = state.sshPort.toIntOrNull()
        if (port == null || port !in 1..65535) {
            localState.update { it.copy(sshErrorMessage = "شماره پورت SSH باید بین ۱ تا ۶۵۵۳۵ باشد.") }
            return
        }
        viewModelScope.launch {
            val result = repository.saveProfile(
                existingId = state.sshSelectedProfileId,
                protocol = RemoteProtocol.SSH,
                title = state.sshTitle,
                host = state.sshHost,
                port = port,
                username = state.sshUsername,
                domain = "",
                authType = state.sshAuthType,
                saveSecret = state.sshSaveSecret,
                plainPassword = state.sshPassword,
                plainPrivateKey = state.sshPrivateKey,
                plainKeyPassphrase = state.sshKeyPassphrase,
                rdpFullscreen = true,
                rdpWidth = 1920,
                rdpHeight = 1080,
                notes = state.sshNotes
            )
            result.onSuccess { saved ->
                localState.update {
                    it.copy(
                        sshSelectedProfileId = saved.id,
                        sshTitle = saved.title,
                        sshErrorMessage = null,
                        sshStatusMessage = if (saved.saveSecret) {
                            "پروفایل «${saved.title}» با رمزنگاری Keystore ذخیره شد."
                        } else {
                            "پروفایل «${saved.title}» (بدون ذخیره رمز/کلید) ذخیره شد."
                        }
                    )
                }
                onSaved(localState.value.sshStatusMessage.orEmpty())
            }.onFailure { err ->
                localState.update {
                    it.copy(sshErrorMessage = err.localizedMessage ?: "خطا در ذخیره پروفایل SSH.")
                }
            }
        }
    }

    fun importPrivateKeyFromUri(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val input = resolver.openInputStream(uri)
                        ?: throw IllegalStateException("فایل کلید قابل خواندن نیست.")
                    input.use { stream ->
                        val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                        if (text.length > 65_536) {
                            throw IllegalArgumentException("حجم فایل کلید بیش از حد مجاز است.")
                        }
                        if (!text.contains("PRIVATE KEY")) {
                            throw IllegalArgumentException("فایل انتخاب‌شده کلید خصوصی معتبر (PEM / OpenSSH) نیست.")
                        }
                        text.trim()
                    }
                }
            }
            readResult.onSuccess { pem ->
                localState.update {
                    it.copy(
                        sshAuthType = SshAuthType.PRIVATE_KEY,
                        sshPrivateKey = pem,
                        sshErrorMessage = null
                    )
                }
                onResult("کلید خصوصی با موفقیت بارگذاری شد.")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "خطا در خواندن فایل کلید خصوصی."
                localState.update { it.copy(sshErrorMessage = msg) }
                onResult(msg)
            }
        }
    }

    // --- SSH Connect / Host Key / Execute / Disconnect ---
    fun connectSsh() {
        val state = localState.value
        val host = state.sshHost.trim()
        val username = state.sshUsername.trim()
        val port = state.sshPort.toIntOrNull()

        if (host.isEmpty()) {
            localState.update { it.copy(sshErrorMessage = "آدرس میزبان (Host یا IP) را وارد کنید.") }
            return
        }
        if (port == null || port !in 1..65535) {
            localState.update { it.copy(sshErrorMessage = "شماره پورت SSH باید بین ۱ تا ۶۵۵۳۵ باشد.") }
            return
        }
        if (username.isEmpty()) {
            localState.update { it.copy(sshErrorMessage = "نام کاربری SSH را وارد کنید.") }
            return
        }
        if (state.sshAuthType == SshAuthType.PASSWORD && state.sshPassword.isEmpty()) {
            localState.update { it.copy(sshErrorMessage = "رمز عبور SSH را وارد کنید.") }
            return
        }
        if (state.sshAuthType == SshAuthType.PRIVATE_KEY && state.sshPrivateKey.isBlank()) {
            localState.update { it.copy(sshErrorMessage = "متن یا فایل کلید خصوصی SSH را وارد کنید.") }
            return
        }

        // Disconnect any previous session cleanly
        disconnectSsh(silent = true)

        sshConnectJob = viewModelScope.launch {
            localState.update {
                it.copy(
                    sshStatus = SshConnectionStatus.CONNECTING,
                    sshErrorMessage = null,
                    sshStatusMessage = "در حال برقراری ارتباط با $username@$host:$port ...",
                    pendingHostKeyChallenge = null
                )
            }
            appendTerminal(
                "در حال اتصال SSH به $username@$host:$port ...",
                TerminalLineKind.INFO
            )

            val handler = object : SshHostKeyHandler {
                override fun lookupSavedHost(host: String, port: Int): SavedSshHostKey? {
                    val saved = runBlocking { repository.getKnownHost(host, port) } ?: return null
                    return SavedSshHostKey(
                        keyType = saved.keyType,
                        fingerprintSha256 = saved.fingerprintSha256,
                        publicKeyBase64 = saved.publicKeyBase64
                    )
                }

                override fun requestUserApproval(challenge: SshHostKeyChallenge): Boolean {
                    val deferred = CompletableDeferred<Boolean>()
                    hostKeyApprovalDeferred = deferred
                    localState.update {
                        it.copy(
                            sshStatus = SshConnectionStatus.AWAITING_HOST_KEY,
                            pendingHostKeyChallenge = challenge,
                            sshStatusMessage = if (challenge.isChangedKey) {
                                "هشدار امنیتی: کلید میزبان تغییر کرده است! منتظر تایید کاربر..."
                            } else {
                                "اتصال اول به میزبان: در انتظار تایید اثر انگشت کلید سرور..."
                            }
                        )
                    }
                    return try {
                        runBlocking { deferred.await() }
                    } catch (_: Exception) {
                        false
                    } finally {
                        hostKeyApprovalDeferred = null
                        localState.update { it.copy(pendingHostKeyChallenge = null) }
                    }
                }

                override fun onHostVerified(
                    host: String,
                    port: Int,
                    keyType: String,
                    fingerprintSha256: String,
                    publicKeyBase64: String
                ) {
                    runBlocking {
                        repository.trustHostKey(
                            host = host,
                            port = port,
                            keyType = keyType,
                            fingerprintSha256 = fingerprintSha256,
                            publicKeyBase64 = publicKeyBase64
                        )
                    }
                }
            }

            try {
                val session = SshEngine.connect(
                    config = SshConnectConfig(
                        host = host,
                        port = port,
                        username = username,
                        authType = state.sshAuthType,
                        password = state.sshPassword,
                        privateKeyPem = state.sshPrivateKey,
                        keyPassphrase = state.sshKeyPassphrase
                    ),
                    hostKeyHandler = handler
                )
                activeSshSession = session
                state.sshSelectedProfileId?.let { repository.markConnected(it) }
                localState.update {
                    it.copy(
                        sshStatus = SshConnectionStatus.CONNECTED,
                        sshConnectedLabel = "${session.username}@${session.host}:${session.port}",
                        sshShellExited = false,
                        sshPromptKind = SshPromptKind.NONE,
                        sshPromptHint = null,
                        sshSecretInputMode = false,
                        sshErrorMessage = null,
                        sshStatusMessage = "اتصال امن SSH برقرار شد (پوسته تعاملی فعال)."
                    )
                }
                appendTerminal(
                    "اتصال به ${session.username}@${session.host}:${session.port} برقرار شد (Host Key تایید شده).",
                    TerminalLineKind.INFO
                )
                startInteractiveShellInternal(session)
            } catch (ce: CancellationException) {
                localState.update {
                    it.copy(
                        sshStatus = SshConnectionStatus.DISCONNECTED,
                        sshConnectedLabel = "",
                        sshShellActive = false,
                        sshShellExited = false,
                        sshStatusMessage = "اتصال SSH توسط کاربر لغو شد."
                    )
                }
                appendTerminal("فرآیند اتصال SSH لغو شد.", TerminalLineKind.INFO)
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: SshEngine.mapFriendlySshError(e)
                localState.update {
                    it.copy(
                        sshStatus = SshConnectionStatus.DISCONNECTED,
                        sshConnectedLabel = "",
                        sshShellActive = false,
                        sshShellExited = false,
                        sshErrorMessage = msg,
                        sshStatusMessage = null
                    )
                }
                appendTerminal(msg, TerminalLineKind.ERROR)
            }
        }
    }

    private fun startInteractiveShellInternal(session: SshActiveSession) {
        sshShellJob?.cancel()
        sshShellJob = viewModelScope.launch(Dispatchers.IO) {
            localState.update {
                it.copy(
                    sshShellActive = true,
                    sshShellExited = false,
                    sshPromptKind = SshPromptKind.NONE,
                    sshPromptHint = null
                )
            }
            try {
                session.runInteractiveShell(
                    onOutputBytes = { buf, len ->
                        terminalChannel.send(TerminalStreamEvent.RawBytes(buf.copyOf(len)))
                    },
                    onShellClosed = { exitStatus ->
                        val stillConnected = session.isConnected && activeSshSession === session
                        localState.update {
                            it.copy(
                                sshShellActive = false,
                                sshShellExited = stillConnected,
                                sshPromptKind = SshPromptKind.NONE,
                                sshPromptHint = null,
                                sshSecretInputMode = false,
                                sshStatus = if (stillConnected) SshConnectionStatus.CONNECTED else SshConnectionStatus.DISCONNECTED,
                                sshConnectedLabel = if (stillConnected) it.sshConnectedLabel else ""
                            )
                        }
                        if (stillConnected) {
                            appendTerminal(
                                "پوسته تعاملی بسته شد (کد خروج: $exitStatus). برای ادامه «شروع مجدد Shell» را بزنید.",
                                TerminalLineKind.INFO
                            )
                        } else if (activeSshSession === session) {
                            activeSshSession = null
                            appendTerminal("ارتباط نشست SSH توسط سرور بسته شد.", TerminalLineKind.INFO)
                        }
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val stillConnected = session.isConnected && activeSshSession === session
                localState.update {
                    it.copy(
                        sshShellActive = false,
                        sshShellExited = stillConnected,
                        sshPromptKind = SshPromptKind.NONE,
                        sshPromptHint = null,
                        sshSecretInputMode = false,
                        sshStatus = if (stillConnected) SshConnectionStatus.CONNECTED else SshConnectionStatus.DISCONNECTED,
                        sshConnectedLabel = if (stillConnected) it.sshConnectedLabel else ""
                    )
                }
                if (stillConnected) {
                    appendTerminal(
                        "پوسته تعاملی باز نشد؛ می‌توانید دستورات را در حالت تک‌دستور اجرا کنید.",
                        TerminalLineKind.INFO
                    )
                } else {
                    val msg = SshEngine.mapFriendlySshError(e)
                    localState.update { it.copy(sshErrorMessage = msg) }
                    appendTerminal(msg, TerminalLineKind.ERROR)
                }
            }
        }
    }

    fun restartSshShell() {
        val session = activeSshSession
        if (session == null || !session.isConnected) {
            localState.update {
                it.copy(
                    sshStatus = SshConnectionStatus.DISCONNECTED,
                    sshShellActive = false,
                    sshErrorMessage = "نشست SSH متصل نیست. ابتدا به سرور متصل شوید."
                )
            }
            return
        }
        appendTerminal("در حال باز کردن مجدد پوسته تعاملی...", TerminalLineKind.INFO)
        startInteractiveShellInternal(session)
    }

    fun toggleSshSecretInputMode() {
        localState.update { it.copy(sshSecretInputMode = !it.sshSecretInputMode, sshErrorMessage = null) }
    }

    fun toggleSshAutoScroll(enabled: Boolean) {
        localState.update { it.copy(sshAutoScroll = enabled) }
    }

    fun fillCommandFromRecent(cmd: String) {
        localState.update { it.copy(sshCommandInput = cmd, sshErrorMessage = null) }
    }

    fun respondToHostKeyChallenge(trust: Boolean) {
        val deferred = hostKeyApprovalDeferred
        localState.update {
            it.copy(
                pendingHostKeyChallenge = null,
                sshStatus = if (trust) SshConnectionStatus.CONNECTING else SshConnectionStatus.DISCONNECTED
            )
        }
        deferred?.complete(trust)
    }

    fun executeSshCommand(overrideCommand: String? = null) {
        val session = activeSshSession
        if (session == null || !session.isConnected) {
            localState.update {
                it.copy(
                    sshStatus = SshConnectionStatus.DISCONNECTED,
                    sshConnectedLabel = "",
                    sshShellActive = false,
                    sshErrorMessage = "نشست SSH فعال نیست. ابتدا دکمه «اتصال» را بزنید."
                )
            }
            return
        }

        val state = localState.value
        val rawInput = overrideCommand ?: state.sshCommandInput
        val isSecret = state.sshSecretInputMode || state.sshPromptKind == SshPromptKind.PASSWORD

        if (session.isShellConnected) {
            if (isSecret) {
                localState.update {
                    it.copy(
                        sshCommandInput = "",
                        sshSecretInputMode = false,
                        sshPromptKind = SshPromptKind.NONE,
                        sshPromptHint = null,
                        sshErrorMessage = null
                    )
                }
                appendTerminal("•••••••• (ورودی امن ارسال شد)", TerminalLineKind.INFO)
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { session.sendShellLine(rawInput) }.onFailure { err ->
                        val msg = err.localizedMessage ?: "خطا در ارسال ورودی امن به پوسته."
                        localState.update { it.copy(sshErrorMessage = msg) }
                        appendTerminal(msg, TerminalLineKind.ERROR)
                    }
                }
                return
            }

            val cmd = rawInput.trim()
            if (cmd.isEmpty()) {
                if (state.sshPromptKind == SshPromptKind.CONFIRMATION) {
                    sendSshQuickInput("", sensitive = false)
                } else {
                    localState.update { it.copy(sshErrorMessage = "متن دستور را وارد کنید یا از دکمه Enter ↵ استفاده کنید.") }
                }
                return
            }

            localState.update { current ->
                current.copy(
                    sshCommandInput = "",
                    sshRecentCommands = (listOf(cmd) + current.sshRecentCommands.filterNot { it == cmd }).take(10),
                    sshPromptKind = SshPromptKind.NONE,
                    sshPromptHint = null,
                    sshErrorMessage = null
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { session.sendShellLine(cmd) }.onFailure { err ->
                    val msg = err.localizedMessage ?: "خطا در ارسال دستور به پوسته SSH."
                    localState.update { it.copy(sshErrorMessage = msg) }
                    appendTerminal(msg, TerminalLineKind.ERROR)
                }
            }
            return
        }

        // Fallback: non-shell exec mode (with PTY enabled)
        val cmd = rawInput.trim()
        if (cmd.isEmpty()) {
            localState.update { it.copy(sshErrorMessage = "متن دستور را برای اجرا وارد کنید.") }
            return
        }
        if (state.sshIsRunningCommand) {
            localState.update { it.copy(sshErrorMessage = "یک دستور در حال اجراست. ابتدا صبر کنید یا آن را متوقف نمایید.") }
            return
        }

        sshCommandJob = viewModelScope.launch {
            localState.update { current ->
                current.copy(
                    sshIsRunningCommand = true,
                    sshCommandInput = "",
                    sshRecentCommands = (listOf(cmd) + current.sshRecentCommands.filterNot { it == cmd }).take(10),
                    sshErrorMessage = null
                )
            }
            appendTerminal(cmd, TerminalLineKind.COMMAND)

            try {
                val result = session.executeCommand(cmd, usePty = true) { chunk, isErr ->
                    val bytes = chunk.toByteArray(Charsets.UTF_8)
                    terminalChannel.send(
                        TerminalStreamEvent.RawBytes(
                            bytes = bytes,
                            kind = if (isErr) SshTerminalLineKind.STDERR else SshTerminalLineKind.STDOUT
                        )
                    )
                }
                appendTerminal("کد خروج (Exit Code): ${result.exitCode}", TerminalLineKind.INFO)
                localState.update {
                    it.copy(
                        sshIsRunningCommand = false,
                        sshStatus = if (session.isConnected) SshConnectionStatus.CONNECTED else SshConnectionStatus.DISCONNECTED
                    )
                }
            } catch (ce: CancellationException) {
                appendTerminal("اجرای دستور توسط کاربر متوقف شد.", TerminalLineKind.INFO)
                localState.update { it.copy(sshIsRunningCommand = false) }
                throw ce
            } catch (e: Exception) {
                val msg = SshEngine.mapFriendlySshError(e)
                appendTerminal(msg, TerminalLineKind.ERROR)
                localState.update {
                    it.copy(
                        sshIsRunningCommand = false,
                        sshErrorMessage = msg,
                        sshStatus = if (session.isConnected) SshConnectionStatus.CONNECTED else SshConnectionStatus.DISCONNECTED
                    )
                }
            }
        }
    }

    fun sendSshQuickInput(input: String, sensitive: Boolean = false) {
        val session = activeSshSession
        if (session == null || !session.isConnected || !session.isShellConnected) {
            localState.update { it.copy(sshErrorMessage = "پوسته تعاملی SSH فعال نیست.") }
            return
        }
        localState.update {
            it.copy(
                sshPromptKind = SshPromptKind.NONE,
                sshPromptHint = null,
                sshSecretInputMode = false,
                sshErrorMessage = null
            )
        }
        if (sensitive) {
            appendTerminal("•••••••• (ورودی امن ارسال شد)", TerminalLineKind.INFO)
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { session.sendShellLine(input) }.onFailure { err ->
                val msg = err.localizedMessage ?: "خطا در ارسال ورودی به پوسته."
                localState.update { it.copy(sshErrorMessage = msg) }
                appendTerminal(msg, TerminalLineKind.ERROR)
            }
        }
    }

    fun sendSshControlC() {
        val session = activeSshSession
        if (session != null && session.isConnected && session.isShellConnected) {
            localState.update {
                it.copy(
                    sshPromptKind = SshPromptKind.NONE,
                    sshPromptHint = null,
                    sshSecretInputMode = false,
                    sshErrorMessage = null
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { session.sendControlChar(0x03.toByte()) }.onFailure { err ->
                    val msg = err.localizedMessage ?: "خطا در ارسال سیگنال توقف (Ctrl+C)."
                    localState.update { it.copy(sshErrorMessage = msg) }
                }
            }
            appendTerminal("^C (سیگنال توقف ارسال شد)", TerminalLineKind.INFO)
        } else {
            cancelRunningSshCommand()
        }
    }

    fun cancelRunningSshCommand() {
        val session = activeSshSession
        if (session?.isShellConnected == true) {
            sendSshControlC()
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                session?.cancelRunningCommand()
            }
            sshCommandJob?.cancel()
            localState.update { it.copy(sshIsRunningCommand = false) }
        }
    }

    fun disconnectSsh(silent: Boolean = false) {
        hostKeyApprovalDeferred?.complete(false)
        hostKeyApprovalDeferred = null
        sshConnectJob?.cancel()
        sshConnectJob = null
        sshShellJob?.cancel()
        sshShellJob = null
        sshCommandJob?.cancel()
        sshCommandJob = null
        val old = activeSshSession
        activeSshSession = null
        viewModelScope.launch(Dispatchers.IO) {
            old?.disconnect()
        }
        localState.update {
            it.copy(
                sshStatus = SshConnectionStatus.DISCONNECTED,
                sshConnectedLabel = "",
                sshIsRunningCommand = false,
                sshShellActive = false,
                sshShellExited = false,
                sshPromptKind = SshPromptKind.NONE,
                sshPromptHint = null,
                sshSecretInputMode = false,
                pendingHostKeyChallenge = null,
                sshStatusMessage = if (silent) it.sshStatusMessage else "اتصال SSH قطع شد."
            )
        }
        if (!silent && old != null) {
            appendTerminal("نشست SSH قطع شد.", TerminalLineKind.INFO)
        }
    }

    fun clearSshOutput() {
        localState.update {
            it.copy(
                sshTerminalEntries = emptyList(),
                sshPromptKind = SshPromptKind.NONE,
                sshPromptHint = null,
                sshErrorMessage = null
            )
        }
        terminalChannel.trySend(TerminalStreamEvent.Clear)
    }

    fun setSshConsoleWindowMode(mode: SshConsoleWindowMode) {
        localState.update { it.copy(sshConsoleWindowMode = mode) }
    }

    fun updateSshConsoleHeightDp(heightDp: Float) {
        val clamped = clampSshConsoleHeightDp(heightDp)
        localState.update { it.copy(sshConsoleHeightDp = clamped) }
    }

    fun adjustSshConsoleHeightByDelta(deltaDp: Float) {
        localState.update { state ->
            state.copy(sshConsoleHeightDp = clampSshConsoleHeightDp(state.sshConsoleHeightDp + deltaDp))
        }
    }

    fun injectCatalogCommand(commandText: String, runImmediately: Boolean = false) {
        localState.update {
            it.copy(
                selectedTab = RemoteTab.SSH,
                sshCommandInput = commandText,
                sshErrorMessage = null
            )
        }
        if (runImmediately && activeSshSession?.isConnected == true) {
            executeSshCommand(commandText)
        }
    }

    private fun appendTerminal(text: String, kind: TerminalLineKind) {
        val mappedKind = when (kind) {
            TerminalLineKind.INFO -> SshTerminalLineKind.INFO
            TerminalLineKind.COMMAND -> SshTerminalLineKind.COMMAND
            TerminalLineKind.STDOUT -> SshTerminalLineKind.STDOUT
            TerminalLineKind.STDERR -> SshTerminalLineKind.STDERR
            TerminalLineKind.ERROR -> SshTerminalLineKind.ERROR
        }
        terminalChannel.trySend(TerminalStreamEvent.SystemLine(text, mappedKind))
    }

    // --- Known Hosts Management ---
    fun revokeKnownHost(hostPortKey: String) {
        viewModelScope.launch {
            repository.removeKnownHost(hostPortKey)
        }
    }

    fun clearAllKnownHosts() {
        viewModelScope.launch {
            repository.clearAllKnownHosts()
        }
    }

    // --- RDP Form Updates & Actions ---
    fun updateRdpTitle(v: String) = localState.update { it.copy(rdpTitle = v) }
    fun updateRdpHost(v: String) = localState.update { it.copy(rdpHost = v, rdpErrorMessage = null, rdpPortCheckResult = null) }
    fun updateRdpPort(v: String) {
        if (v.length <= 5 && v.all { it.isDigit() }) {
            localState.update { it.copy(rdpPort = v, rdpErrorMessage = null, rdpPortCheckResult = null) }
        }
    }
    fun updateRdpUsername(v: String) = localState.update { it.copy(rdpUsername = v) }
    fun updateRdpDomain(v: String) = localState.update { it.copy(rdpDomain = v) }
    fun updateRdpPassword(v: String) = localState.update { it.copy(rdpPassword = v) }
    fun toggleRdpSaveSecret(save: Boolean) = localState.update { it.copy(rdpSaveSecret = save) }
    fun toggleRdpFullscreen(fullscreen: Boolean) = localState.update { it.copy(rdpFullscreen = fullscreen) }
    fun selectRdpResolution(preset: RdpResolutionPreset) {
        localState.update {
            it.copy(
                rdpFullscreen = false,
                rdpWidth = preset.width,
                rdpHeight = preset.height
            )
        }
    }
    fun updateRdpNotes(v: String) = localState.update { it.copy(rdpNotes = v) }

    fun newRdpProfileForm() {
        localState.update {
            it.copy(
                rdpSelectedProfileId = null,
                rdpTitle = "",
                rdpHost = "",
                rdpPort = "3389",
                rdpUsername = "",
                rdpDomain = "",
                rdpPassword = "",
                rdpSaveSecret = false,
                rdpFullscreen = true,
                rdpWidth = 1920,
                rdpHeight = 1080,
                rdpNotes = "",
                rdpPortCheckResult = null,
                rdpErrorMessage = null,
                rdpStatusMessage = null
            )
        }
    }

    fun loadRdpProfile(profile: RemoteProfileEntity) {
        val secrets = repository.decryptSecrets(profile).getOrElse { err ->
            localState.update {
                it.copy(rdpErrorMessage = err.localizedMessage ?: "خطا در رمزگشایی رمز ذخیره‌شده RDP.")
            }
            return
        }
        localState.update {
            it.copy(
                rdpSelectedProfileId = profile.id,
                rdpTitle = profile.title,
                rdpHost = profile.host,
                rdpPort = profile.port.toString(),
                rdpUsername = profile.username,
                rdpDomain = profile.domain,
                rdpPassword = secrets.password,
                rdpSaveSecret = profile.saveSecret,
                rdpFullscreen = profile.rdpFullscreen,
                rdpWidth = profile.rdpWidth,
                rdpHeight = profile.rdpHeight,
                rdpNotes = profile.notes,
                rdpPortCheckResult = null,
                rdpErrorMessage = null,
                rdpStatusMessage = "پروفایل RDP «${profile.title}» بارگذاری شد."
            )
        }
    }

    fun saveCurrentRdpProfile(onSaved: (String) -> Unit = {}) {
        val state = localState.value
        val port = state.rdpPort.toIntOrNull()
        if (port == null || port !in 1..65535) {
            localState.update { it.copy(rdpErrorMessage = "شماره پورت RDP باید بین ۱ تا ۶۵۵۳۵ باشد.") }
            return
        }
        viewModelScope.launch {
            val result = repository.saveProfile(
                existingId = state.rdpSelectedProfileId,
                protocol = RemoteProtocol.RDP,
                title = state.rdpTitle,
                host = state.rdpHost,
                port = port,
                username = state.rdpUsername,
                domain = state.rdpDomain,
                authType = if (state.rdpSaveSecret && state.rdpPassword.isNotEmpty()) SshAuthType.PASSWORD else SshAuthType.NONE,
                saveSecret = state.rdpSaveSecret,
                plainPassword = state.rdpPassword,
                plainPrivateKey = "",
                plainKeyPassphrase = "",
                rdpFullscreen = state.rdpFullscreen,
                rdpWidth = state.rdpWidth,
                rdpHeight = state.rdpHeight,
                notes = state.rdpNotes
            )
            result.onSuccess { saved ->
                localState.update {
                    it.copy(
                        rdpSelectedProfileId = saved.id,
                        rdpTitle = saved.title,
                        rdpErrorMessage = null,
                        rdpStatusMessage = "پروفایل RDP «${saved.title}» ذخیره شد."
                    )
                }
                onSaved(localState.value.rdpStatusMessage.orEmpty())
            }.onFailure { err ->
                localState.update {
                    it.copy(rdpErrorMessage = err.localizedMessage ?: "خطا در ذخیره پروفایل RDP.")
                }
            }
        }
    }

    fun checkRdpPortReachability() {
        val state = localState.value
        val port = state.rdpPort.toIntOrNull()
        if (state.rdpHost.trim().isEmpty()) {
            localState.update { it.copy(rdpErrorMessage = "آدرس سرور مقصد را وارد کنید.") }
            return
        }
        if (port == null || port !in 1..65535) {
            localState.update { it.copy(rdpErrorMessage = "شماره پورت RDP باید بین ۱ تا ۶۵۵۳۵ باشد.") }
            return
        }
        rdpPortCheckJob?.cancel()
        rdpPortCheckJob = viewModelScope.launch {
            localState.update {
                it.copy(
                    rdpIsCheckingPort = true,
                    rdpPortCheckResult = null,
                    rdpErrorMessage = null
                )
            }
            val res = RdpHelper.checkPortReachable(state.rdpHost, port)
            localState.update {
                it.copy(
                    rdpIsCheckingPort = false,
                    rdpPortCheckResult = res
                )
            }
        }
    }

    fun cancelRdpPortCheck() {
        rdpPortCheckJob?.cancel()
        rdpPortCheckJob = null
        localState.update { it.copy(rdpIsCheckingPort = false) }
    }

    fun buildCurrentRdpConfig(): RdpLaunchConfig? {
        val state = localState.value
        val port = state.rdpPort.toIntOrNull()
        if (state.rdpHost.trim().isEmpty()) {
            localState.update { it.copy(rdpErrorMessage = "آدرس سرور مقصد را وارد کنید.") }
            return null
        }
        if (port == null || port !in 1..65535) {
            localState.update { it.copy(rdpErrorMessage = "شماره پورت RDP باید بین ۱ تا ۶۵۵۳۵ باشد.") }
            return null
        }
        return RdpLaunchConfig(
            title = state.rdpTitle,
            host = state.rdpHost,
            port = port,
            username = state.rdpUsername,
            domain = state.rdpDomain,
            fullscreen = state.rdpFullscreen,
            width = state.rdpWidth,
            height = state.rdpHeight
        )
    }

    fun launchRdpSession(onMessage: (String) -> Unit) {
        val config = buildCurrentRdpConfig() ?: return
        val outcome = RdpHelper.launchExternalRdpClient(getApplication(), config)
        when (outcome) {
            is RdpLaunchOutcome.Launched -> {
                localState.value.rdpSelectedProfileId?.let { id ->
                    viewModelScope.launch { repository.markConnected(id) }
                }
                localState.update { it.copy(rdpStatusMessage = outcome.methodLabelFa, rdpErrorMessage = null) }
                onMessage(outcome.methodLabelFa)
            }
            is RdpLaunchOutcome.NoClientInstalled -> {
                localState.update {
                    it.copy(
                        rdpNoClientInfo = outcome,
                        rdpErrorMessage = null
                    )
                }
            }
            is RdpLaunchOutcome.Error -> {
                localState.update { it.copy(rdpErrorMessage = outcome.messageFa) }
                onMessage(outcome.messageFa)
            }
        }
    }

    fun exportAndShareRdpFile(onMessage: (String) -> Unit) {
        val config = buildCurrentRdpConfig() ?: return
        runCatching {
            val (uri, fileName) = RdpHelper.exportRdpFileToCache(getApplication(), config)
            if (!RdpHelper.shareRdpFile(getApplication(), uri, fileName)) {
                onMessage("امکان اشتراک‌گذاری فایل «$fileName» وجود ندارد.")
            }
        }.onFailure {
            onMessage("خطا در ساخت فایل .rdp")
        }
    }

    fun dismissRdpNoClientDialog() {
        localState.update { it.copy(rdpNoClientInfo = null) }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
            localState.update { state ->
                state.copy(
                    sshSelectedProfileId = if (state.sshSelectedProfileId == profileId) null else state.sshSelectedProfileId,
                    rdpSelectedProfileId = if (state.rdpSelectedProfileId == profileId) null else state.rdpSelectedProfileId
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        hostKeyApprovalDeferred?.complete(false)
        terminalConsumerJob?.cancel()
        sshConnectJob?.cancel()
        sshShellJob?.cancel()
        sshCommandJob?.cancel()
        rdpPortCheckJob?.cancel()
        val old = activeSshSession
        activeSshSession = null
        if (old != null) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                old.disconnect()
            }
        }
    }
}

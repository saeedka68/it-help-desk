package com.example.data.network

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class RdpLaunchConfig(
    val title: String,
    val host: String,
    val port: Int = 3389,
    val username: String = "",
    val domain: String = "",
    val fullscreen: Boolean = true,
    val width: Int = 1920,
    val height: Int = 1080
)

sealed interface RdpPortCheckResult {
    data class Reachable(val host: String, val port: Int, val latencyMs: Long) : RdpPortCheckResult
    data class Unreachable(val messageFa: String) : RdpPortCheckResult
}

sealed interface RdpLaunchOutcome {
    data class Launched(val methodLabelFa: String) : RdpLaunchOutcome
    data class NoClientInstalled(
        val rdpFileUri: Uri,
        val rdpFileName: String,
        val rdpConfigText: String
    ) : RdpLaunchOutcome
    data class Error(val messageFa: String) : RdpLaunchOutcome
}

object RdpHelper {

    suspend fun checkPortReachable(
        host: String,
        port: Int,
        timeoutMs: Int = 4500
    ): RdpPortCheckResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            return@withContext RdpPortCheckResult.Unreachable("آدرس سرور مقصد را وارد کنید.")
        }
        if (port !in 1..65535) {
            return@withContext RdpPortCheckResult.Unreachable("پورت RDP باید بین ۱ تا ۶۵۵۳۵ باشد.")
        }

        val socket = Socket()
        return@withContext try {
            val start = System.currentTimeMillis()
            socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
            currentCoroutineContext().ensureActive()
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            RdpPortCheckResult.Reachable(host = cleanHost, port = port, latencyMs = elapsed)
        } catch (_: UnknownHostException) {
            RdpPortCheckResult.Unreachable("آدرس سرور قابل شناسایی نیست. اینترنت یا نام دامنه را بررسی کنید.")
        } catch (_: SocketTimeoutException) {
            RdpPortCheckResult.Unreachable("پورت $port در زمان تعیین‌شده پاسخ نداد (Timeout).")
        } catch (_: NoRouteToHostException) {
            RdpPortCheckResult.Unreachable("مسیری به سرور مقصد وجود ندارد.")
        } catch (_: ConnectException) {
            RdpPortCheckResult.Unreachable("اتصال به پورت $port رد شد (Connection Refused).")
        } catch (_: Exception) {
            RdpPortCheckResult.Unreachable("بررسی اتصال به سرور ناموفق بود.")
        } finally {
            runCatching { socket.close() }
        }
    }

    /**
     * Generates a clean RFC-compatible `.rdp` configuration payload.
     * Security: NEVER writes plaintext passwords into `.rdp` files.
     */
    fun buildRdpFileContent(config: RdpLaunchConfig): String {
        val cleanHost = config.host.trim()
        val fullAddress = if (config.port == 3389) cleanHost else "$cleanHost:${config.port}"
        val cleanUser = config.username.trim()
        val cleanDomain = config.domain.trim()
        val qualifiedUser = when {
            cleanDomain.isNotEmpty() && cleanUser.isNotEmpty() && !cleanUser.contains("\\") && !cleanUser.contains("@") ->
                "$cleanDomain\\$cleanUser"
            else -> cleanUser
        }

        return buildString {
            appendLine("full address:s:$fullAddress")
            if (qualifiedUser.isNotEmpty()) {
                appendLine("username:s:$qualifiedUser")
            }
            if (cleanDomain.isNotEmpty()) {
                appendLine("domain:s:$cleanDomain")
            }
            appendLine("screen mode id:i:${if (config.fullscreen) 2 else 1}")
            appendLine("desktopwidth:i:${config.width.coerceIn(640, 3840)}")
            appendLine("desktopheight:i:${config.height.coerceIn(480, 2160)}")
            appendLine("session bpp:i:32")
            appendLine("compression:i:1")
            appendLine("prompt for credentials:i:1")
            appendLine("authentication level:i:2")
            appendLine("negotiate security layer:i:1")
            appendLine("autoreconnection enabled:i:1")
        }
    }

    fun buildRdpUri(config: RdpLaunchConfig): Uri {
        val cleanHost = config.host.trim()
        val fullAddress = "$cleanHost:${config.port}"
        val cleanUser = config.username.trim()
        val cleanDomain = config.domain.trim()
        val qualifiedUser = when {
            cleanDomain.isNotEmpty() && cleanUser.isNotEmpty() && !cleanUser.contains("\\") && !cleanUser.contains("@") ->
                "$cleanDomain\\$cleanUser"
            else -> cleanUser
        }

        val params = buildList {
            add("full%20address=s:${Uri.encode(fullAddress)}")
            if (qualifiedUser.isNotEmpty()) {
                add("username=s:${Uri.encode(qualifiedUser)}")
            }
            add("screen%20mode%20id=i:${if (config.fullscreen) 2 else 1}")
            if (!config.fullscreen) {
                add("desktopwidth=i:${config.width.coerceIn(640, 3840)}")
                add("desktopheight=i:${config.height.coerceIn(480, 2160)}")
            }
        }
        return Uri.parse("rdp://${params.joinToString("&")}")
    }

    fun exportRdpFileToCache(context: Context, config: RdpLaunchConfig): Pair<Uri, String> {
        val dir = File(context.cacheDir, "rdp_exports").apply { mkdirs() }
        val safeBase = config.title.ifBlank { config.host }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifEmpty { "remote_session" }
        val fileName = "$safeBase.rdp"
        val file = File(dir, fileName)
        file.writeText(buildRdpFileContent(config), Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to fileName
    }

    fun launchExternalRdpClient(context: Context, config: RdpLaunchConfig): RdpLaunchOutcome {
        val cleanHost = config.host.trim()
        if (cleanHost.isEmpty()) {
            return RdpLaunchOutcome.Error("آدرس سرور مقصد برای RDP نمی‌تواند خالی باشد.")
        }
        if (config.port !in 1..65535) {
            return RdpLaunchOutcome.Error("پورت RDP باید بین ۱ تا ۶۵۵۳۵ باشد.")
        }

        val rdpConfigText = buildRdpFileContent(config)

        // 1. Try direct rdp:// deep link (supported by Microsoft Remote Desktop / Windows App / compatible clients)
        val rdpUri = buildRdpUri(config)
        val uriIntent = Intent(Intent.ACTION_VIEW, rdpUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(uriIntent)
            return RdpLaunchOutcome.Launched("نشست RDP به کلاینت خارجی ارسال شد.")
        } catch (_: ActivityNotFoundException) {
            // Fall through to .rdp file launch
        } catch (_: Exception) {
            // Fall through
        }

        // 2. Fallback: generate .rdp file via FileProvider and launch with application/x-rdp
        return runCatching {
            val (fileUri, fileName) = exportRdpFileToCache(context, config)
            val fileIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, "application/x-rdp")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(fileIntent)
                RdpLaunchOutcome.Launched("فایل «$fileName» در کلاینت RDP باز شد.")
            } catch (_: ActivityNotFoundException) {
                RdpLaunchOutcome.NoClientInstalled(
                    rdpFileUri = fileUri,
                    rdpFileName = fileName,
                    rdpConfigText = rdpConfigText
                )
            }
        }.getOrElse {
            RdpLaunchOutcome.Error("امکان آماده‌سازی فایل اتصال RDP وجود ندارد.")
        }
    }

    fun shareRdpFile(context: Context, rdpFileUri: Uri, fileName: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/x-rdp"
                putExtra(Intent.EXTRA_STREAM, rdpFileUri)
                putExtra(Intent.EXTRA_SUBJECT, "فایل اتصال RDP: $fileName")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "ارسال فایل اتصال RDP").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openRdpClientStoreSuggestion(context: Context): Boolean {
        val candidates = listOf(
            "market://details?id=com.microsoft.rdc.androidx",
            "https://play.google.com/store/apps/details?id=com.microsoft.rdc.androidx"
        )
        for (url in candidates) {
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (opened) return true
        }
        return false
    }
}

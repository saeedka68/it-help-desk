package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ConnectException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong

enum class DnsRecordType(val wireType: String, val code: Int) {
    A("A", 1),
    AAAA("AAAA", 28),
    MX("MX", 15),
    TXT("TXT", 16),
    NS("NS", 2),
    CNAME("CNAME", 5),
    PTR("PTR", 12),
    SOA("SOA", 6)
}

data class DeviceIpInfo(
    val isLoading: Boolean = false,
    val isOnline: Boolean = false,
    val transportLabel: String = "نامشخص",
    val localIpv4: String? = null,
    val localIpv6: String? = null,
    val interfaceName: String? = null,
    val dnsServers: List<String> = emptyList(),
    val publicIp: String? = null,
    val publicIpError: String? = null,
    val statusNote: String? = null,
    val lastUpdatedAt: Long = 0L
)

data class PingLogLine(
    val sequence: Int?,
    val rawText: String,
    val rttMs: Double?,
    val isSuccess: Boolean
)

data class PingSummary(
    val targetHost: String,
    val resolvedIp: String,
    val transmitted: Int,
    val received: Int,
    val lossPercent: Int,
    val minMs: Double?,
    val avgMs: Double?,
    val maxMs: Double?
) {
    fun toFormattedText(): String = buildString {
        appendLine("نتیجه خلاصه Ping برای $targetHost ($resolvedIp)")
        append("بسته‌های ارسالی: $transmitted • دریافتی: $received • اتلاف: $lossPercent%")
        if (minMs != null && avgMs != null && maxMs != null) {
            appendLine()
            append(
                "زمان (ms): کمینه=${IpToolsEngine.formatMs(minMs)} • میانگین=${IpToolsEngine.formatMs(avgMs)} • بیشینه=${IpToolsEngine.formatMs(maxMs)}"
            )
        }
    }
}

enum class DevicePingState {
    IDLE,
    CHECKING,
    REACHABLE,
    UNREACHABLE
}

data class DevicePingResult(
    val deviceId: String,
    val hostOrIp: String,
    val state: DevicePingState,
    val rttMs: Double? = null,
    val checkedAt: Long = 0L,
    val errorMessage: String? = null
)

data class DnsRecordResult(
    val name: String,
    val type: String,
    val ttlSeconds: Int,
    val data: String
)

data class DnsLookupResult(
    val queryName: String,
    val recordType: DnsRecordType,
    val providerLabel: String,
    val records: List<DnsRecordResult>,
    val noteFa: String? = null
) {
    fun toFormattedText(): String = buildString {
        appendLine("DNS Lookup: $queryName [${recordType.wireType}] ($providerLabel)")
        if (records.isEmpty()) {
            append(noteFa ?: "رکوردی یافت نشد.")
        } else {
            records.forEachIndexed { idx, rec ->
                append("${idx + 1}. ${rec.name} | ${rec.type} | TTL=${rec.ttlSeconds}s | ${rec.data}")
                if (idx < records.lastIndex) appendLine()
            }
        }
    }
}

data class TracerouteHop(
    val hopNumber: Int,
    val hopIp: String?,
    val hostName: String?,
    val rttMs: Double?,
    val isTimeout: Boolean,
    val isDestinationReached: Boolean
) {
    fun toFormattedLine(): String {
        val label = when {
            isTimeout -> "* (پاسخی دریافت نشد / Timeout)"
            !hostName.isNullOrBlank() && hostName != hopIp -> "$hostName ($hopIp)"
            !hopIp.isNullOrBlank() -> hopIp
            else -> "-"
        }
        val rtt = rttMs?.let { "${IpToolsEngine.formatMs(it)} ms" } ?: "*"
        return String.format("%2d. %-36s  %s", hopNumber, label, rtt)
    }
}

data class SubnetCalculationResult(
    val inputIp: String,
    val cidrPrefix: Int,
    val networkAddress: String,
    val broadcastAddress: String,
    val subnetMask: String,
    val wildcardMask: String,
    val firstUsableHost: String,
    val lastUsableHost: String,
    val totalAddresses: Long,
    val usableHosts: Long,
    val ipClass: String,
    val addressTypeFa: String,
    val binaryMask: String
) {
    fun toFormattedText(): String = buildString {
        appendLine("محاسبه IP و ساب‌نت: $inputIp/$cidrPrefix")
        appendLine("آدرس شبکه (Network): $networkAddress/$cidrPrefix")
        appendLine("آدرس پخش (Broadcast): $broadcastAddress")
        appendLine("ماسک شبکه (Subnet Mask): $subnetMask")
        appendLine("ماسک معکوس (Wildcard): $wildcardMask")
        appendLine("بازه Host قابل استفاده: $firstUsableHost  تا  $lastUsableHost")
        appendLine("تعداد کل آدرس‌ها: $totalAddresses • قابل استفاده: $usableHosts")
        appendLine("کلاس آدرس: $ipClass")
        appendLine("نوع آدرس: $addressTypeFa")
        append("ماسک دودویی: $binaryMask")
    }
}

data class WhoisLookupResult(
    val query: String,
    val isIpQuery: Boolean,
    val sourceLabel: String,
    val registrarOrOrg: String? = null,
    val networkName: String? = null,
    val ipRangeOrCidr: String? = null,
    val asn: String? = null,
    val country: String? = null,
    val statuses: List<String> = emptyList(),
    val createdDate: String? = null,
    val updatedDate: String? = null,
    val expiresDate: String? = null,
    val nameServers: List<String> = emptyList(),
    val dnssecSigned: Boolean? = null,
    val abuseContact: String? = null,
    val rawSummaryText: String = ""
) {
    fun toFormattedText(): String = buildString {
        appendLine("WHOIS Lookup: $query ($sourceLabel)")
        registrarOrOrg?.takeIf { it.isNotBlank() }?.let { appendLine("ثبت‌کننده / سازمان: $it") }
        networkName?.takeIf { it.isNotBlank() }?.let { appendLine("نام شبکه: $it") }
        ipRangeOrCidr?.takeIf { it.isNotBlank() }?.let { appendLine("رنج IP / CIDR: $it") }
        asn?.takeIf { it.isNotBlank() }?.let { appendLine("ASN: $it") }
        country?.takeIf { it.isNotBlank() }?.let { appendLine("کشور: $it") }
        createdDate?.takeIf { it.isNotBlank() }?.let { appendLine("تاریخ ثبت: $it") }
        updatedDate?.takeIf { it.isNotBlank() }?.let { appendLine("آخرین تغییر: $it") }
        expiresDate?.takeIf { it.isNotBlank() }?.let { appendLine("تاریخ انقضا: $it") }
        if (statuses.isNotEmpty()) appendLine("وضعیت: ${statuses.joinToString(" ، ")}")
        if (nameServers.isNotEmpty()) appendLine("Name Serverها: ${nameServers.joinToString(" ، ")}")
        dnssecSigned?.let { appendLine("DNSSEC: ${if (it) "فعال (Signed)" else "غیرفعال"}") }
        abuseContact?.takeIf { it.isNotBlank() }?.let { appendLine("تماس Abuse: $it") }
        if (rawSummaryText.isNotBlank()) {
            appendLine()
            append(rawSummaryText.take(2500))
        }
    }.trim()
}

enum class BlacklistSourceStatus(val labelFa: String) {
    CLEAN("پاک"),
    LISTED("در لیست سیاه / مشکوک"),
    RATE_LIMITED("محدودیت نرخ (Rate Limit)"),
    ERROR("خطا در استعلام"),
    NOT_SUPPORTED("پشتیبانی‌نشده برای این نوع IP")
}

data class BlacklistSourceResult(
    val sourceName: String,
    val categoryLabel: String,
    val status: BlacklistSourceStatus,
    val summaryFa: String,
    val detail: String? = null
)

data class BlacklistCheckResult(
    val targetIp: String,
    val ipVersionLabel: String,
    val listedCount: Int,
    val cleanCount: Int,
    val rateLimitedCount: Int,
    val errorCount: Int,
    val overallSummaryFa: String,
    val hasRisk: Boolean,
    val sources: List<BlacklistSourceResult>
) {
    fun toFormattedText(): String = buildString {
        appendLine("بررسی اعتبار و بلک‌لیست IP: $targetIp ($ipVersionLabel)")
        appendLine("خلاصه: $overallSummaryFa")
        appendLine("ثبت‌شده در لیست سیاه: $listedCount • پاک: $cleanCount • محدودیت نرخ: $rateLimitedCount • خطا: $errorCount")
        appendLine()
        sources.forEachIndexed { idx, src ->
            append("${idx + 1}. ${src.sourceName} [${src.categoryLabel}]: ${src.status.labelFa} — ${src.summaryFa}")
            if (!src.detail.isNullOrBlank()) {
                append(" (${src.detail})")
            }
            if (idx < sources.lastIndex) appendLine()
        }
    }
}

enum class TcpPortStatus(val labelFa: String) {
    OPEN("باز"),
    CLOSED("بسته"),
    TIMEOUT("تایم‌اوت")
}

data class TcpPortScanEntry(
    val port: Int,
    val serviceName: String,
    val status: TcpPortStatus,
    val latencyMs: Long?
)

data class TcpPortScanResult(
    val targetHost: String,
    val resolvedIp: String,
    val totalRequested: Int,
    val entries: List<TcpPortScanEntry>,
    val wasCancelled: Boolean = false
) {
    val openCount: Int get() = entries.count { it.status == TcpPortStatus.OPEN }
    val closedCount: Int get() = entries.count { it.status == TcpPortStatus.CLOSED }
    val timeoutCount: Int get() = entries.count { it.status == TcpPortStatus.TIMEOUT }

    fun toFormattedText(): String = buildString {
        appendLine("اسکن پورت‌های TCP: $targetHost ($resolvedIp)")
        appendLine("تعداد بررسی‌شده: ${entries.size} از $totalRequested • باز: $openCount • بسته: $closedCount • تایم‌اوت: $timeoutCount")
        if (wasCancelled) appendLine("وضعیت: متوقف‌شده توسط کاربر")
        appendLine()
        entries.sortedBy { it.port }.forEachIndexed { idx, entry ->
            val rtt = entry.latencyMs?.let { " (${it} ms)" }.orEmpty()
            append("پورت ${entry.port} [${entry.serviceName}]: ${entry.status.labelFa}$rtt")
            if (idx < entries.lastIndex) appendLine()
        }
    }
}

object IpToolsEngine {

    val COMMON_IT_PORTS = listOf(22, 53, 80, 443, 445, 1433, 3389, 8080)
    const val MAX_PORTS_PER_SCAN = 256

    private val ipv4SegmentRegex = Regex("^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
    private val hostRegex = Regex("^[A-Za-z0-9](?:[A-Za-z0-9._:-]{0,251}[A-Za-z0-9])?$")
    private val pingTimeRegex = Regex("time[=<]\\s*([0-9]+(?:\\.[0-9]+)?)\\s*ms", RegexOption.IGNORE_CASE)
    private val pingSeqRegex = Regex("(?:icmp_seq|seq)=([0-9]+)", RegexOption.IGNORE_CASE)
    private val pingSummaryPacketsRegex = Regex(
        "(\\d+)\\s+packets transmitted,\\s+(\\d+)\\s+(?:packets )?received",
        RegexOption.IGNORE_CASE
    )
    private val pingSummaryRttRegex = Regex(
        "([0-9]+\\.[0-9]+)/([0-9]+\\.[0-9]+)/([0-9]+\\.[0-9]+)(?:/[0-9]+\\.[0-9]+)?\\s*ms",
        RegexOption.IGNORE_CASE
    )
    private val tracerouteFromRegex = Regex(
        "From\\s+([^\\s:()]+)(?:\\s*\\(([^)]+)\\))?",
        RegexOption.IGNORE_CASE
    )
    private val tracerouteReplyRegex = Regex(
        "from\\s+([^\\s:()]+)(?:\\s*\\(([^)]+)\\))?:",
        RegexOption.IGNORE_CASE
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cache(null)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun isValidHostOrIp(raw: String): Boolean {
        val cleaned = raw.trim()
        if (cleaned.isEmpty() || cleaned.length > 253) return false
        if (cleaned.any { it.isWhitespace() || it in setOf(';', '&', '|', '$', '`', '/', '\\', '?', '#') }) {
            return false
        }
        if (parseIpv4ToLong(cleaned) != null) return true
        if (cleaned.contains(':')) {
            return runCatching { InetAddress.getByName(cleaned) is Inet6Address }.getOrDefault(false)
        }
        return hostRegex.matches(cleaned) && !cleaned.contains("..")
    }

    fun parseIpv4ToLong(ip: String): Long? {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            if (!ipv4SegmentRegex.matches(part)) return null
            val octet = part.toLongOrNull() ?: return null
            value = (value shl 8) or octet
        }
        return value
    }

    fun longToIpv4(value: Long): String {
        val masked = value and 0xFFFFFFFFL
        return listOf(
            (masked ushr 24) and 0xFF,
            (masked ushr 16) and 0xFF,
            (masked ushr 8) and 0xFF,
            masked and 0xFF
        ).joinToString(".")
    }

    fun prefixToMaskLong(prefix: Int): Long {
        require(prefix in 0..32)
        return if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
    }

    fun maskToPrefix(maskLong: Long): Int? {
        if (maskLong == 0L) return 0
        val unsigned = maskLong and 0xFFFFFFFFL
        val inverted = (unsigned.inv()) and 0xFFFFFFFFL
        // Valid contiguous subnet mask satisfies inverted & (inverted + 1) == 0
        if ((inverted and (inverted + 1L)) != 0L) return null
        return java.lang.Long.bitCount(unsigned)
    }

    fun calculateSubnet(ipOrCidrInput: String, maskOrPrefixInput: String = ""): Result<SubnetCalculationResult> {
        val trimmedMain = ipOrCidrInput.trim()
        val trimmedMask = maskOrPrefixInput.trim()
        if (trimmedMain.isEmpty()) {
            return Result.failure(IllegalArgumentException("آدرس IP یا CIDR را وارد کنید (مثال: 192.168.1.10/24)."))
        }

        val ipPart: String
        val prefix: Int

        if (trimmedMain.contains('/')) {
            val split = trimmedMain.split('/')
            if (split.size != 2 || split[0].isBlank() || split[1].isBlank()) {
                return Result.failure(IllegalArgumentException("فرمت CIDR نامعتبر است. مثال صحیح: 192.168.1.10/24"))
            }
            if (trimmedMask.isNotEmpty()) {
                return Result.failure(IllegalArgumentException("هنگام استفاده از /CIDR، فیلد Subnet Mask را خالی بگذارید."))
            }
            ipPart = split[0].trim()
            val parsedPrefix = split[1].trim().toIntOrNull()
            if (parsedPrefix == null || parsedPrefix !in 0..32) {
                return Result.failure(IllegalArgumentException("مقدار پیشوند CIDR باید بین 0 تا 32 باشد."))
            }
            prefix = parsedPrefix
        } else {
            ipPart = trimmedMain
            if (trimmedMask.isEmpty()) {
                return Result.failure(IllegalArgumentException("پیشوند (مثل /24) یا Subnet Mask (مثل 255.255.255.0) را وارد کنید."))
            }
            val cleanPrefixCandidate = trimmedMask.removePrefix("/")
            val numericPrefix = cleanPrefixCandidate.toIntOrNull()
            prefix = if (numericPrefix != null && cleanPrefixCandidate.none { it == '.' }) {
                if (numericPrefix !in 0..32) {
                    return Result.failure(IllegalArgumentException("مقدار پیشوند شبکه باید بین 0 تا 32 باشد."))
                }
                numericPrefix
            } else {
                val maskLong = parseIpv4ToLong(trimmedMask)
                    ?: return Result.failure(IllegalArgumentException("فرمت Subnet Mask معتبر نیست (مثال: 255.255.255.0)."))
                maskToPrefix(maskLong)
                    ?: return Result.failure(IllegalArgumentException("Subnet Mask واردشده پیوسته و استاندارد نیست."))
            }
        }

        val ipLong = parseIpv4ToLong(ipPart)
            ?: return Result.failure(IllegalArgumentException("آدرس IPv4 نامعتبر است (هر بخش باید بین 0 تا 255 باشد)."))

        val maskLong = prefixToMaskLong(prefix)
        val wildcardLong = (maskLong.inv()) and 0xFFFFFFFFL
        val networkLong = ipLong and maskLong
        val broadcastLong = networkLong or wildcardLong

        val totalAddresses = 1L shl (32 - prefix)
        val usableHosts: Long
        val firstHostLong: Long
        val lastHostLong: Long

        when (prefix) {
            32 -> {
                usableHosts = 1L
                firstHostLong = networkLong
                lastHostLong = networkLong
            }
            31 -> {
                // RFC 3021 point-to-point link
                usableHosts = 2L
                firstHostLong = networkLong
                lastHostLong = broadcastLong
            }
            else -> {
                usableHosts = (totalAddresses - 2L).coerceAtLeast(0L)
                firstHostLong = networkLong + 1L
                lastHostLong = broadcastLong - 1L
            }
        }

        val firstOctet = ((ipLong ushr 24) and 0xFF).toInt()
        val secondOctet = ((ipLong ushr 16) and 0xFF).toInt()

        val ipClass = when {
            firstOctet in 0..127 -> "Class A"
            firstOctet in 128..191 -> "Class B"
            firstOctet in 192..223 -> "Class C"
            firstOctet in 224..239 -> "Class D (Multicast)"
            else -> "Class E (Experimental)"
        }

        val addressTypeFa = when {
            firstOctet == 127 -> "لوپ‌بک (Loopback - 127.0.0.0/8)"
            firstOctet == 10 -> "خصوصی (Private - RFC 1918)"
            firstOctet == 172 && secondOctet in 16..31 -> "خصوصی (Private - RFC 1918)"
            firstOctet == 192 && secondOctet == 168 -> "خصوصی (Private - RFC 1918)"
            firstOctet == 169 && secondOctet == 254 -> "لینک محلی (Link-Local / APIPA)"
            firstOctet == 100 && secondOctet in 64..127 -> "شبکه مشترک ISP (CGNAT - RFC 6598)"
            firstOctet in 224..239 -> "مالتی‌کست (Multicast)"
            firstOctet >= 240 -> "رزروشده / آزمایشی (Reserved)"
            firstOctet == 0 -> "مسیر پیش‌فرض / نامشخص (0.0.0.0/8)"
            else -> "عمومی (Public IPv4)"
        }

        val binaryMask = listOf(
            (maskLong ushr 24) and 0xFF,
            (maskLong ushr 16) and 0xFF,
            (maskLong ushr 8) and 0xFF,
            maskLong and 0xFF
        ).joinToString(".") { octet ->
            octet.toString(2).padStart(8, '0')
        }

        return Result.success(
            SubnetCalculationResult(
                inputIp = longToIpv4(ipLong),
                cidrPrefix = prefix,
                networkAddress = longToIpv4(networkLong),
                broadcastAddress = longToIpv4(broadcastLong),
                subnetMask = longToIpv4(maskLong),
                wildcardMask = longToIpv4(wildcardLong),
                firstUsableHost = longToIpv4(firstHostLong),
                lastUsableHost = longToIpv4(lastHostLong),
                totalAddresses = totalAddresses,
                usableHosts = usableHosts,
                ipClass = ipClass,
                addressTypeFa = addressTypeFa,
                binaryMask = binaryMask
            )
        )
    }

    suspend fun fetchDeviceIpInfo(context: Context): DeviceIpInfo = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val capabilities = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProperties = activeNetwork?.let { cm.getLinkProperties(it) }

        val hasInternetCap = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val transportLabel = when {
            capabilities == null -> "بدون اتصال فعال"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "داده موبایل"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "شبکه فعال"
        }

        var localV4: String? = null
        var localV6: String? = null
        val ifaceName = linkProperties?.interfaceName

        linkProperties?.linkAddresses?.forEach { la ->
            val addr = la.address
            if (!addr.isLoopbackAddress) {
                when (addr) {
                    is Inet4Address -> if (localV4 == null) localV4 = addr.hostAddress
                    is Inet6Address -> if (!addr.isLinkLocalAddress && localV6 == null) {
                        localV6 = addr.hostAddress?.substringBefore('%')
                    }
                }
            }
        }

        // Fallback enumeration via NetworkInterface when LinkProperties is unavailable (e.g., restricted environments)
        if (localV4 == null || localV6 == null) {
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces()
                while (ifaces != null && ifaces.hasMoreElements()) {
                    val nif = ifaces.nextElement()
                    if (!nif.isUp || nif.isLoopback) continue
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr.isLoopbackAddress) continue
                        when (addr) {
                            is Inet4Address -> if (localV4 == null) localV4 = addr.hostAddress
                            is Inet6Address -> if (!addr.isLinkLocalAddress && localV6 == null) {
                                localV6 = addr.hostAddress?.substringBefore('%')
                            }
                        }
                    }
                }
            }
        }

        val dnsServers = linkProperties?.dnsServers
            ?.mapNotNull { it.hostAddress?.substringBefore('%') }
            ?.distinct()
            .orEmpty()

        var publicIp: String? = null
        var publicIpError: String? = null
        val canAttemptPublicLookup = hasInternetCap || activeNetwork != null

        if (!canAttemptPublicLookup) {
            publicIpError = "اتصال اینترنت برقرار نیست (حالت آفلاین)"
        } else {
            val publicResult = fetchPublicIpFromEndpoints()
            publicIp = publicResult.getOrNull()
            if (publicIp == null) {
                publicIpError = publicResult.exceptionOrNull()?.let { err ->
                    when {
                        err is java.net.UnknownHostException -> "دسترسی به اینترنت یا DNS برقرار نیست"
                        err is java.net.SocketTimeoutException -> "زمان دریافت IP عمومی به پایان رسید"
                        else -> "دریافت IP عمومی ناموفق بود"
                    }
                } ?: "دریافت IP عمومی ناموفق بود"
            }
        }

        DeviceIpInfo(
            isLoading = false,
            isOnline = hasInternetCap && (publicIp != null || localV4 != null),
            transportLabel = transportLabel,
            localIpv4 = localV4,
            localIpv6 = localV6,
            interfaceName = ifaceName,
            dnsServers = dnsServers,
            publicIp = publicIp,
            publicIpError = publicIpError,
            statusNote = if (!canAttemptPublicLookup && localV4 == null) {
                "دستگاه به هیچ شبکه‌ای متصل نیست."
            } else null,
            lastUpdatedAt = System.currentTimeMillis()
        )
    }

    private fun fetchPublicIpFromEndpoints(): Result<String> {
        var lastError: Throwable? = null
        // Primary: ipify JSON
        runCatching {
            val req = Request.Builder()
                .url("https://api.ipify.org?format=json")
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val ip = JSONObject(body).optString("ip").trim()
                if (ip.isBlank()) error("Empty IP")
                return Result.success(ip)
            }
        }.onFailure { lastError = it }

        // Fallback: ifconfig.me/ip plain text
        runCatching {
            val req = Request.Builder()
                .url("https://ifconfig.me/ip")
                .header("Accept", "text/plain")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val ip = resp.body?.string()?.trim().orEmpty()
                if (ip.isBlank() || ip.length > 64) error("Invalid IP")
                return Result.success(ip)
            }
        }.onFailure { lastError = it }

        return Result.failure(lastError ?: IllegalStateException("Public IP unavailable"))
    }

    suspend fun runPing(
        host: String,
        count: Int,
        timeoutSec: Int,
        onLine: (PingLogLine) -> Unit
    ): Result<PingSummary> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (!isValidHostOrIp(cleanHost)) {
            return@withContext Result.failure(IllegalArgumentException("آدرس Host یا IP معتبر نیست."))
        }

        val resolved = runCatching { InetAddress.getByName(cleanHost) }.getOrElse {
            return@withContext Result.failure(
                IllegalStateException("نام دامنه «$cleanHost» قابل تبدیل به IP نبود (عدم دسترسی DNS یا آفلاین).")
            )
        }
        val resolvedIp = resolved.hostAddress?.substringBefore('%') ?: cleanHost
        val isIpv6 = resolved is Inet6Address
        val pingBinary = if (isIpv6) "/system/bin/ping6" else "/system/bin/ping"

        var process: Process? = null
        val collectedRtts = mutableListOf<Double>()
        var transmitted = 0
        var received = 0
        var summaryMin: Double? = null
        var summaryAvg: Double? = null
        var summaryMax: Double? = null

        try {
            val args = listOf(
                pingBinary,
                "-c", count.toString(),
                "-W", timeoutSec.toString(),
                cleanHost
            )
            process = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()

            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    currentCoroutineContext().ensureActive()
                    val text = line?.trim().orEmpty()
                    if (text.isEmpty()) continue

                    val parsedTime = parsePingRttMs(text)
                    val parsedSeq = parsePingSeq(text)
                    if (parsedTime != null) {
                        collectedRtts.add(parsedTime)
                        onLine(
                            PingLogLine(
                                sequence = parsedSeq,
                                rawText = text,
                                rttMs = parsedTime,
                                isSuccess = true
                            )
                        )
                    } else {
                        pingSummaryPacketsRegex.find(text)?.let { match ->
                            transmitted = match.groupValues[1].toIntOrNull() ?: transmitted
                            received = match.groupValues[2].toIntOrNull() ?: received
                        }
                        pingSummaryRttRegex.find(text)?.let { match ->
                            summaryMin = match.groupValues[1].toDoubleOrNull()
                            summaryAvg = match.groupValues[2].toDoubleOrNull()
                            summaryMax = match.groupValues[3].toDoubleOrNull()
                        }
                        onLine(
                            PingLogLine(
                                sequence = parsedSeq,
                                rawText = text,
                                rttMs = null,
                                isSuccess = false
                            )
                        )
                    }
                }
            }
            process.waitFor()
        } catch (ce: CancellationException) {
            process?.destroyForcibly()
            throw ce
        } catch (_: Throwable) {
            process?.destroyForcibly()
            // Fallback for environments where /system/bin/ping cannot be executed
            return@withContext runReachabilityFallbackPing(
                cleanHost = cleanHost,
                resolved = resolved,
                resolvedIp = resolvedIp,
                count = count,
                timeoutSec = timeoutSec,
                onLine = onLine
            )
        } finally {
            process?.destroy()
        }

        val finalTx = if (transmitted > 0) transmitted else count
        val finalRx = if (transmitted > 0) received else collectedRtts.size
        val loss = if (finalTx > 0) (((finalTx - finalRx).coerceAtLeast(0) * 100.0) / finalTx).roundToLong().toInt() else 100

        Result.success(
            PingSummary(
                targetHost = cleanHost,
                resolvedIp = resolvedIp,
                transmitted = finalTx,
                received = finalRx,
                lossPercent = loss,
                minMs = summaryMin ?: collectedRtts.minOrNull(),
                avgMs = summaryAvg ?: if (collectedRtts.isNotEmpty()) collectedRtts.average() else null,
                maxMs = summaryMax ?: collectedRtts.maxOrNull()
            )
        )
    }

    private suspend fun runReachabilityFallbackPing(
        cleanHost: String,
        resolved: InetAddress,
        resolvedIp: String,
        count: Int,
        timeoutSec: Int,
        onLine: (PingLogLine) -> Unit
    ): Result<PingSummary> {
        val rtts = mutableListOf<Double>()
        for (seq in 1..count) {
            currentCoroutineContext().ensureActive()
            val startNs = System.nanoTime()
            val reachable = runCatching { resolved.isReachable(timeoutSec * 1000) }.getOrDefault(false)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            if (reachable) {
                rtts.add(elapsedMs)
                onLine(
                    PingLogLine(
                        sequence = seq,
                        rawText = "Reply from $resolvedIp: seq=$seq time=${formatMs(elapsedMs)} ms",
                        rttMs = elapsedMs,
                        isSuccess = true
                    )
                )
            } else {
                onLine(
                    PingLogLine(
                        sequence = seq,
                        rawText = "Request timeout for seq=$seq ($resolvedIp)",
                        rttMs = null,
                        isSuccess = false
                    )
                )
            }
        }
        val loss = (((count - rtts.size).coerceAtLeast(0) * 100.0) / count).roundToLong().toInt()
        return Result.success(
            PingSummary(
                targetHost = cleanHost,
                resolvedIp = resolvedIp,
                transmitted = count,
                received = rtts.size,
                lossPercent = loss,
                minMs = rtts.minOrNull(),
                avgMs = if (rtts.isNotEmpty()) rtts.average() else null,
                maxMs = rtts.maxOrNull()
            )
        )
    }

    fun parsePingRttMs(line: String): Double? {
        return pingTimeRegex.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    fun parsePingSeq(line: String): Int? {
        return pingSeqRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    suspend fun runQuickReachabilityPing(
        deviceId: String,
        host: String,
        timeoutSec: Int = 2
    ): DevicePingResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val now = System.currentTimeMillis()
        if (!isValidHostOrIp(cleanHost)) {
            return@withContext DevicePingResult(
                deviceId = deviceId,
                hostOrIp = cleanHost,
                state = DevicePingState.UNREACHABLE,
                checkedAt = now,
                errorMessage = "آدرس نامعتبر"
            )
        }
        val safeTimeout = timeoutSec.coerceIn(1, 10)
        var measuredRtt: Double? = null
        val pingRes = runPing(
            host = cleanHost,
            count = 1,
            timeoutSec = safeTimeout,
            onLine = { line ->
                if (line.isSuccess && line.rttMs != null) {
                    measuredRtt = line.rttMs
                }
            }
        )
        val completedAt = System.currentTimeMillis()
        pingRes.fold(
            onSuccess = { summary ->
                if (summary.received > 0) {
                    DevicePingResult(
                        deviceId = deviceId,
                        hostOrIp = cleanHost,
                        state = DevicePingState.REACHABLE,
                        rttMs = summary.avgMs ?: measuredRtt,
                        checkedAt = completedAt
                    )
                } else {
                    DevicePingResult(
                        deviceId = deviceId,
                        hostOrIp = cleanHost,
                        state = DevicePingState.UNREACHABLE,
                        checkedAt = completedAt,
                        errorMessage = "پاسخی دریافت نشد"
                    )
                }
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                DevicePingResult(
                    deviceId = deviceId,
                    hostOrIp = cleanHost,
                    state = DevicePingState.UNREACHABLE,
                    checkedAt = completedAt,
                    errorMessage = err.localizedMessage ?: "ناموفق"
                )
            }
        )
    }

    suspend fun runBulkPing(
        targets: List<Pair<String, String>>,
        timeoutSec: Int = 2,
        maxConcurrency: Int = 6,
        onDeviceUpdate: (DevicePingResult) -> Unit
    ): List<DevicePingResult> = coroutineScope {
        if (targets.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 16))
        targets.map { (deviceId, host) ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    currentCoroutineContext().ensureActive()
                    onDeviceUpdate(
                        DevicePingResult(
                            deviceId = deviceId,
                            hostOrIp = host,
                            state = DevicePingState.CHECKING
                        )
                    )
                    val result = runQuickReachabilityPing(
                        deviceId = deviceId,
                        host = host,
                        timeoutSec = timeoutSec
                    )
                    currentCoroutineContext().ensureActive()
                    onDeviceUpdate(result)
                    result
                }
            }
        }.awaitAll()
    }

    suspend fun runDnsLookup(
        rawQuery: String,
        recordType: DnsRecordType
    ): Result<DnsLookupResult> = withContext(Dispatchers.IO) {
        val clean = rawQuery.trim()
        if (!isValidHostOrIp(clean)) {
            return@withContext Result.failure(IllegalArgumentException("نام دامنه یا IP معتبر نیست."))
        }

        val effectiveQuery = if (recordType == DnsRecordType.PTR) {
            toReverseArpaIfIp(clean) ?: clean
        } else {
            clean
        }

        // Primary: Cloudflare DoH, Fallback: Google DoH
        val endpoints = listOf(
            "Cloudflare DoH" to "https://cloudflare-dns.com/dns-query",
            "Google DoH" to "https://dns.google/resolve"
        )

        var lastError: Throwable? = null
        for ((providerName, baseUrl) in endpoints) {
            currentCoroutineContext().ensureActive()
            val encodedName = URLEncoder.encode(effectiveQuery, "UTF-8")
            val url = "$baseUrl?name=$encodedName&type=${recordType.wireType}"
            val attempt = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val rawBody = resp.body?.string().orEmpty()
                    parseDohJsonResponse(
                        rawJson = rawBody,
                        fallbackQuery = effectiveQuery,
                        recordType = recordType,
                        providerLabel = providerName
                    )
                }
            }
            if (attempt.isSuccess) {
                return@withContext attempt
            } else {
                lastError = attempt.exceptionOrNull()
            }
        }

        // Fallback to local system resolver for A / AAAA / PTR when DoH is unreachable
        if (recordType == DnsRecordType.A || recordType == DnsRecordType.AAAA || recordType == DnsRecordType.PTR) {
            currentCoroutineContext().ensureActive()
            val localFallback = runCatching {
                val records = when (recordType) {
                    DnsRecordType.A -> InetAddress.getAllByName(clean)
                        .filterIsInstance<Inet4Address>()
                        .map { DnsRecordResult(clean, "A", 0, it.hostAddress.orEmpty()) }
                    DnsRecordType.AAAA -> InetAddress.getAllByName(clean)
                        .filterIsInstance<Inet6Address>()
                        .map { DnsRecordResult(clean, "AAAA", 0, it.hostAddress?.substringBefore('%').orEmpty()) }
                    DnsRecordType.PTR -> {
                        val addr = InetAddress.getByName(clean)
                        val canonical = addr.canonicalHostName
                        if (canonical.isNotBlank() && canonical != clean) {
                            listOf(DnsRecordResult(effectiveQuery, "PTR", 0, canonical))
                        } else emptyList()
                    }
                    else -> emptyList()
                }
                DnsLookupResult(
                    queryName = effectiveQuery,
                    recordType = recordType,
                    providerLabel = "سیستم محلی (Fallback)",
                    records = records,
                    noteFa = if (records.isEmpty()) "رکوردی یافت نشد یا اتصال DNS برقرار نیست." else null
                )
            }
            if (localFallback.isSuccess) return@withContext localFallback
        }

        val errMsg = when (lastError) {
            is java.net.UnknownHostException -> "اتصال اینترنت یا سرور DNS در دسترس نیست."
            is java.net.SocketTimeoutException -> "مهلت زمانی استعلام DNS به پایان رسید."
            else -> "خطا در استعلام DNS: ${lastError?.localizedMessage ?: "نامشخص"}"
        }
        Result.failure(IllegalStateException(errMsg))
    }

    fun parseDohJsonResponse(
        rawJson: String,
        fallbackQuery: String,
        recordType: DnsRecordType,
        providerLabel: String
    ): DnsLookupResult {
        val json = JSONObject(rawJson)
        val statusCode = json.optInt("Status", 0)
        val answerArray = json.optJSONArray("Answer")
        val records = mutableListOf<DnsRecordResult>()

        if (answerArray != null) {
            for (i in 0 until answerArray.length()) {
                val obj = answerArray.optJSONObject(i) ?: continue
                val name = obj.optString("name", fallbackQuery).trimEnd('.')
                val typeInt = obj.optInt("type", recordType.code)
                val ttl = obj.optInt("TTL", 0)
                val data = obj.optString("data", "").trim().trim('"')
                if (data.isNotEmpty()) {
                    records.add(
                        DnsRecordResult(
                            name = name.ifBlank { fallbackQuery },
                            type = dnsTypeCodeToName(typeInt),
                            ttlSeconds = ttl,
                            data = data
                        )
                    )
                }
            }
        }

        val noteFa = when {
            records.isNotEmpty() -> null
            statusCode == 3 -> "دامنه یا آدرس مورد نظر وجود ندارد (NXDOMAIN)."
            statusCode != 0 -> "سرور DNS کد وضعیت $statusCode برگرداند."
            else -> "رکورد ${recordType.wireType} برای این دامنه ثبت نشده است."
        }

        return DnsLookupResult(
            queryName = fallbackQuery,
            recordType = recordType,
            providerLabel = providerLabel,
            records = records,
            noteFa = noteFa
        )
    }

    private fun dnsTypeCodeToName(code: Int): String {
        return DnsRecordType.entries.find { it.code == code }?.wireType ?: "TYPE$code"
    }

    fun toReverseArpaIfIp(input: String): String? {
        val v4 = parseIpv4ToLong(input)
        if (v4 != null) {
            val parts = input.trim().split('.')
            return "${parts[3]}.${parts[2]}.${parts[1]}.${parts[0]}.in-addr.arpa"
        }
        val addr = runCatching { InetAddress.getByName(input.trim()) }.getOrNull()
        if (addr is Inet6Address) {
            val nibbles = addr.address.joinToString("") { byte ->
                String.format("%02x", byte.toInt() and 0xFF)
            }.reversed().toCharArray().joinToString(".")
            return "$nibbles.ip6.arpa"
        }
        return null
    }

    suspend fun runTraceroute(
        target: String,
        maxHops: Int,
        onResolvedTarget: (String) -> Unit,
        onHop: (TracerouteHop) -> Unit
    ): Result<List<TracerouteHop>> = withContext(Dispatchers.IO) {
        val cleanTarget = target.trim()
        if (!isValidHostOrIp(cleanTarget)) {
            return@withContext Result.failure(IllegalArgumentException("مقصد واردشده معتبر نیست."))
        }

        val destAddr = runCatching { InetAddress.getByName(cleanTarget) }.getOrElse {
            return@withContext Result.failure(
                IllegalStateException("تبدیل نام مقصد «$cleanTarget» به IP ناموفق بود (عدم دسترسی DNS یا آفلاین).")
            )
        }
        val destIp = destAddr.hostAddress?.substringBefore('%') ?: cleanTarget
        val isIpv6 = destAddr is Inet6Address
        val pingBinary = if (isIpv6) "/system/bin/ping6" else "/system/bin/ping"
        onResolvedTarget(destIp)

        val hops = mutableListOf<TracerouteHop>()
        var currentProcess: Process? = null

        try {
            for (ttl in 1..maxHops) {
                currentCoroutineContext().ensureActive()

                val startNs = System.nanoTime()
                val args = listOf(
                    pingBinary,
                    "-n",
                    "-c", "1",
                    "-t", ttl.toString(),
                    "-W", "2",
                    destIp
                )

                val outputLines = mutableListOf<String>()
                var hopError = false
                try {
                    currentProcess = ProcessBuilder(args)
                        .redirectErrorStream(true)
                        .start()
                    BufferedReader(InputStreamReader(currentProcess.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            currentCoroutineContext().ensureActive()
                            line?.let { outputLines.add(it) }
                        }
                    }
                    currentProcess.waitFor()
                } catch (ce: CancellationException) {
                    currentProcess?.destroyForcibly()
                    throw ce
                } catch (_: Throwable) {
                    hopError = true
                } finally {
                    currentProcess?.destroy()
                    currentProcess = null
                }

                if (hopError) {
                    return@withContext Result.failure(
                        IllegalStateException("ابزار مسیر‌یابی سیستم‌عامل روی این دستگاه محدود شده است.")
                    )
                }

                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                val parsedHop = parseTracerouteProbeOutput(
                    ttl = ttl,
                    destIp = destIp,
                    lines = outputLines,
                    fallbackRttMs = elapsedMs
                )
                val enrichedHop = if (!parsedHop.isTimeout && !parsedHop.hopIp.isNullOrBlank()) {
                    val host = runCatching {
                        val resolvedName = InetAddress.getByName(parsedHop.hopIp).hostName
                        if (resolvedName != parsedHop.hopIp) resolvedName else null
                    }.getOrNull()
                    parsedHop.copy(hostName = host)
                } else {
                    parsedHop
                }

                hops.add(enrichedHop)
                onHop(enrichedHop)

                if (enrichedHop.isDestinationReached) {
                    break
                }
            }
        } catch (ce: CancellationException) {
            currentProcess?.destroyForcibly()
            throw ce
        }

        Result.success(hops)
    }

    fun parseTracerouteProbeOutput(
        ttl: Int,
        destIp: String,
        lines: List<String>,
        fallbackRttMs: Double
    ): TracerouteHop {
        var hopIp: String? = null
        var rttMs: Double? = null
        var reached = false

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue

            val replyMatch = tracerouteReplyRegex.find(line)
            if (replyMatch != null && !line.contains("exceeded", ignoreCase = true)) {
                val extracted = replyMatch.groupValues[2].ifBlank { replyMatch.groupValues[1] }
                hopIp = extracted
                rttMs = parsePingRttMs(line) ?: fallbackRttMs
                reached = true
                break
            }

            val fromMatch = tracerouteFromRegex.find(line)
            if (fromMatch != null) {
                val extracted = fromMatch.groupValues[2].ifBlank { fromMatch.groupValues[1] }
                hopIp = extracted
                rttMs = parsePingRttMs(line) ?: fallbackRttMs
                if (extracted == destIp && line.contains("bytes from", ignoreCase = true)) {
                    reached = true
                }
                break
            }
        }

        return TracerouteHop(
            hopNumber = ttl,
            hopIp = hopIp,
            hostName = null,
            rttMs = if (hopIp != null) rttMs else null,
            isTimeout = hopIp == null,
            isDestinationReached = reached
        )
    }

    fun formatMs(value: Double): String {
        return String.format(Locale.US, "%.1f", value)
    }

    // region WHOIS Lookup (RDAP + Port 43 Fallback)

    fun normalizeDomainOrIpInput(raw: String): String {
        var cleaned = raw.trim()
        if (cleaned.startsWith("https://", ignoreCase = true)) {
            cleaned = cleaned.substring(8)
        } else if (cleaned.startsWith("http://", ignoreCase = true)) {
            cleaned = cleaned.substring(7)
        }
        cleaned = cleaned.substringBefore('/').substringBefore('?').substringBefore('#').trim()
        return cleaned.trimEnd('.')
    }

    fun isValidIpAddress(raw: String): Boolean {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return false
        if (parseIpv4ToLong(cleaned) != null) return true
        return cleaned.contains(':') &&
            runCatching { InetAddress.getByName(cleaned) is Inet6Address }.getOrDefault(false)
    }

    fun classifyNonPublicIpFa(ip: String): String? {
        val v4Long = parseIpv4ToLong(ip)
        if (v4Long != null) {
            val o1 = ((v4Long ushr 24) and 0xFF).toInt()
            val o2 = ((v4Long ushr 16) and 0xFF).toInt()
            return when {
                o1 == 127 -> "آدرس لوپ‌بک (127.0.0.0/8)"
                o1 == 10 || (o1 == 172 && o2 in 16..31) || (o1 == 192 && o2 == 168) ->
                    "آدرس شبکه خصوصی (RFC 1918)"
                o1 == 169 && o2 == 254 -> "آدرس لینک محلی (APIPA)"
                o1 == 100 && o2 in 64..127 -> "آدرس مشترک CGNAT (RFC 6598)"
                o1 in 224..239 -> "آدرس Multicast"
                o1 == 0 || o1 >= 240 -> "آدرس رزروشده سیستم"
                else -> null
            }
        }
        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        return when {
            addr.isLoopbackAddress -> "آدرس لوپ‌بک IPv6 (::1)"
            addr.isLinkLocalAddress -> "آدرس لینک محلی IPv6 (fe80::/10)"
            addr.isSiteLocalAddress -> "آدرس محلی سایت IPv6"
            addr.isMulticastAddress -> "آدرس Multicast IPv6"
            addr is Inet6Address && ((addr.address.firstOrNull()?.toInt()?.and(0xFE)) == 0xFC) ->
                "آدرس خصوصی IPv6 (Unique Local fc00::/7)"
            else -> null
        }
    }

    suspend fun runWhoisLookup(rawQuery: String): Result<WhoisLookupResult> = withContext(Dispatchers.IO) {
        val cleaned = normalizeDomainOrIpInput(rawQuery)
        if (!isValidHostOrIp(cleaned)) {
            return@withContext Result.failure(
                IllegalArgumentException("نام دامنه یا آدرس IP معتبر وارد کنید (مثال: github.com یا 8.8.8.8).")
            )
        }
        val isIp = isValidIpAddress(cleaned)
        if (isIp) {
            val nonPublic = classifyNonPublicIpFa(cleaned)
            if (nonPublic != null) {
                return@withContext Result.failure(
                    IllegalArgumentException("این آدرس $nonPublic است و اطلاعات WHOIS عمومی ندارد.")
                )
            }
        }

        val rdapPathType = if (isIp) "ip" else "domain"
        val encodedQuery = URLEncoder.encode(cleaned, "UTF-8")
        val rdapUrl = "https://rdap.org/$rdapPathType/$encodedQuery"

        var rdapFailure: Throwable? = null
        var rdapStatusCode: Int? = null
        try {
            currentCoroutineContext().ensureActive()
            val req = Request.Builder()
                .url(rdapUrl)
                .header("Accept", "application/rdap+json, application/json")
                .header("User-Agent", "ITToolkit-Android/1.0")
                .build()
            val (code, bodyText) = executeCancellableHttp(req)
            if (code in 200..299 && bodyText.isNotBlank()) {
                val parsed = parseRdapJsonResponse(
                    rawJson = bodyText,
                    query = cleaned,
                    isIpQuery = isIp,
                    sourceLabel = "RDAP (rdap.org)"
                )
                return@withContext Result.success(parsed)
            }
            rdapStatusCode = code
            if (code == 429) {
                return@withContext Result.failure(
                    IllegalStateException("محدودیت نرخ (Rate Limit - کد 429) از سرور RDAP دریافت شد. چند لحظه بعد دوباره تلاش کنید.")
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            rdapFailure = t
        }

        // Fallback to classic TCP Port 43 WHOIS (e.g. .ir or domains not covered by rdap.org)
        if (rdapFailure is UnknownHostException) {
            return@withContext Result.failure(
                IllegalStateException("اتصال اینترنت برقرار نیست یا سرور RDAP/WHOIS در دسترس نمی‌باشد.")
            )
        }

        val port43Attempt = runCatching {
            currentCoroutineContext().ensureActive()
            queryWhoisPort43(cleaned, isIp)
        }
        port43Attempt.onSuccess { res ->
            return@withContext Result.success(res)
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }

        val fallbackErr = port43Attempt.exceptionOrNull() ?: rdapFailure
        val errMsg = mapNetworkErrorToPersian(
            error = fallbackErr,
            httpCode = rdapStatusCode,
            contextFa = "استعلام WHOIS"
        )
        Result.failure(IllegalStateException(errMsg))
    }

    private suspend fun queryWhoisPort43(query: String, isIpQuery: Boolean): WhoisLookupResult {
        val ianaRaw = executeWhoisSocketQuery("whois.iana.org", query)
        val referralServer = extractWhoisReferral(ianaRaw)
            ?: if (!isIpQuery && query.endsWith(".ir", ignoreCase = true)) "whois.nic.ir" else null

        val targetServer: String
        val finalRaw: String
        if (!referralServer.isNullOrBlank() && !referralServer.equals("whois.iana.org", ignoreCase = true)) {
            currentCoroutineContext().ensureActive()
            targetServer = referralServer
            finalRaw = executeWhoisSocketQuery(referralServer, query)
        } else {
            targetServer = "whois.iana.org"
            finalRaw = ianaRaw
        }

        if (finalRaw.isBlank()) {
            error("پاسخ WHOIS از سرور $targetServer خالی بود.")
        }
        return parseRawWhoisText(
            rawText = finalRaw,
            query = query,
            isIpQuery = isIpQuery,
            sourceLabel = "WHOIS ($targetServer)"
        )
    }

    private suspend fun executeWhoisSocketQuery(server: String, query: String): String =
        suspendCancellableCoroutine { cont ->
            val socket = Socket()
            cont.invokeOnCancellation {
                runCatching { socket.close() }
            }
            try {
                socket.connect(InetSocketAddress(server, 43), 6000)
                socket.soTimeout = 7000
                val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
                writer.write("$query\r\n")
                writer.flush()
                val raw = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    .use { it.readText() }
                if (cont.isActive) {
                    cont.resume(raw)
                }
            } catch (t: Throwable) {
                if (cont.isActive) {
                    cont.resumeWithException(t)
                }
            } finally {
                runCatching { socket.close() }
            }
        }

    private fun extractWhoisReferral(ianaRaw: String): String? {
        ianaRaw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("refer:", ignoreCase = true) ||
                trimmed.startsWith("whois:", ignoreCase = true)
            ) {
                val value = trimmed.substringAfter(':').trim()
                if (value.isNotBlank() && !value.contains(' ')) {
                    return value
                }
            }
        }
        return null
    }

    fun parseRdapJsonResponse(
        rawJson: String,
        query: String,
        isIpQuery: Boolean,
        sourceLabel: String = "RDAP"
    ): WhoisLookupResult {
        val json = JSONObject(rawJson)
        val networkName = json.optString("name").trim().ifBlank { null }
        val country = json.optString("country").trim().ifBlank { null }
        val startAddr = json.optString("startAddress").trim()
        val endAddr = json.optString("endAddress").trim()

        val cidrs = mutableListOf<String>()
        val cidrArray = json.optJSONArray("cidr0_cidrs")
        if (cidrArray != null) {
            for (i in 0 until cidrArray.length()) {
                val c = cidrArray.optJSONObject(i) ?: continue
                val prefix4 = c.optString("v4prefix").trim()
                val prefix6 = c.optString("v6prefix").trim()
                val length = c.optInt("length", -1)
                if (length >= 0) {
                    val p = prefix4.ifBlank { prefix6 }
                    if (p.isNotBlank()) cidrs.add("$p/$length")
                }
            }
        }
        val ipRangeOrCidr = when {
            cidrs.isNotEmpty() && startAddr.isNotBlank() && endAddr.isNotBlank() ->
                "${cidrs.joinToString(", ")} ($startAddr - $endAddr)"
            cidrs.isNotEmpty() -> cidrs.joinToString(", ")
            startAddr.isNotBlank() && endAddr.isNotBlank() -> "$startAddr - $endAddr"
            else -> json.optString("handle").trim().ifBlank { null }
        }

        val asnList = mutableListOf<String>()
        val originAutnums = json.optJSONArray("arin_originas0_originautnums")
        if (originAutnums != null) {
            for (i in 0 until originAutnums.length()) {
                val num = originAutnums.optInt(i, -1)
                if (num > 0) asnList.add("AS$num")
            }
        }

        val statuses = mutableListOf<String>()
        val statusArr = json.optJSONArray("status")
        if (statusArr != null) {
            for (i in 0 until statusArr.length()) {
                statusArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { statuses.add(it) }
            }
        }

        var created: String? = null
        var updated: String? = null
        var expires: String? = null
        val eventsArr = json.optJSONArray("events")
        if (eventsArr != null) {
            for (i in 0 until eventsArr.length()) {
                val ev = eventsArr.optJSONObject(i) ?: continue
                val action = ev.optString("eventAction").trim().lowercase(Locale.US)
                val date = ev.optString("eventDate").trim().take(19).replace('T', ' ')
                if (date.isBlank()) continue
                when (action) {
                    "registration" -> if (created == null) created = date
                    "last changed", "last update of rdap database" -> if (updated == null) updated = date
                    "expiration" -> if (expires == null) expires = date
                }
            }
        }

        val nameServers = mutableListOf<String>()
        val nsArr = json.optJSONArray("nameservers")
        if (nsArr != null) {
            for (i in 0 until nsArr.length()) {
                val nsObj = nsArr.optJSONObject(i) ?: continue
                val ldh = nsObj.optString("ldhName").trim()
                if (ldh.isNotBlank()) nameServers.add(ldh.lowercase(Locale.US))
            }
        }

        val dnssecSigned = json.optJSONObject("secureDNS")?.let { sec ->
            if (sec.has("delegationSigned")) sec.optBoolean("delegationSigned") else null
        }

        var registrarOrOrg: String? = null
        var abuseContact: String? = null
        extractEntityDetails(
            entitiesArray = json.optJSONArray("entities"),
            onOrgFound = { name, isPreferred ->
                if (isPreferred || registrarOrOrg == null) registrarOrOrg = name
            },
            onAbuseFound = { contact ->
                if (abuseContact == null) abuseContact = contact
            }
        )

        val rawSummary = buildString {
            appendLine("Source: $sourceLabel")
            json.optString("ldhName").takeIf { it.isNotBlank() }?.let { appendLine("Domain: $it") }
            json.optString("handle").takeIf { it.isNotBlank() }?.let { appendLine("Handle: $it") }
            registrarOrOrg?.let { appendLine("Registrar/Org: $it") }
            networkName?.let { appendLine("Network: $it") }
            ipRangeOrCidr?.let { appendLine("Range/CIDR: $it") }
            if (asnList.isNotEmpty()) appendLine("Origin AS: ${asnList.joinToString(", ")}")
            country?.let { appendLine("Country: $it") }
            created?.let { appendLine("Created: $it") }
            updated?.let { appendLine("Updated: $it") }
            expires?.let { appendLine("Expires: $it") }
            if (statuses.isNotEmpty()) appendLine("Status: ${statuses.joinToString(", ")}")
            if (nameServers.isNotEmpty()) appendLine("Name Servers: ${nameServers.joinToString(", ")}")
            abuseContact?.let { appendLine("Abuse Contact: $it") }
            json.optString("port43").takeIf { it.isNotBlank() }?.let { appendLine("Port43 WHOIS: $it") }
        }.trim()

        return WhoisLookupResult(
            query = query,
            isIpQuery = isIpQuery,
            sourceLabel = sourceLabel,
            registrarOrOrg = registrarOrOrg,
            networkName = networkName,
            ipRangeOrCidr = ipRangeOrCidr,
            asn = asnList.takeIf { it.isNotEmpty() }?.joinToString(", "),
            country = country,
            statuses = statuses.distinct(),
            createdDate = created,
            updatedDate = updated,
            expiresDate = expires,
            nameServers = nameServers.distinct(),
            dnssecSigned = dnssecSigned,
            abuseContact = abuseContact,
            rawSummaryText = rawSummary
        )
    }

    private fun extractEntityDetails(
        entitiesArray: JSONArray?,
        onOrgFound: (name: String, isPreferredRole: Boolean) -> Unit,
        onAbuseFound: (String) -> Unit
    ) {
        if (entitiesArray == null) return
        for (i in 0 until entitiesArray.length()) {
            val entity = entitiesArray.optJSONObject(i) ?: continue
            val roles = mutableListOf<String>()
            val rolesArr = entity.optJSONArray("roles")
            if (rolesArr != null) {
                for (r in 0 until rolesArr.length()) {
                    roles.add(rolesArr.optString(r).lowercase(Locale.US))
                }
            }
            val isPreferred = "registrar" in roles || "registrant" in roles || "administrative" in roles
            val isAbuse = "abuse" in roles

            val vcard = entity.optJSONArray("vcardArray")
            val props = vcard?.optJSONArray(1)
            if (props != null) {
                for (p in 0 until props.length()) {
                    val prop = props.optJSONArray(p) ?: continue
                    val key = prop.optString(0).lowercase(Locale.US)
                    val value = prop.optString(3).trim()
                    if (value.isBlank()) continue
                    if ((key == "fn" || key == "org") && !value.equals("REDACTED FOR PRIVACY", ignoreCase = true)) {
                        onOrgFound(value, isPreferred)
                    } else if (isAbuse && key == "email") {
                        onAbuseFound(value)
                    }
                }
            }
            extractEntityDetails(entity.optJSONArray("entities"), onOrgFound, onAbuseFound)
        }
    }

    fun parseRawWhoisText(
        rawText: String,
        query: String,
        isIpQuery: Boolean,
        sourceLabel: String = "WHOIS"
    ): WhoisLookupResult {
        var registrarOrOrg: String? = null
        var networkName: String? = null
        var ipRange: String? = null
        var cidr: String? = null
        var asn: String? = null
        var country: String? = null
        var created: String? = null
        var updated: String? = null
        var expires: String? = null
        var dnssec: Boolean? = null
        var abuseContact: String? = null
        val statuses = mutableListOf<String>()
        val nameServers = mutableListOf<String>()

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("%") || line.startsWith("#")) return@forEach
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) return@forEach

            val key = line.substring(0, colonIdx).trim().lowercase(Locale.US)
            val value = line.substring(colonIdx + 1).trim()
            if (value.isBlank()) return@forEach

            when (key) {
                "registrar", "sponsoring registrar", "registrar name" ->
                    if (registrarOrOrg == null) registrarOrOrg = value
                "orgname", "org-name", "organization", "org", "descr", "owner", "person", "holder-c" ->
                    if (registrarOrOrg == null && !value.contains("REDACTED", ignoreCase = true)) {
                        registrarOrOrg = value
                    }
                "netname" -> if (networkName == null) networkName = value
                "netrange", "inetnum", "inet6num" -> if (ipRange == null) ipRange = value
                "cidr", "route", "route6" -> if (cidr == null) cidr = value
                "origin", "originas" -> if (asn == null) asn = value.uppercase(Locale.US)
                "country" -> if (country == null) country = value.uppercase(Locale.US)
                "creation date", "creation-date", "created", "created date", "registered", "registration time" ->
                    if (created == null) created = value.take(19).replace('T', ' ')
                "updated date", "updated", "last-modified", "last updated", "last-updated", "last_updated", "changed" ->
                    if (updated == null) updated = value.take(19).replace('T', ' ')
                "registry expiry date", "registrar registration expiration date", "expiration date", "expiry date", "expiry-date", "expires", "expire-date", "paid-till" ->
                    if (expires == null) expires = value.take(19).replace('T', ' ')
                "domain status", "status" -> statuses.add(value.substringBefore(' '))
                "name server", "nserver", "nameserver" ->
                    nameServers.add(value.substringBefore(' ').lowercase(Locale.US))
                "dnssec" -> dnssec = value.contains("signed", ignoreCase = true) &&
                    !value.contains("unsigned", ignoreCase = true)
                "registrar abuse contact email", "abuse-mailbox", "e-mail" ->
                    if (abuseContact == null && value.contains('@')) abuseContact = value
            }
        }

        val combinedRange = listOfNotNull(cidr, ipRange).distinct().takeIf { it.isNotEmpty() }?.joinToString(" • ")

        return WhoisLookupResult(
            query = query,
            isIpQuery = isIpQuery,
            sourceLabel = sourceLabel,
            registrarOrOrg = registrarOrOrg,
            networkName = networkName,
            ipRangeOrCidr = combinedRange,
            asn = asn,
            country = country,
            statuses = statuses.distinct().take(6),
            createdDate = created,
            updatedDate = updated,
            expiresDate = expires,
            nameServers = nameServers.distinct(),
            dnssecSigned = dnssec,
            abuseContact = abuseContact,
            rawSummaryText = rawText.trim().take(3500)
        )
    }

    // endregion

    // region IP Blacklist / Reputation Check

    private data class DnsblProviderSpec(
        val name: String,
        val zone: String,
        val categoryLabel: String,
        val supportsIpv6: Boolean
    )

    private val dnsblProviders = listOf(
        DnsblProviderSpec("Spamhaus ZEN", "zen.spamhaus.org", "DNSBL (اسپم/بات‌نت)", supportsIpv6 = true),
        DnsblProviderSpec("Barracuda BRBL", "b.barracudacentral.org", "DNSBL", supportsIpv6 = false),
        DnsblProviderSpec("SpamCop BL", "bl.spamcop.net", "DNSBL (اسپم)", supportsIpv6 = false),
        DnsblProviderSpec("Abuseat CBL", "cbl.abuseat.org", "DNSBL (بات‌نت)", supportsIpv6 = false),
        DnsblProviderSpec("SORBS DNSBL", "dnsbl.sorbs.net", "DNSBL", supportsIpv6 = false),
        DnsblProviderSpec("DroneBL", "dnsbl.dronebl.org", "DNSBL (پروکسی/بات)", supportsIpv6 = true)
    )

    fun toDnsblReverseLabels(ip: String): Pair<String, Boolean>? {
        val trimmed = ip.trim()
        if (parseIpv4ToLong(trimmed) != null) {
            val parts = trimmed.split('.')
            return "${parts[3]}.${parts[2]}.${parts[1]}.${parts[0]}" to false
        }
        val addr = runCatching { InetAddress.getByName(trimmed) }.getOrNull() as? Inet6Address ?: return null
        val nibbles = addr.address.joinToString("") { b ->
            String.format(Locale.US, "%02x", b.toInt() and 0xFF)
        }.reversed().toCharArray().joinToString(".")
        return nibbles to true
    }

    suspend fun runIpBlacklistCheck(rawIp: String): Result<BlacklistCheckResult> = withContext(Dispatchers.IO) {
        val cleanIp = rawIp.trim()
        if (!isValidIpAddress(cleanIp)) {
            return@withContext Result.failure(
                IllegalArgumentException("آدرس IPv4 یا IPv6 معتبر وارد کنید (مثال: 8.8.8.8 یا 1.1.1.1).")
            )
        }
        val nonPublicFa = classifyNonPublicIpFa(cleanIp)
        if (nonPublicFa != null) {
            return@withContext Result.failure(
                IllegalArgumentException("آدرس «$cleanIp» یک $nonPublicFa است و در بلک‌لیست‌های عمومی اینترنتی ثبت نمی‌شود.")
            )
        }

        val (reversedLabels, isIpv6) = toDnsblReverseLabels(cleanIp)
            ?: return@withContext Result.failure(IllegalArgumentException("امکان پردازش آدرس IP واردشده وجود ندارد."))

        val sourceResults = coroutineScope {
            val dnsblJobs = dnsblProviders.map { provider ->
                async {
                    if (isIpv6 && !provider.supportsIpv6) {
                        BlacklistSourceResult(
                            sourceName = provider.name,
                            categoryLabel = provider.categoryLabel,
                            status = BlacklistSourceStatus.NOT_SUPPORTED,
                            summaryFa = "این سرویس فقط برای آدرس‌های IPv4 فعال است."
                        )
                    } else {
                        checkSingleDnsblProvider(provider, reversedLabels)
                    }
                }
            }
            val stopForumSpamJob = async { checkStopForumSpam(cleanIp) }
            val internetDbJob = async { checkShodanInternetDb(cleanIp) }

            (dnsblJobs + listOf(stopForumSpamJob, internetDbJob)).awaitAll()
        }

        val listedCount = sourceResults.count { it.status == BlacklistSourceStatus.LISTED }
        val cleanCount = sourceResults.count { it.status == BlacklistSourceStatus.CLEAN }
        val rateLimitedCount = sourceResults.count { it.status == BlacklistSourceStatus.RATE_LIMITED }
        val errorCount = sourceResults.count { it.status == BlacklistSourceStatus.ERROR }

        // If every active check failed (e.g. device is completely offline), present a clear network error
        val activeChecks = sourceResults.count { it.status != BlacklistSourceStatus.NOT_SUPPORTED }
        if (activeChecks > 0 && cleanCount == 0 && listedCount == 0 && rateLimitedCount == 0 && errorCount == activeChecks) {
            return@withContext Result.failure(
                IllegalStateException("اتصال به اینترنت یا سرویس‌های بررسی بلک‌لیست برقرار نیست. لطفاً شبکه را بررسی کنید.")
            )
        }

        val overallSummaryFa = when {
            listedCount > 0 ->
                "هشدار: این IP در $listedCount منبع به‌عنوان مشکوک یا بلک‌لیست ثبت شده است."
            cleanCount > 0 && rateLimitedCount == 0 && errorCount == 0 ->
                "وضعیت پاک: این IP در هیچ‌یک از منابع بررسی‌شده گزارش منفی ندارد."
            cleanCount > 0 ->
                "در $cleanCount منبع پاک بود ($rateLimitedCount محدودیت نرخ، $errorCount خطای موقت منبع)."
            rateLimitedCount > 0 ->
                "محدودیت نرخ (Rate Limit) موقت در منابع؛ چند لحظه بعد دوباره امتحان کنید."
            else ->
                "بررسی کامل انجام نشد."
        }

        Result.success(
            BlacklistCheckResult(
                targetIp = cleanIp,
                ipVersionLabel = if (isIpv6) "IPv6" else "IPv4",
                listedCount = listedCount,
                cleanCount = cleanCount,
                rateLimitedCount = rateLimitedCount,
                errorCount = errorCount,
                overallSummaryFa = overallSummaryFa,
                hasRisk = listedCount > 0,
                sources = sourceResults
            )
        )
    }

    private suspend fun checkSingleDnsblProvider(
        provider: DnsblProviderSpec,
        reversedLabels: String
    ): BlacklistSourceResult {
        val queryDomain = "$reversedLabels.${provider.zone}"
        val encoded = URLEncoder.encode(queryDomain, "UTF-8")
        val dohEndpoints = listOf(
            "https://cloudflare-dns.com/dns-query?name=$encoded&type=A",
            "https://dns.google/resolve?name=$encoded&type=A"
        )
        var lastError: Throwable? = null
        var lastHttpCode: Int? = null

        for (url in dohEndpoints) {
            currentCoroutineContext().ensureActive()
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                val (code, bodyText) = executeCancellableHttp(req)
                if (code == 429) {
                    lastHttpCode = 429
                    continue
                }
                if (code !in 200..299) {
                    lastHttpCode = code
                    continue
                }
                return parseDnsblDohResponse(
                    rawJson = bodyText,
                    sourceName = provider.name,
                    categoryLabel = provider.categoryLabel
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
            }
        }

        return if (lastHttpCode == 429) {
            BlacklistSourceResult(
                sourceName = provider.name,
                categoryLabel = provider.categoryLabel,
                status = BlacklistSourceStatus.RATE_LIMITED,
                summaryFa = "محدودیت نرخ درخواست موقت (HTTP 429)"
            )
        } else {
            BlacklistSourceResult(
                sourceName = provider.name,
                categoryLabel = provider.categoryLabel,
                status = BlacklistSourceStatus.ERROR,
                summaryFa = mapNetworkErrorToPersian(lastError, lastHttpCode, provider.name)
            )
        }
    }

    fun parseDnsblDohResponse(
        rawJson: String,
        sourceName: String,
        categoryLabel: String
    ): BlacklistSourceResult {
        val json = JSONObject(rawJson)
        val statusCode = json.optInt("Status", 0)
        val answers = json.optJSONArray("Answer")

        val aCodes = mutableListOf<String>()
        if (answers != null) {
            for (i in 0 until answers.length()) {
                val obj = answers.optJSONObject(i) ?: continue
                if (obj.optInt("type", 1) == 1) {
                    val data = obj.optString("data").trim()
                    if (data.isNotBlank()) aCodes.add(data)
                }
            }
        }

        if (statusCode == 3 || aCodes.isEmpty()) {
            return BlacklistSourceResult(
                sourceName = sourceName,
                categoryLabel = categoryLabel,
                status = BlacklistSourceStatus.CLEAN,
                summaryFa = "پاک (در این لیست سیاه ثبت نشده است)"
            )
        }

        // Spamhaus & common DNSBLs return 127.255.255.* when public resolver rate limit / policy refusal applies
        val rateLimitCodes = aCodes.filter { it.startsWith("127.255.255.") }
        val listingCodes = aCodes.filter { !it.startsWith("127.255.255.") }
        if (listingCodes.isEmpty() && rateLimitCodes.isNotEmpty()) {
            return BlacklistSourceResult(
                sourceName = sourceName,
                categoryLabel = categoryLabel,
                status = BlacklistSourceStatus.RATE_LIMITED,
                summaryFa = "محدودیت نرخ سرویس‌دهنده DNSBL روی Resolver عمومی",
                detail = "کد بازگشتی: ${rateLimitCodes.joinToString(", ")}"
            )
        }

        val effectiveCodes = if (listingCodes.isNotEmpty()) listingCodes else aCodes
        return BlacklistSourceResult(
            sourceName = sourceName,
            categoryLabel = categoryLabel,
            status = BlacklistSourceStatus.LISTED,
            summaryFa = "در لیست سیاه ثبت شده است (${effectiveCodes.joinToString(", ")})",
            detail = effectiveCodes.joinToString(", ")
        )
    }

    private suspend fun checkStopForumSpam(ip: String): BlacklistSourceResult {
        val encoded = URLEncoder.encode(ip, "UTF-8")
        val url = "https://api.stopforumspam.org/api?ip=$encoded&json"
        return try {
            currentCoroutineContext().ensureActive()
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "ITToolkit-Android/1.0")
                .build()
            val (code, bodyText) = executeCancellableHttp(req)
            when {
                code == 429 -> BlacklistSourceResult(
                    sourceName = "StopForumSpam",
                    categoryLabel = "اعتبار IP / اسپم",
                    status = BlacklistSourceStatus.RATE_LIMITED,
                    summaryFa = "محدودیت نرخ درخواست (HTTP 429)"
                )
                code !in 200..299 -> BlacklistSourceResult(
                    sourceName = "StopForumSpam",
                    categoryLabel = "اعتبار IP / اسپم",
                    status = BlacklistSourceStatus.ERROR,
                    summaryFa = mapNetworkErrorToPersian(null, code, "StopForumSpam")
                )
                else -> parseStopForumSpamJson(bodyText)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            BlacklistSourceResult(
                sourceName = "StopForumSpam",
                categoryLabel = "اعتبار IP / اسپم",
                status = BlacklistSourceStatus.ERROR,
                summaryFa = mapNetworkErrorToPersian(t, null, "StopForumSpam")
            )
        }
    }

    fun parseStopForumSpamJson(rawJson: String): BlacklistSourceResult {
        val root = JSONObject(rawJson)
        if (root.optInt("success", 1) == 0) {
            val errText = sanitizeNetworkErrorMessage(root.optString("error"))
            val isRate = errText.contains("rate", ignoreCase = true) || errText.contains("limit", ignoreCase = true)
            return BlacklistSourceResult(
                sourceName = "StopForumSpam",
                categoryLabel = "اعتبار IP / اسپم",
                status = if (isRate) BlacklistSourceStatus.RATE_LIMITED else BlacklistSourceStatus.ERROR,
                summaryFa = if (isRate) "محدودیت نرخ StopForumSpam" else "خطای سرویس: $errText"
            )
        }
        val ipObj = root.optJSONObject("ip") ?: return BlacklistSourceResult(
            sourceName = "StopForumSpam",
            categoryLabel = "اعتبار IP / اسپم",
            status = BlacklistSourceStatus.ERROR,
            summaryFa = "پاسخ نامعتبر از StopForumSpam"
        )
        val appears = ipObj.optInt("appears", 0) > 0
        val frequency = ipObj.optInt("frequency", 0)
        val confidence = ipObj.optDouble("confidence", 0.0)
        return if (appears) {
            BlacklistSourceResult(
                sourceName = "StopForumSpam",
                categoryLabel = "اعتبار IP / اسپم",
                status = BlacklistSourceStatus.LISTED,
                summaryFa = "گزارش اسپم/سوءاستفاده ثبت شده ($frequency بار • اطمینان ${formatMs(confidence)}%)",
                detail = "frequency=$frequency, confidence=${formatMs(confidence)}%"
            )
        } else {
            BlacklistSourceResult(
                sourceName = "StopForumSpam",
                categoryLabel = "اعتبار IP / اسپم",
                status = BlacklistSourceStatus.CLEAN,
                summaryFa = "پاک (گزارش اسپم ثبت نشده است)"
            )
        }
    }

    private suspend fun checkShodanInternetDb(ip: String): BlacklistSourceResult {
        val encoded = URLEncoder.encode(ip, "UTF-8")
        val url = "https://internetdb.shodan.io/$encoded"
        return try {
            currentCoroutineContext().ensureActive()
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "ITToolkit-Android/1.0")
                .build()
            val (code, bodyText) = executeCancellableHttp(req)
            when {
                code == 404 -> BlacklistSourceResult(
                    sourceName = "Shodan InternetDB",
                    categoryLabel = "ریسک / آسیب‌پذیری",
                    status = BlacklistSourceStatus.CLEAN,
                    summaryFa = "پاک (برچسب ریسک یا آسیب‌پذیری ثبت نشده است)"
                )
                code == 429 -> BlacklistSourceResult(
                    sourceName = "Shodan InternetDB",
                    categoryLabel = "ریسک / آسیب‌پذیری",
                    status = BlacklistSourceStatus.RATE_LIMITED,
                    summaryFa = "محدودیت نرخ درخواست (HTTP 429)"
                )
                code !in 200..299 -> BlacklistSourceResult(
                    sourceName = "Shodan InternetDB",
                    categoryLabel = "ریسک / آسیب‌پذیری",
                    status = BlacklistSourceStatus.ERROR,
                    summaryFa = mapNetworkErrorToPersian(null, code, "Shodan InternetDB")
                )
                else -> parseInternetDbJson(bodyText)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            BlacklistSourceResult(
                sourceName = "Shodan InternetDB",
                categoryLabel = "ریسک / آسیب‌پذیری",
                status = BlacklistSourceStatus.ERROR,
                summaryFa = mapNetworkErrorToPersian(t, null, "Shodan InternetDB")
            )
        }
    }

    fun parseInternetDbJson(rawJson: String): BlacklistSourceResult {
        val json = JSONObject(rawJson)
        val tags = jsonArrayToList(json.optJSONArray("tags"))
        val vulns = jsonArrayToList(json.optJSONArray("vulns"))
        val ports = mutableListOf<Int>()
        val portsArr = json.optJSONArray("ports")
        if (portsArr != null) {
            for (i in 0 until portsArr.length()) {
                val p = portsArr.optInt(i, -1)
                if (p > 0) ports.add(p)
            }
        }

        val riskyTags = setOf("compromised", "honeypot", "malware", "botnet", "scanner", "tor", "vpn", "proxy", "self-signed")
        val matchedRiskTags = tags.filter { it.lowercase(Locale.US) in riskyTags }
        val isRisky = matchedRiskTags.isNotEmpty() || vulns.isNotEmpty()

        val detailParts = buildList {
            if (tags.isNotEmpty()) add("برچسب‌ها: ${tags.joinToString(", ")}")
            if (vulns.isNotEmpty()) add("${vulns.size} CVE")
            if (ports.isNotEmpty()) add("پورت‌های باز: ${ports.take(8).joinToString(", ")}")
        }.joinToString(" • ").ifBlank { null }

        return if (isRisky) {
            BlacklistSourceResult(
                sourceName = "Shodan InternetDB",
                categoryLabel = "ریسک / آسیب‌پذیری",
                status = BlacklistSourceStatus.LISTED,
                summaryFa = buildString {
                    append("برچسب یا آسیب‌پذیری ریسک ثبت شده")
                    if (matchedRiskTags.isNotEmpty()) append(" (${matchedRiskTags.joinToString(", ")})")
                    if (vulns.isNotEmpty()) append(" • ${vulns.size} آسیب‌پذیری CVE")
                },
                detail = detailParts
            )
        } else {
            BlacklistSourceResult(
                sourceName = "Shodan InternetDB",
                categoryLabel = "ریسک / آسیب‌پذیری",
                status = BlacklistSourceStatus.CLEAN,
                summaryFa = if (ports.isNotEmpty()) {
                    "بدون برچسب بدافزار/ریسک (${ports.size} پورت باز مشاهده شده)"
                } else {
                    "پاک (بدون برچسب ریسک یا آسیب‌پذیری)"
                },
                detail = detailParts
            )
        }
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until array.length()) {
            array.optString(i).trim().takeIf { it.isNotEmpty() }?.let { list.add(it) }
        }
        return list
    }

    private suspend fun executeCancellableHttp(request: Request): Pair<Int, String> =
        suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        if (cont.isActive) {
                            cont.resume(resp.code to body)
                        }
                    }
                }
            })
        }

    fun sanitizeNetworkErrorMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return "خطای نامشخص"
        var sanitized = raw
        sanitized = sanitized.replace(
            Regex("(api[_-]?key|token|access[_-]?token|auth|secret|key)\\s*[=:]\\s*[^\\s&\"']+", RegexOption.IGNORE_CASE),
            "$1=***"
        )
        sanitized = sanitized.replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer ***")
        sanitized = sanitized.replace(Regex("github_pat_[A-Za-z0-9_]+"), "github_pat_***")
        sanitized = sanitized.replace(Regex("gh[pousr]_[A-Za-z0-9_]+"), "gh_***")
        return sanitized.trim().take(160)
    }

    private fun mapNetworkErrorToPersian(
        error: Throwable?,
        httpCode: Int?,
        contextFa: String
    ): String {
        if (httpCode != null) {
            return when (httpCode) {
                404 -> "رکوردی برای این ورودی در سرویس $contextFa یافت نشد (404)."
                429 -> "محدودیت نرخ (Rate Limit - 429) در سرویس $contextFa فعال شده است؛ لحظاتی بعد تلاش کنید."
                401, 403 -> "دسترسی به سرویس $contextFa محدود شده است ($httpCode)."
                in 500..599 -> "خطای موقت سرور $contextFa (کد $httpCode)."
                else -> "پاسخ ناموفق از $contextFa (کد $httpCode)."
            }
        }
        return when (error) {
            is UnknownHostException, is ConnectException ->
                "اتصال اینترنت برقرار نیست یا سرور در دسترس نمی‌باشد."
            is SocketTimeoutException ->
                "زمان انتظار برای پاسخ $contextFa به پایان رسید (Timeout)."
            is IOException ->
                "خطای شبکه هنگام ارتباط با $contextFa."
            null -> "پاسخی از سرویس $contextFa دریافت نشد."
            else -> "خطا در $contextFa: ${sanitizeNetworkErrorMessage(error.localizedMessage ?: error.message)}"
        }
    }

    // endregion

    // region Quick TCP Port Scanner

    fun parsePortSpec(rawSpec: String, maxPorts: Int = MAX_PORTS_PER_SCAN): Result<List<Int>> {
        val cleaned = rawSpec.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("حداقل یک شماره پورت یا بازه (مثل 22, 80, 443 یا 8000-8010) وارد کنید.")
            )
        }
        val tokens = cleaned.split(',', '،', ';', '\n', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return Result.failure(IllegalArgumentException("شماره پورتی برای اسکن یافت نشد."))
        }

        val parsedPorts = LinkedHashSet<Int>()
        for (token in tokens) {
            if (token.contains('-') || token.contains("..")) {
                val sep = if (token.contains("..")) ".." else "-"
                val parts = token.split(sep)
                if (parts.size != 2) {
                    return Result.failure(IllegalArgumentException("بازه پورت «$token» نامعتبر است (مثال صحیح: 8000-8010)."))
                }
                val start = parts[0].trim().toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("شروع بازه «$token» باید عدد باشد."))
                val end = parts[1].trim().toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("پایان بازه «$token» باید عدد باشد."))
                if (start !in 1..65535 || end !in 1..65535 || start > end) {
                    return Result.failure(IllegalArgumentException("بازه پورت «$token» باید بین 1 تا 65535 و صعودی باشد."))
                }
                if (parsedPorts.size + (end - start + 1) > maxPorts) {
                    return Result.failure(IllegalArgumentException("حداکثر $maxPorts پورت در هر نوبت اسکن مجاز است."))
                }
                for (p in start..end) {
                    parsedPorts.add(p)
                }
            } else {
                val port = token.toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("مقدار پورت «$token» نامعتبر است."))
                if (port !in 1..65535) {
                    return Result.failure(IllegalArgumentException("شماره پورت «$port» باید بین 1 تا 65535 باشد."))
                }
                parsedPorts.add(port)
                if (parsedPorts.size > maxPorts) {
                    return Result.failure(IllegalArgumentException("حداکثر $maxPorts پورت در هر نوبت اسکن مجاز است."))
                }
            }
        }

        return Result.success(parsedPorts.sorted())
    }

    fun suggestPortServiceName(port: Int): String = when (port) {
        20, 21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        25 -> "SMTP"
        53 -> "DNS"
        67, 68 -> "DHCP"
        80 -> "HTTP"
        110 -> "POP3"
        123 -> "NTP"
        135 -> "RPC"
        139, 445 -> "SMB"
        143 -> "IMAP"
        161 -> "SNMP"
        389 -> "LDAP"
        443 -> "HTTPS"
        465, 587 -> "SMTPS"
        636 -> "LDAPS"
        993 -> "IMAPS"
        995 -> "POP3S"
        1433 -> "MSSQL"
        1521 -> "Oracle"
        3306 -> "MySQL"
        3389 -> "RDP"
        5432 -> "PostgreSQL"
        5900 -> "VNC"
        6379 -> "Redis"
        8080, 8443 -> "HTTP-Alt"
        else -> "TCP"
    }

    suspend fun scanTcpPorts(
        host: String,
        ports: List<Int>,
        timeoutMs: Int = 800,
        onPortScanned: (TcpPortScanEntry) -> Unit = {}
    ): Result<TcpPortScanResult> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (!isValidHostOrIp(cleanHost)) {
            return@withContext Result.failure(IllegalArgumentException("آدرس Host یا IP معتبر نیست."))
        }
        if (ports.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("لیست پورت‌ها خالی است."))
        }

        val resolved = runCatching { InetAddress.getByName(cleanHost) }.getOrElse {
            return@withContext Result.failure(
                IllegalStateException("نام میزبان «$cleanHost» قابل تبدیل به IP نبود (عدم دسترسی DNS یا آفلاین).")
            )
        }
        val resolvedIp = resolved.hostAddress?.substringBefore('%') ?: cleanHost
        val boundedTimeout = timeoutMs.coerceIn(200, 5000)
        val semaphore = Semaphore(16)

        val entries = coroutineScope {
            ports.map { port ->
                async {
                    semaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        val entry = probeSingleTcpPort(
                            resolvedIp = resolvedIp,
                            port = port,
                            timeoutMs = boundedTimeout
                        )
                        onPortScanned(entry)
                        entry
                    }
                }
            }.awaitAll()
        }

        Result.success(
            TcpPortScanResult(
                targetHost = cleanHost,
                resolvedIp = resolvedIp,
                totalRequested = ports.size,
                entries = entries.sortedBy { it.port },
                wasCancelled = false
            )
        )
    }

    private suspend fun probeSingleTcpPort(
        resolvedIp: String,
        port: Int,
        timeoutMs: Int
    ): TcpPortScanEntry = suspendCancellableCoroutine { cont ->
        val socket = Socket()
        cont.invokeOnCancellation {
            runCatching { socket.close() }
        }
        val startNs = System.nanoTime()
        try {
            socket.connect(InetSocketAddress(resolvedIp, port), timeoutMs)
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            if (cont.isActive) {
                cont.resume(
                    TcpPortScanEntry(
                        port = port,
                        serviceName = suggestPortServiceName(port),
                        status = TcpPortStatus.OPEN,
                        latencyMs = elapsedMs
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            if (cont.isActive) {
                cont.resume(
                    TcpPortScanEntry(
                        port = port,
                        serviceName = suggestPortServiceName(port),
                        status = TcpPortStatus.TIMEOUT,
                        latencyMs = null
                    )
                )
            }
        } catch (_: Throwable) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            if (cont.isActive) {
                cont.resume(
                    TcpPortScanEntry(
                        port = port,
                        serviceName = suggestPortServiceName(port),
                        status = TcpPortStatus.CLOSED,
                        latencyMs = elapsedMs
                    )
                )
            }
        } finally {
            runCatching { socket.close() }
        }
    }

    // endregion
}

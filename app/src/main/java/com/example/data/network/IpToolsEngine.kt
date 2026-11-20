package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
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

object IpToolsEngine {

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
        return String.format(java.util.Locale.US, "%.1f", value)
    }
}

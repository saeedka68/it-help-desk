package com.example.data

import com.example.data.local.CustomReferenceEntryEntity
import com.example.data.local.CustomReferenceKind
import com.example.data.local.PersianCalendarUtils
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import java.security.SecureRandom
import kotlin.math.ln

// ---------------------------------------------------------------------------
// 1. Calculator Engine (BigDecimal Recursive-Descent Parser)
// ---------------------------------------------------------------------------

data class CalculatorHistoryItem(
    val expression: String,
    val result: String
)

object CalculatorEngine {
    private val mathContext = MathContext(16, RoundingMode.HALF_UP)

    fun normalizeExpression(raw: String): String {
        val ascii = PersianCalendarUtils.toAsciiDigits(raw)
        return buildString(ascii.length) {
            for (ch in ascii) {
                when (ch) {
                    '×', 'x', 'X' -> append('*')
                    '÷' -> append('/')
                    '−', '–', '—' -> append('-')
                    '٫', '،' -> append('.')
                    ' ' -> Unit
                    else -> append(ch)
                }
            }
        }
    }

    fun tryEvaluatePreview(expression: String): String? {
        val norm = normalizeExpression(expression)
        if (norm.isBlank()) return null
        val hasOperatorOrParen = norm.any { it in charArrayOf('+', '-', '*', '/', '%', '(', ')') }
        if (!hasOperatorOrParen) return null
        return evaluate(expression).getOrNull()
    }

    fun evaluate(expression: String): Result<String> {
        val norm = normalizeExpression(expression)
        if (norm.isBlank()) {
            return Result.failure(IllegalArgumentException("عبارت ریاضی خالی است"))
        }
        return runCatching {
            val parser = Parser(norm)
            val value = parser.parseExpression()
            if (!parser.isAtEnd()) {
                throw IllegalArgumentException("کاراکتر نامعتبر در عبارت: ${parser.peek()}")
            }
            formatBigDecimal(value)
        }
    }

    private fun formatBigDecimal(value: BigDecimal): String {
        val normalized = if (value.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO
        } else {
            value.stripTrailingZeros()
        }
        val plain = normalized.toPlainString()
        return if (plain.length > 22) {
            normalized.round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros().toString()
        } else {
            plain
        }
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length
        fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        fun parseExpression(): BigDecimal {
            var left = parseTerm()
            while (!isAtEnd()) {
                when (peek()) {
                    '+' -> {
                        pos++
                        left = left.add(parseTerm(), mathContext)
                    }
                    '-' -> {
                        pos++
                        left = left.subtract(parseTerm(), mathContext)
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): BigDecimal {
            var left = parseFactor()
            while (!isAtEnd()) {
                when {
                    peek() == '*' -> {
                        pos++
                        left = left.multiply(parseFactor(), mathContext)
                    }
                    peek() == '/' -> {
                        pos++
                        val right = parseFactor()
                        if (right.compareTo(BigDecimal.ZERO) == 0) {
                            throw ArithmeticException("تقسیم بر صفر مجاز نیست")
                        }
                        left = left.divide(right, 12, RoundingMode.HALF_UP)
                    }
                    peek() == '(' -> {
                        // Implicit multiplication such as 2(3+4)
                        left = left.multiply(parseFactor(), mathContext)
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseFactor(): BigDecimal {
            if (!isAtEnd()) {
                if (peek() == '+') {
                    pos++
                    return parseFactor()
                }
                if (peek() == '-') {
                    pos++
                    return parseFactor().negate()
                }
            }
            var value = parsePrimary()
            while (!isAtEnd() && peek() == '%') {
                pos++
                value = value.divide(BigDecimal(100), 12, RoundingMode.HALF_UP)
            }
            return value
        }

        private fun parsePrimary(): BigDecimal {
            if (isAtEnd()) {
                throw IllegalArgumentException("عبارت ریاضی ناقص است")
            }
            if (peek() == '(') {
                pos++
                val inner = parseExpression()
                if (isAtEnd() || peek() != ')') {
                    throw IllegalArgumentException("پرانتز بسته نشده است")
                }
                pos++
                return inner
            }
            val start = pos
            var hasDigit = false
            var hasDot = false
            while (!isAtEnd()) {
                val ch = peek()
                if (ch in '0'..'9') {
                    hasDigit = true
                    pos++
                } else if (ch == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else {
                    break
                }
            }
            if (!hasDigit) {
                throw IllegalArgumentException("ساختار عبارت ریاضی معتبر نیست")
            }
            val numStr = src.substring(start, pos)
            val normalizedNum = if (numStr.startsWith(".")) "0$numStr" else numStr
            return BigDecimal(normalizedNum)
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Password Generator Engine (SecureRandom Only)
// ---------------------------------------------------------------------------

enum class PasswordStrengthLevel(val labelFa: String) {
    WEAK("ضعیف"),
    MEDIUM("متوسط"),
    STRONG("قوی"),
    VERY_STRONG("بسیار قوی")
}

data class PasswordGeneratorOptions(
    val length: Int = 16,
    val includeUpper: Boolean = true,
    val includeLower: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = false
)

data class GeneratedPasswordResult(
    val password: String,
    val strength: PasswordStrengthLevel,
    val entropyBits: Int
)

object PasswordGeneratorEngine {
    private const val UPPER_ALL = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val UPPER_CLEAR = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val LOWER_ALL = "abcdefghijklmnopqrstuvwxyz"
    private const val LOWER_CLEAR = "abcdefghijkmnpqrstuvwxyz"
    private const val DIGITS_ALL = "0123456789"
    private const val DIGITS_CLEAR = "23456789"
    private const val SYMBOLS_ALL = "!@#\$%^&*()-_=+[]{};:,.<>?/|~"
    private const val SYMBOLS_CLEAR = "!@#\$%^&*()-_=+[]{};:,.<>?/~"

    private val secureRandom = SecureRandom()

    fun generate(options: PasswordGeneratorOptions): Result<GeneratedPasswordResult> {
        val safeLength = options.length.coerceIn(8, 64)
        val pools = buildList {
            if (options.includeUpper) {
                add(if (options.excludeAmbiguous) UPPER_CLEAR else UPPER_ALL)
            }
            if (options.includeLower) {
                add(if (options.excludeAmbiguous) LOWER_CLEAR else LOWER_ALL)
            }
            if (options.includeDigits) {
                add(if (options.excludeAmbiguous) DIGITS_CLEAR else DIGITS_ALL)
            }
            if (options.includeSymbols) {
                add(if (options.excludeAmbiguous) SYMBOLS_CLEAR else SYMBOLS_ALL)
            }
        }
        if (pools.isEmpty()) {
            return Result.failure(IllegalArgumentException("حداقل یک نوع کاراکتر را انتخاب کنید."))
        }

        val combinedPool = pools.joinToString("")
        val chars = CharArray(safeLength)

        val guaranteedCount = minOf(pools.size, safeLength)
        for (i in 0 until guaranteedCount) {
            val pool = pools[i]
            chars[i] = pool[secureRandom.nextInt(pool.length)]
        }
        for (i in guaranteedCount until safeLength) {
            chars[i] = combinedPool[secureRandom.nextInt(combinedPool.length)]
        }

        // Fisher-Yates shuffle using SecureRandom
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        val password = String(chars)
        val (level, entropy) = evaluateStrength(password, combinedPool.length)
        return Result.success(
            GeneratedPasswordResult(
                password = password,
                strength = level,
                entropyBits = entropy
            )
        )
    }

    fun evaluateStrength(password: String, explicitPoolSize: Int? = null): Pair<PasswordStrengthLevel, Int> {
        if (password.isEmpty()) return PasswordStrengthLevel.WEAK to 0
        val poolSize = explicitPoolSize ?: run {
            var size = 0
            if (password.any { it in 'A'..'Z' }) size += 26
            if (password.any { it in 'a'..'z' }) size += 26
            if (password.any { it in '0'..'9' }) size += 10
            if (password.any { !it.isLetterOrDigit() }) size += 28
            size.coerceAtLeast(10)
        }
        val entropyBits = (password.length * (ln(poolSize.toDouble()) / ln(2.0))).toInt()
        val level = when {
            password.length < 10 || entropyBits < 45 -> PasswordStrengthLevel.WEAK
            entropyBits < 65 -> PasswordStrengthLevel.MEDIUM
            entropyBits < 85 -> PasswordStrengthLevel.STRONG
            else -> PasswordStrengthLevel.VERY_STRONG
        }
        return level to entropyBits
    }
}

// ---------------------------------------------------------------------------
// 3. Base & Data Unit Converter Engine
// ---------------------------------------------------------------------------

enum class NumberBase(val labelFa: String, val radix: Int) {
    DECIMAL("ده‌دهی (Decimal)", 10),
    BINARY("دودویی (Binary)", 2),
    HEXADECIMAL("شانزده‌شانزدهی (Hex)", 16)
}

data class BaseConversionResult(
    val decimal: String = "",
    val binary: String = "",
    val hexadecimal: String = "",
    val errorFa: String? = null
)

enum class DataSizeUnit(val code: String, val labelFa: String, val power: Int) {
    KB("KB", "کیلوبایت", 1),
    MB("MB", "مگابایت", 2),
    GB("GB", "گیگابایت", 3),
    TB("TB", "ترابایت", 4)
}

enum class BandwidthUnit(val code: String, val labelFa: String, val bitsPerSecMultiplier: Double) {
    KBPS("Kbps", "کیلوبیت بر ثانیه", 1_000.0),
    MBPS("Mbps", "مگابیت بر ثانیه", 1_000_000.0),
    MB_PER_SEC("MB/s", "مگابایت بر ثانیه", 8_000_000.0),
    GBPS("Gbps", "گیگابیت بر ثانیه", 1_000_000_000.0)
}

object BaseAndUnitConverterEngine {

    fun convertBase(rawInput: String, sourceBase: NumberBase): BaseConversionResult {
        val cleanedRaw = PersianCalendarUtils.toAsciiDigits(rawInput)
            .trim()
            .replace(" ", "")
            .replace("_", "")
        if (cleanedRaw.isEmpty()) {
            return BaseConversionResult()
        }

        val isNegative = cleanedRaw.startsWith("-")
        val withoutSign = if (isNegative || cleanedRaw.startsWith("+")) {
            cleanedRaw.substring(1)
        } else {
            cleanedRaw
        }
        val strippedPrefix = when (sourceBase) {
            NumberBase.HEXADECIMAL ->
                if (withoutSign.startsWith("0x", ignoreCase = true)) withoutSign.substring(2) else withoutSign
            NumberBase.BINARY ->
                if (withoutSign.startsWith("0b", ignoreCase = true)) withoutSign.substring(2) else withoutSign
            NumberBase.DECIMAL -> withoutSign
        }
        if (strippedPrefix.isEmpty()) {
            return BaseConversionResult()
        }

        return runCatching {
            val signed = if (isNegative) "-$strippedPrefix" else strippedPrefix
            val value = BigInteger(signed, sourceBase.radix)
            BaseConversionResult(
                decimal = value.toString(10),
                binary = value.toString(2),
                hexadecimal = value.toString(16).uppercase(),
                errorFa = null
            )
        }.getOrElse {
            BaseConversionResult(
                errorFa = "مقدار واردشده با مبنای ${sourceBase.labelFa} سازگار نیست."
            )
        }
    }

    fun convertStorageSizes(
        rawValue: String,
        sourceUnit: DataSizeUnit,
        useBinary1024: Boolean
    ): Result<Map<DataSizeUnit, String>> {
        val norm = PersianCalendarUtils.toAsciiDigits(rawValue).trim().replace(',', '.')
        if (norm.isEmpty()) {
            return Result.success(DataSizeUnit.entries.associateWith { "" })
        }
        val num = norm.toBigDecimalOrNull()
            ?: return Result.failure(IllegalArgumentException("عدد واردشده معتبر نیست."))
        if (num < BigDecimal.ZERO) {
            return Result.failure(IllegalArgumentException("حجم داده نمی‌تواند منفی باشد."))
        }
        val base = BigDecimal(if (useBinary1024) 1024 else 1000)
        val bytes = num.multiply(base.pow(sourceUnit.power))
        val mc = MathContext(12, RoundingMode.HALF_UP)
        val out = DataSizeUnit.entries.associateWith { target ->
            val divisor = base.pow(target.power)
            val converted = bytes.divide(divisor, 6, RoundingMode.HALF_UP)
                .round(mc)
                .stripTrailingZeros()
            converted.toPlainString()
        }
        return Result.success(out)
    }

    fun convertBandwidth(
        rawValue: String,
        sourceUnit: BandwidthUnit
    ): Result<Map<BandwidthUnit, String>> {
        val norm = PersianCalendarUtils.toAsciiDigits(rawValue).trim().replace(',', '.')
        if (norm.isEmpty()) {
            return Result.success(BandwidthUnit.entries.associateWith { "" })
        }
        val num = norm.toDoubleOrNull()
            ?: return Result.failure(IllegalArgumentException("عدد واردشده معتبر نیست."))
        if (num < 0.0 || !num.isFinite()) {
            return Result.failure(IllegalArgumentException("مقدار پهنای باند معتبر نیست."))
        }
        val bitsPerSecond = num * sourceUnit.bitsPerSecMultiplier
        val out = BandwidthUnit.entries.associateWith { target ->
            val converted = bitsPerSecond / target.bitsPerSecMultiplier
            formatCompactDouble(converted)
        }
        return Result.success(out)
    }

    private fun formatCompactDouble(value: Double): String {
        val bd = BigDecimal.valueOf(value)
            .setScale(4, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return bd.toPlainString()
    }
}

// ---------------------------------------------------------------------------
// 4. Text Diff & Cleanup Engine
// ---------------------------------------------------------------------------

enum class DiffLineType {
    UNCHANGED,
    ADDED,
    REMOVED
}

data class DiffLine(
    val type: DiffLineType,
    val beforeLineNumber: Int?,
    val afterLineNumber: Int?,
    val text: String
)

data class LineDiffResult(
    val lines: List<DiffLine> = emptyList(),
    val addedCount: Int = 0,
    val removedCount: Int = 0,
    val unchangedCount: Int = 0
)

object TextDiffEngine {

    fun computeLineDiff(beforeText: String, afterText: String): LineDiffResult {
        if (beforeText.isEmpty() && afterText.isEmpty()) {
            return LineDiffResult()
        }
        val a = splitNormalizedLines(beforeText)
        val b = splitNormalizedLines(afterText)

        // Trim common prefix and suffix to keep DP matrix tiny on typical files
        var prefix = 0
        while (prefix < a.size && prefix < b.size && a[prefix] == b[prefix]) {
            prefix++
        }
        var suffix = 0
        while (
            suffix < (a.size - prefix) &&
            suffix < (b.size - prefix) &&
            a[a.size - 1 - suffix] == b[b.size - 1 - suffix]
        ) {
            suffix++
        }

        val out = mutableListOf<DiffLine>()
        for (i in 0 until prefix) {
            out += DiffLine(DiffLineType.UNCHANGED, i + 1, i + 1, a[i])
        }

        val midAStart = prefix
        val midAEnd = a.size - suffix
        val midBStart = prefix
        val midBEnd = b.size - suffix
        val m = midAEnd - midAStart
        val n = midBEnd - midBStart

        if (m > 0 || n > 0) {
            if (m.toLong() * n.toLong() <= 400_000L) {
                val dp = Array(m + 1) { IntArray(n + 1) }
                for (i in m - 1 downTo 0) {
                    for (j in n - 1 downTo 0) {
                        dp[i][j] = if (a[midAStart + i] == b[midBStart + j]) {
                            dp[i + 1][j + 1] + 1
                        } else {
                            maxOf(dp[i + 1][j], dp[i][j + 1])
                        }
                    }
                }
                var i = 0
                var j = 0
                while (i < m && j < n) {
                    when {
                        a[midAStart + i] == b[midBStart + j] -> {
                            out += DiffLine(
                                DiffLineType.UNCHANGED,
                                midAStart + i + 1,
                                midBStart + j + 1,
                                a[midAStart + i]
                            )
                            i++
                            j++
                        }
                        dp[i + 1][j] >= dp[i][j + 1] -> {
                            out += DiffLine(
                                DiffLineType.REMOVED,
                                midAStart + i + 1,
                                null,
                                a[midAStart + i]
                            )
                            i++
                        }
                        else -> {
                            out += DiffLine(
                                DiffLineType.ADDED,
                                null,
                                midBStart + j + 1,
                                b[midBStart + j]
                            )
                            j++
                        }
                    }
                }
                while (i < m) {
                    out += DiffLine(DiffLineType.REMOVED, midAStart + i + 1, null, a[midAStart + i])
                    i++
                }
                while (j < n) {
                    out += DiffLine(DiffLineType.ADDED, null, midBStart + j + 1, b[midBStart + j])
                    j++
                }
            } else {
                // Safe bounded fallback for unusually huge inputs
                for (i in 0 until m) {
                    out += DiffLine(DiffLineType.REMOVED, midAStart + i + 1, null, a[midAStart + i])
                }
                for (j in 0 until n) {
                    out += DiffLine(DiffLineType.ADDED, null, midBStart + j + 1, b[midBStart + j])
                }
            }
        }

        for (k in 0 until suffix) {
            val aIdx = a.size - suffix + k
            val bIdx = b.size - suffix + k
            out += DiffLine(DiffLineType.UNCHANGED, aIdx + 1, bIdx + 1, a[aIdx])
        }

        var added = 0
        var removed = 0
        var unchanged = 0
        out.forEach {
            when (it.type) {
                DiffLineType.ADDED -> added++
                DiffLineType.REMOVED -> removed++
                DiffLineType.UNCHANGED -> unchanged++
            }
        }
        return LineDiffResult(
            lines = out,
            addedCount = added,
            removedCount = removed,
            unchangedCount = unchanged
        )
    }

    fun formatDiffForCopy(result: LineDiffResult): String {
        return result.lines.joinToString("\n") { line ->
            val prefix = when (line.type) {
                DiffLineType.ADDED -> "+ "
                DiffLineType.REMOVED -> "- "
                DiffLineType.UNCHANGED -> "  "
            }
            "$prefix${line.text}"
        }
    }

    fun removeDuplicateLines(text: String): String {
        if (text.isEmpty()) return ""
        val lines = splitNormalizedLines(text)
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (line in lines) {
            if (seen.add(line)) {
                result += line
            }
        }
        return result.joinToString("\n")
    }

    fun removeExtraBlankLines(text: String): String {
        if (text.isEmpty()) return ""
        val lines = splitNormalizedLines(text)
        val result = mutableListOf<String>()
        var lastWasBlank = true // trims leading blank lines
        for (line in lines) {
            val isBlank = line.isBlank()
            if (isBlank) {
                if (!lastWasBlank) {
                    result += ""
                    lastWasBlank = true
                }
            } else {
                result += line.trimEnd()
                lastWasBlank = false
            }
        }
        while (result.isNotEmpty() && result.last().isBlank()) {
            result.removeAt(result.lastIndex)
        }
        return result.joinToString("\n")
    }

    private fun splitNormalizedLines(text: String): List<String> {
        return text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    }
}

// ---------------------------------------------------------------------------
// 5. Built-in Offline Reference Catalog (Ports, HTTP & Error Codes)
// ---------------------------------------------------------------------------

enum class ReferenceFilter(val labelFa: String) {
    ALL("همه"),
    PORTS("پورت‌ها"),
    HTTP("کدهای HTTP"),
    ERRORS("کدهای خطا"),
    CUSTOM("سفارشی")
}

data class ReferenceItemUi(
    val id: String,
    val kind: String,
    val codeOrPort: String,
    val protocolOrSource: String,
    val titleFa: String,
    val descriptionFa: String,
    val noteFa: String,
    val isCustom: Boolean,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

fun CustomReferenceEntryEntity.toUi(): ReferenceItemUi = ReferenceItemUi(
    id = id,
    kind = CustomReferenceKind.normalize(kind),
    codeOrPort = codeOrPort,
    protocolOrSource = protocolOrSource,
    titleFa = titleFa,
    descriptionFa = descriptionFa,
    noteFa = noteFa,
    isCustom = true,
    createdAt = createdAt,
    updatedAt = updatedAt
)

object BuiltInReferenceCatalog {

    private fun port(
        code: String,
        protocol: String,
        titleFa: String,
        descriptionFa: String,
        noteFa: String = ""
    ) = ReferenceItemUi(
        id = "builtin_port_$code",
        kind = CustomReferenceKind.PORT,
        codeOrPort = code,
        protocolOrSource = protocol,
        titleFa = titleFa,
        descriptionFa = descriptionFa,
        noteFa = noteFa,
        isCustom = false
    )

    private fun http(
        code: String,
        source: String,
        titleFa: String,
        descriptionFa: String,
        noteFa: String = ""
    ) = ReferenceItemUi(
        id = "builtin_http_$code",
        kind = CustomReferenceKind.HTTP,
        codeOrPort = code,
        protocolOrSource = source,
        titleFa = titleFa,
        descriptionFa = descriptionFa,
        noteFa = noteFa,
        isCustom = false
    )

    private fun errorCode(
        code: String,
        source: String,
        titleFa: String,
        descriptionFa: String,
        noteFa: String = ""
    ) = ReferenceItemUi(
        id = "builtin_err_$code",
        kind = CustomReferenceKind.ERROR,
        codeOrPort = code,
        protocolOrSource = source,
        titleFa = titleFa,
        descriptionFa = descriptionFa,
        noteFa = noteFa,
        isCustom = false
    )

    val builtInItems: List<ReferenceItemUi> = listOf(
        // Common Ports
        port("20 / 21", "TCP", "FTP (انتقال فایل)", "پورت ۲۱ برای دستورات کنترل و پورت ۲۰ برای انتقال داده در FTP.", "در شبکه سازمانی بهتر است از SFTP یا FTPS استفاده شود."),
        port("22", "TCP", "SSH / SFTP / SCP", "دسترسی امن خط فرمان و انتقال فایل رمزنگاری‌شده به سرورها و تجهیزات شبکه."),
        port("23", "TCP", "Telnet", "اتصال متنی غیررمزنگاری‌شده؛ صرفاً برای تست شبکه داخلی یا تجهیزات قدیمی."),
        port("25", "TCP", "SMTP", "ارسال ایمیل بین سرورهای ایمیل (Relay).", "پورت‌های 465 و 587 برای ارسال احراز هویت‌شده کاربر استفاده می‌شوند."),
        port("53", "TCP / UDP", "DNS", "تبدیل نام دامنه به IP؛ UDP برای کوئری استاندارد و TCP برای Zone Transfer یا پاسخ بزرگ."),
        port("67 / 68", "UDP", "DHCP", "تخصیص خودکار آدرس IP، Subnet Mask، Gateway و DNS به کلاینت‌ها."),
        port("80", "TCP", "HTTP", "ترافیک وب رمزنگاری‌نشده؛ معمولاً به HTTPS ریدایرکت می‌شود."),
        port("110", "TCP", "POP3", "دریافت ایمیل از سرور بدون رمزنگاری (نسخه امن: ۹۹۵)."),
        port("123", "UDP", "NTP", "همگام‌سازی ساعت و زمان دقیق سرورها و تجهیزات شبکه.", "برای Active Directory و لاگ‌ها حیاتی است."),
        port("143", "TCP", "IMAP", "همگام‌سازی و مدیریت ایمیل‌ها روی سرور (نسخه امن: ۹۹۳)."),
        port("161 / 162", "UDP", "SNMP / SNMP Trap", "پورت ۱۶۱ برای پایش وضعیت تجهیزات (Polling) و ۱۶۲ برای ارسال هشدارهای Trap."),
        port("389", "TCP / UDP", "LDAP", "احراز هویت و جستجو در سرویس دایرکتوری مانند Active Directory."),
        port("443", "TCP / UDP", "HTTPS / TLS / QUIC", "ترافیک وب امن و بسیاری از تونل‌های VPN و APIهای وب."),
        port("445", "TCP", "SMB / CIFS", "اشتراک‌گذاری فایل و چاپگر در ویندوز و اتصال به پوشه‌های شبکه."),
        port("465 / 587", "TCP", "SMTPS / Submission", "ارسال امن ایمیل کلاینت‌ها با رمزنگاری TLS/STARTTLS."),
        port("514", "UDP", "Syslog", "ارسال متمرکز لاگ‌های روتر، فایروال و سرورهای لینوکس."),
        port("636", "TCP", "LDAPS", "ارتباط رمزنگاری‌شده با Active Directory / LDAP روی بستر TLS."),
        port("993 / 995", "TCP", "IMAPS / POP3S", "دریافت امن ایمیل از طریق TLS."),
        port("1433", "TCP", "Microsoft SQL Server", "پورت پیش‌فرض اتصال به دیتابیس MSSQL."),
        port("1521", "TCP", "Oracle Database", "پورت پیش‌فرض Oracle Net Listener."),
        port("3306", "TCP", "MySQL / MariaDB", "پورت پیش‌فرض اتصال به دیتابیس‌های MySQL و MariaDB."),
        port("3389", "TCP / UDP", "RDP (Remote Desktop)", "دسترسی گرافیکی از راه دور به دسکتاپ و سرورهای ویندوز."),
        port("5432", "TCP", "PostgreSQL", "پورت پیش‌فرض اتصال به سرور دیتابیس PostgreSQL."),
        port("5900", "TCP", "VNC", "کنترل گرافیکی از راه دور (معمولاً روی تونل SSH پیشنهاد می‌شود)."),
        port("6379", "TCP", "Redis", "سرویس کش و ذخیره‌سازی کلید-مقدار در حافظه."),
        port("8080", "TCP", "HTTP Alternate / Proxy", "پورت جایگزین وب، پروکسی‌ها و پنل‌های مدیریتی سرویس‌ها."),
        port("8443", "TCP", "HTTPS Alternate", "پنل‌های مدیریتی امن وب، کنترلرها و سرویس‌های سازمانی."),
        port("9200", "TCP", "Elasticsearch HTTP", "رابط REST API برای جستجو و لاگ‌های Elasticsearch."),
        port("27017", "TCP", "MongoDB", "پورت پیش‌فرض اتصال به دیتابیس NoSQL مانگو."),

        // HTTP Status Codes
        http("200", "HTTP 2xx", "OK — موفقیت کامل", "درخواست با موفقیت توسط سرور پردازش و پاسخ ارسال شد."),
        http("201", "HTTP 2xx", "Created — ایجاد موفق", "منبع جدید (مانند رکورد یا فایل) با موفقیت ساخته شد."),
        http("204", "HTTP 2xx", "No Content — بدون بدنه", "عملیات موفق بود اما پاسخ بدنه‌ای ندارد (معمول در DELETE/PUT)."),
        http("301", "HTTP 3xx", "Moved Permanently — انتقال دائمی", "آدرس به صورت دائمی تغییر کرده و مرورگر کش می‌کند."),
        http("302", "HTTP 3xx", "Found — ریدایرکت موقت", "انتقال موقت درخواست به آدرس دیگر."),
        http("304", "HTTP 3xx", "Not Modified — بدون تغییر", "نسخه کش‌شده در کلاینت همچنان معتبر است."),
        http("400", "HTTP 4xx", "Bad Request — درخواست نامعتبر", "ساختار JSON، پارامترها یا هدرهای ارسالی اشتباه است."),
        http("401", "HTTP 4xx", "Unauthorized — عدم احراز هویت", "توکن، نشست یا نام کاربری/رمز عبور معتبر ارسال نشده یا منقضی شده است."),
        http("403", "HTTP 4xx", "Forbidden — عدم دسترسی", "هویت مشخص است اما کاربر مجوز دسترسی به این منبع را ندارد."),
        http("404", "HTTP 4xx", "Not Found — یافت نشد", "مسیر یا منبع درخواستی روی سرور وجود ندارد."),
        http("405", "HTTP 4xx", "Method Not Allowed", "متد HTTP (مثل GET یا POST) برای این مسیر مجاز نیست."),
        http("408", "HTTP 4xx", "Request Timeout — پایان زمان انتظار", "ارسال کامل درخواست توسط کلاینت بیش از زمان مجاز طول کشید."),
        http("409", "HTTP 4xx", "Conflict — تداخل نسخه/داده", "تغییر درخواستی با وضعیت فعلی سرور یا SHA/نسخه هم‌خوانی ندارد."),
        http("413", "HTTP 4xx", "Payload Too Large — حجم بیش از حد", "حجم فایل یا بدنه ارسالی از محدودیت Nginx/سرور بیشتر است."),
        http("429", "HTTP 4xx", "Too Many Requests — محدودیت نرخ", "تعداد درخواست‌ها در بازه زمانی از سقف مجاز (Rate Limit) عبور کرده است."),
        http("500", "HTTP 5xx", "Internal Server Error — خطای داخلی سرور", "خطای غیرمنتظره در کد یا پیکربندی سمت سرور رخ داده است."),
        http("502", "HTTP 5xx", "Bad Gateway — خطای دروازه", "سرور واسط (Proxy/Gateway) پاسخ معتبری از سرویس پشت‌صحنه دریافت نکرد."),
        http("503", "HTTP 5xx", "Service Unavailable — سرویس در دسترس نیست", "سرور موقتاً زیر بار سنگین یا در حال نگهداری است."),
        http("504", "HTTP 5xx", "Gateway Timeout — زمان انتظار دروازه", "پروکسی یا Load Balancer در زمان مقرر پاسخی از Upstream نگرفت."),

        // Common Windows / SMB / Network Error Codes
        errorCode("0x80070005", "Windows / SMB", "Access Denied — عدم مجوز دسترسی", "کاربر مجوز کافی (Admin/NTFS/Share) برای انجام عملیات ندارد."),
        errorCode("0x80070035", "Windows / SMB", "Network Path Not Found — مسیر شبکه یافت نشد", "دسترسی به نام/IP سرور ممکن نیست؛ DNS، فایروال یا پورت 445 را بررسی کنید."),
        errorCode("0x800704CF", "Windows Network", "Network Location Cannot Be Reached", "مسیر شبکه یا Gateway در دسترس نیست یا آداپتور قطع است."),
        errorCode("0x80070002", "Windows", "The System Cannot Find File Specified", "فایل یا مسیر پیکربندی مورد انتظار یافت نشد."),
        errorCode("0x80070079", "Windows / SMB", "Semaphore Timeout Period Expired", "قطع موقت ارتباط یا تاخیر شدید شبکه هنگام کپی فایل یا اتصال."),
        errorCode("0x80004005", "Windows / COM", "Unspecified Error — خطای عمومی", "خطای عمومی در اشتراک‌گذاری، رجیستری یا مجوزهای سیستمی."),
        errorCode("0xC000006D", "Active Directory", "Logon Failure — نام کاربری یا رمز اشتباه", "اطلاعات ورود اشتباه است یا دامنه/ساعت سیستم هم‌تراز نیست."),
        errorCode("0xC0000234", "Active Directory", "Account Locked Out — قفل شدن حساب", "تعداد تلاش ناموفق زیاد بوده و حساب کاربری در AD قفل شده است."),
        errorCode("10054", "Winsock (WSAECONNRESET)", "قطع ناگهانی اتصال توسط میزبان", "ارتباط TCP به صورت ناگهانی توسط سرور مقابل یا فایروال ریست شد."),
        errorCode("10060", "Winsock (WSAETIMEDOUT)", "پایان مهلت اتصال (Connection Timed Out)", "پاسخی از IP/پورت مقصد دریافت نشد؛ مسیر شبکه یا فایروال را چک کنید."),
        errorCode("10061", "Winsock (WSAECONNREFUSED)", "رد اتصال (Connection Refused)", "سرور قابل دسترس است اما روی پورت مورد نظر سرویسی گوش نمی‌دهد."),
        errorCode("11001", "Winsock (WSAHOST_NOT_FOUND)", "نام میزبان توسط DNS یافت نشد", "رکورد DNS برای نام دامنه/سرور وجود ندارد یا سرور DNS پاسخگو نیست."),
        errorCode("ECONNREFUSED", "Linux / Socket", "Connection Refused", "سرویس مقصد روی پورت مشخص‌شده متوقف است یا مسدود شده است."),
        errorCode("ERR_NAME_NOT_RESOLVED", "Browser / DNS", "عدم تفکیک نام دامنه", "DNS نتوانست دامنه را به IP تبدیل کند؛ تنظیمات DNS و اینترنت را بررسی کنید.")
    )
}

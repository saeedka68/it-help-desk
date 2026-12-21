package com.example.data.local

import com.example.data.remote.UpdateApi
import com.squareup.moshi.Types
import java.io.InputStream
import java.util.Locale

data class VaultCsvColumnMapping(
    val titleCol: Int? = null,
    val categoryCol: Int? = null,
    val hostCol: Int? = null,
    val usernameCol: Int? = null,
    val passwordCol: Int? = null,
    val notesCol: Int? = null,
    val deviceIdCol: Int? = null,
    val credentialsJsonCol: Int? = null,
    val oldPasswordCol: Int? = null
)

data class ParsedCsvTable(
    val headers: List<String>,
    val rows: List<List<String>>,
    val detectedDelimiter: Char,
    val suggestedMapping: VaultCsvColumnMapping,
    val detectedPresetLabelFa: String? = null
)

data class MappedCsvVaultRow(
    val title: String,
    val category: String,
    val host: String,
    val username: String,
    val password: String,
    val notes: String,
    val deviceId: String = "",
    val credentialPairs: List<VaultCredentialPair> = emptyList(),
    val ips: List<String> = emptyList()
) {
    val effectiveCredentialPairs: List<VaultCredentialPair>
        get() = if (credentialPairs.isNotEmpty()) {
            VaultEntryCodec.normalizeCredentialPairs(credentialPairs)
        } else {
            val cleanUser = username.trim()
            if (cleanUser.isNotEmpty() || password.isNotEmpty()) {
                listOf(VaultCredentialPair(username = cleanUser, password = password))
            } else {
                emptyList()
            }
        }

    val effectiveIps: List<String>
        get() = if (ips.isNotEmpty()) {
            VaultEntryCodec.normalizeIps(ips)
        } else {
            VaultEntryCodec.normalizeIps(
                host.split('|', '\n', '\r', ';').map { it.trim() }.filter { it.isNotEmpty() }
            )
        }
}

data class CsvSkippedRowReason(
    val rowNumber: Int,
    val reasonFa: String
)

data class CsvVaultMappingResult(
    val rows: List<MappedCsvVaultRow>,
    val totalDataRows: Int,
    val mergedCredentialsCount: Int,
    val totalCredentialsCount: Int,
    val skippedRows: List<CsvSkippedRowReason>,
    val warnings: List<String> = emptyList()
)

private data class ParsedCredentialsJsonResult(
    val pairs: List<VaultCredentialPair>,
    val oldPasswordNotes: List<String>,
    val malformed: Boolean = false
)

private data class GroupedVaultAccumulator(
    var deviceId: String = "",
    var title: String = "",
    var category: String = "",
    val ips: MutableList<String> = mutableListOf(),
    val credentialPairs: MutableList<VaultCredentialPair> = mutableListOf(),
    val notesParts: MutableList<String> = mutableListOf(),
    val firstRowIndex: Int
)

/**
 * RFC 4180 CSV parser & writer for Credential Vault imports/exports.
 *
 * Supported external password manager column mappings (unknown columns are safely ignored):
 * - **Bitwarden CSV**:
 *   `name` -> title, `folder` -> category, `login_uri` -> host/URL,
 *   `login_username` -> username, `login_password` -> password, `notes` -> notes
 *   (ignores `favorite`, `type`, `fields`, `reprompt`, `login_totp`).
 * - **1Password CSV**:
 *   `Title` -> title, `Vault`/`Tags`/`Type` -> category, `Website`/`URL` -> host,
 *   `Username` -> username, `Password` -> password, `Notes` -> notes
 *   (ignores `OTPAuth`).
 * - **Chrome Passwords CSV**:
 *   `name` -> title, `url` -> host, `username` -> username,
 *   `password` -> password, `note` -> notes.
 * - **KeePass CSV**:
 *   `Title` -> title, `Group` -> category, `URL` -> host,
 *   `Username` -> username, `Password` -> password, `Notes` -> notes.
 * - **IT Toolkit / Persian custom CSV**:
 *   Matches Persian & English synonyms (e.g., عنوان/نام/نام دستگاه, دسته‌بندی/گروه, آدرس/هاست/IP,
 *   نام کاربری, رمز عبور, رمز قبلی/old pass, توضیحات, device_id, credentials_json).
 *   Automatically groups flat multi-row devices and optional `credentials_json` entries by
 *   normalized `device_id` or `device_name`.
 */
object CsvVaultParser {
    const val UTF8_BOM = "\uFEFF"

    private val moshi by lazy { UpdateApi.createMoshi() }
    private val mapAnyAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        moshi.adapter<Map<String, Any?>>(type)
    }
    private val listMapAnyAdapter by lazy {
        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val listType = Types.newParameterizedType(List::class.java, mapType)
        moshi.adapter<List<Map<String, Any?>>>(listType)
    }

    private val jsonUserKeys = setOf("username", "user", "u", "login", "email", "user_name", "userid", "نام کاربری")
    private val jsonPassKeys = setOf("password", "pass", "pwd", "p", "secret", "رمز عبور", "رمز")
    private val jsonOldPassKeys = setOf(
        "old_pass", "old pass", "old-pass", "oldpass", "old_password", "old password", "old-password", "oldpassword",
        "password_old", "pass_old", "prev_pass", "prev pass", "prev-pass",
        "previous_password", "previous password", "previous-password", "previous_pass",
        "prev_password", "prev password", "prev-password", "old_pwd", "old pwd",
        "رمز قبلی", "پسورد قبلی", "گذرواژه قبلی", "رمز قدیمی", "پسورد قدیمی"
    )

    fun parseStream(inputStream: InputStream): Result<ParsedCsvTable> {
        return runCatching {
            val bytes = inputStream.readBytes()
            val decoded = decodeBytesWithBom(bytes)
            parseText(decoded).getOrThrow()
        }
    }

    private fun decodeBytesWithBom(bytes: ByteArray): String {
        return when {
            bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte() -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xFE.toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 &&
                bytes[0] == 0xFE.toByte() &&
                bytes[1] == 0xFF.toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> bytes.toString(Charsets.UTF_8)
        }
    }

    fun parseText(rawText: String): Result<ParsedCsvTable> {
        var cleaned = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trimStart('\uFEFF', '\u200E', '\u200F')

        // Skip leading blank lines before checking Excel `sep=` directive or headers.
        var scanStart = 0
        while (scanStart < cleaned.length) {
            val nl = cleaned.indexOf('\n', scanStart)
            val lineEnd = if (nl >= 0) nl else cleaned.length
            if (cleaned.substring(scanStart, lineEnd).isBlank()) {
                scanStart = if (nl >= 0) nl + 1 else cleaned.length
            } else {
                break
            }
        }
        cleaned = cleaned.substring(scanStart)

        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("فایل CSV انتخاب‌شده خالی است."))
        }

        // Handle Excel optional delimiter directive line (e.g. "sep=;" or "sep=,")
        var directiveDelimiter: Char? = null
        val firstNewlineIdx = cleaned.indexOf('\n')
        val candidateFirstLine = (if (firstNewlineIdx >= 0) cleaned.substring(0, firstNewlineIdx) else cleaned)
            .trimStart('\uFEFF', '\u200E', '\u200F')
            .trim()
        if (candidateFirstLine.length == 5 && candidateFirstLine.startsWith("sep=", ignoreCase = true)) {
            val sepChar = candidateFirstLine[4]
            if (sepChar == ',' || sepChar == ';' || sepChar == '\t') {
                directiveDelimiter = sepChar
                cleaned = if (firstNewlineIdx >= 0) cleaned.substring(firstNewlineIdx + 1) else ""
            }
        }

        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("فایل CSV انتخاب‌شده خالی است."))
        }

        val delimiter = directiveDelimiter ?: detectDelimiter(cleaned)
        val allRecords = parseRecords(cleaned, delimiter)
        val headerIdx = allRecords.indexOfFirst { row -> row.any { it.isNotBlank() } }

        if (headerIdx < 0) {
            return Result.failure(IllegalArgumentException("هیچ ردیف معتبری در فایل CSV یافت نشد."))
        }

        val rawHeaders = allRecords[headerIdx]
        // Keep explicit empty delimiter-separated rows (e.g. ",,,,") so the importer reports them as skipped.
        val bodyRecords = allRecords.drop(headerIdx + 1).filter { row ->
            row.any { it.isNotBlank() } || row.size > 1
        }
        val columnCount = (listOf(rawHeaders) + bodyRecords).maxOf { it.size }.coerceAtLeast(rawHeaders.size)
        val headers = (0 until columnCount).map { idx ->
            cleanHeaderToken(rawHeaders.getOrNull(idx).orEmpty()).ifBlank { "ستون ${idx + 1}" }
        }

        val dataRows = bodyRecords.map { row ->
            (0 until columnCount).map { idx -> row.getOrNull(idx)?.trim().orEmpty() }
        }

        if (dataRows.isEmpty()) {
            return Result.failure(IllegalArgumentException("فایل فقط ردیف سرستون دارد و هیچ ردیف داده‌ای در آن نیست."))
        }

        return Result.success(
            ParsedCsvTable(
                headers = headers,
                rows = dataRows,
                detectedDelimiter = delimiter,
                suggestedMapping = suggestColumnMapping(headers),
                detectedPresetLabelFa = detectSourcePresetFa(headers)
            )
        )
    }

    fun formatCsvDocument(headers: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.append(headers.joinToString(",") { escapeCsvField(it) })
        rows.forEach { row ->
            sb.append("\r\n")
            sb.append((0 until headers.size).joinToString(",") { colIdx ->
                escapeCsvField(row.getOrNull(colIdx).orEmpty())
            })
        }
        return sb.toString()
    }

    fun escapeCsvField(value: String): String {
        val needsQuotes = value.contains(',') ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        if (!needsQuotes) return value
        return buildString(value.length + 4) {
            append('"')
            for (ch in value) {
                if (ch == '"') append("\"\"") else append(ch)
            }
            append('"')
        }
    }

    fun applyMapping(
        rows: List<List<String>>,
        mapping: VaultCsvColumnMapping
    ): List<MappedCsvVaultRow> = applyMappingWithSummary(rows, mapping).rows

    fun applyMappingWithSummary(
        rows: List<List<String>>,
        mapping: VaultCsvColumnMapping
    ): CsvVaultMappingResult {
        val grouped = LinkedHashMap<String, GroupedVaultAccumulator>()
        val titleToIdGroupKey = HashMap<String, String>()
        val ambiguousTitles = HashSet<String>()
        val skippedRows = mutableListOf<CsvSkippedRowReason>()
        val warnings = mutableListOf<String>()

        rows.forEachIndexed { index, row ->
            val lineNumber = index + 2 // 1-based CSV row index including header
            val rawDeviceId = mapping.deviceIdCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawTitle = mapping.titleCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val category = mapping.categoryCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawHost = mapping.hostCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val username = mapping.usernameCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val password = mapping.passwordCol?.let { row.getOrNull(it) }.orEmpty()
            val oldPassword = mapping.oldPasswordCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawCredentialsJson = mapping.credentialsJsonCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val notes = mapping.notesCol?.let { row.getOrNull(it) }.orEmpty().trim()

            if (
                rawDeviceId.isBlank() &&
                rawTitle.isBlank() &&
                rawHost.isBlank() &&
                username.isBlank() &&
                password.isBlank() &&
                oldPassword.isBlank() &&
                rawCredentialsJson.isBlank() &&
                notes.isBlank()
            ) {
                skippedRows.add(
                    CsvSkippedRowReason(
                        rowNumber = lineNumber,
                        reasonFa = "ردیف $lineNumber: مقدار قابل ورودی در ستون‌های نگاشت‌شده وجود نداشت."
                    )
                )
                return@forEachIndexed
            }

            val normDeviceId = if (rawDeviceId.isNotBlank()) normalizeIdKey(rawDeviceId) else ""
            val normTitle = if (rawTitle.isNotBlank()) normalizeNameKey(rawTitle) else ""

            val groupKey = when {
                normDeviceId.isNotEmpty() -> {
                    val idKey = "id:$normDeviceId"
                    if (normTitle.isNotEmpty() && normTitle !in ambiguousTitles) {
                        val existingIdForTitle = titleToIdGroupKey[normTitle]
                        if (existingIdForTitle == null) {
                            titleToIdGroupKey[normTitle] = idKey
                        } else if (existingIdForTitle != idKey) {
                            titleToIdGroupKey.remove(normTitle)
                            ambiguousTitles.add(normTitle)
                        }
                    }
                    idKey
                }
                normTitle.isNotEmpty() -> {
                    // Link blank device_id continuation rows to the unique matching device_id group when unambiguous.
                    val linkedIdKey = titleToIdGroupKey[normTitle]
                    linkedIdKey ?: "name:$normTitle"
                }
                else -> "row:$index"
            }

            val acc = grouped.getOrPut(groupKey) {
                GroupedVaultAccumulator(firstRowIndex = index)
            }

            if (acc.deviceId.isBlank() && rawDeviceId.isNotBlank()) acc.deviceId = rawDeviceId
            if (acc.title.isBlank() && rawTitle.isNotBlank()) acc.title = rawTitle
            if (acc.category.isBlank() && category.isNotBlank()) acc.category = category

            if (rawHost.isNotBlank()) {
                acc.ips.addAll(splitHosts(rawHost))
            }

            if (username.isNotBlank() || password.isNotEmpty()) {
                acc.credentialPairs.add(VaultCredentialPair(username = username, password = password))
            }

            if (rawCredentialsJson.isNotBlank()) {
                val parsedCreds = parseCredentialsJson(rawCredentialsJson)
                if (parsedCreds.malformed) {
                    warnings.add("ردیف $lineNumber: ستون credentials_json ساختار JSON معتبری نداشت.")
                }
                acc.credentialPairs.addAll(parsedCreds.pairs)
                acc.notesParts.addAll(parsedCreds.oldPasswordNotes)
            }

            if (oldPassword.isNotBlank()) {
                acc.notesParts.add(formatOldPasswordNote(oldPassword, username))
            }

            if (notes.isNotBlank()) {
                acc.notesParts.add(notes)
            }
        }

        val mappedRows = grouped.values.map { acc ->
            val mergedIps = VaultEntryCodec.normalizeIps(acc.ips)
            val mergedPairs = VaultEntryCodec.normalizeCredentialPairs(acc.credentialPairs)
            val mergedNotes = VaultEntryCodec.mergeNotes(acc.notesParts)
            val primaryPair = mergedPairs.firstOrNull()
            val resolvedTitle = acc.title
                .ifBlank { acc.deviceId }
                .ifBlank { mergedIps.firstOrNull().orEmpty() }
                .ifBlank { primaryPair?.username.orEmpty() }
                .ifBlank { "حساب شماره ${acc.firstRowIndex + 1}" }

            MappedCsvVaultRow(
                title = resolvedTitle,
                category = acc.category,
                host = mergedIps.joinToString(" | "),
                username = primaryPair?.username.orEmpty(),
                password = primaryPair?.password.orEmpty(),
                notes = mergedNotes,
                deviceId = acc.deviceId,
                credentialPairs = mergedPairs,
                ips = mergedIps
            )
        }

        val totalCredentials = mappedRows.sumOf { it.effectiveCredentialPairs.size }
        val mergedCredentials = mappedRows.sumOf { (it.effectiveCredentialPairs.size - 1).coerceAtLeast(0) }

        return CsvVaultMappingResult(
            rows = mappedRows,
            totalDataRows = rows.size,
            mergedCredentialsCount = mergedCredentials,
            totalCredentialsCount = totalCredentials,
            skippedRows = skippedRows,
            warnings = warnings
        )
    }

    private fun cleanHeaderToken(raw: String): String =
        raw.replace("\uFEFF", "")
            .replace("\u200E", "")
            .replace("\u200F", "")
            .replace("\u200D", "")
            .trim()

    private fun normalizeBasePersianAndDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                '\u064A', '\u0649', '\u06D2' -> sb.append('\u06CC') // ي ى ے -> ی
                '\u0643' -> sb.append('\u06A9') // ك -> ک
                '\u0629', '\u06C0' -> sb.append('\u0647') // ة ۀ -> ه
                '\u0623', '\u0625', '\u0671' -> sb.append('\u0627') // أ إ ٱ -> ا
                '\u0624' -> sb.append('\u0648') // ؤ -> و
                '\u200C' -> sb.append(' ') // ZWNJ -> space
                '\uFEFF', '\u200D', '\u200E', '\u200F', '\u0640' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
    }

    private fun normalizeIdKey(raw: String): String = normalizeBasePersianAndDigits(raw)

    private fun normalizeNameKey(raw: String): String = normalizeBasePersianAndDigits(raw)

    private fun normalizeHeaderForMatch(raw: String): String =
        normalizeBasePersianAndDigits(cleanHeaderToken(raw))

    private fun normalizeHeaderLoose(norm: String): String =
        norm.replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ").trim()

    private fun splitHosts(rawHost: String): List<String> =
        rawHost.split('|', '\n', '\r', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun formatOldPasswordNote(oldPass: String, username: String): String {
        val cleanOld = oldPass.trim()
        val cleanUser = username.trim()
        return if (cleanUser.isNotEmpty()) {
            "old pass ($cleanUser): $cleanOld"
        } else {
            "old pass: $cleanOld"
        }
    }

    private fun parseCredentialsJson(rawJson: String): ParsedCredentialsJsonResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return ParsedCredentialsJsonResult(emptyList(), emptyList())
        }
        val maps: List<Map<String, Any?>> = when {
            trimmed.startsWith("[") -> {
                val parsed = runCatching { listMapAnyAdapter.fromJson(trimmed) }
                if (parsed.isFailure) {
                    return ParsedCredentialsJsonResult(emptyList(), emptyList(), malformed = true)
                }
                parsed.getOrNull().orEmpty()
            }
            trimmed.startsWith("{") -> {
                val parsed = runCatching { mapAnyAdapter.fromJson(trimmed) }
                if (parsed.isFailure) {
                    return ParsedCredentialsJsonResult(emptyList(), emptyList(), malformed = true)
                }
                listOfNotNull(parsed.getOrNull())
            }
            else -> return ParsedCredentialsJsonResult(emptyList(), emptyList(), malformed = true)
        }

        val pairs = mutableListOf<VaultCredentialPair>()
        val oldNotes = mutableListOf<String>()

        for (obj in maps) {
            var user = ""
            var pass = ""
            var oldPass = ""
            for ((rawKey, rawValue) in obj) {
                if (rawValue == null) continue
                val key = rawKey.trim().lowercase(Locale.ROOT)
                val valueStr = anyValueToString(rawValue)
                when {
                    key in jsonOldPassKeys && oldPass.isEmpty() -> oldPass = valueStr.trim()
                    key in jsonUserKeys && user.isEmpty() -> user = valueStr.trim()
                    key in jsonPassKeys && pass.isEmpty() -> pass = valueStr
                }
            }
            if (user.isNotEmpty() || pass.isNotEmpty()) {
                pairs.add(VaultCredentialPair(username = user, password = pass))
            }
            if (oldPass.isNotEmpty()) {
                oldNotes.add(formatOldPasswordNote(oldPass, user))
            }
        }

        return ParsedCredentialsJsonResult(pairs = pairs, oldPasswordNotes = oldNotes)
    }

    private fun anyValueToString(value: Any): String = when (value) {
        is String -> value
        is Double -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        is Float -> if (value % 1.0f == 0.0f) value.toLong().toString() else value.toString()
        else -> value.toString()
    }

    fun detectSourcePresetFa(headers: List<String>): String? {
        val lower = headers.map { normalizeHeaderForMatch(it) }.toSet()
        return when {
            "login_username" in lower && "login_password" in lower -> "Bitwarden"
            "otpauth" in lower && ("website" in lower || "vault" in lower || "title" in lower) -> "1Password"
            "group" in lower && "title" in lower && "username" in lower && "password" in lower -> "KeePass"
            setOf("name", "url", "username", "password").all { it in lower } -> "Chrome Passwords"
            else -> null
        }
    }

    private fun detectDelimiter(text: String): Char {
        val sampleLines = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in text) {
            if (ch == '"') inQuotes = !inQuotes
            if (ch == '\n' && !inQuotes) {
                val line = current.toString()
                current.clear()
                if (line.isNotBlank()) {
                    sampleLines.add(line)
                    if (sampleLines.size >= 5) break
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotBlank() && sampleLines.size < 5) {
            sampleLines.add(current.toString())
        }
        val headerSample = sampleLines.firstOrNull().orEmpty()
        val combinedSample = sampleLines.joinToString("\n")
        val candidates = listOf(',', ';', '\t')
        fun countDelim(sample: String, delim: Char): Int {
            var count = 0
            var q = false
            for (ch in sample) {
                if (ch == '"') q = !q
                else if (ch == delim && !q) count++
            }
            return count
        }
        val headerCounts = candidates.associateWith { countDelim(headerSample, it) }
        val headerBest = headerCounts.maxByOrNull { it.value }
        if (headerBest != null && headerBest.value > 0) {
            return headerBest.key
        }
        val combinedCounts = candidates.associateWith { countDelim(combinedSample, it) }
        return combinedCounts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    private fun parseRecords(text: String, delimiter: Char): List<List<String>> {
        val records = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    val next = text.getOrNull(i + 1)
                    if (next == '"') {
                        currentField.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        val isLeadingWhitespaceOnly = currentField.isEmpty() ||
                            currentField.all { it == ' ' || (delimiter != '\t' && it == '\t') }
                        if (isLeadingWhitespaceOnly) {
                            currentField.clear()
                            inQuotes = true
                        } else {
                            currentField.append(ch)
                        }
                    }
                    delimiter -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        records.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            records.add(currentRow)
        }
        return records
    }

    fun suggestColumnMapping(headers: List<String>): VaultCsvColumnMapping {
        val used = mutableSetOf<Int>()
        val ignoredNonCredentialTokens = listOf("totp", "otpauth", "reprompt", "favorite")

        fun isIgnoredAuxHeader(norm: String): Boolean =
            ignoredNonCredentialTokens.any { token -> norm.contains(token) }

        fun findMatch(exactKeywords: List<String>, partialKeywords: List<String> = exactKeywords): Int? {
            for (kw in exactKeywords) {
                val kwLoose = normalizeHeaderLoose(kw)
                headers.forEachIndexed { idx, h ->
                    if (idx !in used) {
                        val norm = normalizeHeaderForMatch(h)
                        if (norm == kw || normalizeHeaderLoose(norm) == kwLoose) {
                            used.add(idx)
                            return idx
                        }
                    }
                }
            }
            for (kw in partialKeywords) {
                val kwLoose = normalizeHeaderLoose(kw)
                headers.forEachIndexed { idx, h ->
                    if (idx !in used) {
                        val norm = normalizeHeaderForMatch(h)
                        val loose = normalizeHeaderLoose(norm)
                        if (!isIgnoredAuxHeader(norm) && (norm.contains(kw) || loose.contains(kwLoose))) {
                            used.add(idx)
                            return idx
                        }
                    }
                }
            }
            return null
        }

        // Match specialized columns first so partial checks (e.g. "pass", "name") cannot steal them.
        val credentialsJsonCol = findMatch(
            exactKeywords = listOf("credentials_json", "credentialsjson", "creds_json", "accounts_json", "credentials", "اطلاعات ورود"),
            partialKeywords = listOf("credentials_json", "credentialsjson", "creds_json", "accounts_json")
        )
        // Intentionally do NOT auto-match bare "id" as deviceIdCol because sequential row IDs (1,2,3...) break device_name grouping.
        val deviceIdCol = findMatch(
            exactKeywords = listOf(
                "device_id", "deviceid", "device id", "device-id",
                "entry_id", "entry-id", "asset_id", "asset id", "asset-id",
                "شناسه دستگاه", "کد دستگاه", "آیدی دستگاه"
            ),
            partialKeywords = listOf(
                "device_id", "deviceid", "device id", "asset_id", "شناسه دستگاه", "کد دستگاه"
            )
        )
        val oldPasswordCol = findMatch(
            exactKeywords = listOf(
                "old_pass", "old pass", "old-pass", "oldpass",
                "old_password", "old password", "old-password", "oldpassword",
                "password_old", "pass_old", "previous_password", "previous password",
                "previous-password", "previous_pass", "prev_pass", "prev pass", "prev-pass",
                "prev_password", "prev password", "prev-password", "old_pwd", "old pwd",
                "رمز قبلی", "پسورد قبلی", "گذرواژه قبلی", "کلمه عبور قبلی",
                "رمز قدیمی", "پسورد قدیمی"
            )
        )
        val titleCol = findMatch(
            exactKeywords = listOf(
                "device_name", "devicename", "device name", "device-name",
                "device_title", "server_name", "system_name", "title", "name",
                "عنوان", "نام", "نام دستگاه", "دستگاه", "نام سرور", "نام سیستم",
                "device", "سرویس", "service", "system", "account", "app", "label"
            ),
            partialKeywords = listOf(
                "device_name", "devicename", "device name", "نام دستگاه",
                "device_title", "server_name", "system_name", "نام سرور", "نام سیستم",
                "title", "عنوان", "سرویس", "service", "system", "account", "app"
            )
        )
        val usernameCol = findMatch(
            exactKeywords = listOf("login_username", "username", "user_name", "login_name", "نام کاربری", "user", "login", "email", "userid", "کاربر", "یوزرنیم", "یوزر"),
            partialKeywords = listOf("login_username", "username", "user_name", "نام کاربری", "یوزرنیم", "یوزر", "userid", "user", "email")
        )
        val passwordCol = findMatch(
            exactKeywords = listOf("login_password", "password", "pass_word", "رمز عبور", "کلمه عبور", "گذرواژه", "پسورد", "رمز", "pass", "pwd", "secret"),
            partialKeywords = listOf("login_password", "password", "pass_word", "رمز عبور", "گذرواژه", "پسورد", "pwd", "pass", "secret")
        )
        val hostCol = findMatch(
            exactKeywords = listOf("login_uri", "website", "url", "host", "ip", "ips", "ip_address", "server_ip", "server", "address", "domain", "endpoint", "آدرس", "هاست", "سرور", "آی‌پی", "ای پی")
        )
        val categoryCol = findMatch(
            exactKeywords = listOf("folder", "group", "category", "vault", "tags", "type", "دسته‌بندی", "دسته بندی", "دسته", "گروه", "بخش")
        )
        val notesCol = findMatch(
            exactKeywords = listOf("notes", "note", "توضیحات", "یادداشت", "شرح", "ملاحظات", "comment", "description", "remarks")
        )

        return VaultCsvColumnMapping(
            titleCol = titleCol,
            categoryCol = categoryCol,
            hostCol = hostCol,
            usernameCol = usernameCol,
            passwordCol = passwordCol,
            notesCol = notesCol,
            deviceIdCol = deviceIdCol,
            credentialsJsonCol = credentialsJsonCol,
            oldPasswordCol = oldPasswordCol
        )
    }
}

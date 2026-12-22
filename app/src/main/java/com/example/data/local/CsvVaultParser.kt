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
    val detectedPresetLabelFa: String? = null,
    val usedHeaderlessFallback: Boolean = false,
    val usedPositionalFallback: Boolean = false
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
    val ips: List<String> = emptyList(),
    val deviceEntry: DeviceEntry? = null,
    val preserveDuplicatePasswords: Boolean = false
) {
    val effectiveCredentialPairs: List<VaultCredentialPair>
        get() = if (credentialPairs.isNotEmpty()) {
            if (preserveDuplicatePasswords) {
                VaultEntryCodec.cleanCredentialPairsPreservingDuplicates(credentialPairs)
            } else {
                VaultEntryCodec.normalizeCredentialPairs(credentialPairs)
            }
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

data class CsvImportMetaSummary(
    val skippedRowsCount: Int = 0,
    val partialRowsCount: Int = 0,
    val mergedDevicesCount: Int = 0,
    val reasons: List<String> = emptyList()
)

data class CsvVaultMappingResult(
    val rows: List<MappedCsvVaultRow>,
    val totalDataRows: Int,
    val mergedCredentialsCount: Int,
    val totalCredentialsCount: Int,
    val skippedRows: List<CsvSkippedRowReason>,
    val warnings: List<String> = emptyList(),
    val devices: List<DeviceEntry> = emptyList(),
    val totalUsersCount: Int = 0,
    val totalPasswordsCount: Int = 0,
    val partialRows: List<CsvSkippedRowReason> = emptyList(),
    val mergedDevicesCount: Int = 0,
    val usedPositionalThreeColumnFallback: Boolean = false
)

private data class ParsedCredentialsJsonResult(
    val pairs: List<VaultCredentialPair>,
    val oldPasswordNotes: List<String>,
    val malformed: Boolean = false
)

private data class DeviceInfoTokens(
    val names: List<String>,
    val addresses: List<String>
)

private const val DEFAULT_GENERAL_USER_KEY = "__default_general_user__"

private class StatefulUserAccumulator(
    val username: String,
    val passwords: MutableList<String> = mutableListOf()
)

private class StatefulDeviceAccumulator(
    val deviceKey: String,
    var deviceId: String = "",
    var title: String = "",
    var category: String = "",
    val addresses: MutableList<String> = mutableListOf(),
    val addressKeys: MutableSet<String> = LinkedHashSet(),
    val users: LinkedHashMap<String, StatefulUserAccumulator> = LinkedHashMap(),
    val notesParts: MutableList<String> = mutableListOf(),
    val firstRowIndex: Int,
    val isPlaceholder: Boolean = false
) {
    var activeUserKey: String? = null

    fun addAddress(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val matchKey = VaultEntryCodec.normalizeHostOrIpForMatch(trimmed)
            .ifBlank { trimmed.lowercase(Locale.ROOT) }
        if (addressKeys.add(matchKey)) {
            addresses.add(trimmed)
        }
    }

    fun selectOrCreateUser(rawUsername: String, normalizeKey: (String) -> String): StatefulUserAccumulator {
        val clean = rawUsername.trim()
        val key = if (clean.isEmpty()) DEFAULT_GENERAL_USER_KEY else normalizeKey(clean)
        val existing = users[key]
        if (existing != null) {
            activeUserKey = key
            return existing
        }
        val created = StatefulUserAccumulator(username = clean)
        users[key] = created
        activeUserKey = key
        return created
    }

    fun appendPasswordToActive(password: String, normalizeKey: (String) -> String) {
        if (password.isEmpty()) return
        val target = activeUserKey?.let { users[it] } ?: selectOrCreateUser("", normalizeKey)
        target.passwords.add(password)
    }

    fun appendUserAndPassword(rawUsername: String, password: String, normalizeKey: (String) -> String) {
        val cleanUser = rawUsername.trim()
        if (cleanUser.isNotEmpty()) {
            val userAcc = selectOrCreateUser(cleanUser, normalizeKey)
            if (password.isNotEmpty()) {
                userAcc.passwords.add(password)
            }
        } else if (password.isNotEmpty()) {
            appendPasswordToActive(password, normalizeKey)
        }
    }
}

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

        val rawFirstRow = allRecords[headerIdx]
        val remainingRecords = allRecords.drop(headerIdx + 1).filter { row ->
            row.any { it.isNotBlank() } || row.size > 1
        }
        val treatAsHeaderless = looksLikeHeaderlessThreeColumnFirstRow(rawFirstRow, remainingRecords)

        val bodyRecords = if (treatAsHeaderless) {
            (listOf(rawFirstRow) + remainingRecords).filter { row ->
                row.any { it.isNotBlank() } || row.size > 1
            }
        } else {
            remainingRecords
        }
        val columnCount = (listOf(rawFirstRow) + bodyRecords).maxOf { it.size }.coerceAtLeast(rawFirstRow.size)
        val headers = if (treatAsHeaderless) {
            (0 until columnCount).map { idx -> "ستون ${idx + 1}" }
        } else {
            (0 until columnCount).map { idx ->
                cleanHeaderToken(rawFirstRow.getOrNull(idx).orEmpty()).ifBlank { "ستون ${idx + 1}" }
            }
        }

        val dataRows = bodyRecords.map { row ->
            (0 until columnCount).map { idx -> row.getOrNull(idx)?.trim().orEmpty() }
        }

        if (dataRows.isEmpty()) {
            return Result.failure(IllegalArgumentException("فایل فقط ردیف سرستون دارد و هیچ ردیف داده‌ای در آن نیست."))
        }

        val (suggestedMapping, usedPositionalFallback) = suggestColumnMappingWithMeta(headers, dataRows)

        return Result.success(
            ParsedCsvTable(
                headers = headers,
                rows = dataRows,
                detectedDelimiter = delimiter,
                suggestedMapping = suggestedMapping,
                detectedPresetLabelFa = detectSourcePresetFa(headers),
                usedHeaderlessFallback = treatAsHeaderless,
                usedPositionalFallback = usedPositionalFallback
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
        mapping: VaultCsvColumnMapping,
        usedPositionalThreeColumnFallback: Boolean = false
    ): CsvVaultMappingResult {
        val grouped = LinkedHashMap<String, StatefulDeviceAccumulator>()
        val titleToIdGroupKey = HashMap<String, String>()
        val ambiguousTitles = HashSet<String>()
        val skippedRows = mutableListOf<CsvSkippedRowReason>()
        val partialRows = mutableListOf<CsvSkippedRowReason>()
        val warnings = mutableListOf<String>()

        var activeDeviceKey: String? = null
        var placeholderCounter = 0
        var mergedDevicesCount = 0

        rows.forEachIndexed { index, row ->
            val lineNumber = index + 2 // 1-based CSV row index including header
            val rawDeviceId = mapping.deviceIdCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawDeviceInfo = mapping.titleCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val category = mapping.categoryCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawHost = mapping.hostCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val username = mapping.usernameCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val password = mapping.passwordCol?.let { row.getOrNull(it) }.orEmpty()
            val oldPassword = mapping.oldPasswordCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawCredentialsJson = mapping.credentialsJsonCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val notes = mapping.notesCol?.let { row.getOrNull(it) }.orEmpty().trim()

            if (
                rawDeviceId.isBlank() &&
                rawDeviceInfo.isBlank() &&
                category.isBlank() &&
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

            // Classify device_info into device name(s) vs IPv4/IPv6/URL/host:port/FQDN address(es).
            val deviceInfoTokens = splitDeviceInfoTokens(rawDeviceInfo)
            val resolvedRowName = deviceInfoTokens.names.joinToString(" ").trim()
            val rowAddresses = buildList {
                addAll(deviceInfoTokens.addresses)
                if (rawHost.isNotBlank()) addAll(splitHosts(rawHost))
            }

            val normDeviceId = if (rawDeviceId.isNotBlank()) normalizeIdKey(rawDeviceId) else ""
            val normTitle = if (resolvedRowName.isNotBlank()) normalizeNameKey(resolvedRowName) else ""

            val acc: StatefulDeviceAccumulator = when {
                normDeviceId.isNotEmpty() || normTitle.isNotEmpty() -> {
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
                        else -> {
                            // Link blank device_id continuation rows to the unique matching device_id group when unambiguous.
                            val linkedIdKey = titleToIdGroupKey[normTitle]
                            linkedIdKey ?: "name:$normTitle"
                        }
                    }

                    val existing = grouped[groupKey]
                    if (existing != null) {
                        if (activeDeviceKey != null && activeDeviceKey != groupKey) {
                            mergedDevicesCount++
                        }
                        activeDeviceKey = groupKey
                        existing
                    } else {
                        val created = StatefulDeviceAccumulator(
                            deviceKey = groupKey,
                            firstRowIndex = index
                        )
                        grouped[groupKey] = created
                        activeDeviceKey = groupKey
                        created
                    }
                }
                else -> {
                    // Continuation row (address-only, user-only, password-only, or notes-only).
                    val current = activeDeviceKey?.let { grouped[it] }
                    if (current != null) {
                        current
                    } else {
                        // Orphan data before any device name: create a placeholder/fallback device so nothing is lost.
                        placeholderCounter++
                        val placeholderKey = "placeholder:$placeholderCounter"
                        val placeholderTitle = "دستگاه بدون نام $placeholderCounter"
                        val created = StatefulDeviceAccumulator(
                            deviceKey = placeholderKey,
                            title = placeholderTitle,
                            firstRowIndex = index,
                            isPlaceholder = true
                        )
                        grouped[placeholderKey] = created
                        activeDeviceKey = placeholderKey
                        partialRows.add(
                            CsvSkippedRowReason(
                                rowNumber = lineNumber,
                                reasonFa = "ردیف $lineNumber: پیش از تعریف نام دستگاه ثبت شده و به دستگاه موقت «$placeholderTitle» افزوده شد."
                            )
                        )
                        created
                    }
                }
            }

            if (acc.deviceId.isBlank() && rawDeviceId.isNotBlank()) acc.deviceId = rawDeviceId
            if ((acc.title.isBlank() || acc.isPlaceholder) && resolvedRowName.isNotBlank()) {
                acc.title = resolvedRowName
            }
            if (acc.category.isBlank() && category.isNotBlank()) acc.category = category

            rowAddresses.forEach { acc.addAddress(it) }

            // Track passwords appearing before any username in the current device (placed into default/general user group).
            val hasPassword = password.isNotBlank()
            val passwordBeforeAnyUser = username.isBlank() && hasPassword && acc.activeUserKey == null
            if (passwordBeforeAnyUser) {
                partialRows.add(
                    CsvSkippedRowReason(
                        rowNumber = lineNumber,
                        reasonFa = "ردیف $lineNumber: رمز عبور بدون نام کاربری در دستگاه «${acc.title.ifBlank { acc.deviceKey }}» در گروه کاربر پیش‌فرض ثبت شد."
                    )
                )
            }

            if (username.isNotBlank() || hasPassword) {
                acc.appendUserAndPassword(username, if (hasPassword) password else "", ::normalizeNameKey)
            }

            if (rawCredentialsJson.isNotBlank()) {
                val parsedCreds = parseCredentialsJson(rawCredentialsJson)
                if (parsedCreds.malformed) {
                    val msg = "ردیف $lineNumber: ستون credentials_json ساختار JSON معتبری نداشت."
                    warnings.add(msg)
                    partialRows.add(CsvSkippedRowReason(rowNumber = lineNumber, reasonFa = msg))
                }
                parsedCreds.pairs.forEach { pair ->
                    acc.appendUserAndPassword(pair.username, pair.password, ::normalizeNameKey)
                }
                acc.notesParts.addAll(parsedCreds.oldPasswordNotes)
            }

            if (oldPassword.isNotBlank()) {
                val effectiveUserForOldPass = username.ifBlank {
                    acc.activeUserKey?.let { acc.users[it]?.username }.orEmpty()
                }
                acc.notesParts.add(formatOldPasswordNote(oldPassword, effectiveUserForOldPass))
            }

            if (notes.isNotBlank()) {
                acc.notesParts.add(notes)
            }
        }

        val devices = ArrayList<DeviceEntry>(grouped.size)
        val mappedRows = ArrayList<MappedCsvVaultRow>(grouped.size)

        for (acc in grouped.values) {
            val mergedIps = acc.addresses.toList()
            val userList = acc.users.values.map { userAcc ->
                UserCredentials(
                    username = userAcc.username,
                    passwords = userAcc.passwords.toList()
                )
            }
            val mergedNotes = VaultEntryCodec.mergeNotes(acc.notesParts)
            val resolvedTitle = acc.title
                .ifBlank { acc.deviceId }
                .ifBlank { mergedIps.firstOrNull().orEmpty() }
                .ifBlank { userList.firstOrNull()?.username.orEmpty() }
                .ifBlank { "حساب شماره ${acc.firstRowIndex + 1}" }

            val deviceEntry = DeviceEntry(
                deviceKey = acc.deviceKey,
                deviceId = acc.deviceId,
                name = resolvedTitle,
                category = acc.category,
                addresses = mergedIps,
                users = userList,
                notes = mergedNotes
            )
            devices.add(deviceEntry)

            val allPairs = deviceEntry.toCredentialPairs()
            val primaryPair = allPairs.firstOrNull()

            mappedRows.add(
                MappedCsvVaultRow(
                    title = resolvedTitle,
                    category = acc.category,
                    host = mergedIps.joinToString(" | "),
                    username = primaryPair?.username.orEmpty(),
                    password = primaryPair?.password.orEmpty(),
                    notes = mergedNotes,
                    deviceId = acc.deviceId,
                    credentialPairs = allPairs,
                    ips = mergedIps,
                    deviceEntry = deviceEntry,
                    preserveDuplicatePasswords = true
                )
            )
        }

        val totalUsers = devices.sumOf { it.users.size }
        val totalPasswords = devices.sumOf { dev -> dev.users.sumOf { it.passwords.size } }
        val totalCredentials = mappedRows.sumOf { it.effectiveCredentialPairs.size }
        val mergedCredentials = mappedRows.sumOf { (it.effectiveCredentialPairs.size - 1).coerceAtLeast(0) }

        return CsvVaultMappingResult(
            rows = mappedRows,
            totalDataRows = rows.size,
            mergedCredentialsCount = mergedCredentials,
            totalCredentialsCount = totalCredentials,
            skippedRows = skippedRows,
            warnings = warnings,
            devices = devices,
            totalUsersCount = totalUsers,
            totalPasswordsCount = totalPasswords,
            partialRows = partialRows,
            mergedDevicesCount = mergedDevicesCount,
            usedPositionalThreeColumnFallback = usedPositionalThreeColumnFallback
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

    private val urlSchemeRegex = Regex("^(?:https?|ssh|rdp|sftp|ftp|telnet|vnc|tcp|udp|wss?|rtsp|snmp)://\\S+$", RegexOption.IGNORE_CASE)
    private val embeddedUrlRegex = Regex("(?:https?|ssh|rdp|sftp|ftp|telnet|vnc|tcp|udp|wss?|rtsp|snmp)://\\S+", RegexOption.IGNORE_CASE)
    private val ipv4Regex = Regex("^(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(:\\d{1,5}|/\\d{1,2})?$")
    private val embeddedIpv4Regex = Regex("(?<![\\w.])((?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?::\\d{1,5}|/\\d{1,2})?(?![\\w.])")
    private val bracketedIpv6Regex = Regex("^\\[([0-9a-fA-F:]+)](?::(\\d{1,5}))?$")
    private val embeddedBracketedIpv6Regex = Regex("\\[[0-9a-fA-F:]+](?::\\d{1,5})?")
    private val hostPortRegex = Regex("^[a-zA-Z0-9](?:[a-zA-Z0-9.-]*[a-zA-Z0-9])?:(\\d{1,5})(?:/\\S*)?$")
    private val fqdnRegex = Regex("^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+(?:/\\S*)?$")
    private val commonUserTokens = setOf(
        "admin", "administrator", "root", "user", "operator", "backup", "readonly", "ro",
        "guest", "sa", "postgres", "mysql", "cisco", "enable", "support", "manager",
        "ops", "noc", "dev", "monitor", "audit", "auditor", "service", "svc", "superadmin"
    )
    private val deviceHintTokens = listOf(
        "switch", "router", "server", "firewall", "rack", "nas", "esxi", "vcenter",
        "ilo", "idrac", "mikrotik", "fortigate", "cisco", "pfsense", "vmware", "proxmox",
        "camera", "nvr", "dvr", "ap", "wifi", "printer", "ups", "core", "edge", "branch",
        "سوئیچ", "سوییچ", "روتر", "سرور", "فایروال", "رک", "دوربین", "دستگاه", "مودم", "چاپگر", "اکسس"
    )
    private val allKnownHeaderKeywords: Set<String> by lazy {
        setOf(
            "credentials_json", "credentialsjson", "creds_json", "accounts_json", "credentials", "اطلاعات ورود",
            "device_id", "deviceid", "device id", "device-id", "entry_id", "asset_id", "شناسه دستگاه", "کد دستگاه", "آیدی دستگاه",
            "old_pass", "old pass", "old-pass", "oldpass", "old_password", "old password", "password_old", "pass_old",
            "previous_password", "previous_pass", "prev_pass", "prev_password", "old_pwd", "رمز قبلی", "پسورد قبلی", "گذرواژه قبلی",
            "device_info", "device info", "device-info", "اطلاعات دستگاه", "مشخصات دستگاه", "نام و آدرس",
            "device_name", "devicename", "device name", "device-name", "device_title", "server_name", "system_name",
            "title", "name", "عنوان", "نام", "نام دستگاه", "دستگاه", "نام سرور", "نام سیستم", "device", "سرویس", "service",
            "login_username", "username", "user_name", "login_name", "نام کاربری", "user", "login", "email", "userid", "کاربر", "یوزرنیم", "یوزر",
            "login_password", "password", "pass_word", "رمز عبور", "کلمه عبور", "گذرواژه", "پسورد", "رمز", "pass", "pwd", "secret",
            "login_uri", "website", "url", "host", "ip", "ips", "ip_address", "server_ip", "server", "address", "domain", "endpoint",
            "آدرس", "هاست", "سرور", "آی‌پی", "ای پی", "folder", "group", "category", "vault", "tags", "type",
            "دسته‌بندی", "دسته بندی", "دسته", "گروه", "بخش", "notes", "note", "توضیحات", "یادداشت", "شرح", "ملاحظات", "comment", "description", "remarks"
        )
    }

    private fun isValidPort(portStr: String): Boolean {
        val port = portStr.toIntOrNull() ?: return false
        return port in 1..65535
    }

    private fun isValidIpv6Address(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
        val bracketMatch = bracketedIpv6Regex.matchEntire(trimmed)
        if (bracketMatch != null) {
            val port = bracketMatch.groupValues[2]
            if (port.isNotEmpty() && !isValidPort(port)) return false
            return isValidPlainIpv6(bracketMatch.groupValues[1])
        }
        val withoutPrefix = trimmed.substringBefore('/')
        if (withoutPrefix != trimmed) {
            val prefix = trimmed.substringAfter('/').toIntOrNull() ?: return false
            if (prefix !in 0..128) return false
        }
        val withoutZone = withoutPrefix.substringBefore('%')
        return isValidPlainIpv6(withoutZone)
    }

    private fun isValidPlainIpv6(raw: String): Boolean {
        val colonCount = raw.count { it == ':' }
        if (colonCount < 2) return false
        val parts = raw.split("::")
        if (parts.size > 2) return false
        fun validSegments(seg: String): Int {
            if (seg.isEmpty()) return 0
            val groups = seg.split(':')
            var count = 0
            for ((idx, g) in groups.withIndex()) {
                if (g.isEmpty()) return -1
                if (g.contains('.') && idx == groups.lastIndex && ipv4Regex.matches(g)) {
                    count += 2
                } else if (g.length in 1..4 && g.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                    count += 1
                } else {
                    return -1
                }
            }
            return count
        }
        return if (parts.size == 2) {
            val left = validSegments(parts[0])
            val right = validSegments(parts[1])
            left >= 0 && right >= 0 && (left + right) < 8
        } else {
            validSegments(parts[0]) == 8
        }
    }

    private fun isPureAddressToken(raw: String): Boolean {
        val s = normalizeBaseDigitsOnly(raw).trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return false
        if (urlSchemeRegex.matches(s)) return true
        val ipv4Match = ipv4Regex.matchEntire(s)
        if (ipv4Match != null) {
            val suffix = ipv4Match.groupValues[1]
            return when {
                suffix.isEmpty() -> true
                suffix.startsWith(":") -> isValidPort(suffix.removePrefix(":"))
                suffix.startsWith("/") -> (suffix.removePrefix("/").toIntOrNull() ?: -1) in 0..32
                else -> false
            }
        }
        if (isValidIpv6Address(s)) return true
        val hpMatch = hostPortRegex.matchEntire(s)
        if (hpMatch != null && isValidPort(hpMatch.groupValues[1])) {
            return true
        }
        if (fqdnRegex.matches(s)) {
            val hostOnly = s.substringBefore('/')
            val lastLabel = hostOnly.substringAfterLast('.')
            if (lastLabel.length in 2..24 && lastLabel.all { it in 'a'..'z' || it in 'A'..'Z' }) {
                return true
            }
        }
        return false
    }

    private fun normalizeBaseDigitsOnly(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                '\uFEFF', '\u200D', '\u200E', '\u200F' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun splitDeviceInfoTokens(raw: String): DeviceInfoTokens {
        if (raw.isBlank()) return DeviceInfoTokens(emptyList(), emptyList())
        val names = mutableListOf<String>()
        val addresses = mutableListOf<String>()

        val lines = raw.split('\n', '\r', '|', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            if (isPureAddressToken(line)) {
                addresses.add(line)
                continue
            }

            // Extract unambiguous embedded addresses (URL, IPv4[:port|/cidr], [IPv6][:port]) from mixed lines.
            val extracted = mutableListOf<String>()
            var remainder = line
            for (regex in listOf(embeddedUrlRegex, embeddedBracketedIpv6Regex, embeddedIpv4Regex)) {
                remainder = regex.replace(remainder) { match ->
                    val token = match.value.trimEnd(',', '،', ')', ']')
                    if (isPureAddressToken(token)) {
                        extracted.add(token)
                        " "
                    } else {
                        match.value
                    }
                }
            }
            if (extracted.isNotEmpty()) {
                addresses.addAll(extracted)
                val cleanName = remainder
                    .trim()
                    .replace(Regex("^[-–—,:،/\\s]+|[-–—,:،/\\s]+$"), "")
                    .replace(Regex("\\s+"), " ")
                if (cleanName.any { it.isLetterOrDigit() }) {
                    names.add(cleanName)
                }
            } else {
                names.add(line)
            }
        }

        return DeviceInfoTokens(names = names, addresses = addresses)
    }

    private fun isKnownHeaderCell(raw: String): Boolean {
        val norm = normalizeHeaderForMatch(raw)
        if (norm.isEmpty()) return false
        val loose = normalizeHeaderLoose(norm)
        return norm in allKnownHeaderKeywords || loose in allKnownHeaderKeywords
    }

    private fun looksLikePasswordData(raw: String): Boolean {
        val s = raw.trim()
        if (s.length < 4 || s.contains(' ')) return false
        val hasDigit = s.any { it.isDigit() }
        val hasSymbol = s.any { !it.isLetterOrDigit() }
        return (hasDigit && hasSymbol) || (s.length >= 6 && hasDigit && s.any { it.isLetter() })
    }

    private fun looksLikeHeaderlessThreeColumnFirstRow(
        rawFirstRow: List<String>,
        remainingRecords: List<List<String>>
    ): Boolean {
        if (rawFirstRow.size != 3) return false
        if (rawFirstRow.any { isKnownHeaderCell(it) }) return false
        val c0 = rawFirstRow[0].trim()
        val c1 = rawFirstRow[1].trim()
        val c2 = rawFirstRow[2].trim()
        val hasBlankCell = c0.isEmpty() || c1.isEmpty() || c2.isEmpty()
        val hasAddress = isPureAddressToken(c0) || isPureAddressToken(c1) || isPureAddressToken(c2)
        val hasCommonUser = rawFirstRow.any { it.trim().lowercase(Locale.ROOT) in commonUserTokens }
        val hasPasswordLike = rawFirstRow.any { looksLikePasswordData(it) }
        return hasBlankCell || hasAddress || (hasCommonUser && hasPasswordLike) ||
            (remainingRecords.isNotEmpty() && remainingRecords.all { it.size <= 3 } && hasPasswordLike)
    }

    private fun inferThreeColumnMapping(sampleRows: List<List<String>>): VaultCsvColumnMapping {
        val rows = sampleRows.take(200)
        if (rows.isEmpty()) {
            return VaultCsvColumnMapping(passwordCol = 0, usernameCol = 1, titleCol = 2)
        }

        val deviceScores = DoubleArray(3)
        val userScores = DoubleArray(3)
        val passScores = DoubleArray(3)
        val nonEmptyCounts = IntArray(3)
        val distinctValues = Array(3) { HashSet<String>() }

        for (row in rows) {
            val vals = Array(3) { idx -> row.getOrNull(idx).orEmpty().trim() }
            val nonEmptyIndices = (0..2).filter { vals[it].isNotEmpty() }
            for (c in nonEmptyIndices) {
                val v = vals[c]
                val lower = v.lowercase(Locale.ROOT)
                nonEmptyCounts[c]++
                distinctValues[c].add(lower)

                val tokens = splitDeviceInfoTokens(v)
                if (tokens.addresses.isNotEmpty()) {
                    deviceScores[c] += 8.0
                }
                if (deviceHintTokens.any { lower.contains(it) }) {
                    deviceScores[c] += 4.5
                }
                if (v.contains(' ') && !looksLikePasswordData(v)) {
                    deviceScores[c] += 2.0
                }
                if (v.any { it in '\u0600'..'\u06FF' } && !looksLikePasswordData(v)) {
                    deviceScores[c] += 1.5
                }

                if (lower in commonUserTokens) {
                    userScores[c] += 6.0
                }
                if (!v.contains(' ') && v.length in 2..32 && v.all { it.isLetterOrDigit() || it in "_-.@" } && !isPureAddressToken(v)) {
                    userScores[c] += 1.5
                    if (v.none { it.isDigit() } || v.contains('@')) {
                        userScores[c] += 1.0
                    }
                }

                if (looksLikePasswordData(v)) {
                    passScores[c] += 4.5
                }
                if (v.any { !it.isLetterOrDigit() && it !in "._-@:/ " }) {
                    passScores[c] += 3.0
                }
                if (!v.contains(' ') && !isPureAddressToken(v) && lower !in commonUserTokens) {
                    passScores[c] += 1.0
                }
            }
            // Password-only continuation row is a strong signal that the sole populated column is password.
            if (nonEmptyIndices.size == 1) {
                val solo = nonEmptyIndices[0]
                if (!isPureAddressToken(vals[solo]) && vals[solo].lowercase(Locale.ROOT) !in commonUserTokens) {
                    passScores[solo] += 2.5
                }
            }
        }

        // Density & repetition signals: passwords are usually densest; usernames repeat; device_info is sparsest.
        val maxCount = nonEmptyCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
        for (c in 0..2) {
            val density = nonEmptyCounts[c].toDouble() / maxCount.toDouble()
            passScores[c] += density * 4.0
            deviceScores[c] += (1.0 - density) * 2.5
            if (nonEmptyCounts[c] >= 2 && distinctValues[c].size < nonEmptyCounts[c]) {
                userScores[c] += 2.0
            }
        }

        // Evaluate all 6 permutations of (deviceInfo, username, password) to pick the globally best assignment.
        val permutations = listOf(
            Triple(2, 1, 0), // RTL visual default: password, username, device_info
            Triple(0, 1, 2), // LTR visual: device_info, username, password
            Triple(0, 2, 1),
            Triple(1, 0, 2),
            Triple(1, 2, 0),
            Triple(2, 0, 1)
        )
        var bestPerm = permutations.first()
        var bestScore = Double.NEGATIVE_INFINITY
        for (perm in permutations) {
            val (devCol, usrCol, pwdCol) = perm
            val score = deviceScores[devCol] + userScores[usrCol] + passScores[pwdCol]
            if (score > bestScore + 1e-6) {
                bestScore = score
                bestPerm = perm
            }
        }
        return VaultCsvColumnMapping(
            titleCol = bestPerm.first,
            usernameCol = bestPerm.second,
            passwordCol = bestPerm.third
        )
    }

    fun suggestColumnMapping(headers: List<String>, sampleRows: List<List<String>> = emptyList()): VaultCsvColumnMapping =
        suggestColumnMappingWithMeta(headers, sampleRows).first

    private fun suggestColumnMappingWithMeta(
        headers: List<String>,
        sampleRows: List<List<String>>
    ): Pair<VaultCsvColumnMapping, Boolean> {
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
                "device_info", "device info", "device-info", "اطلاعات دستگاه", "مشخصات دستگاه", "نام و آدرس",
                "device_name", "devicename", "device name", "device-name",
                "device_title", "server_name", "system_name", "title", "name",
                "عنوان", "نام", "نام دستگاه", "دستگاه", "نام سرور", "نام سیستم",
                "device", "سرویس", "service", "system", "account", "app", "label"
            ),
            partialKeywords = listOf(
                "device_info", "device info", "اطلاعات دستگاه", "مشخصات دستگاه",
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

        val baseMapping = VaultCsvColumnMapping(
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

        // Positional fallback for 3-column layouts (password, username, device_info in any RTL/LTR order).
        val noSpecializedCols = deviceIdCol == null &&
            credentialsJsonCol == null &&
            oldPasswordCol == null &&
            categoryCol == null &&
            notesCol == null
        val isCoreIncomplete = titleCol == null || usernameCol == null || passwordCol == null
        val isHostOnly3Col = hostCol != null && titleCol == null && usernameCol != null && passwordCol != null
        if (
            headers.size == 3 &&
            detectSourcePresetFa(headers) == null &&
            noSpecializedCols &&
            isCoreIncomplete &&
            !isHostOnly3Col
        ) {
            return inferThreeColumnMapping(sampleRows) to true
        }

        return baseMapping to false
    }
}

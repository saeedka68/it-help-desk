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

private data class ParsedCredentialsJsonResult(
    val pairs: List<VaultCredentialPair>,
    val oldPasswordNotes: List<String>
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
        "old_pass", "old pass", "oldpass", "old_password", "old password", "oldpassword",
        "prev_pass", "prev pass", "previous_password", "previous password",
        "old_pwd", "old pwd", "رمز قبلی", "پسورد قبلی", "گذرواژه قبلی"
    )

    fun parseStream(inputStream: InputStream): Result<ParsedCsvTable> {
        return runCatching {
            val bytes = inputStream.readBytes()
            val utf8 = bytes.toString(Charsets.UTF_8)
            parseText(utf8).getOrThrow()
        }
    }

    fun parseText(rawText: String): Result<ParsedCsvTable> {
        val cleaned = rawText
            .removePrefix(UTF8_BOM)
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("فایل CSV انتخاب‌شده خالی است."))
        }

        val delimiter = detectDelimiter(cleaned)
        val parsedRecords = parseRecords(cleaned, delimiter)
            .filter { row -> row.any { it.isNotBlank() } }

        if (parsedRecords.isEmpty()) {
            return Result.failure(IllegalArgumentException("هیچ ردیف معتبری در فایل CSV یافت نشد."))
        }

        val rawHeaders = parsedRecords.first()
        val columnCount = parsedRecords.maxOf { it.size }.coerceAtLeast(rawHeaders.size)
        val headers = (0 until columnCount).map { idx ->
            rawHeaders.getOrNull(idx)?.trim().orEmpty().ifBlank { "ستون ${idx + 1}" }
        }

        val dataRows = parsedRecords.drop(1).map { row ->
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
    ): List<MappedCsvVaultRow> {
        val grouped = LinkedHashMap<String, GroupedVaultAccumulator>()

        rows.forEachIndexed { index, row ->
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
                return@forEachIndexed
            }

            val groupKey = when {
                rawDeviceId.isNotBlank() -> "id:${normalizeGroupKey(rawDeviceId)}"
                rawTitle.isNotBlank() -> "name:${normalizeGroupKey(rawTitle)}"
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

        return grouped.values.map { acc ->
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
    }

    private fun normalizeGroupKey(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")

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
            trimmed.startsWith("[") -> runCatching {
                listMapAnyAdapter.fromJson(trimmed).orEmpty()
            }.getOrDefault(emptyList())
            trimmed.startsWith("{") -> runCatching {
                listOfNotNull(mapAnyAdapter.fromJson(trimmed))
            }.getOrDefault(emptyList())
            else -> emptyList()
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
        val lower = headers.map { it.trim().lowercase() }.toSet()
        return when {
            "login_username" in lower && "login_password" in lower -> "Bitwarden"
            "otpauth" in lower && ("website" in lower || "vault" in lower || "title" in lower) -> "1Password"
            "group" in lower && "title" in lower && "username" in lower && "password" in lower -> "KeePass"
            setOf("name", "url", "username", "password").all { it in lower } -> "Chrome Passwords"
            else -> null
        }
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = buildString {
            var inQuotes = false
            for (ch in text) {
                if (ch == '"') inQuotes = !inQuotes
                if (ch == '\n' && !inQuotes) break
                append(ch)
            }
        }
        val candidates = listOf(',', ';', '\t')
        val counts = candidates.associateWith { delim ->
            var count = 0
            var inQuotes = false
            for (ch in firstLine) {
                if (ch == '"') {
                    inQuotes = !inQuotes
                } else if (ch == delim && !inQuotes) {
                    count++
                }
            }
            count
        }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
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
                headers.forEachIndexed { idx, h ->
                    if (idx !in used) {
                        val norm = h.trim().lowercase(Locale.ROOT)
                        if (norm == kw) {
                            used.add(idx)
                            return idx
                        }
                    }
                }
            }
            for (kw in partialKeywords) {
                headers.forEachIndexed { idx, h ->
                    if (idx !in used) {
                        val norm = h.trim().lowercase(Locale.ROOT)
                        if (!isIgnoredAuxHeader(norm) && norm.contains(kw)) {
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
        val deviceIdCol = findMatch(
            exactKeywords = listOf("device_id", "deviceid", "device id", "entry_id", "asset_id", "id", "شناسه دستگاه", "کد دستگاه"),
            partialKeywords = listOf("device_id", "deviceid", "device id", "asset_id", "شناسه دستگاه", "کد دستگاه")
        )
        val oldPasswordCol = findMatch(
            exactKeywords = listOf(
                "old_pass", "old pass", "oldpass", "old_password", "old password", "oldpassword",
                "previous_password", "previous password", "prev_pass", "prev pass",
                "prev_password", "prev password", "old_pwd", "old pwd",
                "رمز قبلی", "پسورد قبلی", "گذرواژه قبلی", "کلمه عبور قبلی"
            )
        )
        val titleCol = findMatch(
            exactKeywords = listOf(
                "device_name", "devicename", "device name", "title", "name",
                "عنوان", "نام", "نام دستگاه", "دستگاه", "device", "سرویس", "service", "system", "account", "app"
            ),
            partialKeywords = listOf(
                "device_name", "devicename", "device name", "نام دستگاه",
                "title", "عنوان", "سرویس", "service", "system", "account", "app"
            )
        )
        val usernameCol = findMatch(
            exactKeywords = listOf("login_username", "username", "نام کاربری", "user", "login", "email", "userid", "کاربر", "یوزرنیم", "یوزر"),
            partialKeywords = listOf("login_username", "username", "نام کاربری", "یوزرنیم", "یوزر", "userid", "user", "email")
        )
        val passwordCol = findMatch(
            exactKeywords = listOf("login_password", "password", "رمز عبور", "کلمه عبور", "گذرواژه", "پسورد", "رمز", "pass", "pwd", "secret"),
            partialKeywords = listOf("login_password", "password", "رمز عبور", "گذرواژه", "پسورد", "pwd", "pass", "secret")
        )
        val hostCol = findMatch(
            exactKeywords = listOf("login_uri", "website", "url", "host", "ip", "ips", "server", "address", "domain", "endpoint", "آدرس", "هاست", "سرور", "آی‌پی", "ای پی")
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

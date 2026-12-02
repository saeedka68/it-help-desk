package com.example.data.local

import java.io.InputStream

data class VaultCsvColumnMapping(
    val titleCol: Int? = null,
    val categoryCol: Int? = null,
    val hostCol: Int? = null,
    val usernameCol: Int? = null,
    val passwordCol: Int? = null,
    val notesCol: Int? = null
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
    val notes: String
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
 *   Matches Persian & English synonyms (e.g., عنوان/نام, دسته‌بندی/گروه, آدرس/هاست/IP, نام کاربری, رمز عبور, توضیحات).
 */
object CsvVaultParser {
    const val UTF8_BOM = "\uFEFF"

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
        return rows.mapIndexedNotNull { index, row ->
            val rawTitle = mapping.titleCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val category = mapping.categoryCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val host = mapping.hostCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val username = mapping.usernameCol?.let { row.getOrNull(it) }.orEmpty().trim()
            val password = mapping.passwordCol?.let { row.getOrNull(it) }.orEmpty()
            val notes = mapping.notesCol?.let { row.getOrNull(it) }.orEmpty().trim()

            if (rawTitle.isBlank() && host.isBlank() && username.isBlank() && password.isBlank()) {
                return@mapIndexedNotNull null
            }

            val resolvedTitle = rawTitle
                .ifBlank { host }
                .ifBlank { username }
                .ifBlank { "حساب شماره ${index + 1}" }

            MappedCsvVaultRow(
                title = resolvedTitle,
                category = category,
                host = host,
                username = username,
                password = password,
                notes = notes
            )
        }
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
                        if (currentField.isEmpty()) {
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
                        val norm = h.trim().lowercase()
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
                        val norm = h.trim().lowercase()
                        if (!isIgnoredAuxHeader(norm) && norm.contains(kw)) {
                            used.add(idx)
                            return idx
                        }
                    }
                }
            }
            return null
        }

        val titleCol = findMatch(
            exactKeywords = listOf("title", "name", "عنوان", "نام", "سرویس", "service", "system", "account", "app")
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
            notesCol = notesCol
        )
    }
}

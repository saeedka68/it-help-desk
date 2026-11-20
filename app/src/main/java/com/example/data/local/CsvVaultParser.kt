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
    val suggestedMapping: VaultCsvColumnMapping
)

data class MappedCsvVaultRow(
    val title: String,
    val category: String,
    val host: String,
    val username: String,
    val password: String,
    val notes: String
)

object CsvVaultParser {
    private const val UTF8_BOM = "\uFEFF"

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
                suggestedMapping = suggestColumnMapping(headers)
            )
        )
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

        fun findMatch(keywords: List<String>): Int? {
            headers.forEachIndexed { idx, h ->
                if (idx !in used) {
                    val norm = h.trim().lowercase()
                    if (keywords.any { kw -> norm == kw }) {
                        used.add(idx)
                        return idx
                    }
                }
            }
            headers.forEachIndexed { idx, h ->
                if (idx !in used) {
                    val norm = h.trim().lowercase()
                    if (keywords.any { kw -> norm.contains(kw) }) {
                        used.add(idx)
                        return idx
                    }
                }
            }
            return null
        }

        val titleCol = findMatch(listOf("عنوان", "نام", "سرویس", "title", "name", "service", "system", "account", "app"))
        val usernameCol = findMatch(listOf("نام کاربری", "کاربر", "یوزرنیم", "یوزر", "username", "user", "login", "email", "userid"))
        val passwordCol = findMatch(listOf("رمز عبور", "کلمه عبور", "گذرواژه", "پسورد", "رمز", "password", "pass", "pwd", "secret"))
        val hostCol = findMatch(listOf("آدرس", "هاست", "سرور", "آی‌پی", "ای پی", "ip", "host", "server", "url", "address", "domain", "endpoint"))
        val categoryCol = findMatch(listOf("دسته‌بندی", "دسته بندی", "دسته", "گروه", "بخش", "category", "group", "folder", "type"))
        val notesCol = findMatch(listOf("توضیحات", "یادداشت", "شرح", "ملاحظات", "notes", "note", "comment", "description", "remarks"))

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

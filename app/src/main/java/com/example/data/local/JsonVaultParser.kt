package com.example.data.local

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.InputStream
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

data class JsonVaultItem(
    val title: String,
    val username: String,
    val password: String,
    val url: String,
    val notes: String,
    val category: String = ""
)

data class JsonVaultParseResult(
    val items: List<JsonVaultItem>,
    val totalCount: Int,
    val skippedEmptyCount: Int,
    val skippedMalformedCount: Int,
    val nonSensitiveErrors: List<String>
) {
    val skippedCount: Int get() = skippedEmptyCount + skippedMalformedCount
    val emptyPasswordCount: Int get() = items.count { it.password.isEmpty() }
}

data class VaultJsonImportSummary(
    val importedCount: Int,
    val skippedCount: Int,
    val nonSensitiveDetails: List<String>,
    val emptyPasswordCount: Int = 0
)

object JsonVaultParser {
    private const val UTF8_BOM = "\uFEFF"
    private const val MAX_ERROR_DETAILS = 8

    val EMPTY_TEMPLATE_JSON: String = """
        [
          {
            "title": "",
            "username": "",
            "password": "",
            "url": "",
            "notes": ""
          }
        ]
    """.trimIndent()

    val SAMPLE_TEMPLATE_JSON: String = """
        [
          {
            "title": "پنل میکروتیک دفتر",
            "username": "admin",
            "password": "Strong@Password/1405",
            "url": "https://192.168.10.1/webfig",
            "notes": "دسترسی مدیریت روتر اصلی"
          }
        ]
    """.trimIndent()

    private val titleAliases = listOf(
        "title", "name", "service", "account", "app", "label",
        "عنوان", "نام", "سرویس"
    )
    private val usernameAliases = listOf(
        "username", "user", "user_name", "user-name", "login", "email", "userid", "account_name",
        "نام کاربری", "نامکاربری", "کاربر", "یوزرنیم", "یوزر"
    )
    private val passwordAliases = listOf(
        "password", "pass", "pwd", "secret", "passcode",
        "رمز عبور", "رمزعبور", "کلمه عبور", "گذرواژه", "پسورد", "رمز"
    )
    private val urlAliases = listOf(
        "url", "host", "server", "ip", "address", "domain", "website", "site", "uri", "endpoint",
        "آدرس", "هاست", "سرور", "ای پی", "وبسایت"
    )
    private val notesAliases = listOf(
        "notes", "note", "description", "desc", "comment", "comments", "remarks",
        "توضیحات", "یادداشت", "شرح", "ملاحظات"
    )
    private val categoryAliases = listOf(
        "category", "group", "folder", "tag",
        "دسته بندی", "دسته", "گروه", "بخش"
    )
    private val wrapperArrayKeys = listOf(
        "items", "entries", "passwords", "accounts", "credentials", "vault", "data"
    )

    fun parseStream(inputStream: InputStream): Result<JsonVaultParseResult> {
        return try {
            val bytes = inputStream.readBytes()
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val utf8 = decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
            parseText(utf8)
        } catch (_: CharacterCodingException) {
            Result.failure(IllegalArgumentException("فایل انتخاب‌شده رمزگذاری UTF-8 معتبر ندارد."))
        } catch (_: Exception) {
            Result.failure(IllegalArgumentException("امکان خواندن فایل JSON وجود ندارد."))
        }
    }

    fun parseText(rawText: String): Result<JsonVaultParseResult> {
        val outer = rawText.removePrefix(UTF8_BOM).trim()
        if (outer.isEmpty()) {
            return Result.failure(IllegalArgumentException("فایل JSON انتخاب‌شده خالی است."))
        }

        val rootValue = try {
            val tokener = JSONTokener(outer)
            val value = tokener.nextValue()
            if (tokener.more()) {
                val trailing = outer.substringAfterLast(if (value is JSONArray) "]" else "}").trim()
                if (trailing.isNotEmpty()) {
                    return Result.failure(
                        IllegalArgumentException("ساختار فایل JSON معتبر نیست؛ پس از پایان آرایه یا آبجکت داده‌های اضافی وجود دارد.")
                    )
                }
            }
            value
        } catch (_: JSONException) {
            return Result.failure(
                IllegalArgumentException("ساختار فایل JSON معتبر نیست؛ لطفاً قالب آرایه ([...]) و ویرگول‌ها را بررسی کنید.")
            )
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("خطا در پردازش ساختار JSON."))
        }

        val arrayToParse: JSONArray = when (rootValue) {
            is JSONArray -> rootValue
            is JSONObject -> resolveArrayFromRootObject(rootValue)
                ?: return Result.failure(
                    IllegalArgumentException(
                        "فایل JSON باید یک آرایه ([...]) از حساب‌ها با کلیدهای title، username، password، url و notes باشد."
                    )
                )
            else -> return Result.failure(
                IllegalArgumentException("ساختار ریشه فایل JSON باید یک آرایه ([...]) از آبجکت‌ها باشد.")
            )
        }

        val validItems = mutableListOf<JsonVaultItem>()
        val errors = mutableListOf<String>()
        var skippedEmpty = 0
        var skippedMalformed = 0

        fun addErrorDetail(detail: String) {
            if (errors.size < MAX_ERROR_DETAILS) {
                errors += detail
            }
        }

        for (index in 0 until arrayToParse.length()) {
            val element = arrayToParse.opt(index)
            if (element !is JSONObject) {
                skippedMalformed++
                addErrorDetail("ردیف ${index + 1}: ساختار عنصر شیء JSON معتبر نیست و نادیده گرفته شد.")
                continue
            }

            val parsedRow = parseItemObject(element)
            if (parsedRow == null) {
                skippedMalformed++
                addErrorDetail("ردیف ${index + 1}: مقدار یکی از فیلدها از نوع متنی ساده نیست و نادیده گرفته شد.")
                continue
            }

            if (
                parsedRow.title.isBlank() &&
                parsedRow.username.isBlank() &&
                parsedRow.password.isBlank() &&
                parsedRow.url.isBlank() &&
                parsedRow.notes.isBlank()
            ) {
                skippedEmpty++
                addErrorDetail("ردیف ${index + 1}: تمام فیلدهای حساب خالی است و نادیده گرفته شد.")
                continue
            }

            val resolvedTitle = if (parsedRow.title.isBlank()) {
                parsedRow.url.trim()
                    .ifBlank { parsedRow.username.trim() }
                    .ifBlank { "حساب شماره ${index + 1}" }
            } else {
                parsedRow.title
            }

            validItems += parsedRow.copy(title = resolvedTitle)
        }

        val totalSkipped = skippedEmpty + skippedMalformed
        if (totalSkipped > errors.size) {
            errors += "و ${totalSkipped - errors.size} مورد دیگر..."
        }

        return Result.success(
            JsonVaultParseResult(
                items = validItems,
                totalCount = arrayToParse.length(),
                skippedEmptyCount = skippedEmpty,
                skippedMalformedCount = skippedMalformed,
                nonSensitiveErrors = errors
            )
        )
    }

    private fun resolveArrayFromRootObject(obj: JSONObject): JSONArray? {
        for (wrapperKey in wrapperArrayKeys) {
            val matchedKey = findMatchingKey(obj, listOf(wrapperKey))
            if (matchedKey != null) {
                val inner = obj.opt(matchedKey)
                if (inner is JSONArray) return inner
            }
        }
        val recognizedAnyField = listOf(
            titleAliases,
            usernameAliases,
            passwordAliases,
            urlAliases,
            notesAliases
        ).any { aliases -> findMatchingKey(obj, aliases) != null }

        return if (recognizedAnyField) JSONArray().apply { put(obj) } else null
    }

    private fun parseItemObject(obj: JSONObject): JsonVaultItem? {
        val title = readExactField(obj, "title", titleAliases) ?: return null
        val username = readExactField(obj, "username", usernameAliases) ?: return null
        val password = readExactField(obj, "password", passwordAliases) ?: return null
        val url = readExactField(obj, "url", urlAliases) ?: return null
        val notes = readExactField(obj, "notes", notesAliases) ?: return null
        val category = readExactField(obj, "category", categoryAliases) ?: return null

        return JsonVaultItem(
            title = title,
            username = username,
            password = password,
            url = url,
            notes = notes,
            category = category
        )
    }

    /**
     * Reads the exact string value for [primaryKey] or its aliases without trimming or normalizing characters.
     * Returns null only if the matched JSON value is a nested JSONObject or JSONArray (malformed scalar field).
     */
    private fun readExactField(
        obj: JSONObject,
        primaryKey: String,
        aliases: List<String>
    ): String? {
        val key = if (obj.has(primaryKey)) primaryKey else findMatchingKey(obj, aliases)
        if (key == null || obj.isNull(key)) return ""
        val raw = obj.opt(key) ?: return ""
        if (raw === JSONObject.NULL) return ""
        return when (raw) {
            is String -> raw
            is Number, is Boolean -> raw.toString()
            is JSONObject, is JSONArray -> null
            else -> raw.toString()
        }
    }

    private fun findMatchingKey(obj: JSONObject, aliases: List<String>): String? {
        val normalizedAliases = aliases.map { normalizeKey(it) }
        val keys = mutableListOf<String>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            keys += iter.next()
        }
        for (alias in normalizedAliases) {
            val exact = keys.firstOrNull { normalizeKey(it) == alias }
            if (exact != null) return exact
        }
        return null
    }

    private fun normalizeKey(key: String): String {
        return key
            .replace("\u200C", "") // ZWNJ
            .replace("آ", "ا")
            .replace("ی", "ی")
            .replace("ي", "ی")
            .replace("ك", "ک")
            .trim()
            .lowercase()
    }
}

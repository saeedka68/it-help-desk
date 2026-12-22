package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject

import java.util.Locale

data class VaultCredentialPair(
    val username: String = "",
    val password: String = ""
)

data class UserCredentials(
    val username: String = "",
    val passwords: List<String> = emptyList()
)

data class DeviceEntry(
    val deviceKey: String = "",
    val deviceId: String = "",
    val name: String = "",
    val category: String = "",
    val addresses: List<String> = emptyList(),
    val users: List<UserCredentials> = emptyList(),
    val notes: String = ""
) {
    fun toCredentialPairs(): List<VaultCredentialPair> = buildList {
        users.forEach { user ->
            val cleanUser = user.username.trim()
            if (user.passwords.isEmpty()) {
                if (cleanUser.isNotEmpty()) {
                    add(VaultCredentialPair(username = cleanUser, password = ""))
                }
            } else {
                user.passwords.forEach { pwd ->
                    if (cleanUser.isNotEmpty() || pwd.isNotEmpty()) {
                        add(VaultCredentialPair(username = cleanUser, password = pwd))
                    }
                }
            }
        }
    }
}

data class VaultCredentialMeta(
    val username: String = "",
    val hasPassword: Boolean = false
)

data class DuplicateGroup(
    val id: String,
    val reasonLabelFa: String,
    val entryIds: List<String>
)

object VaultEntryCodec {

    fun toPersianDigits(value: Int): String {
        val raw = value.toString()
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(
                when (ch) {
                    in '0'..'9' -> ('۰'.code + (ch.code - '0'.code)).toChar()
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun normalizeDigitsToAscii(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalizeHostOrIpForMatch(raw: String): String {
        var value = normalizeDigitsToAscii(raw)
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\u200E", "")
            .replace("\u200F", "")
            .replace("\uFEFF", "")
            .trim()
            .lowercase(Locale.ROOT)
        if (value.isEmpty()) return ""

        val hadHttp = value.startsWith("http://")
        val hadHttps = value.startsWith("https://")
        val schemePrefixes = listOf("https://", "http://", "ssh://", "rdp://", "sftp://", "ftp://", "tcp://", "udp://")
        for (prefix in schemePrefixes) {
            if (value.startsWith(prefix)) {
                value = value.removePrefix(prefix)
                break
            }
        }
        value = value.trimEnd('/')
        if (hadHttp && value.endsWith(":80")) {
            value = value.removeSuffix(":80")
        } else if (hadHttps && value.endsWith(":443")) {
            value = value.removeSuffix(":443")
        }
        return value.trim()
    }

    fun normalizeTitleForMatch(raw: String): String {
        val asciiDigits = normalizeDigitsToAscii(raw)
        val sb = StringBuilder(asciiDigits.length)
        for (ch in asciiDigits) {
            when (ch) {
                '\u064A', '\u0649', '\u06D2' -> sb.append('\u06CC') // ي ى ے -> ی
                '\u0643' -> sb.append('\u06A9') // ك -> ک
                '\u0629', '\u06C0' -> sb.append('\u0647') // ة ۀ -> ه
                '\u0623', '\u0625', '\u0671' -> sb.append('\u0627') // أ إ ٱ -> ا
                '\u0624' -> sb.append('\u0648') // ؤ -> و
                '\u200C' -> sb.append(' ') // ZWNJ -> space
                '\u0640', '\u200D', '\u200E', '\u200F', '\uFEFF' -> Unit // strip tatweel & invisible marks
                in '\u064B'..'\u065F', '\u0670' -> Unit // strip Arabic diacritics
                '-', '–', '—', '_', '/', '\\', '.', ':', ',', '،', '؛', ';',
                '(', ')', '[', ']', '{', '}', '"', '\'', '«', '»', '·', '•' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun detectDuplicateGroups(entries: List<VaultEntryEntity>): List<DuplicateGroup> {
        val validEntries = entries.filter { it.id.isNotBlank() }
        if (validEntries.size < 2) return emptyList()

        val parent = IntArray(validEntries.size) { it }
        fun find(x: Int): Int {
            var cur = x
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]]
                cur = parent[cur]
            }
            return cur
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val ipToIndices = LinkedHashMap<String, MutableList<Int>>()
        val titleToIndices = LinkedHashMap<String, MutableList<Int>>()

        validEntries.forEachIndexed { idx, entry ->
            val ips = extractIps(entry)
                .map(::normalizeHostOrIpForMatch)
                .filter { it.isNotEmpty() }
                .distinct()
            ips.forEach { ipKey ->
                ipToIndices.getOrPut(ipKey) { mutableListOf() }.add(idx)
            }

            val titleKey = normalizeTitleForMatch(entry.title)
            if (titleKey.isNotEmpty()) {
                titleToIndices.getOrPut(titleKey) { mutableListOf() }.add(idx)
            }
        }

        val sharedIpIndices = HashSet<Int>()
        ipToIndices.values.forEach { indices ->
            if (indices.size >= 2) {
                val head = indices[0]
                sharedIpIndices.add(head)
                for (i in 1 until indices.size) {
                    sharedIpIndices.add(indices[i])
                    union(head, indices[i])
                }
            }
        }

        val sharedTitleIndices = HashSet<Int>()
        titleToIndices.values.forEach { indices ->
            if (indices.size >= 2) {
                val head = indices[0]
                sharedTitleIndices.add(head)
                for (i in 1 until indices.size) {
                    sharedTitleIndices.add(indices[i])
                    union(head, indices[i])
                }
            }
        }

        val components = LinkedHashMap<Int, MutableList<Int>>()
        for (idx in validEntries.indices) {
            val root = find(idx)
            components.getOrPut(root) { mutableListOf() }.add(idx)
        }

        return components.values
            .filter { it.size >= 2 }
            .map { indices ->
                val hasSharedIp = indices.any { it in sharedIpIndices }
                val hasSharedTitle = indices.any { it in sharedTitleIndices }
                val reasonLabel = when {
                    hasSharedIp && hasSharedTitle -> "IP مشترک و عنوان مشابه"
                    hasSharedIp -> "IP مشترک"
                    else -> "عنوان مشابه"
                }
                val ids = indices.map { validEntries[it].id }
                DuplicateGroup(
                    id = "dup_" + ids.sorted().joinToString("_"),
                    reasonLabelFa = reasonLabel,
                    entryIds = ids
                )
            }
    }

    fun normalizeIps(ips: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        for (raw in ips) {
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty()) {
                seen.add(trimmed)
            }
        }
        return seen.toList()
    }

    fun encodeIps(ips: List<String>): String {
        val clean = normalizeIps(ips)
        if (clean.isEmpty()) return "[]"
        val arr = JSONArray()
        clean.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeIpsJson(ipsJson: String): List<String> {
        val trimmed = ipsJson.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(trimmed)
            val result = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val value = arr.optString(i, "").trim()
                if (value.isNotEmpty()) {
                    result.add(value)
                }
            }
            result.toList()
        }.getOrDefault(emptyList())
    }

    fun extractIps(entry: VaultEntryEntity): List<String> {
        val fromJson = decodeIpsJson(entry.ipsJson)
        if (fromJson.isNotEmpty()) return fromJson
        val legacyHost = entry.host.trim()
        return if (legacyHost.isNotEmpty()) listOf(legacyHost) else emptyList()
    }

    fun normalizeCredentialPairs(pairs: List<VaultCredentialPair>): List<VaultCredentialPair> {
        val seen = LinkedHashSet<VaultCredentialPair>()
        for (pair in pairs) {
            val cleanUser = pair.username.trim()
            val cleanPass = pair.password
            if (cleanUser.isNotEmpty() || cleanPass.isNotEmpty()) {
                seen.add(VaultCredentialPair(username = cleanUser, password = cleanPass))
            }
        }
        return seen.toList()
    }

    fun cleanCredentialPairsPreservingDuplicates(pairs: List<VaultCredentialPair>): List<VaultCredentialPair> {
        val result = ArrayList<VaultCredentialPair>(pairs.size)
        for (pair in pairs) {
            val cleanUser = pair.username.trim()
            val cleanPass = pair.password
            if (cleanUser.isNotEmpty() || cleanPass.isNotEmpty()) {
                result.add(VaultCredentialPair(username = cleanUser, password = cleanPass))
            }
        }
        return result
    }

    fun encodeCredentialsMeta(
        pairs: List<VaultCredentialPair>,
        preserveDuplicates: Boolean = false
    ): String {
        val clean = if (preserveDuplicates) {
            cleanCredentialPairsPreservingDuplicates(pairs)
        } else {
            normalizeCredentialPairs(pairs)
        }
        if (clean.isEmpty()) return "[]"
        val arr = JSONArray()
        clean.forEach { pair ->
            arr.put(
                JSONObject().apply {
                    put("u", pair.username)
                    put("hp", pair.password.isNotEmpty())
                }
            )
        }
        return arr.toString()
    }

    fun decodeCredentialsMetaJson(metaJson: String): List<VaultCredentialMeta> {
        val trimmed = metaJson.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(trimmed)
            val list = ArrayList<VaultCredentialMeta>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val u = obj.optString("u", "")
                val hp = obj.optBoolean("hp", false)
                if (u.isNotEmpty() || hp) {
                    list.add(VaultCredentialMeta(username = u, hasPassword = hp))
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun extractCredentialMetas(entry: VaultEntryEntity): List<VaultCredentialMeta> {
        val fromJson = decodeCredentialsMetaJson(entry.credentialsMetaJson)
        if (fromJson.isNotEmpty()) return fromJson
        val hasUser = entry.username.isNotBlank()
        val hasPass = entry.encryptedPassword.isNotBlank()
        return if (hasUser || hasPass) {
            listOf(VaultCredentialMeta(username = entry.username, hasPassword = hasPass))
        } else {
            emptyList()
        }
    }

    fun encodeCredentialPairsPlainJson(
        pairs: List<VaultCredentialPair>,
        preserveDuplicates: Boolean = false
    ): String {
        val clean = if (preserveDuplicates) {
            cleanCredentialPairsPreservingDuplicates(pairs)
        } else {
            normalizeCredentialPairs(pairs)
        }
        if (clean.isEmpty()) return "[]"
        val arr = JSONArray()
        clean.forEach { pair ->
            arr.put(
                JSONObject().apply {
                    put("u", pair.username)
                    put("p", pair.password)
                }
            )
        }
        return arr.toString()
    }

    fun decodeCredentialPairsPlainJson(
        rawJson: String,
        preserveDuplicates: Boolean = true
    ): List<VaultCredentialPair> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(trimmed)
            val list = ArrayList<VaultCredentialPair>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val u = obj.optString("u", "")
                val p = obj.optString("p", "")
                if (u.isNotEmpty() || p.isNotEmpty()) {
                    list.add(VaultCredentialPair(username = u, password = p))
                }
            }
            if (preserveDuplicates) {
                cleanCredentialPairsPreservingDuplicates(list)
            } else {
                normalizeCredentialPairs(list)
            }
        }.getOrDefault(emptyList())
    }

    fun encryptCredentialPairs(
        pairs: List<VaultCredentialPair>,
        preserveDuplicates: Boolean = false
    ): Result<Pair<String, String>> {
        val clean = if (preserveDuplicates) {
            cleanCredentialPairsPreservingDuplicates(pairs)
        } else {
            normalizeCredentialPairs(pairs)
        }
        val primaryPlain = clean.firstOrNull()?.password.orEmpty()
        val primaryEncrypted = VaultCrypto.encryptLocal(primaryPlain).getOrElse {
            return Result.failure(it)
        }
        val multiEncrypted = if (clean.isEmpty()) {
            ""
        } else {
            val plainJson = encodeCredentialPairsPlainJson(clean, preserveDuplicates = preserveDuplicates)
            VaultCrypto.encryptLocal(plainJson).getOrElse {
                return Result.failure(it)
            }
        }
        return Result.success(primaryEncrypted to multiEncrypted)
    }

    fun decryptCredentialPairs(entry: VaultEntryEntity): Result<List<VaultCredentialPair>> {
        if (entry.encryptedCredentialsJson.isNotBlank()) {
            val decryptedJson = VaultCrypto.decryptLocal(entry.encryptedCredentialsJson).getOrElse {
                return Result.failure(it)
            }
            val parsed = decodeCredentialPairsPlainJson(decryptedJson)
            if (parsed.isNotEmpty()) {
                return Result.success(parsed)
            }
        }
        val legacyPass = VaultCrypto.decryptLocal(entry.encryptedPassword).getOrElse {
            return Result.failure(it)
        }
        val pairs = if (entry.username.isNotBlank() || legacyPass.isNotEmpty()) {
            listOf(VaultCredentialPair(username = entry.username, password = legacyPass))
        } else {
            emptyList()
        }
        return Result.success(pairs)
    }

    fun mergeNotes(notesList: List<String>): String {
        val seenLines = LinkedHashSet<String>()
        val resultLines = mutableListOf<String>()
        for (block in notesList) {
            val normalizedBlock = block.replace("\r\n", "\n").trim()
            if (normalizedBlock.isEmpty()) continue
            val lines = normalizedBlock.split('\n')
            for (line in lines) {
                val cleanLine = line.trimEnd()
                val key = cleanLine.trim()
                if (key.isEmpty()) continue
                if (seenLines.add(key)) {
                    resultLines.add(cleanLine)
                }
            }
        }
        return resultLines.joinToString("\n")
    }
}

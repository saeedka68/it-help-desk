package com.example.data

import com.example.data.local.CommandCategoryEntity
import com.example.data.local.CommandItemEntity
import com.example.data.local.DirectoryContactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteFollowUpCodec
import com.example.data.local.VaultEntryCodec
import com.example.data.local.VaultEntryEntity
import java.util.Locale

enum class GlobalSearchGroupType(val labelFa: String) {
    COMMAND("دستورات"),
    NOTE("یادداشت‌ها"),
    CONTACT("ارتباط با پشتیبان‌ها"),
    VAULT("Password Manager")
}

data class GlobalSearchCommandHit(
    val command: CommandItemEntity,
    val categoryTitle: String,
    val matchSnippet: String
)

data class GlobalSearchNoteHit(
    val note: NoteEntity,
    val matchSnippet: String
)

data class GlobalSearchContactHit(
    val contact: DirectoryContactEntity,
    val matchSnippet: String
)

data class GlobalSearchVaultHit(
    val entry: VaultEntryEntity,
    val ipsLabel: String,
    val usernamesLabel: String
)

data class GlobalSearchResults(
    val normalizedQuery: String = "",
    val commands: List<GlobalSearchCommandHit> = emptyList(),
    val notes: List<GlobalSearchNoteHit> = emptyList(),
    val contacts: List<GlobalSearchContactHit> = emptyList(),
    val vaultEntries: List<GlobalSearchVaultHit> = emptyList(),
    val vaultLockedExcluded: Boolean = false
) {
    val totalCount: Int
        get() = commands.size + notes.size + contacts.size + vaultEntries.size

    val isEmpty: Boolean
        get() = totalCount == 0
}

/**
 * Pure, off-main-thread-safe search engine across Commands, Notes, Contacts, and (when unlocked) Vault metadata.
 * Never reads, indexes, or returns encrypted passwords or decrypted secrets.
 */
object GlobalSearchEngine {

    /**
     * Normalizes Persian, Arabic, and English text for unified search:
     * - Arabic letters (ي/ى/ے -> ی, ك -> ک, ة/ۀ -> ه, أ/إ/ٱ/آ -> ا, ؤ -> و)
     * - Strips Arabic diacritics / Tashkeel and tatweel
     * - Strips ZWNJ (\u200C) & directional marks
     * - Maps Persian (۰-۹) and Arabic-Indic (٠-٩) digits to ASCII (0-9)
     * - Lowercases Latin letters and collapses whitespace
     */
    fun normalizeForSearch(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                '\u064A', '\u0649', '\u06D2', '\u06CC' -> sb.append('\u06CC') // ي ى ے ی -> ی
                '\u0643', '\u06A9' -> sb.append('\u06A9') // ك ک -> ک
                '\u0629', '\u06C0', '\u0647' -> sb.append('\u0647') // ة ۀ ه -> ه
                '\u0623', '\u0625', '\u0671', '\u0622', '\u0627' -> sb.append('\u0627') // أ إ ٱ آ ا -> ا
                '\u0624', '\u0648' -> sb.append('\u0648') // ؤ و -> و
                '\u200C', '\u200D', '\u200E', '\u200F', '\uFEFF', '\u0640' -> Unit // strip ZWNJ, tatweel, bidi marks
                in '\u064B'..'\u065F', '\u0670' -> Unit // strip diacritics / Tashkeel
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun tokenizeQuery(rawQuery: String): List<String> {
        val normalized = normalizeForSearch(rawQuery)
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(' ').filter { it.isNotEmpty() }
    }

    fun matchesAllTokens(tokens: List<String>, vararg fields: String?): Boolean {
        if (tokens.isEmpty()) return true
        val combined = buildString {
            for (field in fields) {
                if (!field.isNullOrBlank()) {
                    append(normalizeForSearch(field)).append(' ')
                }
            }
        }
        if (combined.isBlank()) return false
        return tokens.all { token -> combined.contains(token) }
    }

    fun search(
        rawQuery: String,
        categories: List<CommandCategoryEntity>,
        commands: List<CommandItemEntity>,
        notes: List<NoteEntity>,
        contacts: List<DirectoryContactEntity>,
        vaultEntries: List<VaultEntryEntity>,
        isVaultUnlocked: Boolean,
        maxPerGroup: Int = 40
    ): GlobalSearchResults {
        val tokens = tokenizeQuery(rawQuery)
        val normalizedQuery = tokens.joinToString(" ")
        if (tokens.isEmpty()) {
            return GlobalSearchResults(
                normalizedQuery = "",
                vaultLockedExcluded = !isVaultUnlocked && vaultEntries.isNotEmpty()
            )
        }

        val categoryById = categories.associateBy { it.id }

        val commandHits = commands.asSequence()
            .mapNotNull { cmd ->
                val cat = categoryById[cmd.categoryId]
                val matched = matchesAllTokens(
                    tokens,
                    cmd.titleFa,
                    cmd.command,
                    cmd.descriptionFa,
                    cmd.notesFa,
                    cmd.shellType,
                    cat?.titleFa,
                    cat?.subtitleFa
                )
                if (!matched) {
                    null
                } else {
                    GlobalSearchCommandHit(
                        command = cmd,
                        categoryTitle = cat?.titleFa.orEmpty(),
                        matchSnippet = cmd.command.lineSequence().firstOrNull().orEmpty().take(90)
                    )
                }
            }
            .take(maxPerGroup)
            .toList()

        val noteHits = notes.asSequence()
            .mapNotNull { note ->
                val followUpTexts = NoteFollowUpCodec.decode(note.followUpsJson)
                    .joinToString(" ") { "${it.status} ${it.summary} ${it.dateLabelFa}" }
                val linkedCat = note.linkedCategoryId?.let { categoryById[it]?.titleFa }
                    ?: note.linkedCategoryTitleSnapshot
                val matched = matchesAllTokens(
                    tokens,
                    note.title,
                    note.content,
                    note.tag,
                    linkedCat,
                    note.linkedCommandTitleSnapshot,
                    followUpTexts
                )
                if (!matched) {
                    null
                } else {
                    val snippet = note.content.lineSequence()
                        .firstOrNull { it.isNotBlank() }
                        .orEmpty()
                        .take(90)
                    GlobalSearchNoteHit(
                        note = note,
                        matchSnippet = snippet
                    )
                }
            }
            .take(maxPerGroup)
            .toList()

        val contactHits = contacts.asSequence()
            .filter { contact ->
                matchesAllTokens(
                    tokens,
                    contact.name,
                    contact.roleOrCompany,
                    contact.phone,
                    contact.extensionOrEmail,
                    contact.tag,
                    contact.notes
                )
            }
            .map { contact ->
                val snippet = listOf(contact.roleOrCompany, contact.phone, contact.extensionOrEmail)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                GlobalSearchContactHit(
                    contact = contact,
                    matchSnippet = snippet
                )
            }
            .take(maxPerGroup)
            .toList()

        // STRICT SECURITY GATE:
        // Vault entries are ONLY searched in memory when unlocked, and ONLY against non-secret metadata
        // (title, category, IPs/hosts, usernames). Passwords and encrypted fields are NEVER searched or returned.
        val vaultHits = if (!isVaultUnlocked) {
            emptyList()
        } else {
            vaultEntries.asSequence()
                .mapNotNull { entry ->
                    val ips = VaultEntryCodec.extractIps(entry)
                    val usernames = VaultEntryCodec.extractCredentialMetas(entry)
                        .map { it.username.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                    val matched = matchesAllTokens(
                        tokens,
                        entry.title,
                        entry.category,
                        ips.joinToString(" "),
                        usernames.joinToString(" ")
                    )
                    if (!matched) {
                        null
                    } else {
                        GlobalSearchVaultHit(
                            entry = entry,
                            ipsLabel = ips.joinToString("، "),
                            usernamesLabel = usernames.joinToString("، ")
                        )
                    }
                }
                .take(maxPerGroup)
                .toList()
        }

        return GlobalSearchResults(
            normalizedQuery = normalizedQuery,
            commands = commandHits,
            notes = noteHits,
            contacts = contactHits,
            vaultEntries = vaultHits,
            vaultLockedExcluded = !isVaultUnlocked && vaultEntries.isNotEmpty()
        )
    }
}

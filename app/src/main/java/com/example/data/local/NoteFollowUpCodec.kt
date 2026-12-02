package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object NoteFollowUpStatus {
    const val FOLLOWED_UP = "پیگیری شد"
    const val WAITING_RESPONSE = "در انتظار پاسخ"
    const val NEEDS_FOLLOW_UP = "نیاز به اقدام مجدد"
    const val RESOLVED = "حل‌وفصل شد"

    val presets: List<String> = listOf(
        FOLLOWED_UP,
        WAITING_RESPONSE,
        NEEDS_FOLLOW_UP,
        RESOLVED
    )
}

data class NoteFollowUp(
    val id: String,
    val createdAtMillis: Long,
    val dateLabelFa: String,
    val summary: String,
    val status: String = ""
)

object NoteFollowUpCodec {

    fun createNewFollowUp(
        summary: String,
        status: String = NoteFollowUpStatus.FOLLOWED_UP,
        dateLabelFa: String = "",
        createdAtMillis: Long = System.currentTimeMillis()
    ): NoteFollowUp {
        val cleanSummary = summary.trim()
        val cleanStatus = status.trim()
        val resolvedDateLabel = dateLabelFa.trim().ifBlank {
            PersianCalendarUtils.toPersianDigits(
                PersianCalendarUtils.formatJalaliDateTimeNumeric(createdAtMillis)
            )
        }
        return NoteFollowUp(
            id = "fu_${UUID.randomUUID().toString().take(8)}",
            createdAtMillis = createdAtMillis,
            dateLabelFa = resolvedDateLabel,
            summary = cleanSummary,
            status = cleanStatus
        )
    }

    fun normalizeList(items: List<NoteFollowUp>): List<NoteFollowUp> {
        val seenIds = HashSet<String>()
        return items
            .mapNotNull { item ->
                val cleanSummary = item.summary.trim()
                if (cleanSummary.isEmpty()) return@mapNotNull null
                val cleanId = item.id.trim().ifBlank {
                    "fu_${UUID.randomUUID().toString().take(8)}"
                }
                if (!seenIds.add(cleanId)) return@mapNotNull null
                val cleanTs = if (item.createdAtMillis > 0L) item.createdAtMillis else System.currentTimeMillis()
                val cleanDateLabel = item.dateLabelFa.trim().ifBlank {
                    PersianCalendarUtils.toPersianDigits(
                        PersianCalendarUtils.formatJalaliDateTimeNumeric(cleanTs)
                    )
                }
                NoteFollowUp(
                    id = cleanId,
                    createdAtMillis = cleanTs,
                    dateLabelFa = cleanDateLabel,
                    summary = cleanSummary,
                    status = item.status.trim()
                )
            }
            .sortedByDescending { it.createdAtMillis }
    }

    fun encode(items: List<NoteFollowUp>): String {
        val clean = normalizeList(items)
        if (clean.isEmpty()) return "[]"
        val array = JSONArray()
        clean.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("createdAtMillis", item.createdAtMillis)
                    put("dateLabelFa", item.dateLabelFa)
                    put("summary", item.summary)
                    put("status", item.status)
                }
            )
        }
        return array.toString()
    }

    fun decode(rawJson: String?): List<NoteFollowUp> {
        val trimmed = rawJson?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        return runCatching {
            val array = JSONArray(trimmed)
            val parsed = ArrayList<NoteFollowUp>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val summary = obj.optString("summary", "").trim()
                if (summary.isEmpty()) continue
                val ts = obj.optLong("createdAtMillis", 0L).let {
                    if (it > 0L) it else System.currentTimeMillis()
                }
                val dateLabel = obj.optString("dateLabelFa", "").trim().ifBlank {
                    PersianCalendarUtils.toPersianDigits(
                        PersianCalendarUtils.formatJalaliDateTimeNumeric(ts)
                    )
                }
                val id = obj.optString("id", "").trim().ifBlank {
                    "fu_${i}_$ts"
                }
                parsed.add(
                    NoteFollowUp(
                        id = id,
                        createdAtMillis = ts,
                        dateLabelFa = dateLabel,
                        summary = summary,
                        status = obj.optString("status", "").trim()
                    )
                )
            }
            normalizeList(parsed)
        }.getOrDefault(emptyList())
    }

    fun count(rawJson: String?): Int = decode(rawJson).size

    fun latest(rawJson: String?): NoteFollowUp? = decode(rawJson).firstOrNull()

    fun areEquivalent(firstJson: String?, secondJson: String?): Boolean {
        return decode(firstJson) == decode(secondJson)
    }
}

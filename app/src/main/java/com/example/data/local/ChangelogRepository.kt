package com.example.data.local

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class AppChangelogEntryDto(
    val versionCode: Int,
    val versionName: String,
    val releaseDateFa: String = "",
    val headlineFa: String = "",
    val features: List<String> = emptyList(),
    val improvements: List<String> = emptyList(),
    val fixes: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AppChangelogBundleDto(
    val versions: List<AppChangelogEntryDto> = emptyList()
)

object ChangelogRepository {
    private const val ASSET_CHANGELOG_FILE = "changelog.json"

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun shouldShowWhatsNew(lastSeenVersionCode: Int, currentVersionCode: Int): Boolean {
        return currentVersionCode > 0 && lastSeenVersionCode < currentVersionCode
    }

    fun loadChangelogEntries(
        context: Context,
        remoteFallbackNote: String = ""
    ): List<AppChangelogEntryDto> {
        val parsed = runCatching {
            context.assets.open(ASSET_CHANGELOG_FILE).bufferedReader(Charsets.UTF_8).use { reader ->
                parseChangelogJson(reader.readText())
            }
        }.getOrNull()

        val baseList = if (!parsed.isNullOrEmpty()) {
            parsed
        } else {
            defaultFallbackEntries(remoteFallbackNote)
        }

        return baseList
            .distinctBy { it.versionCode to it.versionName }
            .sortedWith(
                compareByDescending<AppChangelogEntryDto> { it.versionCode }
                    .thenByDescending { it.versionName }
            )
    }

    fun parseChangelogJson(rawJson: String): List<AppChangelogEntryDto>? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val adapter = moshi.adapter(AppChangelogBundleDto::class.java)
            val bundle = adapter.fromJson(rawJson)
            bundle?.versions
                ?.filter { it.versionCode > 0 && it.versionName.isNotBlank() }
                ?.takeIf { it.isNotEmpty() }
                ?.sortedByDescending { it.versionCode }
        }.getOrNull()
    }

    fun resolveEntryForVersion(
        entries: List<AppChangelogEntryDto>,
        versionCode: Int,
        versionName: String,
        remoteFallbackNote: String = ""
    ): AppChangelogEntryDto {
        val exact = entries.firstOrNull { it.versionCode == versionCode }
            ?: entries.firstOrNull { it.versionName.equals(versionName, ignoreCase = true) }
        if (exact != null) return exact

        val cleanNote = remoteFallbackNote.trim()
        val latest = entries.firstOrNull()
        return AppChangelogEntryDto(
            versionCode = versionCode,
            versionName = versionName,
            releaseDateFa = latest?.releaseDateFa.orEmpty(),
            headlineFa = "به‌روزرسانی جدید برنامه (نسخه $versionName)",
            features = buildList {
                if (cleanNote.isNotBlank()) {
                    add(cleanNote)
                } else {
                    add("این نسخه با قابلیت‌های جدید، بهبود سرعت و ارتقای پایداری آماده استفاده است.")
                }
            },
            improvements = latest?.improvements?.take(2).orEmpty(),
            fixes = latest?.fixes?.take(2).orEmpty()
        )
    }

    fun defaultFallbackEntries(remoteFallbackNote: String = ""): List<AppChangelogEntryDto> {
        val cleanRemote = remoteFallbackNote.trim()
        return listOf(
            AppChangelogEntryDto(
                versionCode = 2,
                versionName = "1.0",
                releaseDateFa = "۱۴۰۴/۰۹/۰۱",
                headlineFa = "بخش توپولوژی شبکه، قراردادهای شمسی و تغییرات نسخه‌ها",
                features = buildList {
                    if (cleanRemote.isNotBlank()) add(cleanRemote)
                    add("افزودن بخش «توپولوژی شبکه» با نگهداری آفلاین تصاویر و اسناد PDF و زوم چندلمسی")
                    add("افزودن بخش «قراردادها و تمدیدها» با تقویم شمسی و هشدار سررسید")
                    add("افزودن بخش «تغییرات نسخه‌ها» و نمایش خلاصه تازه‌ها پس از آپدیت")
                },
                improvements = listOf(
                    "پیش‌نویس خودکار (Auto-Draft) و هشدار خروج برای جلوگیری از از بین رفتن متن‌ها",
                    "خوانایی بهینه در هر دو حالت Light Mode و Dark Mode"
                ),
                fixes = listOf(
                    "مدیریت امن حافظه در نمایشگر PDF و پایداری بیشتر فرم‌ها"
                )
            ),
            AppChangelogEntryDto(
                versionCode = 1,
                versionName = "0.9",
                releaseDateFa = "۱۴۰۴/۰۸/۰۱",
                headlineFa = "نسخه پایه جعبه ابزار دستورات، شبکه و امنیت",
                features = listOf(
                    "کاتالوگ دستورات شبکه و سیستم با پارامترساز سریع و دفترچه یادداشت فنی",
                    "ابزارهای IP Tools، SSH/RDP و خزانه امن حساب‌ها"
                ),
                improvements = listOf(
                    "همگام‌سازی GitHub و پشتیبان‌گیری JSON"
                ),
                fixes = listOf(
                    "پایداری ناوبری و رمزنگاری امن با Android Keystore"
                )
            )
        )
    }
}

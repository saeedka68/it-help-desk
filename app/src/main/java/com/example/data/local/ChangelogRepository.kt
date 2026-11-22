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
        return AppChangelogEntryDto(
            versionCode = versionCode,
            versionName = versionName,
            releaseDateFa = "",
            headlineFa = "تغییرات نسخه جدید $versionName",
            features = buildList {
                if (cleanNote.isNotBlank()) {
                    add(cleanNote)
                } else {
                    add("این نسخه با قابلیت‌های جدید، بهبود سرعت و ارتقای پایداری آماده استفاده است.")
                }
            },
            improvements = emptyList(),
            fixes = emptyList()
        )
    }

    fun defaultFallbackEntries(remoteFallbackNote: String = ""): List<AppChangelogEntryDto> {
        val cleanRemote = remoteFallbackNote.trim()
        return listOf(
            AppChangelogEntryDto(
                versionCode = 2,
                versionName = "1.0",
                releaseDateFa = "۱۴۰۴/۰۹/۰۱",
                headlineFa = "اسکنر پورت TCP، چک‌لیست‌های عملیاتی، مخاطبین، بکاپ کامل و زوم پیشرفته توپولوژی",
                features = buildList {
                    if (cleanRemote.isNotBlank()) add(cleanRemote)
                    add("بزرگ‌نمایی واقعی تا ۱۵ برابر و رندر باکیفیت نواحی تصویر و PDF در نمایشگر تمام‌صفحه «توپولوژی شبکه» همراه با دکمه‌های کنترل زوم")
                    add("افزودن ابزار «اسکن سریع پورت TCP» در بخش ابزارهای IP با قابلیت لغو آنی، پورت‌های سفارشی و کپی تک‌ضرب نتایج")
                    add("افزودن بخش «چک‌لیست‌ها و رانبوک‌های عملیاتی» با پیشرفت زنده، ذخیره خودکار در دیتابیس و دکمه «بازنشانی مراحل»")
                    add("افزودن «دفترچه مخاطبین و ارجاع اضطراری» همراه با جستجو، فیلتر برچسب و تماس یا کپی تک‌ضرب")
                    add("افزودن «پشتیبان‌گیری و بازیابی کامل محلی (ZIP)» برای تمام جداول برنامه و فایل‌های توپولوژی")
                    add("افزودن بخش «قراردادها و تمدیدها» با تقویم شمسی کامل و بخش «تغییرات نسخه‌ها» با نمایش خلاصه تازه‌های نسخه جدید")
                },
                improvements = listOf(
                    "دسترسی مستقیم به «کاتالوگ جامع» و لینک ارتباطی تلگرام توسعه‌دهنده در بخش «درباره نرم افزار»",
                    "ذخیره خودکار پیش‌نویس (Auto-Draft)، دکمه تیک سبز ثبت سریع و کنتراست بهینه در Light و Dark Mode"
                ),
                fixes = listOf(
                    "حذف افت کیفیت و تاری در بزرگ‌نمایی نقشه‌های توپولوژی و محدودسازی دقیق جابه‌جایی تا لبه‌های تصویر",
                    "مدیریت ایمن حافظه برای فایل‌های تصویری و PDF حجیم و جلوگیری از کرش در لینک‌های خارجی و فایل‌های بکاپ"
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

package com.example.data.local

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.InputStream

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
        return loadChangelogEntries(
            openAsset = { context.assets.open(ASSET_CHANGELOG_FILE) },
            remoteFallbackNote = remoteFallbackNote
        )
    }

    fun loadChangelogEntries(
        openAsset: () -> InputStream,
        remoteFallbackNote: String = ""
    ): List<AppChangelogEntryDto> {
        val parsed = runCatching {
            openAsset().bufferedReader(Charsets.UTF_8).use { reader ->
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
                ?.mapNotNull { item ->
                    val cleanName = item.versionName.trim()
                    if (item.versionCode <= 0 || cleanName.isBlank()) {
                        null
                    } else {
                        item.copy(
                            versionName = cleanName,
                            releaseDateFa = item.releaseDateFa.trim(),
                            headlineFa = item.headlineFa.trim(),
                            features = item.features.map { it.trim() }.filter { it.isNotBlank() },
                            improvements = item.improvements.map { it.trim() }.filter { it.isNotBlank() },
                            fixes = item.fixes.map { it.trim() }.filter { it.isNotBlank() }
                        )
                    }
                }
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
                releaseDateFa = "۱۴۰۵/۰۹/۰۸",
                headlineFa = "یادآور و انجام‌شده یادداشت‌ها، خزانه چند IP و چند حساب، تشخیص تکراری و خودکارسازی تغییرات نسخه‌ها",
                features = buildList {
                    if (cleanRemote.isNotBlank()) add(cleanRemote)
                    add("افزودن یادآور زمان‌بندی‌شده با تقویم شمسی و نوتیفیکیشن محلی در دفترچه یادداشت")
                    add("افزودن وضعیت «انجام شده» با تاریخ شمسی قابل ویرایش و خط‌خوردن خودکار متن در کارت‌های یادداشت")
                    add("پشتیبانی از چند IP و چند ردیف هم‌زمان یوزر و پسورد در خزانه حساب‌ها همراه با ورود مستقیم متن JSON و تشخیص موارد تکراری")
                    add("بخش «توپولوژی شبکه» با زوم واقعی تا ۱۵ برابر، ابزار «اسکن سریع پورت TCP»، چک‌لیست‌های عملیاتی، دفترچه مخاطبین، قراردادها و بکاپ کامل ZIP")
                    add("خودکارسازی بخش «تغییرات نسخه‌ها» با خواندن نسخه فعلی از BuildConfig و فایل تولیدشده changelog.json")
                },
                improvements = listOf(
                    "اعمال لوگوی اختصاصی Soft-3D جدید در آیکون برنامه، صفحه ورود و هدر بخش‌ها",
                    "ذخیره خودکار پیش‌نویس (Auto-Draft)، دکمه دسترسی سریع «کاتالوگ جامع» و بهینه‌سازی کنتراست در Light و Dark Mode"
                ),
                fixes = listOf(
                    "حذف افت کیفیت و تاری در بزرگ‌نمایی نقشه‌های توپولوژی و مدیریت ایمن حافظه برای فایل‌های تصویری و PDF حجیم",
                    "بارگذاری ایمن فهرست تغییرات با بازگشت خودکار به لیست پیش‌فرض در صورت نبود یا خرابی فایل JSON"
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

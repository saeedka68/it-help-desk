package com.example.data.local

import android.content.Context
import com.example.BuildConfig
import com.example.data.OnlineUpdateResult
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.json.JSONArray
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
    private val COMMIT_HASH_REGEX = Regex("^[0-9a-fA-F]{6,40}$")

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun shouldShowWhatsNew(lastSeenVersionCode: Int, currentVersionCode: Int): Boolean {
        return currentVersionCode > 0 && lastSeenVersionCode < currentVersionCode
    }

    fun versionSignature(versionCode: Int, versionName: String): String {
        val cleanName = versionName.trim()
        return if (cleanName.isNotEmpty()) "$versionCode:$cleanName" else versionCode.toString()
    }

    fun isCommitHashOnly(rawVersion: String): Boolean {
        val clean = rawVersion.trim()
        return clean.isNotEmpty() && !clean.contains('.') && COMMIT_HASH_REGEX.matches(clean)
    }

    fun compareDottedVersions(v1: String, v2: String): Int {
        val clean1 = v1.trim().removePrefix("v").removePrefix("V").trim()
        val clean2 = v2.trim().removePrefix("v").removePrefix("V").trim()
        if (clean1.equals(clean2, ignoreCase = true)) return 0
        if (isCommitHashOnly(clean1) || isCommitHashOnly(clean2)) return 0

        val p1 = clean1.split('.').mapNotNull { seg ->
            val digits = seg.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
        val p2 = clean2.split('.').mapNotNull { seg ->
            val digits = seg.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
        if (p1.isEmpty() || p2.isEmpty()) {
            return clean1.compareTo(clean2, ignoreCase = true)
        }
        val maxLen = maxOf(p1.size, p2.size)
        for (i in 0 until maxLen) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    fun isVersionNewer(
        incomingVersionCode: Int,
        incomingVersionName: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        if (incomingVersionCode > currentVersionCode && currentVersionCode >= 0) return true
        if (incomingVersionCode < currentVersionCode) return false
        val cleanIncoming = incomingVersionName.trim()
        val cleanCurrent = currentVersionName.trim()
        if (cleanIncoming.isEmpty() || isCommitHashOnly(cleanIncoming)) return false
        if (cleanCurrent.isEmpty() || isCommitHashOnly(cleanCurrent)) return false
        return compareDottedVersions(cleanIncoming, cleanCurrent) > 0
    }

    fun shouldShowChangelogPrompt(
        lastSeenVersionCode: Int,
        lastSeenChangelogVersion: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        if (currentVersionCode <= 0) return false
        val cleanCurrentName = currentVersionName.trim()
        if (cleanCurrentName.isEmpty() || isCommitHashOnly(cleanCurrentName)) return false

        val currentSig = versionSignature(currentVersionCode, cleanCurrentName)
        val cleanSeenSig = lastSeenChangelogVersion.trim()
        if (cleanSeenSig == currentSig) return false

        if (lastSeenVersionCode < currentVersionCode) return true
        if (lastSeenVersionCode == currentVersionCode && cleanSeenSig.contains(':')) {
            val seenName = cleanSeenSig.substringAfter(':', "").trim()
            if (seenName.isNotEmpty() && !isCommitHashOnly(seenName)) {
                return compareDottedVersions(cleanCurrentName, seenName) > 0
            }
        }
        return false
    }

    fun filterLaunchUpdatePrompt(
        result: OnlineUpdateResult.UpdateAvailable,
        settings: AppSettings,
        currentAppVersionCode: Int = BuildConfig.VERSION_CODE
    ): OnlineUpdateResult.UpdateAvailable? {
        val remoteAppCode = result.manifest.latestAppVersionCode
        val hasApkUrl = !result.manifest.apkDownloadUrl.isNullOrBlank()
        val showAppBinaryUpdate = result.hasNewAppBinary &&
            hasApkUrl &&
            remoteAppCode > currentAppVersionCode &&
            remoteAppCode > settings.lastDismissedAppVersionCode

        val updateKey = result.versionKey()
        val alreadyDismissedKey = settings.lastDismissedUpdateVersion == updateKey
        val showCatalogUpdate = result.hasNewCatalog && !alreadyDismissedKey

        if (!showAppBinaryUpdate && !showCatalogUpdate) {
            return null
        }
        return result.copy(
            hasNewAppBinary = showAppBinaryUpdate,
            hasNewCatalog = result.hasNewCatalog && (showCatalogUpdate || showAppBinaryUpdate)
        )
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
            .sortedWith { a, b ->
                val codeCmp = b.versionCode.compareTo(a.versionCode)
                if (codeCmp != 0) codeCmp else compareDottedVersions(b.versionName, a.versionName)
            }
    }

    fun parseChangelogJson(rawJson: String): List<AppChangelogEntryDto>? {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("[")) {
            return runCatching {
                val arr = JSONArray(trimmed)
                val list = mutableListOf<AppChangelogEntryDto>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawVer = obj.optString("version").trim()
                    val code = obj.optInt("versionCode", 0)
                    val verName = obj.optString("versionName").trim().ifBlank {
                        if (rawVer.isBlank() || isCommitHashOnly(rawVer)) "" else rawVer
                    }
                    if (code <= 0 || verName.isBlank() || isCommitHashOnly(verName)) continue
                    val dateFa = obj.optString("releaseDateFa").trim()
                    val headline = obj.optString("headlineFa").trim().ifBlank {
                        obj.optString("title").trim()
                    }
                    val features = jsonArrayToStrings(obj.optJSONArray("features") ?: obj.optJSONArray("newFeatures"))
                    val improvements = jsonArrayToStrings(obj.optJSONArray("improvements"))
                    val fixes = jsonArrayToStrings(obj.optJSONArray("fixes") ?: obj.optJSONArray("bugFixes"))
                    list.add(
                        AppChangelogEntryDto(
                            versionCode = code,
                            versionName = verName,
                            releaseDateFa = dateFa,
                            headlineFa = headline,
                            features = features,
                            improvements = improvements,
                            fixes = fixes
                        )
                    )
                }
                list.takeIf { it.isNotEmpty() }?.sortedWith { a, b ->
                    val codeCmp = b.versionCode.compareTo(a.versionCode)
                    if (codeCmp != 0) codeCmp else compareDottedVersions(b.versionName, a.versionName)
                }
            }.getOrNull()
        }
        return runCatching {
            val adapter = moshi.adapter(AppChangelogBundleDto::class.java)
            val bundle = adapter.fromJson(trimmed)
            bundle?.versions
                ?.mapNotNull { item ->
                    val cleanName = item.versionName.trim()
                    if (item.versionCode <= 0 || cleanName.isBlank() || isCommitHashOnly(cleanName)) {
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
                ?.sortedWith { a, b ->
                    val codeCmp = b.versionCode.compareTo(a.versionCode)
                    if (codeCmp != 0) codeCmp else compareDottedVersions(b.versionName, a.versionName)
                }
        }.getOrNull()
    }

    private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) add(item)
            }
        }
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

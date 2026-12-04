package com.example.widget

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.PersianCalendarUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class ITToolkitWidgetSnapshot(
    val commandsCount: Int = 0,
    val notesCount: Int = 0,
    val pinnedNotesCount: Int = 0,
    val contractsCount: Int = 0,
    val contactsCount: Int = 0,
    val checklistsCount: Int = 0,
    val todayJalaliFa: String = "",
    val syncBackupStatusFa: String = "آماده همگام‌سازی و بکاپ"
)

object ITToolkitWidgetData {
    const val EXTRA_WIDGET_ROUTE = "widget_target_route"

    const val ROUTE_HUB = "hub"
    const val ROUTE_MENU = "menu"
    const val ROUTE_NOTES = "notes"
    const val ROUTE_CONTACTS = "contacts"
    const val ROUTE_CONTRACTS = "contracts"
    const val ROUTE_CHECKLISTS = "checklists"

    /**
     * Explicit allowlist of non-sensitive routes accessible directly from the Home screen widget.
     * "vault" (Password Manager) is intentionally excluded so passwords are never exposed or
     * opened directly without in-app biometric/lock verification.
     */
    val ALLOWED_SHORTCUT_ROUTES: Set<String> = setOf(
        ROUTE_HUB,
        ROUTE_MENU,
        ROUTE_NOTES,
        ROUTE_CONTACTS,
        ROUTE_CONTRACTS,
        ROUTE_CHECKLISTS
    )

    fun sanitizeShortcutRoute(rawRoute: String?): String? {
        val candidate = rawRoute?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return candidate.takeIf { it in ALLOWED_SHORTCUT_ROUTES }
    }

    fun formatFaCount(count: Int): String =
        PersianCalendarUtils.toPersianDigits(count.coerceAtLeast(0).toString())

    fun formatSyncBackupStatusFa(
        settings: AppSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val latestSyncAt = maxOf(settings.lastSelectiveSyncAt, settings.lastAutoGitHubSyncAt)
        val latestBackupAt = maxOf(settings.lastLocalBackupAt, settings.lastAutoLocalBackupAt)
        return when {
            latestSyncAt > 0L && latestBackupAt > 0L -> {
                val latestOverall = maxOf(latestSyncAt, latestBackupAt)
                "همگام‌سازی و بکاپ: ${formatRelativeRecencyFa(latestOverall, nowMillis)}"
            }
            latestSyncAt > 0L ->
                "همگام‌سازی GitHub: ${formatRelativeRecencyFa(latestSyncAt, nowMillis)}"
            latestBackupAt > 0L ->
                "بکاپ محلی: ${formatRelativeRecencyFa(latestBackupAt, nowMillis)}"
            settings.hasPendingSelectiveSyncChanges ->
                "تغییرات در انتظار همگام‌سازی"
            else ->
                "آماده همگام‌سازی و بکاپ"
        }
    }

    fun formatRelativeRecencyFa(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (timestampMillis <= 0L) return "نامشخص"
        val diffMillis = (nowMillis - timestampMillis).coerceAtLeast(0L)
        val oneHour = 60L * 60L * 1000L
        val oneDay = 24L * oneHour
        val sevenDays = 7L * oneDay
        return when {
            diffMillis < oneHour -> "لحظاتی پیش"
            diffMillis < oneDay -> "امروز"
            diffMillis < sevenDays -> {
                val days = (diffMillis / oneDay).coerceAtLeast(1L)
                "${PersianCalendarUtils.toPersianDigits(days.toString())} روز پیش"
            }
            else -> PersianCalendarUtils.toPersianDigits(
                PersianCalendarUtils.formatJalaliNumeric(timestampMillis)
            )
        }
    }

    suspend fun loadSnapshot(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): ITToolkitWidgetSnapshot = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val todayInfo = PersianCalendarUtils.getTodayDateBadgeInfo(nowMillis)
        val todayText = "${todayInfo.weekdayFa} ${todayInfo.jalaliDateFa}"

        val dao = AppDatabase.getInstance(appContext).commandDao()
        val commandsCount = runCatching { dao.getCommandCount() }.getOrDefault(0)
        val notes = runCatching { dao.getAllNotesOnce() }.getOrDefault(emptyList())
        val contractsCount = runCatching { dao.getAllContractsOnce().size }.getOrDefault(0)
        val contactsCount = runCatching { dao.getAllDirectoryContactsOnce().size }.getOrDefault(0)
        val checklistsCount = runCatching { dao.getAllChecklistsOnce().size }.getOrDefault(0)

        val settings = runCatching { AppPreferences(appContext).settingsFlow.first() }
            .getOrDefault(AppSettings())

        ITToolkitWidgetSnapshot(
            commandsCount = commandsCount,
            notesCount = notes.size,
            pinnedNotesCount = notes.count { it.isPinned },
            contractsCount = contractsCount,
            contactsCount = contactsCount,
            checklistsCount = checklistsCount,
            todayJalaliFa = todayText,
            syncBackupStatusFa = formatSyncBackupStatusFa(settings, nowMillis)
        )
    }
}

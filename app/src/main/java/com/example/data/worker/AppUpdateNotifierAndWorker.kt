package com.example.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.R
import com.example.data.CommandRepository
import com.example.data.OnlineUpdateResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.CatalogSnapshotStorage
import com.example.data.reminder.NotificationNavigationRouter
import com.example.data.reminder.NotificationRouteParser
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

object AppUpdateNotifier {
    const val CHANNEL_ID = "app_updates_channel"
    const val NOTIFICATION_ID = 4409
    const val ROUTE_MANAGE_TARGET = "manage"

    data class NotificationCopy(
        val title: String,
        val summaryText: String,
        val expandedText: String
    )

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "اعلان‌های به‌روزرسانی برنامه",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "اطلاع‌رسانی انتشار نسخه جدید برنامه و کاتالوگ دستورات"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun shouldNotifyUpdate(
        result: OnlineUpdateResult.UpdateAvailable,
        settings: AppSettings,
        forceNotify: Boolean
    ): Boolean {
        if (!result.hasNewAppBinary && !result.hasNewCatalog) return false
        if (forceNotify) return true

        val key = result.versionKey()
        val hasUnnotifiedAppBinary = result.hasNewAppBinary &&
            result.manifest.latestAppVersionCode > settings.lastNotifiedAppVersionCode
        val hasUnnotifiedKey = settings.lastNotifiedUpdateVersionKey != key
        return hasUnnotifiedAppBinary || hasUnnotifiedKey
    }

    fun buildNotificationContent(result: OnlineUpdateResult.UpdateAvailable): NotificationCopy {
        val manifest = result.manifest
        val appVerName = manifest.latestAppVersionName.trim().ifBlank { manifest.latestAppVersionCode.toString() }
        val title = when {
            result.hasNewAppBinary && result.hasNewCatalog ->
                "نسخه جدید IT Toolkit ($appVerName) و کاتالوگ منتشر شد"
            result.hasNewAppBinary ->
                "نسخه جدید IT Toolkit ($appVerName) آماده دریافت است"
            else ->
                "به‌روزرسانی جدید دستورات (${manifest.catalogVersion})"
        }
        val summary = when {
            result.hasNewAppBinary && result.hasNewCatalog ->
                "نسخه ${appVerName} (کد ${manifest.latestAppVersionCode}) و کاتالوگ ${manifest.catalogVersion} آماده دریافت است."
            result.hasNewAppBinary ->
                "کد نسخه جدید: ${manifest.latestAppVersionCode} (نسخه فعلی: ${BuildConfig.VERSION_NAME}) • برای دانلود لمس کنید"
            else ->
                "${manifest.commands.size} دستور در نسخه ${manifest.catalogVersion} آماده همگام‌سازی است."
        }
        val notes = manifest.changelogFa.trim()
        val expanded = if (notes.isNotEmpty()) "$summary\n$notes" else summary
        return NotificationCopy(
            title = title,
            summaryText = summary,
            expandedText = expanded
        )
    }

    suspend fun notifyIfUpdateAvailable(
        context: Context,
        preferences: AppPreferences,
        result: OnlineUpdateResult.UpdateAvailable,
        currentSettings: AppSettings,
        forceNotify: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext
        if (!shouldNotifyUpdate(result, currentSettings, forceNotify)) {
            return false
        }
        if (!hasNotificationPermission(appContext)) {
            return false
        }

        ensureChannel(appContext)
        val versionKey = result.versionKey()
        val requestCode = NotificationRouteParser.requestCodeForAppUpdate(versionKey)
        val pendingIntent = NotificationNavigationRouter.buildMainActivityPendingIntent(
            context = appContext,
            requestCode = requestCode,
            route = ROUTE_MANAGE_TARGET,
            itemId = versionKey,
            subSection = NotificationRouteParser.SUB_SECTION_ONLINE_UPDATE
        )
        val copy = buildNotificationContent(result)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(copy.title)
            .setContentText(copy.summaryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.expandedText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val posted = runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)

        if (posted) {
            preferences.markAppUpdateVersionNotified(
                appVersionCode = if (result.hasNewAppBinary) result.manifest.latestAppVersionCode else 0,
                updateVersionKey = versionKey
            )
        }
        return posted
    }
}

class AppUpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = executeUpdateCheckWork(
        context = applicationContext,
        attemptCount = runAttemptCount
    )

    companion object {
        internal suspend fun executeUpdateCheckWork(
            context: Context,
            attemptCount: Int = 0,
            repositoryOverride: CommandRepository? = null,
            preferencesOverride: AppPreferences? = null
        ): Result {
            val appContext = context.applicationContext
            val preferences = preferencesOverride ?: AppPreferences(appContext)
            val settings = preferences.settingsFlow.first()
            val manifestUrl = settings.remoteManifestUrl.trim()
            if (manifestUrl.isBlank()) {
                return Result.success()
            }

            val repository = repositoryOverride ?: CommandRepository(
                dao = AppDatabase.getInstance(appContext).commandDao(),
                preferences = preferences,
                snapshotStorage = CatalogSnapshotStorage(appContext)
            )

            return when (val res = repository.checkOnlineUpdate(manifestUrl, settings.catalogVersion)) {
                is OnlineUpdateResult.UpdateAvailable -> {
                    AppUpdateNotifier.notifyIfUpdateAvailable(
                        context = appContext,
                        preferences = preferences,
                        result = res,
                        currentSettings = settings,
                        forceNotify = false
                    )
                    Result.success()
                }
                is OnlineUpdateResult.UpToDate -> Result.success()
                is OnlineUpdateResult.Error -> {
                    if (attemptCount < 2) Result.retry() else Result.success()
                }
            }
        }
    }
}

object AppUpdateScheduler {
    const val PERIODIC_WORK_NAME = "app_online_update_periodic_check"

    fun ensurePeriodicScheduled(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInitialDelay(6, TimeUnit.HOURS)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

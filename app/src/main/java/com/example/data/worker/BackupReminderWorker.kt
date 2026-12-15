package com.example.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppPreferences
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class BackupReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = executeReminderWork(applicationContext)

    companion object {
        const val CHANNEL_ID = "weekly_backup_reminder_channel"
        const val NOTIFICATION_ID = 4407
        const val ROUTE_MANAGE_TARGET = "manage"

        internal suspend fun executeReminderWork(context: Context): Result {
            val preferences = AppPreferences(context)
            val settings = preferences.settingsFlow.first()
            if (!settings.weeklyBackupReminderEnabled) {
                return Result.success()
            }
            if (!hasNotificationPermission(context)) {
                return Result.success()
            }

            ensureChannel(context)

            val now = System.currentTimeMillis()
            val lastBackupAt = settings.lastLocalBackupAt
            val daysSince = if (lastBackupAt > 0L) {
                ((now - lastBackupAt) / TimeUnit.DAYS.toMillis(1)).coerceAtLeast(0L)
            } else {
                -1L
            }

            val bodyText = when {
                lastBackupAt <= 0L ->
                    "هنوز بکاپ محلی رمزنگاری‌شده تهیه نکرده‌اید. برای حفظ اطلاعات کل بخش‌ها، یک نسخه پشتیبان بگیرید."
                daysSince >= 7L ->
                    "$daysSince روز از آخرین بکاپ محلی گذشته است. پیشنهاد می‌شود نسخه پشتیبان رمزنگاری‌شده جدید بسازید."
                else ->
                    "یادآوری دوره‌ای بکاپ هفتگی: از بخش تنظیمات و همگام‌سازی یک نسخه بکاپ رمزنگاری‌شده تهیه کنید."
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(ContractReminderWorker.EXTRA_TARGET_ROUTE, ROUTE_MANAGE_TARGET)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("یادآوری هفتگی بکاپ IT Toolkit")
                .setContentText(bodyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
            return Result.success()
        }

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
                        "یادآوری هفتگی بکاپ محلی",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "یادآوری هفتگی برای تهیه فایل بکاپ رمزنگاری‌شده از داده‌های برنامه"
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}

object BackupReminderScheduler {
    const val PERIODIC_WORK_NAME = "weekly_local_backup_reminder_work"

    fun scheduleWeekly(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupReminderWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(7, TimeUnit.DAYS)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    fun cancelWeekly(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}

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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.PersianCalendarUtils
import java.util.concurrent.TimeUnit

class ContractReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val dao = AppDatabase.getInstance(applicationContext).commandDao()
        val contracts = runCatching { dao.getAllContractsOnce() }.getOrElse { return Result.retry() }
        if (contracts.isEmpty()) return Result.success()

        ensureChannel(applicationContext)
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayEpochDay = PersianCalendarUtils.currentEpochDay()

        val dueContracts = contracts.filter { contract ->
            if (!contract.autoNotify) return@filter false
            val daysLeft = PersianCalendarUtils.daysUntil(contract.endDateMillis)
            val withinReminderWindow = daysLeft <= contract.reminderDaysBefore && daysLeft >= -30
            if (!withinReminderWindow) return@filter false
            val lastNotifiedDay = prefs.getLong(prefKey(contract.id), Long.MIN_VALUE)
            lastNotifiedDay != todayEpochDay
        }

        if (dueContracts.isEmpty()) return Result.success()

        val manager = NotificationManagerCompat.from(applicationContext)
        val editor = prefs.edit()
        dueContracts.forEach { contract ->
            val daysLeft = PersianCalendarUtils.daysUntil(contract.endDateMillis)
            val endShamsi = PersianCalendarUtils.formatJalaliNumeric(contract.endDateMillis)
            val statusText = PersianCalendarUtils.formatRemainingDaysFa(daysLeft)
            val partySuffix = contract.partyOrVendor.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()

            val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_ROUTE, ROUTE_CONTRACTS_TARGET)
            }
            val requestCode = contract.id.hashCode()
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                requestCode,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("یادآوری قرارداد: ${contract.title}")
                .setContentText("$statusText • سررسید: $endShamsi$partySuffix")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("${contract.title}$partySuffix\nتاریخ اتمام: $endShamsi\nوضعیت: $statusText")
                )
                .setPriority(
                    if (daysLeft <= 7) NotificationCompat.PRIORITY_HIGH
                    else NotificationCompat.PRIORITY_DEFAULT
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            if (hasNotificationPermission(applicationContext)) {
                runCatching {
                    manager.notify(requestCode, notification)
                    editor.putLong(prefKey(contract.id), todayEpochDay)
                }
            }
        }
        editor.apply()
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "contracts_renewal_channel"
        const val EXTRA_TARGET_ROUTE = "extra_target_route"
        const val ROUTE_CONTRACTS_TARGET = "contracts"
        private const val PREFS_NAME = "contract_reminder_state"

        private fun prefKey(id: String) = "notified_day_$id"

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
                        "یادآوری قراردادها و تمدیدها",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "اعلان یادآوری سررسید و تمدید قراردادهای پشتیبانی و سرویس‌ها"
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}

object ContractNotificationScheduler {
    private const val PERIODIC_WORK_NAME = "contracts_expiration_periodic_check"
    private const val IMMEDIATE_WORK_NAME = "contracts_expiration_immediate_check"

    fun ensurePeriodicScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<ContractReminderWorker>(12, TimeUnit.HOURS)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun triggerImmediateCheck(context: Context) {
        val request = OneTimeWorkRequestBuilder<ContractReminderWorker>()
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

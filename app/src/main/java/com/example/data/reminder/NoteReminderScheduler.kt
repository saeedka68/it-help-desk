package com.example.data.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.local.CommandDao
import com.example.data.local.NoteEntity
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.PersianCalendarUtils

object NoteReminderScheduler {
    const val CHANNEL_ID = "note_reminders_channel"
    const val CHANNEL_NAME_FA = "یادآور یادداشت‌ها"
    const val CHANNEL_DESC_FA = "اعلان‌های زمان‌بندی‌شده برای یادداشت‌های فنی"

    const val ACTION_NOTE_REMINDER = "com.example.action.NOTE_REMINDER"
    const val EXTRA_NOTE_ID = "extra_note_id"
    const val EXTRA_OPEN_NOTE_ID = "extra_open_note_id"
    const val ROUTE_NOTES_TARGET = "notes"

    fun requestCodeForNote(noteId: String): Int =
        (noteId.hashCode() and 0x0FFFFFFF) or 0x20000000

    fun notificationIdForNote(noteId: String): Int =
        (noteId.hashCode() and 0x0FFFFFFF) or 0x30000000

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
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME_FA,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC_FA
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun buildAlarmPendingIntent(
        context: Context,
        noteId: String,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent? {
        val intent = Intent(context.applicationContext, NoteReminderReceiver::class.java).apply {
            action = ACTION_NOTE_REMINDER
            putExtra(EXTRA_NOTE_ID, noteId)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            requestCodeForNote(noteId),
            intent,
            flags
        )
    }

    fun syncForNote(
        context: Context,
        note: NoteEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val triggerAt = note.reminderAtMillis
        val interval = NoteRepeatInterval.normalize(note.repeatInterval)
        if ((note.isCompleted && interval == NoteRepeatInterval.NONE) ||
            !note.isReminderActive ||
            triggerAt == null ||
            triggerAt <= 0L
        ) {
            cancel(context, note.id)
            return false
        }
        val effectiveTrigger = if (triggerAt > nowMillis) {
            triggerAt
        } else {
            if (interval != NoteRepeatInterval.NONE) {
                PersianCalendarUtils.computeNextReminderOccurrence(
                    currentTriggerMillis = triggerAt,
                    repeatInterval = interval,
                    nowMillis = nowMillis
                ) ?: return false
            } else {
                return false
            }
        }
        return scheduleAtMillis(context, note.id, effectiveTrigger)
    }

    fun scheduleAtMillis(
        context: Context,
        noteId: String,
        triggerAtMillis: Long
    ): Boolean {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        val pendingIntent = buildAlarmPendingIntent(appContext, noteId) ?: return false

        ensureChannel(appContext)
        return try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    if (alarmManager.canScheduleExactAlarms()) {
                        try {
                            alarmManager.setExactAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerAtMillis,
                                pendingIntent
                            )
                        } catch (_: SecurityException) {
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerAtMillis,
                                pendingIntent
                            )
                        }
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    }
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
                else -> {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
            }
            true
        } catch (_: SecurityException) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
            }.isSuccess
        }
    }

    fun cancel(context: Context, noteId: String) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val noCreateFlags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        val existingIntent = buildAlarmPendingIntent(appContext, noteId, flags = noCreateFlags)
        if (existingIntent != null && alarmManager != null) {
            runCatching { alarmManager.cancel(existingIntent) }
            runCatching { existingIntent.cancel() }
        }
        val fallbackIntent = buildAlarmPendingIntent(appContext, noteId)
        if (fallbackIntent != null && alarmManager != null) {
            runCatching { alarmManager.cancel(fallbackIntent) }
        }
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(notificationIdForNote(noteId))
        }
    }

    suspend fun rescheduleAllActive(
        context: Context,
        dao: CommandDao,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val activeNotes = runCatching { dao.getActiveReminderNotesOnce() }.getOrElse { return 0 }
        var scheduledCount = 0
        activeNotes.forEach { note ->
            val currentTrigger = note.reminderAtMillis
            if (currentTrigger == null || currentTrigger <= 0L) {
                cancel(context, note.id)
                return@forEach
            }
            if (currentTrigger > nowMillis) {
                if (scheduleAtMillis(context, note.id, currentTrigger)) {
                    scheduledCount++
                }
            } else {
                val interval = NoteRepeatInterval.normalize(note.repeatInterval)
                if (interval != NoteRepeatInterval.NONE) {
                    val nextTrigger = PersianCalendarUtils.computeNextReminderOccurrence(
                        currentTriggerMillis = currentTrigger,
                        repeatInterval = interval,
                        nowMillis = nowMillis
                    )
                    if (nextTrigger != null) {
                        dao.updateNoteReminder(
                            noteId = note.id,
                            reminderAtMillis = nextTrigger,
                            isReminderActive = true,
                            repeatInterval = interval,
                            updatedAt = nowMillis
                        )
                        if (scheduleAtMillis(context, note.id, nextTrigger)) {
                            scheduledCount++
                        }
                    }
                } else {
                    dao.updateNoteReminder(
                        noteId = note.id,
                        reminderAtMillis = currentTrigger,
                        isReminderActive = false,
                        repeatInterval = NoteRepeatInterval.NONE,
                        updatedAt = nowMillis
                    )
                    cancel(context, note.id)
                }
            }
        }
        return scheduledCount
    }
}

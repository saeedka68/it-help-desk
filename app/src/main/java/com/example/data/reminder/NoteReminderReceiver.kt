package com.example.data.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.NoteEntity
import com.example.data.local.NoteRepeatInterval
import com.example.data.local.PersianCalendarUtils
import com.example.data.worker.ContractReminderWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NoteReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val appContext = context?.applicationContext ?: return
        val noteId = intent?.getStringExtra(NoteReminderScheduler.EXTRA_NOTE_ID)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handleReminderTrigger(appContext, noteId)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        suspend fun handleReminderTrigger(
            context: Context,
            noteId: String,
            nowMillis: Long = System.currentTimeMillis()
        ) {
            val appContext = context.applicationContext
            val dao = AppDatabase.getInstance(appContext).commandDao()
            val note = dao.getNoteById(noteId)
            if (note == null || !note.isReminderActive || note.reminderAtMillis == null) {
                NoteReminderScheduler.cancel(appContext, noteId)
                return
            }

            showReminderNotification(appContext, note)

            val interval = NoteRepeatInterval.normalize(note.repeatInterval)
            if (interval != NoteRepeatInterval.NONE) {
                val nextTrigger = PersianCalendarUtils.computeNextReminderOccurrence(
                    currentTriggerMillis = note.reminderAtMillis,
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
                    NoteReminderScheduler.scheduleAtMillis(appContext, note.id, nextTrigger)
                }
            } else {
                dao.updateNoteReminder(
                    noteId = note.id,
                    reminderAtMillis = note.reminderAtMillis,
                    isReminderActive = false,
                    repeatInterval = NoteRepeatInterval.NONE,
                    updatedAt = nowMillis
                )
            }
        }

        private fun showReminderNotification(context: Context, note: NoteEntity) {
            if (!NoteReminderScheduler.hasNotificationPermission(context)) return
            NoteReminderScheduler.ensureChannel(context)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ContractReminderWorker.EXTRA_TARGET_ROUTE, NoteReminderScheduler.ROUTE_NOTES_TARGET)
                putExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID, note.id)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NoteReminderScheduler.notificationIdForNote(note.id),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val noteTitle = note.title.trim().ifBlank { "یادداشت بدون عنوان" }
            val preview = note.content
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?.take(140)
                ?: "زمان یادآوری این یادداشت فرا رسیده است."

            val interval = NoteRepeatInterval.normalize(note.repeatInterval)
            val jalaliText = note.reminderAtMillis?.let {
                PersianCalendarUtils.formatJalaliDateTimeReadable(it)
            }.orEmpty()
            val detailLine = buildString {
                append(preview)
                if (jalaliText.isNotBlank()) {
                    append("\nزمان: ")
                    append(jalaliText)
                }
                if (interval != NoteRepeatInterval.NONE) {
                    append(" • تکرار: ")
                    append(NoteRepeatInterval.labelFa(interval))
                }
            }

            val notification = NotificationCompat.Builder(context, NoteReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("یادآور: $noteTitle")
                .setContentText(preview)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detailLine))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(
                    NoteReminderScheduler.notificationIdForNote(note.id),
                    notification
                )
            }
        }
    }
}

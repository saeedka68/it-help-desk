package com.example.data.reminder

import android.app.PendingIntent
import android.content.Intent
import com.example.MainActivity

object NotificationNavigationRouter {
    const val EXTRA_TARGET_ROUTE = "extra_target_route"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_SUB_SECTION = "extra_sub_section"

    data class NavTarget(
        val route: String,
        val itemId: String? = null,
        val subSection: String? = null
    )

    fun buildMainActivityPendingIntent(
        context: android.content.Context,
        requestCode: Int,
        route: String,
        itemId: String? = null,
        subSection: String? = null,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent {
        val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_TARGET_ROUTE, route)
            if (!itemId.isNullOrBlank()) {
                putExtra(EXTRA_ITEM_ID, itemId)
                if (route == NoteReminderScheduler.ROUTE_NOTES_TARGET) {
                    putExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID, itemId)
                }
            }
            if (!subSection.isNullOrBlank()) {
                putExtra(EXTRA_SUB_SECTION, subSection)
            }
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            requestCode,
            intent,
            flags
        )
    }

    fun parseIntent(intent: Intent?): NavTarget? {
        if (intent == null) return null
        val route = intent.getStringExtra(EXTRA_TARGET_ROUTE)?.trim().orEmpty()
        if (route.isEmpty()) return null
        val itemId = (intent.getStringExtra(EXTRA_ITEM_ID)
            ?: if (route == NoteReminderScheduler.ROUTE_NOTES_TARGET) {
                intent.getStringExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID)
            } else {
                null
            })
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val subSection = intent.getStringExtra(EXTRA_SUB_SECTION)?.trim()?.takeIf { it.isNotEmpty() }
        return NavTarget(route = route, itemId = itemId, subSection = subSection)
    }

    fun consumeNavigationExtras(intent: Intent?) {
        if (intent == null) return
        intent.removeExtra(EXTRA_TARGET_ROUTE)
        intent.removeExtra(EXTRA_ITEM_ID)
        intent.removeExtra(EXTRA_SUB_SECTION)
        intent.removeExtra(NoteReminderScheduler.EXTRA_OPEN_NOTE_ID)
    }
}

object NotificationRouteParser {
    const val SUB_SECTION_PROJECT = "project"
    const val SUB_SECTION_TASK = "task"
    const val SUB_SECTION_LOCAL_BACKUP = "local_backup"
    const val SUB_SECTION_ONLINE_UPDATE = "online_update"
    const val SUB_SECTION_SSH = "ssh"
    const val SUB_SECTION_RDP = "rdp"

    fun requestCodeForContract(contractId: String): Int =
        (contractId.hashCode() and 0x0FFFFFFF) or 0x40000000

    fun requestCodeForAppUpdate(versionKey: String): Int =
        (versionKey.hashCode() and 0x0FFFFFFF) or 0x50000000
}

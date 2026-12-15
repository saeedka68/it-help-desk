package com.example.data.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.MainActivity
import com.example.widget.ITToolkitWidgetData

data class NotificationNavTarget(
    val route: String,
    val itemId: String? = null,
    val subSection: String? = null,
    val fromWidget: Boolean = false
)

/**
 * Pure-Kotlin deep-link normalization & resolution engine shared between runtime Android Intent
 * routing and plain-JVM unit tests.
 */
object NotificationRouteParser {
    const val EXTRA_TARGET_ROUTE = "extra_target_route"
    const val EXTRA_TARGET_ITEM_ID = "extra_target_item_id"
    const val EXTRA_TARGET_SUB_SECTION = "extra_target_sub_section"
    const val EXTRA_OPEN_NOTE_ID = "extra_open_note_id"
    const val EXTRA_OPEN_CONTRACT_ID = "extra_open_contract_id"
    const val EXTRA_OPEN_TASK_ID = "extra_open_task_id"
    const val EXTRA_OPEN_PROJECT_ID = "extra_open_project_id"
    const val EXTRA_OPEN_VAULT_ENTRY_ID = "extra_open_vault_entry_id"

    const val ACTION_OPEN_NOTIFICATION_TARGET = "com.example.action.OPEN_NOTIFICATION_TARGET"
    const val URI_SCHEME = "ittoolkit"
    const val URI_HOST = "notification"

    const val ROUTE_HUB = "hub"
    const val ROUTE_MENU = "menu"
    const val ROUTE_FAVORITES = "favorites"
    const val ROUTE_NOTES = "notes"
    const val ROUTE_CONTRACTS = "contracts"
    const val ROUTE_CHECKLISTS = "checklists"
    const val ROUTE_PROJECTS = "projects"
    const val ROUTE_CONTACTS = "contacts"
    const val ROUTE_TOPOLOGY = "topology"
    const val ROUTE_VAULT = "vault"
    const val ROUTE_IP_TOOLS = "ip_tools"
    const val ROUTE_SSH_RDP = "ssh_rdp"
    const val ROUTE_UTILITIES = "utilities"
    const val ROUTE_MANAGE = "manage"

    const val SUB_SECTION_LOCAL_BACKUP = "local_encrypted_backup_card"
    const val SUB_SECTION_GITHUB_SYNC = "github_sync_section_card"
    const val SUB_SECTION_SECURITY = "security_and_reminders_card"
    const val SUB_SECTION_TASK = "task"
    const val SUB_SECTION_PROJECT = "project"
    const val SUB_SECTION_SSH = "ssh"
    const val SUB_SECTION_RDP = "rdp"

    val VALID_ROUTES: Set<String> = setOf(
        ROUTE_HUB,
        ROUTE_MENU,
        ROUTE_FAVORITES,
        ROUTE_NOTES,
        ROUTE_CONTRACTS,
        ROUTE_CHECKLISTS,
        ROUTE_PROJECTS,
        ROUTE_CONTACTS,
        ROUTE_TOPOLOGY,
        ROUTE_VAULT,
        ROUTE_IP_TOOLS,
        ROUTE_SSH_RDP,
        ROUTE_UTILITIES,
        ROUTE_MANAGE
    )

    fun normalizeRoute(rawRoute: String?): String? {
        val trimmed = rawRoute?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed in VALID_ROUTES) return trimmed
        if (trimmed.startsWith("category_detail/")) {
            val categoryId = trimmed.removePrefix("category_detail/").trim()
            if (categoryId.isNotEmpty() && !categoryId.contains('/')) {
                return "category_detail/$categoryId"
            }
        }
        return null
    }

    fun resolveTarget(
        rawRoute: String?,
        rawItemId: String? = null,
        rawSubSection: String? = null,
        openNoteId: String? = null,
        openContractId: String? = null,
        openTaskId: String? = null,
        openProjectId: String? = null,
        openVaultEntryId: String? = null,
        rawWidgetRoute: String? = null
    ): NotificationNavTarget? {
        val cleanNoteId = openNoteId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanContractId = openContractId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTaskId = openTaskId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanProjectId = openProjectId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanVaultId = openVaultEntryId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanItemId = rawItemId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSub = rawSubSection?.trim()?.takeIf { it.isNotEmpty() }

        val normalizedPrimary = normalizeRoute(rawRoute)
        if (normalizedPrimary != null) {
            val resolvedItem = when (normalizedPrimary) {
                ROUTE_NOTES -> cleanNoteId ?: cleanItemId
                ROUTE_CONTRACTS -> cleanContractId ?: cleanItemId
                ROUTE_PROJECTS -> cleanTaskId ?: cleanProjectId ?: cleanItemId
                ROUTE_VAULT -> cleanVaultId ?: cleanItemId
                else -> cleanItemId
            }
            val resolvedSub = when {
                normalizedPrimary == ROUTE_PROJECTS && cleanSub == null && cleanProjectId != null && cleanTaskId == null ->
                    SUB_SECTION_PROJECT
                normalizedPrimary == ROUTE_PROJECTS && cleanSub == null && cleanTaskId != null ->
                    SUB_SECTION_TASK
                else -> cleanSub
            }
            return NotificationNavTarget(
                route = normalizedPrimary,
                itemId = resolvedItem,
                subSection = resolvedSub,
                fromWidget = false
            )
        }

        // Infer route if caller only supplied a domain-specific ID extra
        when {
            cleanNoteId != null -> return NotificationNavTarget(
                route = ROUTE_NOTES,
                itemId = cleanNoteId,
                subSection = cleanSub,
                fromWidget = false
            )
            cleanContractId != null -> return NotificationNavTarget(
                route = ROUTE_CONTRACTS,
                itemId = cleanContractId,
                subSection = cleanSub,
                fromWidget = false
            )
            cleanTaskId != null -> return NotificationNavTarget(
                route = ROUTE_PROJECTS,
                itemId = cleanTaskId,
                subSection = cleanSub ?: SUB_SECTION_TASK,
                fromWidget = false
            )
            cleanProjectId != null -> return NotificationNavTarget(
                route = ROUTE_PROJECTS,
                itemId = cleanProjectId,
                subSection = cleanSub ?: SUB_SECTION_PROJECT,
                fromWidget = false
            )
            cleanVaultId != null -> return NotificationNavTarget(
                route = ROUTE_VAULT,
                itemId = cleanVaultId,
                subSection = cleanSub,
                fromWidget = false
            )
        }

        val safeWidgetRoute = ITToolkitWidgetData.sanitizeShortcutRoute(rawWidgetRoute)
        if (safeWidgetRoute != null) {
            return NotificationNavTarget(
                route = safeWidgetRoute,
                itemId = null,
                subSection = null,
                fromWidget = true
            )
        }

        return null
    }

    fun requestCodeForContract(contractId: String): Int =
        (contractId.hashCode() and 0x0FFFFFFF) or 0x40000000

    fun requestCodeForProjectTask(itemId: String): Int =
        (itemId.hashCode() and 0x0FFFFFFF) or 0x60000000

    fun requestCodeForRoute(
        route: String,
        itemId: String? = null,
        subSection: String? = null
    ): Int {
        val composite = "${route.trim()}|${itemId.orEmpty().trim()}|${subSection.orEmpty().trim()}"
        return (composite.hashCode() and 0x0FFFFFFF) or 0x70000000
    }
}

object NotificationNavigationRouter {

    fun buildMainActivityIntent(
        context: Context,
        route: String,
        itemId: String? = null,
        subSection: String? = null
    ): Intent {
        val appContext = context.applicationContext
        val normalizedRoute = NotificationRouteParser.normalizeRoute(route) ?: NotificationRouteParser.ROUTE_HUB
        val cleanItemId = itemId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSub = subSection?.trim()?.takeIf { it.isNotEmpty() }

        val uriBuilder = Uri.Builder()
            .scheme(NotificationRouteParser.URI_SCHEME)
            .authority(NotificationRouteParser.URI_HOST)
            .appendPath(normalizedRoute)
        if (cleanSub != null) {
            uriBuilder.appendQueryParameter("sub", cleanSub)
        }
        if (cleanItemId != null) {
            uriBuilder.appendQueryParameter("id", cleanItemId)
        }

        return Intent(appContext, MainActivity::class.java).apply {
            action = NotificationRouteParser.ACTION_OPEN_NOTIFICATION_TARGET
            data = uriBuilder.build()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationRouteParser.EXTRA_TARGET_ROUTE, normalizedRoute)
            if (cleanItemId != null) {
                putExtra(NotificationRouteParser.EXTRA_TARGET_ITEM_ID, cleanItemId)
                when (normalizedRoute) {
                    NotificationRouteParser.ROUTE_NOTES ->
                        putExtra(NotificationRouteParser.EXTRA_OPEN_NOTE_ID, cleanItemId)
                    NotificationRouteParser.ROUTE_CONTRACTS ->
                        putExtra(NotificationRouteParser.EXTRA_OPEN_CONTRACT_ID, cleanItemId)
                    NotificationRouteParser.ROUTE_PROJECTS -> {
                        if (cleanSub == NotificationRouteParser.SUB_SECTION_PROJECT) {
                            putExtra(NotificationRouteParser.EXTRA_OPEN_PROJECT_ID, cleanItemId)
                        } else {
                            putExtra(NotificationRouteParser.EXTRA_OPEN_TASK_ID, cleanItemId)
                        }
                    }
                    NotificationRouteParser.ROUTE_VAULT ->
                        putExtra(NotificationRouteParser.EXTRA_OPEN_VAULT_ENTRY_ID, cleanItemId)
                }
            }
            if (cleanSub != null) {
                putExtra(NotificationRouteParser.EXTRA_TARGET_SUB_SECTION, cleanSub)
            }
        }
    }

    fun buildMainActivityPendingIntent(
        context: Context,
        requestCode: Int,
        route: String,
        itemId: String? = null,
        subSection: String? = null
    ): PendingIntent {
        val intent = buildMainActivityIntent(
            context = context,
            route = route,
            itemId = itemId,
            subSection = subSection
        )
        return PendingIntent.getActivity(
            context.applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun parseIntent(intent: Intent?): NotificationNavTarget? {
        if (intent == null) return null
        val dataUri = intent.data
        val isNotifyUri = dataUri?.scheme == NotificationRouteParser.URI_SCHEME &&
            dataUri.host == NotificationRouteParser.URI_HOST
        val uriRoute = if (isNotifyUri) {
            dataUri.pathSegments?.takeIf { it.isNotEmpty() }?.joinToString("/")
        } else {
            null
        }
        val uriItemId = if (isNotifyUri) dataUri.getQueryParameter("id") else null
        val uriSub = if (isNotifyUri) dataUri.getQueryParameter("sub") else null

        return NotificationRouteParser.resolveTarget(
            rawRoute = intent.getStringExtra(NotificationRouteParser.EXTRA_TARGET_ROUTE) ?: uriRoute,
            rawItemId = intent.getStringExtra(NotificationRouteParser.EXTRA_TARGET_ITEM_ID) ?: uriItemId,
            rawSubSection = intent.getStringExtra(NotificationRouteParser.EXTRA_TARGET_SUB_SECTION) ?: uriSub,
            openNoteId = intent.getStringExtra(NotificationRouteParser.EXTRA_OPEN_NOTE_ID),
            openContractId = intent.getStringExtra(NotificationRouteParser.EXTRA_OPEN_CONTRACT_ID),
            openTaskId = intent.getStringExtra(NotificationRouteParser.EXTRA_OPEN_TASK_ID),
            openProjectId = intent.getStringExtra(NotificationRouteParser.EXTRA_OPEN_PROJECT_ID),
            openVaultEntryId = intent.getStringExtra(NotificationRouteParser.EXTRA_OPEN_VAULT_ENTRY_ID),
            rawWidgetRoute = intent.getStringExtra(ITToolkitWidgetData.EXTRA_WIDGET_ROUTE)
        )
    }

    fun consumeNavigationExtras(intent: Intent?) {
        if (intent == null) return
        intent.removeExtra(NotificationRouteParser.EXTRA_TARGET_ROUTE)
        intent.removeExtra(NotificationRouteParser.EXTRA_TARGET_ITEM_ID)
        intent.removeExtra(NotificationRouteParser.EXTRA_TARGET_SUB_SECTION)
        intent.removeExtra(NotificationRouteParser.EXTRA_OPEN_NOTE_ID)
        intent.removeExtra(NotificationRouteParser.EXTRA_OPEN_CONTRACT_ID)
        intent.removeExtra(NotificationRouteParser.EXTRA_OPEN_TASK_ID)
        intent.removeExtra(NotificationRouteParser.EXTRA_OPEN_PROJECT_ID)
        intent.removeExtra(NotificationRouteParser.EXTRA_OPEN_VAULT_ENTRY_ID)
        intent.removeExtra(ITToolkitWidgetData.EXTRA_WIDGET_ROUTE)
        val uri = intent.data
        if (uri?.scheme == NotificationRouteParser.URI_SCHEME &&
            uri.host == NotificationRouteParser.URI_HOST
        ) {
            intent.data = null
        }
    }
}

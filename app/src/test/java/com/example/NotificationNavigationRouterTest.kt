package com.example

import com.example.data.reminder.NoteReminderScheduler
import com.example.data.reminder.NotificationRouteParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationNavigationRouterTest {

    @Test
    fun normalizeRoute_acceptsValidRoutesAndCategoryDetail_rejectsInvalid() {
        assertEquals(NotificationRouteParser.ROUTE_NOTES, NotificationRouteParser.normalizeRoute(" notes "))
        assertEquals(NotificationRouteParser.ROUTE_CONTRACTS, NotificationRouteParser.normalizeRoute("contracts"))
        assertEquals(NotificationRouteParser.ROUTE_MANAGE, NotificationRouteParser.normalizeRoute("manage"))
        assertEquals(NotificationRouteParser.ROUTE_PROJECTS, NotificationRouteParser.normalizeRoute("projects"))
        assertEquals(NotificationRouteParser.ROUTE_VAULT, NotificationRouteParser.normalizeRoute("vault"))
        assertEquals("category_detail/cat_5", NotificationRouteParser.normalizeRoute("category_detail/cat_5"))

        assertNull(NotificationRouteParser.normalizeRoute(null))
        assertNull(NotificationRouteParser.normalizeRoute("   "))
        assertNull(NotificationRouteParser.normalizeRoute("category_detail/"))
        assertNull(NotificationRouteParser.normalizeRoute("category_detail/a/b"))
        assertNull(NotificationRouteParser.normalizeRoute("unknown_screen"))
    }

    @Test
    fun resolveTarget_resolvesExplicitRoutesWithItemAndSubSection() {
        val noteTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_NOTES,
            openNoteId = "note-42"
        )
        assertNotNull(noteTarget)
        assertEquals(NotificationRouteParser.ROUTE_NOTES, noteTarget?.route)
        assertEquals("note-42", noteTarget?.itemId)
        assertFalse(noteTarget?.fromWidget == true)

        val contractTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_CONTRACTS,
            openContractId = "contract-7"
        )
        assertEquals(NotificationRouteParser.ROUTE_CONTRACTS, contractTarget?.route)
        assertEquals("contract-7", contractTarget?.itemId)

        val backupTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_MANAGE,
            rawItemId = NotificationRouteParser.SUB_SECTION_LOCAL_BACKUP,
            rawSubSection = NotificationRouteParser.SUB_SECTION_LOCAL_BACKUP
        )
        assertEquals(NotificationRouteParser.ROUTE_MANAGE, backupTarget?.route)
        assertEquals(NotificationRouteParser.SUB_SECTION_LOCAL_BACKUP, backupTarget?.itemId)
        assertEquals(NotificationRouteParser.SUB_SECTION_LOCAL_BACKUP, backupTarget?.subSection)

        val taskTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_PROJECTS,
            openTaskId = "task-9"
        )
        assertEquals(NotificationRouteParser.ROUTE_PROJECTS, taskTarget?.route)
        assertEquals("task-9", taskTarget?.itemId)
        assertEquals(NotificationRouteParser.SUB_SECTION_TASK, taskTarget?.subSection)

        val projectTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_PROJECTS,
            openProjectId = "proj-3"
        )
        assertEquals(NotificationRouteParser.ROUTE_PROJECTS, projectTarget?.route)
        assertEquals("proj-3", projectTarget?.itemId)
        assertEquals(NotificationRouteParser.SUB_SECTION_PROJECT, projectTarget?.subSection)

        val vaultTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_VAULT,
            openVaultEntryId = "vault-entry-1"
        )
        assertEquals(NotificationRouteParser.ROUTE_VAULT, vaultTarget?.route)
        assertEquals("vault-entry-1", vaultTarget?.itemId)

        val rdpTarget = NotificationRouteParser.resolveTarget(
            rawRoute = NotificationRouteParser.ROUTE_SSH_RDP,
            rawSubSection = NotificationRouteParser.SUB_SECTION_RDP
        )
        assertEquals(NotificationRouteParser.ROUTE_SSH_RDP, rdpTarget?.route)
        assertEquals(NotificationRouteParser.SUB_SECTION_RDP, rdpTarget?.subSection)
    }

    @Test
    fun resolveTarget_infersRouteFromDomainIdsAndWidgetShortcuts() {
        assertEquals(
            NotificationRouteParser.ROUTE_NOTES,
            NotificationRouteParser.resolveTarget(rawRoute = null, openNoteId = "n1")?.route
        )
        assertEquals(
            NotificationRouteParser.ROUTE_CONTRACTS,
            NotificationRouteParser.resolveTarget(rawRoute = null, openContractId = "c1")?.route
        )
        val inferredTask = NotificationRouteParser.resolveTarget(rawRoute = null, openTaskId = "t1")
        assertEquals(NotificationRouteParser.ROUTE_PROJECTS, inferredTask?.route)
        assertEquals(NotificationRouteParser.SUB_SECTION_TASK, inferredTask?.subSection)

        val inferredProject = NotificationRouteParser.resolveTarget(rawRoute = null, openProjectId = "p1")
        assertEquals(NotificationRouteParser.ROUTE_PROJECTS, inferredProject?.route)
        assertEquals(NotificationRouteParser.SUB_SECTION_PROJECT, inferredProject?.subSection)

        assertEquals(
            NotificationRouteParser.ROUTE_VAULT,
            NotificationRouteParser.resolveTarget(rawRoute = null, openVaultEntryId = "v1")?.route
        )

        val widgetNotes = NotificationRouteParser.resolveTarget(
            rawRoute = null,
            rawWidgetRoute = "notes"
        )
        assertEquals("notes", widgetNotes?.route)
        assertTrue(widgetNotes?.fromWidget == true)

        // Sensitive vault route is intentionally blocked for direct widget shortcuts
        assertNull(
            NotificationRouteParser.resolveTarget(
                rawRoute = null,
                rawWidgetRoute = "vault"
            )
        )
        assertNull(NotificationRouteParser.resolveTarget(rawRoute = "invalid_route"))
    }

    @Test
    fun requestCodes_arePartitionedWithoutCrossTypeCollisions() {
        val id = "shared-item-42"
        val noteNotifCode = NoteReminderScheduler.notificationIdForNote(id)
        val contractCode = NotificationRouteParser.requestCodeForContract(id)
        val taskCode = NotificationRouteParser.requestCodeForProjectTask(id)
        val routeCode = NotificationRouteParser.requestCodeForRoute(
            route = NotificationRouteParser.ROUTE_MANAGE,
            itemId = id,
            subSection = NotificationRouteParser.SUB_SECTION_LOCAL_BACKUP
        )

        val codes = setOf(noteNotifCode, contractCode, taskCode, routeCode)
        assertEquals(4, codes.size)
        assertNotEquals(
            NotificationRouteParser.requestCodeForContract("contract-a"),
            NotificationRouteParser.requestCodeForContract("contract-b")
        )
    }
}

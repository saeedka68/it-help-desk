package com.example

import com.example.data.local.AppSettings
import com.example.widget.ITToolkitWidgetData
import com.example.widget.ITToolkitWidgetSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAndDashboardTest {

    @Test
    fun widgetShortcutRoutesExcludePasswordManagerVault() {
        assertFalse(ITToolkitWidgetData.ALLOWED_SHORTCUT_ROUTES.contains("vault"))
        assertNull(ITToolkitWidgetData.sanitizeShortcutRoute("vault"))
        assertNull(ITToolkitWidgetData.sanitizeShortcutRoute("  vault  "))
        assertNull(ITToolkitWidgetData.sanitizeShortcutRoute(""))
        assertNull(ITToolkitWidgetData.sanitizeShortcutRoute("unknown_route"))
    }

    @Test
    fun widgetShortcutRoutesAllowSafeWorkspaceDestinations() {
        val expected = listOf("hub", "menu", "notes", "contacts", "contracts", "checklists")
        expected.forEach { route ->
            assertTrue(ITToolkitWidgetData.ALLOWED_SHORTCUT_ROUTES.contains(route))
            assertEquals(route, ITToolkitWidgetData.sanitizeShortcutRoute("  $route "))
        }
    }

    @Test
    fun widgetSnapshotExposesNoPasswordOrVaultFields() {
        val fieldNames = ITToolkitWidgetSnapshot::class.java.declaredFields.map { it.name.lowercase() }
        val forbiddenFragments = listOf("password", "vault", "secret", "token", "passphrase", "credential")
        forbiddenFragments.forEach { bad ->
            assertFalse(
                "Widget snapshot must never contain sensitive field matching '$bad'",
                fieldNames.any { it.contains(bad) }
            )
        }
    }

    @Test
    fun widgetSyncBackupStatusFormatsSafelyInPersian() {
        val now = 1_750_000_000_000L
        assertEquals(
            "آماده همگام‌سازی و بکاپ",
            ITToolkitWidgetData.formatSyncBackupStatusFa(AppSettings(), nowMillis = now)
        )
        assertEquals(
            "تغییرات در انتظار همگام‌سازی",
            ITToolkitWidgetData.formatSyncBackupStatusFa(
                AppSettings(hasPendingSelectiveSyncChanges = true),
                nowMillis = now
            )
        )
        assertEquals(
            "همگام‌سازی GitHub: لحظاتی پیش",
            ITToolkitWidgetData.formatSyncBackupStatusFa(
                AppSettings(lastSelectiveSyncAt = now - 60_000L),
                nowMillis = now
            )
        )
        assertEquals(
            "بکاپ محلی: امروز",
            ITToolkitWidgetData.formatSyncBackupStatusFa(
                AppSettings(lastLocalBackupAt = now - 3 * 60 * 60_000L),
                nowMillis = now
            )
        )
        assertEquals(
            "همگام‌سازی و بکاپ: ۲ روز پیش",
            ITToolkitWidgetData.formatSyncBackupStatusFa(
                AppSettings(
                    lastAutoGitHubSyncAt = now - 2 * 24 * 60 * 60_000L,
                    lastAutoLocalBackupAt = now - 4 * 24 * 60 * 60_000L
                ),
                nowMillis = now
            )
        )
    }
}

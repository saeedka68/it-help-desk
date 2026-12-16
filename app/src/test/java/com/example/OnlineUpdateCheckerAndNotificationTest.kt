package com.example

import com.example.data.OnlineUpdateResult
import com.example.data.local.AppSettings
import com.example.data.local.ChangelogRepository
import com.example.data.remote.RemoteManifestDto
import com.example.data.remote.RemoteManifestJsonParser
import com.example.data.remote.UpdateApi
import com.example.data.reminder.NotificationRouteParser
import com.example.data.worker.AppUpdateNotifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineUpdateCheckerAndNotificationTest {

    private val moshi = UpdateApi.createMoshi()

    @Test
    fun remoteManifestJsonParser_parsesStandardBomNullsAndAliasFields() {
        val standardJson = "\uFEFF" + """
            {
              "catalogVersion": "1.0.11",
              "minAppVersionCode": 1,
              "latestAppVersionCode": 250,
              "latestAppVersionName": "1.0.150",
              "apkDownloadUrl": "https://github.com/saeedka68/it-help-desk-releases/releases/download/v1.0.150/IT-Toolkit-v1.0.150.apk",
              "changelogFa": null,
              "categories": null,
              "commands": [
                {
                  "id": "cmd_1",
                  "categoryId": "cat_1",
                  "command": "ipconfig /all",
                  "titleFa": "نمایش آی‌پی",
                  "descriptionFa": "جزئیات شبکه"
                }
              ]
            }
        """.trimIndent()

        val standard = RemoteManifestJsonParser.parse(standardJson, moshi)
        assertEquals("1.0.11", standard.catalogVersion)
        assertEquals(250, standard.latestAppVersionCode)
        assertEquals("1.0.150", standard.latestAppVersionName)
        assertEquals("", standard.changelogFa)
        assertTrue(standard.categories.isEmpty())
        assertEquals(1, standard.commands.size)
        assertNotNull(standard.apkDownloadUrl)

        val aliasJson = """
            {
              "catalogVersion": "1.0.11",
              "versionCode": "300",
              "versionName": "1.2.0",
              "downloadUrl": "https://example.com/app.apk",
              "releaseNotes": "انتشار نسخه جدید"
            }
        """.trimIndent()
        val alias = RemoteManifestJsonParser.parse(aliasJson, moshi)
        assertEquals(300, alias.latestAppVersionCode)
        assertEquals("1.2.0", alias.latestAppVersionName)
        assertEquals("https://example.com/app.apk", alias.apkDownloadUrl)
        assertEquals("انتشار نسخه جدید", alias.changelogFa)
    }

    @Test
    fun filterLaunchUpdatePrompt_surfacesNewerVersionCodeEvenWithoutApkDownloadUrl() {
        val nextCode = BuildConfig.VERSION_CODE + 10
        val updateWithoutApk = OnlineUpdateResult.UpdateAvailable(
            manifest = RemoteManifestDto(
                catalogVersion = "1.0.11",
                latestAppVersionCode = nextCode,
                latestAppVersionName = "1.0.110",
                apkDownloadUrl = null,
                changelogFa = "تغییرات جدید"
            ),
            hasNewCatalog = false,
            hasNewAppBinary = true
        )

        val shown = ChangelogRepository.filterLaunchUpdatePrompt(
            result = updateWithoutApk,
            settings = AppSettings(lastDismissedAppVersionCode = 0),
            currentAppVersionCode = BuildConfig.VERSION_CODE
        )
        assertNotNull(shown)
        assertTrue(shown!!.hasNewAppBinary)

        val dismissed = ChangelogRepository.filterLaunchUpdatePrompt(
            result = updateWithoutApk,
            settings = AppSettings(lastDismissedAppVersionCode = nextCode),
            currentAppVersionCode = BuildConfig.VERSION_CODE
        )
        assertNull(dismissed)

        // Catalog version 1.0.11 comparison remains intact
        assertTrue(ChangelogRepository.compareDottedVersions("1.0.11", "1.0.0") > 0)
        assertEquals(0, ChangelogRepository.compareDottedVersions("1.0.11", "1.0.11"))
        assertTrue(ChangelogRepository.compareDottedVersions("1.0.11", "1.0.12") < 0)
    }

    @Test
    fun appUpdateNotifier_deduplicatesBackgroundNotificationsAndBuildsPersianCopy() {
        val nextCode = BuildConfig.VERSION_CODE + 25
        val result = OnlineUpdateResult.UpdateAvailable(
            manifest = RemoteManifestDto(
                catalogVersion = "1.0.11",
                latestAppVersionCode = nextCode,
                latestAppVersionName = "1.0.125",
                apkDownloadUrl = "https://github.com/saeedka68/it-help-desk-releases/releases/download/v1.0.125/app.apk",
                changelogFa = "بهبود بخش آپدیت"
            ),
            hasNewCatalog = false,
            hasNewAppBinary = true
        )

        // Fresh settings -> notifies even if launch dialog was previously dismissed separately
        val freshSettings = AppSettings(
            lastDismissedAppVersionCode = nextCode,
            lastNotifiedAppVersionCode = 0,
            lastNotifiedUpdateVersionKey = ""
        )
        assertTrue(AppUpdateNotifier.shouldNotifyUpdate(result, freshSettings, forceNotify = false))

        // Already notified for this exact version -> background skips, manual forceNotify still notifies
        val alreadyNotifiedSettings = AppSettings(
            lastNotifiedAppVersionCode = nextCode,
            lastNotifiedUpdateVersionKey = result.versionKey()
        )
        assertFalse(AppUpdateNotifier.shouldNotifyUpdate(result, alreadyNotifiedSettings, forceNotify = false))
        assertTrue(AppUpdateNotifier.shouldNotifyUpdate(result, alreadyNotifiedSettings, forceNotify = true))

        // Newer versionCode triggers again in background
        val evenNewer = result.copy(
            manifest = result.manifest.copy(
                latestAppVersionCode = nextCode + 1,
                latestAppVersionName = "1.0.126"
            )
        )
        assertTrue(AppUpdateNotifier.shouldNotifyUpdate(evenNewer, alreadyNotifiedSettings, forceNotify = false))

        val copy = AppUpdateNotifier.buildNotificationContent(result)
        assertTrue(copy.title.contains("1.0.125"))
        assertTrue(copy.summaryText.contains(nextCode.toString()))
        assertTrue(copy.expandedText.contains("بهبود بخش آپدیت"))

        val codeA = NotificationRouteParser.requestCodeForAppUpdate(result.versionKey())
        val codeB = NotificationRouteParser.requestCodeForAppUpdate(evenNewer.versionKey())
        assertNotEquals(codeA, codeB)
        assertTrue(codeA >= 0x50000000)
        assertTrue(codeB >= 0x50000000)
    }
}

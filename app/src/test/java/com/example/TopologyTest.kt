package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopologyRepository
import com.example.data.local.AppDatabase
import com.example.data.local.TopologyImageLoader
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import com.example.ui.TopologyEditorFormState
import com.example.ui.TopologyValidator
import com.example.ui.components.TOPOLOGY_MAX_ZOOM
import com.example.ui.components.TOPOLOGY_MIN_ZOOM
import com.example.ui.components.TopologyViewerDialog
import com.example.ui.components.clampPanOffset
import com.example.ui.components.computeEffectiveMaxZoom
import com.example.ui.components.computeFocalOffset
import com.example.ui.components.nextDoubleTapZoomScale
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.screens.TopologyEditorDialog
import com.example.ui.theme.ITCommandsTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TopologyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    @After
    fun resetFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun migration7To8_preservesContracts_andDeletesInternalTopologyFileOnMapDelete() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_topo_migration_v7_v8.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `categories` (`id` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `subtitleFa` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `accentHex` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `commands` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `command` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `notesFa` TEXT NOT NULL, `shellType` TEXT NOT NULL DEFAULT 'PowerShell', `requiresAdmin` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `lastCopiedAt` INTEGER NOT NULL, `copyCount` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_commands_categoryId` ON `commands` (`categoryId`)")
                        db.execSQL("CREATE TABLE `attachments` (`id` TEXT NOT NULL, `commandId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `isImage` INTEGER NOT NULL, `captionFa` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_attachments_commandId` ON `attachments` (`commandId`)")
                        db.execSQL("CREATE TABLE `notes` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `tag` TEXT NOT NULL DEFAULT '', `linkedCategoryId` TEXT, `linkedCategoryTitleSnapshot` TEXT NOT NULL DEFAULT '', `linkedCommandId` TEXT, `linkedCommandTitleSnapshot` TEXT NOT NULL DEFAULT '', `isPinned` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_notes_linkedCategoryId` ON `notes` (`linkedCategoryId`)")
                        db.execSQL("CREATE INDEX `index_notes_linkedCommandId` ON `notes` (`linkedCommandId`)")
                        db.execSQL("CREATE INDEX `index_notes_isPinned` ON `notes` (`isPinned`)")
                        db.execSQL("CREATE TABLE `vault_entries` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL DEFAULT '', `host` TEXT NOT NULL DEFAULT '', `username` TEXT NOT NULL DEFAULT '', `encryptedPassword` TEXT NOT NULL DEFAULT '', `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_vault_entries_category` ON `vault_entries` (`category`)")
                        db.execSQL("CREATE INDEX `index_vault_entries_updatedAt` ON `vault_entries` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `remote_profiles` (`id` TEXT NOT NULL, `protocol` TEXT NOT NULL, `title` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `username` TEXT NOT NULL DEFAULT '', `domain` TEXT NOT NULL DEFAULT '', `authType` TEXT NOT NULL DEFAULT 'PASSWORD', `saveSecret` INTEGER NOT NULL DEFAULT 0, `encryptedPassword` TEXT NOT NULL DEFAULT '', `encryptedPrivateKey` TEXT NOT NULL DEFAULT '', `encryptedKeyPassphrase` TEXT NOT NULL DEFAULT '', `rdpFullscreen` INTEGER NOT NULL DEFAULT 1, `rdpWidth` INTEGER NOT NULL DEFAULT 1920, `rdpHeight` INTEGER NOT NULL DEFAULT 1080, `notes` TEXT NOT NULL DEFAULT '', `lastConnectedAt` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_remote_profiles_protocol` ON `remote_profiles` (`protocol`)")
                        db.execSQL("CREATE INDEX `index_remote_profiles_updatedAt` ON `remote_profiles` (`updatedAt`)")
                        db.execSQL("CREATE TABLE `ssh_known_hosts` (`hostPortKey` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `keyType` TEXT NOT NULL, `fingerprintSha256` TEXT NOT NULL, `publicKeyBase64` TEXT NOT NULL, `firstTrustedAt` INTEGER NOT NULL, `lastVerifiedAt` INTEGER NOT NULL, PRIMARY KEY(`hostPortKey`))")
                        db.execSQL("CREATE INDEX `index_ssh_known_hosts_host` ON `ssh_known_hosts` (`host`)")
                        db.execSQL("CREATE TABLE `contracts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `partyOrVendor` TEXT NOT NULL DEFAULT '', `category` TEXT NOT NULL DEFAULT '', `contractCode` TEXT NOT NULL DEFAULT '', `startDateMillis` INTEGER NOT NULL, `endDateMillis` INTEGER NOT NULL, `reminderDaysBefore` INTEGER NOT NULL DEFAULT 30, `autoNotify` INTEGER NOT NULL DEFAULT 1, `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX `index_contracts_endDateMillis` ON `contracts` (`endDateMillis`)")
                        db.execSQL("CREATE INDEX `index_contracts_category` ON `contracts` (`category`)")
                        db.execSQL("INSERT INTO `contracts` VALUES ('c_keep', 'قرارداد دیتاسنتر', 'شرکت الف', 'دیتاسنتر', 'C-100', 1000, 2000, 30, 1, '', 1000, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val keptContracts = db.commandDao().getAllContractsOnce()
            assertEquals(1, keptContracts.size)
            assertEquals("قرارداد دیتاسنتر", keptContracts.first().title)

            val internalDir = TopologyStorage.getTopologiesDir(context)
            val internalFile = File(internalDir, "core_rack.png").apply {
                writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            }
            assertTrue(internalFile.exists())

            val repo = TopologyRepository(db.commandDao())
            val map = TopologyMapEntity(
                id = "topo_1",
                title = "توپولوژی رک مرکزی",
                category = "دیتاسنتر",
                filePath = internalFile.absolutePath,
                fileType = TopologyMapEntity.FILE_TYPE_IMAGE,
                description = "رک اصلی و Core Switch"
            )
            repo.upsertTopologyMap(map)

            val loaded = repo.getTopologyMapById("topo_1")
            assertNotNull(loaded)
            assertEquals("دیتاسنتر", loaded!!.category)

            // Deleting map removes both DB entry and internal file
            repo.deleteTopologyMapAndFile("topo_1")
            assertNull(repo.getTopologyMapById("topo_1"))
            assertFalse(internalFile.exists())
        }

        db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun storage_copiesValidPngAndPdfToFilesDirTopologies_andExposesViaFileProvider() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val srcDir = File(context.cacheDir, "topo_src_test").apply { mkdirs() }
        val srcPng = File(srcDir, "branch_diagram.png").apply {
            val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
        }
        val srcPdf = File(srcDir, "vlan_map.pdf").apply {
            writeBytes("%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".toByteArray(Charsets.US_ASCII))
        }
        val badFile = File(srcDir, "script.sh").apply {
            writeText("#!/bin/bash")
        }

        runBlocking {
            val pngResult = TopologyStorage.copyUriToInternalStorage(context, Uri.fromFile(srcPng))
            assertTrue(
                "copyUriToInternalStorage(png) failed: ${pngResult.exceptionOrNull()?.stackTraceToString()}",
                pngResult.isSuccess
            )
            val copiedPng = pngResult.getOrThrow()
            assertEquals(TopologyMapEntity.FILE_TYPE_IMAGE, copiedPng.fileType)
            assertTrue(copiedPng.filePath.contains("/topologies/"))
            assertTrue(File(copiedPng.filePath).exists())

            // Even if source file is removed, internal copy remains intact
            assertTrue(srcPng.delete())
            assertTrue(File(copiedPng.filePath).exists())

            // Verify FileProvider exposes the topologies path cleanly
            val sharedUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(copiedPng.filePath)
            )
            assertTrue(sharedUri.toString().contains("topologies"))

            val pdfResult = TopologyStorage.copyUriToInternalStorage(context, Uri.fromFile(srcPdf))
            assertTrue(pdfResult.isSuccess)
            val copiedPdf = pdfResult.getOrThrow()
            assertEquals(TopologyMapEntity.FILE_TYPE_PDF, copiedPdf.fileType)
            assertTrue(File(copiedPdf.filePath).exists())

            val badResult = TopologyStorage.copyUriToInternalStorage(context, Uri.fromFile(badFile))
            assertTrue(badResult.isFailure)

            TopologyStorage.deleteFileSafely(copiedPng.filePath)
            TopologyStorage.deleteFileSafely(copiedPdf.filePath)
        }
        srcDir.deleteRecursively()
    }

    @Test
    fun validator_andFormState_enforceRequiredFieldsAndDetectChanges() {
        val emptyForm = TopologyEditorFormState()
        assertFalse(emptyForm.hasUnsavedChanges)
        val errEmpty = TopologyValidator.validateForm(emptyForm)
        assertFalse(errEmpty.isValid)
        assertNotNull(errEmpty.titleError)
        assertNotNull(errEmpty.fileError)

        val validForm = emptyForm.copy(
            title = "توپولوژی شعبه غرب",
            filePath = "/tmp/west.png",
            fileType = TopologyMapEntity.FILE_TYPE_IMAGE
        )
        assertTrue(validForm.hasUnsavedChanges)
        assertTrue(TopologyValidator.validateForm(validForm).isValid)
    }

    @Test
    fun hubDashboard_displaysNetworkTopologyTile_andNavigatesOnTap() {
        var navigatedRoute: String? = null
        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                HubDashboardScreen(
                    catalogVersion = "1.0.0",
                    themeMode = ThemeMode.LIGHT,
                    onNavigateToSection = { navigatedRoute = it },
                    onCycleThemeMode = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hub_dashboard_grid").performScrollToKey("topology")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("توپولوژی شبکه").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_card_topology").performClick()
        composeRule.waitForIdle()
        assertEquals(ROUTE_TOPOLOGY, navigatedRoute)
    }

    @Test
    fun topologyEditorHeaderGreenCheckmark_validatesAndSaves() {
        var saveClickedCount = 0
        var formState by mutableStateOf(
            TopologyEditorFormState(
                title = "",
                category = "دیتاسنتر",
                filePath = "/tmp/rack.pdf",
                fileType = TopologyMapEntity.FILE_TYPE_PDF,
                pickedFileName = "rack.pdf",
                pickedFileSizeBytes = 2048L
            )
        )
        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                TopologyEditorDialog(
                    form = formState,
                    isPickingFile = false,
                    isSaving = false,
                    onUpdateForm = { transform -> formState = transform(formState) },
                    onPickDocument = {},
                    onDismissAndCleanup = {},
                    onSave = { saveClickedCount += 1 }
                )
            }
        }
        composeRule.waitForIdle()

        // Tapping green checkmark when title is blank shows Persian validation error and does not save
        composeRule.onNodeWithTag("topology_header_save_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(0, saveClickedCount)
        composeRule.onNodeWithTag("topology_validation_error_banner").assertIsDisplayed()

        // Fill valid title and tap green checkmark again -> triggers save
        composeRule.onNodeWithTag("topology_input_title").performTextReplacement("نقشه فیبر دیتاسنتر")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("topology_header_save_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, saveClickedCount)
    }

    @Test
    fun topologyViewer_rendersResetZoomAndActionButtons() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val imgFile = File(TopologyStorage.getTopologiesDir(context), "viewer_test.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        }
        val map = TopologyMapEntity(
            id = "topo_view_1",
            title = "توپولوژی WAN و شعب",
            category = "ارتباط شعب",
            filePath = imgFile.absolutePath,
            fileType = TopologyMapEntity.FILE_TYPE_IMAGE,
            description = "اتصال MPLS"
        )
        var editTriggered = false
        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.LIGHT) {
                TopologyViewerDialog(
                    topologyMap = map,
                    onDismiss = {},
                    onEdit = { editTriggered = true },
                    onShare = {},
                    onDelete = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("توپولوژی WAN و شعب").assertIsDisplayed()
        composeRule.onNodeWithTag("topology_viewer_reset_zoom_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("topology_viewer_edit_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(editTriggered)

        TopologyStorage.deleteFileSafely(imgFile.absolutePath)
    }

    @Test
    fun highResTopology_preservesOriginalQualityOnImport_decodesFullRes_andSupportsSafeCapAndRegion(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val srcDir = File(context.cacheDir, "topo_hires_test").apply { mkdirs() }
        val srcFile = File(srcDir, "core_vlan_diagram.png").apply {
            val bmp = Bitmap.createBitmap(2400, 1600, Bitmap.Config.ARGB_8888)
            outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
        }

        val copied = TopologyStorage.copyUriToInternalStorage(context, Uri.fromFile(srcFile)).getOrThrow()
        val copiedFile = File(copied.filePath)
        assertTrue(copiedFile.exists())
        // Raw file copy must preserve exact original bytes & dimensions without recompression
        assertEquals(srcFile.length(), copiedFile.length())

        // Default full-res decode keeps all 2400x1600 pixels instead of downscaling to screen bounds
        val fullRes = TopologyImageLoader.decodeHighResTopologyBitmap(copiedFile).getOrThrow()
        assertEquals(2400, fullRes.originalWidth)
        assertEquals(1600, fullRes.originalHeight)
        assertEquals(2400, fullRes.bitmap.width)
        assertEquals(1600, fullRes.bitmap.height)
        assertFalse(fullRes.isDownsampled)
        fullRes.bitmap.recycle()

        // Cap-safe fallback scales huge diagrams safely without losing aspect ratio
        val capped = TopologyImageLoader.decodeHighResTopologyBitmap(copiedFile, maxDimensionCap = 800).getOrThrow()
        assertTrue(maxOf(capped.bitmap.width, capped.bitmap.height) <= 800)
        assertTrue(capped.isDownsampled)
        capped.bitmap.recycle()

        // Region refinement helper handles fractional crops safely (gracefully returns region or null on headless host)
        val region = TopologyImageLoader.decodeHighResRegion(
            file = copiedFile,
            originalWidth = 2400,
            originalHeight = 1600,
            leftFraction = 0.25f,
            topFraction = 0.25f,
            rightFraction = 0.75f,
            bottomFraction = 0.75f
        )
        if (region != null) {
            assertTrue(region.bitmap.width > 0 && region.bitmap.height > 0)
            region.bitmap.recycle()
        }

        TopologyStorage.deleteFileSafely(copied.filePath)
        srcDir.deleteRecursively()
    }

    @Test
    fun topologyViewer_loadsRealHighResImageAndDisplaysNativeResolutionMetadata() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val imgFile = File(TopologyStorage.getTopologiesDir(context), "viewer_hires.png").apply {
            val bmp = Bitmap.createBitmap(2000, 1200, Bitmap.Config.ARGB_8888)
            outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
        }
        val map = TopologyMapEntity(
            id = "topo_view_hires",
            title = "دیاگرام فیبر دیتاسنتر",
            category = "دیتاسنتر",
            filePath = imgFile.absolutePath,
            fileType = TopologyMapEntity.FILE_TYPE_IMAGE,
            description = "VLAN 10, 20, 30"
        )

        composeRule.setContent {
            ITCommandsTheme(themeMode = ThemeMode.DARK) {
                TopologyViewerDialog(
                    topologyMap = map,
                    onDismiss = {},
                    onEdit = {},
                    onShare = {},
                    onDelete = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("topology_viewer_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithText("دیتاسنتر  •  تصویر 2000×1200  •  بزرگ‌نمایی 100%").assertIsDisplayed()
        composeRule.onNodeWithTag("topology_viewer_zoom_badge").assertIsDisplayed()
        composeRule.onNodeWithText("100%").assertIsDisplayed()
        composeRule.onNodeWithTag("topology_viewer_zoom_in_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("topology_viewer_zoom_out_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("topology_viewer_reset_zoom_btn").assertIsDisplayed()
        composeRule.onNodeWithText("ریست").assertIsDisplayed()

        // Stepper (+) zooms in smoothly -> 150%, then (-) returns -> 100%
        composeRule.onNodeWithTag("topology_viewer_zoom_in_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithText("150%").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("topology_viewer_zoom_out_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithText("100%").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Double-tap steps smoothly from 1x (100%) -> 4x (400%) -> 10x (1000%) -> 1x (100%)
        composeRule.onNodeWithTag("topology_viewer_canvas").performTouchInput {
            doubleClick(position = center)
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithText("400%").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("topology_viewer_canvas").performTouchInput {
            doubleClick(position = center)
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithText("1000%").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Tapping "ریست" smoothly returns back to 100%
        composeRule.onNodeWithTag("topology_viewer_reset_zoom_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithText("100%").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        TopologyStorage.deleteFileSafely(imgFile.absolutePath)
    }

    @Test
    fun zoomRangeAndSteppedDoubleTapMath_supports15xZoom_panToEveryCorner_andExifMapping() {
        assertEquals(1f, TOPOLOGY_MIN_ZOOM, 0.001f)
        assertTrue(TOPOLOGY_MAX_ZOOM >= 15f)

        // Ultra-wide native image scales max zoom proportionally past 15x
        val dynamicMax = computeEffectiveMaxZoom(
            originalWidth = 8000,
            originalHeight = 5000,
            fittedWidth = 1000f,
            fittedHeight = 625f
        )
        assertTrue(dynamicMax >= 25f)

        // 1x -> 4x -> 10x -> 1x cycle
        assertEquals(4f, nextDoubleTapZoomScale(1f), 0.001f)
        assertEquals(10f, nextDoubleTapZoomScale(4f), 0.001f)
        assertEquals(1f, nextDoubleTapZoomScale(10f), 0.001f)
        assertEquals(1f, nextDoubleTapZoomScale(14.5f), 0.001f)

        val viewport = IntSize(1000, 2000)
        val focal = Offset(800f, 400f)
        val offset4x = computeFocalOffset(
            currentOffset = Offset.Zero,
            currentScale = 1f,
            targetScale = 4f,
            focalPoint = focal,
            viewportSize = viewport
        )
        // Pivot = (300, -600); with zoomFactor 4x, offset = -pivot * (4 - 1) = (-900, 1800)
        assertEquals(-900f, offset4x.x, 0.1f)
        assertEquals(1800f, offset4x.y, 0.1f)

        // Pan clamping lets user reach all 4 edges cleanly without hiding behind top/bottom overlay bars
        val scale = 10f
        val fittedW = 1000f
        val fittedH = 600f
        val topBar = 200f
        val bottomBar = 220f
        val topLeftEdge = clampPanOffset(
            candidate = Offset(99_999f, 99_999f),
            targetScale = scale,
            fittedWidth = fittedW,
            fittedHeight = fittedH,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            topBarHeightPx = topBar,
            bottomBarHeightPx = bottomBar
        )
        val scaledW = fittedW * scale
        val scaledH = fittedH * scale
        val dstLeftAtMaxPan = 1000f / 2f - scaledW / 2f + topLeftEdge.x
        val dstTopAtMaxPan = 2000f / 2f - scaledH / 2f + topLeftEdge.y
        assertEquals(0f, dstLeftAtMaxPan, 0.5f)
        assertEquals(topBar, dstTopAtMaxPan, 0.5f)

        val bottomRightEdge = clampPanOffset(
            candidate = Offset(-99_999f, -99_999f),
            targetScale = scale,
            fittedWidth = fittedW,
            fittedHeight = fittedH,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            topBarHeightPx = topBar,
            bottomBarHeightPx = bottomBar
        )
        val dstRightAtMinPan = 1000f / 2f + scaledW / 2f + bottomRightEdge.x
        val dstBottomAtMinPan = 2000f / 2f + scaledH / 2f + bottomRightEdge.y
        assertEquals(1000f, dstRightAtMinPan, 0.5f)
        assertEquals(2000f - bottomBar, dstBottomAtMinPan, 0.5f)

        // EXIF coordinate inverse/forward mapping roundtrips for all 4 orientations
        for (deg in listOf(0, 90, 180, 270)) {
            val raw = TopologyImageLoader.mapOrientedRectToRawFractions(0.1f, 0.2f, 0.4f, 0.6f, deg)
            val back = TopologyImageLoader.mapRawRectToOrientedFractions(raw[0], raw[1], raw[2], raw[3], deg)
            assertEquals(0.1f, back[0], 0.001f)
            assertEquals(0.2f, back[1], 0.001f)
            assertEquals(0.4f, back[2], 0.001f)
            assertEquals(0.6f, back[3], 0.001f)
        }
    }
}

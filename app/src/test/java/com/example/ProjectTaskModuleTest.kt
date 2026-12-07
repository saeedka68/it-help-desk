package com.example

import com.example.data.local.BackupProjectDto
import com.example.data.local.BackupProjectTaskDto
import com.example.data.local.BackupRestoreSelection
import com.example.data.local.FullBackupArchiveDto
import com.example.data.local.PersianCalendarUtils
import com.example.data.local.ProjectStatus
import com.example.data.local.ProjectTaskCalculator
import com.example.data.local.ProjectTaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import com.example.data.local.TaskSubtaskCodec
import com.example.data.local.TaskSubtaskItem
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ProjectTaskModuleTest {

    @Test
    fun computeProjectProgress_calculatesCompletionAndOverdueFromTasks() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = PersianCalendarUtils.todayStartOfDayMillis(1_750_000_000_000L, tz)
        val yesterday = PersianCalendarUtils.addDaysToMillis(now, -1, tz)
        val tomorrow = PersianCalendarUtils.addDaysToMillis(now, 1, tz)

        val tasks = listOf(
            ProjectTaskEntity(id = "t1", projectId = "p1", title = "A", status = TaskStatus.DONE, dueDateMillis = yesterday),
            ProjectTaskEntity(id = "t2", projectId = "p1", title = "B", status = TaskStatus.DONE, dueDateMillis = tomorrow),
            ProjectTaskEntity(id = "t3", projectId = "p1", title = "C", status = TaskStatus.IN_PROGRESS, dueDateMillis = yesterday),
            ProjectTaskEntity(id = "t4", projectId = "p1", title = "D", status = TaskStatus.TODO, dueDateMillis = tomorrow)
        )

        val summary = ProjectTaskCalculator.computeProjectProgress(tasks, nowMillis = now, timeZone = tz)
        assertEquals(4, summary.totalTasks)
        assertEquals(2, summary.completedTasks)
        assertEquals(1, summary.inProgressTasks)
        assertEquals(1, summary.todoTasks)
        assertEquals(1, summary.overdueTasks)
        assertEquals(0.5f, summary.progressFraction, 0.001f)
        assertEquals(50, summary.progressPercent)
    }

    @Test
    fun monitoringStatsAndDashboardSelection_prioritizeOverdueAndTodayTasks() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = PersianCalendarUtils.todayStartOfDayMillis(1_750_000_000_000L, tz)
        val yesterday = PersianCalendarUtils.addDaysToMillis(now, -2, tz)
        val nextWeek = PersianCalendarUtils.addDaysToMillis(now, 7, tz)

        val tasks = listOf(
            ProjectTaskEntity(id = "done_today", title = "Done Today", status = TaskStatus.DONE, dueDateMillis = now),
            ProjectTaskEntity(id = "later_low", title = "Later Low", status = TaskStatus.TODO, priority = TaskPriority.LOW, dueDateMillis = nextWeek),
            ProjectTaskEntity(id = "today_med", title = "Today Med", status = TaskStatus.IN_PROGRESS, priority = TaskPriority.MEDIUM, dueDateMillis = now),
            ProjectTaskEntity(id = "overdue_high", title = "Overdue High", status = TaskStatus.TODO, priority = TaskPriority.HIGH, dueDateMillis = yesterday)
        )

        val stats = ProjectTaskCalculator.computeMonitoringStats(tasks, nowMillis = now, timeZone = tz)
        assertEquals(1, stats.todayCount) // excludes done_today
        assertEquals(1, stats.overdueCount)
        assertEquals(1, stats.inProgressCount)
        assertEquals(1, stats.completedCount)
        assertEquals(2, stats.todoCount)
        assertEquals(4, stats.totalCount)

        val active = ProjectTaskCalculator.selectDashboardActiveTasks(tasks, limit = 3, nowMillis = now, timeZone = tz)
        assertEquals(listOf("overdue_high", "today_med", "later_low"), active.map { it.id })
    }

    @Test
    fun taskSubtaskCodec_roundtripsAndDropsBlankItems() {
        val raw = listOf(
            TaskSubtaskItem(id = "s1", title = "  بررسی پورت ۴۴۳  ", isCompleted = true, sortOrder = 0),
            TaskSubtaskItem(id = "s2", title = "   ", isCompleted = false, sortOrder = 1),
            TaskSubtaskItem(id = "s3", title = "ثبت گزارش", isCompleted = false, sortOrder = 2)
        )
        val json = TaskSubtaskCodec.encode(raw)
        val decoded = TaskSubtaskCodec.decode(json)

        assertEquals(2, decoded.size)
        assertEquals("بررسی پورت ۴۴۳", decoded[0].title)
        assertTrue(decoded[0].isCompleted)
        assertEquals("ثبت گزارش", decoded[1].title)
        assertFalse(decoded[1].isCompleted)
    }

    @Test
    fun fullBackupArchiveDto_supportsLegacyBackupsAndRoundtripsProjectsTasks() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(FullBackupArchiveDto::class.java)

        val legacyJson = """{"formatTag":"IT_TOOLKIT_FULL_BACKUP","schemaVersion":2,"appVersionName":"1.0","appVersionCode":1}"""
        val legacyDecoded = adapter.fromJson(legacyJson)!!
        assertTrue(legacyDecoded.projects.isEmpty())
        assertTrue(legacyDecoded.projectTasks.isEmpty())

        val archive = FullBackupArchiveDto(
            projects = listOf(
                BackupProjectDto(id = "p1", title = "مهاجرت فایروال", category = "شبکه", status = ProjectStatus.ACTIVE)
            ),
            projectTasks = listOf(
                BackupProjectTaskDto(
                    id = "t1",
                    projectId = "p1",
                    title = "بکاپ تنظیمات قبلی",
                    priority = TaskPriority.URGENT,
                    status = TaskStatus.IN_PROGRESS,
                    subtasksJson = TaskSubtaskCodec.encode(listOf(TaskSubtaskItem(id = "s1", title = "چک Hash", isCompleted = true)))
                )
            )
        )
        val encoded = adapter.toJson(archive)
        val decoded = adapter.fromJson(encoded)!!
        assertEquals(1, decoded.projects.size)
        assertEquals("مهاجرت فایروال", decoded.projects.single().title)
        assertEquals(1, decoded.projectTasks.size)
        assertEquals(TaskPriority.URGENT, decoded.projectTasks.single().priority)

        val allTrue = BackupRestoreSelection.all(true)
        assertTrue(allTrue.projectsAndTasks)
        assertTrue(allTrue.allSelected)
        val withoutProjects = allTrue.copy(projectsAndTasks = false)
        assertFalse(withoutProjects.allSelected)
        assertTrue(withoutProjects.hasAnySelected)
    }
}

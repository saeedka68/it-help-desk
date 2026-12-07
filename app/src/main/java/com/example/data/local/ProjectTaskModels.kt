package com.example.data.local

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.TimeZone
import java.util.UUID
import kotlin.math.roundToInt

object ProjectStatus {
    const val ACTIVE = "ACTIVE"
    const val ON_HOLD = "ON_HOLD"
    const val COMPLETED = "COMPLETED"
    const val ARCHIVED = "ARCHIVED"

    val allOptions = listOf(ACTIVE, ON_HOLD, COMPLETED, ARCHIVED)

    fun normalize(raw: String?): String = when (raw?.trim()?.uppercase()) {
        ON_HOLD -> ON_HOLD
        COMPLETED -> COMPLETED
        ARCHIVED -> ARCHIVED
        else -> ACTIVE
    }

    fun labelFa(raw: String?): String = when (normalize(raw)) {
        ACTIVE -> "در جریان"
        ON_HOLD -> "متوقف‌شده"
        COMPLETED -> "تکمیل‌شده"
        ARCHIVED -> "بایگانی"
        else -> "در جریان"
    }
}

object TaskStatus {
    const val TODO = "TODO"
    const val IN_PROGRESS = "IN_PROGRESS"
    const val DONE = "DONE"

    val allOptions = listOf(TODO, IN_PROGRESS, DONE)

    fun normalize(raw: String?): String = when (raw?.trim()?.uppercase()) {
        IN_PROGRESS -> IN_PROGRESS
        DONE -> DONE
        else -> TODO
    }

    fun labelFa(raw: String?): String = when (normalize(raw)) {
        TODO -> "برای انجام"
        IN_PROGRESS -> "در حال انجام"
        DONE -> "تکمیل‌شده"
        else -> "برای انجام"
    }

    fun nextStatus(current: String?): String = when (normalize(current)) {
        TODO -> IN_PROGRESS
        IN_PROGRESS -> DONE
        DONE -> TODO
        else -> IN_PROGRESS
    }
}

object TaskPriority {
    const val LOW = "LOW"
    const val MEDIUM = "MEDIUM"
    const val HIGH = "HIGH"
    const val URGENT = "URGENT"

    val allOptions = listOf(URGENT, HIGH, MEDIUM, LOW)

    fun normalize(raw: String?): String = when (raw?.trim()?.uppercase()) {
        LOW -> LOW
        HIGH -> HIGH
        URGENT -> URGENT
        else -> MEDIUM
    }

    fun labelFa(raw: String?): String = when (normalize(raw)) {
        URGENT -> "فوری"
        HIGH -> "زیاد"
        MEDIUM -> "متوسط"
        LOW -> "کم"
        else -> "متوسط"
    }

    fun sortWeight(raw: String?): Int = when (normalize(raw)) {
        URGENT -> 0
        HIGH -> 1
        MEDIUM -> 2
        LOW -> 3
        else -> 2
    }
}

@JsonClass(generateAdapter = true)
data class TaskSubtaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

object TaskSubtaskCodec {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val listType = Types.newParameterizedType(List::class.java, TaskSubtaskItem::class.java)
    private val adapter by lazy { moshi.adapter<List<TaskSubtaskItem>>(listType) }

    fun decode(rawJson: String?): List<TaskSubtaskItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            adapter.fromJson(rawJson).orEmpty()
                .mapIndexedNotNull { index, item ->
                    val cleanTitle = item.title.trim()
                    if (cleanTitle.isEmpty()) null
                    else item.copy(
                        id = item.id.ifBlank { UUID.randomUUID().toString() },
                        title = cleanTitle,
                        sortOrder = index
                    )
                }
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<TaskSubtaskItem>): String {
        val cleaned = items.mapIndexedNotNull { index, item ->
            val cleanTitle = item.title.trim()
            if (cleanTitle.isEmpty()) null
            else item.copy(
                id = item.id.ifBlank { UUID.randomUUID().toString() },
                title = cleanTitle,
                sortOrder = index
            )
        }
        return if (cleaned.isEmpty()) "[]" else runCatching { adapter.toJson(cleaned) }.getOrDefault("[]")
    }
}

data class ProjectProgressSummary(
    val totalTasks: Int = 0,
    val completedTasks: Int = 0,
    val inProgressTasks: Int = 0,
    val todoTasks: Int = 0,
    val overdueTasks: Int = 0
) {
    val progressFraction: Float
        get() = if (totalTasks <= 0) 0f else (completedTasks.toFloat() / totalTasks.toFloat()).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = (progressFraction * 100f).roundToInt().coerceIn(0, 100)
}

data class TaskMonitoringStats(
    val todayCount: Int = 0,
    val overdueCount: Int = 0,
    val inProgressCount: Int = 0,
    val completedCount: Int = 0,
    val todoCount: Int = 0,
    val totalCount: Int = 0
)

object ProjectTaskCalculator {

    fun isTaskDueToday(
        task: ProjectTaskEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val due = task.dueDateMillis ?: return false
        return PersianCalendarUtils.daysUntil(due, nowMillis, timeZone) == 0
    }

    fun isTaskOverdue(
        task: ProjectTaskEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (TaskStatus.normalize(task.status) == TaskStatus.DONE) return false
        val due = task.dueDateMillis ?: return false
        return PersianCalendarUtils.daysUntil(due, nowMillis, timeZone) < 0
    }

    fun formatDueDateStatusFa(
        dueDateMillis: Long?,
        status: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String? {
        if (dueDateMillis == null) return null
        val jalali = PersianCalendarUtils.toPersianDigits(
            PersianCalendarUtils.formatJalaliNumeric(dueDateMillis, timeZone)
        )
        if (TaskStatus.normalize(status) == TaskStatus.DONE) {
            return jalali
        }
        val diff = PersianCalendarUtils.daysUntil(dueDateMillis, nowMillis, timeZone)
        return when {
            diff < 0 -> "معوق (${PersianCalendarUtils.toPersianDigits((-diff).toString())} روز) • $jalali"
            diff == 0 -> "امروز • $jalali"
            diff == 1 -> "فردا • $jalali"
            else -> jalali
        }
    }

    fun computeProjectProgress(
        tasks: List<ProjectTaskEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ProjectProgressSummary {
        var completed = 0
        var inProgress = 0
        var todo = 0
        var overdue = 0
        tasks.forEach { task ->
            when (TaskStatus.normalize(task.status)) {
                TaskStatus.DONE -> completed++
                TaskStatus.IN_PROGRESS -> inProgress++
                else -> todo++
            }
            if (isTaskOverdue(task, nowMillis, timeZone)) {
                overdue++
            }
        }
        return ProjectProgressSummary(
            totalTasks = tasks.size,
            completedTasks = completed,
            inProgressTasks = inProgress,
            todoTasks = todo,
            overdueTasks = overdue
        )
    }

    fun computeMonitoringStats(
        tasks: List<ProjectTaskEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): TaskMonitoringStats {
        var today = 0
        var overdue = 0
        var inProgress = 0
        var completed = 0
        var todo = 0
        tasks.forEach { task ->
            val normStatus = TaskStatus.normalize(task.status)
            when (normStatus) {
                TaskStatus.DONE -> completed++
                TaskStatus.IN_PROGRESS -> inProgress++
                else -> todo++
            }
            if (normStatus != TaskStatus.DONE && isTaskDueToday(task, nowMillis, timeZone)) {
                today++
            }
            if (isTaskOverdue(task, nowMillis, timeZone)) {
                overdue++
            }
        }
        return TaskMonitoringStats(
            todayCount = today,
            overdueCount = overdue,
            inProgressCount = inProgress,
            completedCount = completed,
            todoCount = todo,
            totalCount = tasks.size
        )
    }

    fun sortTasksForDisplay(
        tasks: List<ProjectTaskEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ProjectTaskEntity> {
        return tasks.sortedWith(
            compareBy<ProjectTaskEntity>(
                { TaskStatus.normalize(it.status) == TaskStatus.DONE },
                { !isTaskOverdue(it, nowMillis, timeZone) },
                { !isTaskDueToday(it, nowMillis, timeZone) },
                { TaskStatus.normalize(it.status) != TaskStatus.IN_PROGRESS },
                { it.dueDateMillis ?: Long.MAX_VALUE },
                { TaskPriority.sortWeight(it.priority) },
                { -it.updatedAt }
            )
        )
    }

    fun selectDashboardActiveTasks(
        tasks: List<ProjectTaskEntity>,
        limit: Int = 3,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ProjectTaskEntity> {
        return sortTasksForDisplay(
            tasks = tasks.filter { TaskStatus.normalize(it.status) != TaskStatus.DONE },
            nowMillis = nowMillis,
            timeZone = timeZone
        ).take(limit)
    }
}

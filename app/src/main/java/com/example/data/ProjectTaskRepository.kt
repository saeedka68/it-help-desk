package com.example.data

import com.example.data.local.CommandDao
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectStatus
import com.example.data.local.ProjectTaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import com.example.data.local.TaskSubtaskCodec
import com.example.data.local.TaskSubtaskItem
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ProjectTaskRepository(
    private val dao: CommandDao
) {
    val allProjectsFlow: Flow<List<ProjectEntity>> = dao.getAllProjectsFlow()
    val allTasksFlow: Flow<List<ProjectTaskEntity>> = dao.getAllProjectTasksFlow()

    suspend fun saveProject(
        existingId: String?,
        title: String,
        description: String,
        category: String,
        status: String
    ): ProjectEntity {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getProjectByIdSync(it) }
        val entity = ProjectEntity(
            id = existing?.id ?: "prj_${UUID.randomUUID()}",
            title = title.trim(),
            description = description.trim(),
            category = category.trim(),
            status = ProjectStatus.normalize(status),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertProject(entity)
        return entity
    }

    suspend fun deleteProjectUnlinkingTasks(projectId: String) {
        dao.deleteProjectUnlinkingTasks(projectId, System.currentTimeMillis())
    }

    suspend fun saveTask(
        existingId: String?,
        projectId: String?,
        title: String,
        priority: String,
        dueDateMillis: Long?,
        status: String,
        notes: String,
        subtasks: List<TaskSubtaskItem>
    ): ProjectTaskEntity {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getProjectTaskByIdSync(it) }
        val entity = ProjectTaskEntity(
            id = existing?.id ?: "tsk_${UUID.randomUUID()}",
            projectId = projectId?.trim()?.takeIf { it.isNotEmpty() },
            title = title.trim(),
            priority = TaskPriority.normalize(priority),
            dueDateMillis = dueDateMillis,
            status = TaskStatus.normalize(status),
            notes = notes.trim(),
            subtasksJson = TaskSubtaskCodec.encode(subtasks),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertProjectTask(entity)
        return entity
    }

    suspend fun updateTaskStatus(taskId: String, nextStatus: String) {
        val existing = dao.getProjectTaskByIdSync(taskId) ?: return
        dao.upsertProjectTask(
            existing.copy(
                status = TaskStatus.normalize(nextStatus),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleSubtask(taskId: String, subtaskId: String, completed: Boolean) {
        val existing = dao.getProjectTaskByIdSync(taskId) ?: return
        val updatedSubtasks = TaskSubtaskCodec.decode(existing.subtasksJson).map { sub ->
            if (sub.id == subtaskId) sub.copy(isCompleted = completed) else sub
        }
        dao.upsertProjectTask(
            existing.copy(
                subtasksJson = TaskSubtaskCodec.encode(updatedSubtasks),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteTask(taskId: String) {
        dao.deleteProjectTaskById(taskId)
    }
}

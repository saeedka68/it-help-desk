package com.example.data

import android.content.Context
import com.example.data.local.AppPreferences
import com.example.data.local.ChecklistAttachmentCodec
import com.example.data.local.ChecklistAttachmentItem
import com.example.data.local.ChecklistAttachmentStorage
import com.example.data.local.ChecklistEntity
import com.example.data.local.ChecklistStepEntity
import com.example.data.local.CommandDao
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class ChecklistWithSteps(
    val checklist: ChecklistEntity,
    val steps: List<ChecklistStepEntity>,
    val attachments: List<ChecklistAttachmentItem> = ChecklistAttachmentCodec.decode(checklist.attachmentsJson)
) {
    val totalCount: Int get() = steps.size
    val completedCount: Int get() = steps.count { it.isCompleted }
    val progressFraction: Float
        get() = if (steps.isEmpty()) 0f else completedCount.toFloat() / steps.size.toFloat()
    val progressPercent: Int get() = (progressFraction * 100f).toInt()
    val isAllDone: Boolean get() = steps.isNotEmpty() && completedCount == steps.size
}

class ChecklistRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences? = null,
    private val context: Context? = null
) {
    val allChecklistsFlow: Flow<List<ChecklistEntity>> = dao.observeAllChecklists()
    val allStepsFlow: Flow<List<ChecklistStepEntity>> = dao.observeAllChecklistSteps()

    suspend fun seedStarterRunbooksIfEmpty() {
        if (dao.getAllChecklistsOnce().isNotEmpty()) return
        val now = System.currentTimeMillis()

        val networkTroubleshootId = "starter_net_troubleshoot"
        val onboardingId = "starter_user_onboarding"

        val starterChecklists = listOf(
            ChecklistEntity(
                id = networkTroubleshootId,
                title = "چک‌لیست عیب‌یابی قطعی شبکه و اینترنت",
                category = "عیب‌یابی شبکه",
                description = "مراحل گام‌به‌گام بررسی لایه فیزیکی، DHCP، DNS و مسیریابی هنگام قطع دسترسی کاربران",
                createdAt = now,
                updatedAt = now
            ),
            ChecklistEntity(
                id = onboardingId,
                title = "چک‌لیست آماده‌سازی سیستم همکار جدید (Onboarding)",
                category = "پذیرش همکار جدید",
                description = "بررسی تحویل سخت‌افزار، ساخت حساب دامنه، ایمیل سازمانی، دسترسی VPN و آنتی‌ویروس",
                createdAt = now - 1000L,
                updatedAt = now - 1000L
            )
        )

        val starterSteps = listOf(
            ChecklistStepEntity("step_net_1", networkTroubleshootId, "بررسی اتصال کابل LAN / چراغ لینک یا وضعیت Wi-Fi", false, 0),
            ChecklistStepEntity("step_net_2", networkTroubleshootId, "بررسی دریافت IP معتبر و Gateway با دستور ipconfig / ip addr", false, 1),
            ChecklistStepEntity("step_net_3", networkTroubleshootId, "پینگ گرفتن از Default Gateway و سوئیچ یا روتر داخلی", false, 2),
            ChecklistStepEntity("step_net_4", networkTroubleshootId, "تست پینگ به IP عمومی (مانند 8.8.8.8 یا 4.2.2.4)", false, 3),
            ChecklistStepEntity("step_net_5", networkTroubleshootId, "بررسی عملکرد DNS با دستور nslookup / dig", false, 4),
            ChecklistStepEntity("step_net_6", networkTroubleshootId, "بررسی پورت‌های فایروال یا تنظیمات پروکسی / VPN", false, 5),

            ChecklistStepEntity("step_onb_1", onboardingId, "نصب و به‌روزرسانی سیستم‌عامل و درایورهای اصلی", false, 0),
            ChecklistStepEntity("step_onb_2", onboardingId, "عضویت سیستم در Active Directory یا تنظیم حساب محلی استاندارد", false, 1),
            ChecklistStepEntity("step_onb_3", onboardingId, "ایجاد ایمیل سازمانی و تنظیم دسترسی‌های پوشه مشترک", false, 2),
            ChecklistStepEntity("step_onb_4", onboardingId, "نصب عامل آنتی‌ویروس سازمانی و تایید اتصال به کنسول مدیریت", false, 3),
            ChecklistStepEntity("step_onb_5", onboardingId, "تنظیم VPN و تست اتصال ریموت، پرینتر و نرم‌افزارهای واحد مربوطه", false, 4)
        )

        starterChecklists.forEach { checklist ->
            dao.saveChecklistWithSteps(
                checklist = checklist,
                steps = starterSteps.filter { it.checklistId == checklist.id }
            )
        }
    }

    suspend fun saveChecklistWithSteps(
        existingId: String?,
        title: String,
        category: String,
        description: String,
        stepItems: List<Pair<String?, Pair<String, Boolean>>>,
        attachments: List<ChecklistAttachmentItem> = emptyList()
    ): ChecklistEntity {
        val now = System.currentTimeMillis()
        val id = existingId ?: "chk_${UUID.randomUUID().toString().take(12)}"
        val existingChecklist = existingId?.let { dao.getChecklistById(it) }
        val existingCreatedAt = existingChecklist?.createdAt ?: now
        val cleanAttachments = attachments.distinctBy { it.id }

        val entity = ChecklistEntity(
            id = id,
            title = title.trim(),
            category = category.trim(),
            description = description.trim(),
            createdAt = existingCreatedAt,
            updatedAt = now,
            attachmentsJson = ChecklistAttachmentCodec.encode(cleanAttachments)
        )
        val steps = stepItems.mapIndexed { idx, (stepId, titleAndDone) ->
            ChecklistStepEntity(
                id = stepId?.takeIf { it.isNotBlank() } ?: "step_${UUID.randomUUID().toString().take(12)}",
                checklistId = id,
                title = titleAndDone.first.trim(),
                isCompleted = titleAndDone.second,
                sortOrder = idx
            )
        }
        dao.saveChecklistWithSteps(entity, steps)

        if (context != null && existingChecklist != null) {
            val oldAttachments = ChecklistAttachmentCodec.decode(existingChecklist.attachmentsJson)
            val keptIds = cleanAttachments.map { it.id }.toSet()
            val keptFileNames = cleanAttachments.map { it.fileName }.toSet()
            val removedAttachments = oldAttachments.filter {
                it.id !in keptIds && it.fileName !in keptFileNames
            }
            ChecklistAttachmentStorage.deleteAttachmentFiles(context, removedAttachments)
        }

        preferences?.markSelectiveSyncChangesPending(true)
        return entity
    }

    suspend fun toggleStepCompleted(stepId: String, isCompleted: Boolean) {
        dao.setChecklistStepCompleted(stepId, isCompleted)
        preferences?.markSelectiveSyncChangesPending(true)
    }

    suspend fun resetSteps(checklistId: String) {
        dao.resetChecklistSteps(checklistId, System.currentTimeMillis())
        preferences?.markSelectiveSyncChangesPending(true)
    }

    suspend fun deleteChecklist(checklistId: String) {
        val existing = dao.getChecklistById(checklistId)
        dao.deleteChecklistWithSteps(checklistId)
        if (context != null && existing != null) {
            val existingAttachments = ChecklistAttachmentCodec.decode(existing.attachmentsJson)
            ChecklistAttachmentStorage.deleteAttachmentFiles(context, existingAttachments)
        }
        preferences?.markSelectiveSyncChangesPending(true)
    }
}

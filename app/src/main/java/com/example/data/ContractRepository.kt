package com.example.data

import android.content.Context
import com.example.data.local.AppPreferences
import com.example.data.local.CommandDao
import com.example.data.local.ContractAttachmentCodec
import com.example.data.local.ContractAttachmentStorage
import com.example.data.local.ContractEntity
import com.example.data.local.PersianCalendarUtils
import kotlinx.coroutines.flow.Flow

class ContractRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences? = null,
    private val context: Context? = null
) {
    fun observeAllContracts(): Flow<List<ContractEntity>> = dao.observeAllContracts()

    suspend fun getAllContractsOnce(): List<ContractEntity> = dao.getAllContractsOnce()

    suspend fun getContractById(id: String): ContractEntity? = dao.getContractById(id)

    suspend fun upsertContract(contract: ContractEntity) {
        val previousAttachments = if (context != null) {
            dao.getContractById(contract.id)?.let { existing ->
                ContractAttachmentCodec.decode(existing.attachmentsJson)
            }.orEmpty()
        } else {
            emptyList()
        }

        val normalizedJson = ContractAttachmentCodec.encode(
            ContractAttachmentCodec.decode(contract.attachmentsJson)
        )
        val updated = contract.copy(attachmentsJson = normalizedJson)
        dao.upsertContract(updated)
        preferences?.markSelectiveSyncChangesPending(true)

        if (context != null && previousAttachments.isNotEmpty()) {
            val retainedIds = ContractAttachmentCodec.decode(normalizedJson).map { it.id }.toSet()
            val removed = previousAttachments.filter { it.id !in retainedIds }
            if (removed.isNotEmpty()) {
                ContractAttachmentStorage.deleteAttachmentFiles(context, removed)
            }
        }
    }

    suspend fun removeAttachmentFromContract(
        contractId: String,
        attachmentId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ContractEntity? {
        val current = dao.getContractById(contractId) ?: return null
        val decoded = ContractAttachmentCodec.decode(current.attachmentsJson)
        val removed = decoded.filter { it.id == attachmentId }
        if (removed.isEmpty()) return current
        val remaining = decoded.filterNot { it.id == attachmentId }
        val updated = current.copy(
            attachmentsJson = ContractAttachmentCodec.encode(remaining),
            updatedAt = nowMillis
        )
        dao.upsertContract(updated)
        preferences?.markSelectiveSyncChangesPending(true)
        context?.let { ctx ->
            ContractAttachmentStorage.deleteAttachmentFiles(ctx, removed)
        }
        return updated
    }

    suspend fun renewContractOneYear(
        contractId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ContractEntity? {
        val current = dao.getContractById(contractId) ?: return null
        val todayStart = PersianCalendarUtils.todayStartOfDayMillis(nowMillis)
        val plusOneYearFromEnd = PersianCalendarUtils.addOneJalaliYearToMillis(current.endDateMillis)
        // If contract expired more than a year ago, renew 1 Jalali year from today so it becomes active.
        val nextEndMillis = if (plusOneYearFromEnd <= todayStart) {
            PersianCalendarUtils.addOneJalaliYearToMillis(todayStart)
        } else {
            plusOneYearFromEnd
        }
        val updated = current.copy(
            endDateMillis = nextEndMillis,
            updatedAt = nowMillis
        )
        dao.upsertContract(updated)
        preferences?.markSelectiveSyncChangesPending(true)
        return updated
    }

    suspend fun deleteContract(contractId: String) {
        val existingAttachments = if (context != null) {
            dao.getContractById(contractId)?.let { existing ->
                ContractAttachmentCodec.decode(existing.attachmentsJson)
            }.orEmpty()
        } else {
            emptyList()
        }
        dao.deleteContractById(contractId)
        preferences?.markSelectiveSyncChangesPending(true)
        if (context != null && existingAttachments.isNotEmpty()) {
            ContractAttachmentStorage.deleteAttachmentFiles(context, existingAttachments)
        }
    }
}

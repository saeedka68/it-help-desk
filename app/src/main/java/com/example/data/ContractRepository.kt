package com.example.data

import com.example.data.local.AppPreferences
import com.example.data.local.CommandDao
import com.example.data.local.ContractEntity
import com.example.data.local.PersianCalendarUtils
import kotlinx.coroutines.flow.Flow

class ContractRepository(
    private val dao: CommandDao,
    private val preferences: AppPreferences? = null
) {
    fun observeAllContracts(): Flow<List<ContractEntity>> = dao.observeAllContracts()

    suspend fun getAllContractsOnce(): List<ContractEntity> = dao.getAllContractsOnce()

    suspend fun getContractById(id: String): ContractEntity? = dao.getContractById(id)

    suspend fun upsertContract(contract: ContractEntity) {
        dao.upsertContract(contract)
        preferences?.markSelectiveSyncChangesPending(true)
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

    suspend fun removeAttachmentFromContract(
        contractId: String,
        attachmentId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ContractEntity? {
        val contract = dao.getContractById(contractId) ?: return null
        val items = com.example.data.local.ContractAttachmentCodec.decode(contract.attachmentsJson)
        val updatedItems = items.filterNot { it.id == attachmentId }
        val updated = contract.copy(
            attachmentsJson = com.example.data.local.ContractAttachmentCodec.encode(updatedItems),
            updatedAt = nowMillis
        )
        dao.upsertContract(updated)
        preferences?.markSelectiveSyncChangesPending(true)
        return updated
    }

    suspend fun deleteContract(contractId: String) {
        dao.deleteContractById(contractId)
        preferences?.markSelectiveSyncChangesPending(true)
    }
}

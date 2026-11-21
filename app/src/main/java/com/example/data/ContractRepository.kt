package com.example.data

import com.example.data.local.CommandDao
import com.example.data.local.ContractEntity
import com.example.data.local.PersianCalendarUtils
import kotlinx.coroutines.flow.Flow

class ContractRepository(
    private val dao: CommandDao
) {
    fun observeAllContracts(): Flow<List<ContractEntity>> = dao.observeAllContracts()

    suspend fun getAllContractsOnce(): List<ContractEntity> = dao.getAllContractsOnce()

    suspend fun getContractById(id: String): ContractEntity? = dao.getContractById(id)

    suspend fun upsertContract(contract: ContractEntity) {
        dao.upsertContract(contract)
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
        return updated
    }

    suspend fun deleteContract(contractId: String) {
        dao.deleteContractById(contractId)
    }
}

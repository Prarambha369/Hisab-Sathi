package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.data.database.dao.IrdBillDao
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class IrdBillRepository @Inject constructor(private val irdBillDao: IrdBillDao) {

    fun getAllBills(): Flow<List<IrdBillEntity>> = irdBillDao.getAllBills()

    suspend fun getBillById(id: Long): IrdBillEntity? = irdBillDao.getBillById(id)

    suspend fun getBillForTransaction(transactionId: Long): IrdBillEntity? =
        irdBillDao.getBillForTransaction(transactionId)

    /** Inserts a new bill or updates an existing one (id != 0). */
    suspend fun saveBill(bill: IrdBillEntity): Long =
        if (bill.id == 0L) {
            irdBillDao.insertBill(bill)
        } else {
            irdBillDao.updateBill(bill.copy(updatedAt = LocalDateTime.now()))
            bill.id
        }

    suspend fun deleteBill(id: Long) = irdBillDao.deleteBill(id)

    suspend fun deleteAllBills() = irdBillDao.deleteAllBills()
}

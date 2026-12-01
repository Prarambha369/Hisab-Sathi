package com.prarambha.hisabsathi.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IrdBillDao {

    @Query("SELECT * FROM ird_bills ORDER BY purchase_date DESC, id DESC")
    fun getAllBills(): Flow<List<IrdBillEntity>>

    @Query("SELECT * FROM ird_bills ORDER BY purchase_date DESC, id DESC")
    suspend fun getAllBillsList(): List<IrdBillEntity>

    @Query("SELECT * FROM ird_bills WHERE id = :id")
    suspend fun getBillById(id: Long): IrdBillEntity?

    @Query("SELECT * FROM ird_bills WHERE transaction_id = :transactionId LIMIT 1")
    suspend fun getBillForTransaction(transactionId: Long): IrdBillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBill(bill: IrdBillEntity): Long

    @Update
    suspend fun updateBill(bill: IrdBillEntity)

    @Query("DELETE FROM ird_bills WHERE id = :id")
    suspend fun deleteBill(id: Long)

    @Query("DELETE FROM ird_bills")
    suspend fun deleteAllBills()
}

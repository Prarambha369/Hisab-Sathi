package com.prarambha.hisabsathi.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * A VAT/PAN bill the user is keeping for IRD's Taxpayer Incentive Gift Programme
 * (करदाता प्रोत्साहन उपहार कार्यक्रम, prize.ird.gov.np).
 *
 * Stored on the phone. Details go to IRD only when the user submits the portal's own form in
 * the in-app portal view; the photo is sent only with a prize claim.
 *
 * [transactionId] links the bill to a tracked transaction when there is one. Cash bills often
 * have no SMS, so it is nullable. A row with [status] = [IrdBillStatus.NO_BILL] only records
 * that an eligible transaction had no bill, so it stops being suggested.
 */
@Entity(
    tableName = "ird_bills",
    indices = [Index(value = ["transaction_id"]), Index(value = ["purchase_date"])]
)
data class IrdBillEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "transaction_id") val transactionId: Long? = null,
    @ColumnInfo(name = "seller_name") val sellerName: String,
    @ColumnInfo(name = "seller_pan") val sellerPan: String? = null,
    @ColumnInfo(name = "bill_number") val billNumber: String? = null,
    @ColumnInfo(name = "amount") val amount: BigDecimal,
    @ColumnInfo(name = "purchase_date") val purchaseDate: LocalDateTime,
    /** [IrdPaymentMode] name. */
    @ColumnInfo(name = "payment_mode") val paymentMode: String,
    /** [IrdBillStatus] name. */
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "coupon_number") val couponNumber: String? = null,
    /** IRD fiscal year code returned with the coupon (needed to claim a prize). */
    @ColumnInfo(name = "fiscal_year_code") val fiscalYearCode: String? = null,
    /** Relative path of the bill photo, e.g. `attachments/ird_bill_123.jpg`. */
    @ColumnInfo(name = "photo_path") val photoPath: String? = null,
    @ColumnInfo(name = "note") val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: LocalDateTime = LocalDateTime.now(),
    @ColumnInfo(name = "updated_at") val updatedAt: LocalDateTime = LocalDateTime.now()
)

enum class IrdPaymentMode {
    /** Paid in cash: the bill must be uploaded on prize.ird.gov.np to get a coupon. */
    CASH,
    /** Paid by bank/wallet QR: IRD says these may be entered automatically. */
    QR;

    companion object {
        fun from(value: String?): IrdPaymentMode = entries.firstOrNull { it.name == value } ?: CASH
    }
}

enum class IrdBillStatus {
    /** Bill kept, not uploaded yet. */
    PENDING,
    /** Enrolled on the portal (or auto-entered for QR) and a coupon received. */
    UPLOADED,
    /** The purchase had no VAT/PAN bill; only hides the suggestion. */
    NO_BILL;

    companion object {
        fun from(value: String?): IrdBillStatus = entries.firstOrNull { it.name == value } ?: PENDING
    }
}

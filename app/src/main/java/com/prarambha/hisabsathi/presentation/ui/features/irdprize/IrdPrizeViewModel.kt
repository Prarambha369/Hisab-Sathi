package com.prarambha.hisabsathi.presentation.ui.features.irdprize

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prarambha.hisabsathi.core.Constants
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import com.prarambha.hisabsathi.data.database.entity.IrdBillStatus
import com.prarambha.hisabsathi.data.database.entity.IrdPaymentMode
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.repository.IrdBillRepository
import com.prarambha.hisabsathi.data.repository.TransactionRepository
import com.prarambha.hisabsathi.domain.irdprize.IrdPrizeRules
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class IrdPrizeUiState(
    val isLoading: Boolean = true,
    /** Eligible purchases the user hasn't said anything about yet. */
    val suggestions: List<TransactionEntity> = emptyList(),
    val pending: List<IrdBillEntity> = emptyList(),
    val uploaded: List<IrdBillEntity> = emptyList()
)

/** Form state for the add/edit bill dialog. */
data class IrdBillForm(
    val id: Long = 0,
    val transactionId: Long? = null,
    val sellerName: String = "",
    val sellerPan: String = "",
    val billNumber: String = "",
    val amount: String = "",
    val date: String = LocalDate.now().toString(),
    val paymentMode: IrdPaymentMode = IrdPaymentMode.CASH,
    val status: IrdBillStatus = IrdBillStatus.PENDING,
    val couponNumber: String = "",
    val createdAt: LocalDateTime? = null
) {
    val parsedAmount: BigDecimal? get() = amount.trim().toBigDecimalOrNull()
    val parsedDate: LocalDate? get() = try {
        LocalDate.parse(date.trim())
    } catch (e: DateTimeParseException) {
        null
    }
    val panError: Boolean get() = !IrdPrizeRules.isValidPanOrBlank(sellerPan)
    val canSave: Boolean get() =
        sellerName.isNotBlank() && parsedAmount != null && parsedDate != null && !panError
    /** Purchases on or below Rs 100 or before Shrawan 1 2083 don't count. */
    val isEligible: Boolean get() {
        val a = parsedAmount ?: return false
        val d = parsedDate ?: return false
        return IrdPrizeRules.isEligiblePurchase(a, Constants.DEFAULT_CURRENCY, d.atStartOfDay())
    }
}

@HiltViewModel
class IrdPrizeViewModel @Inject constructor(
    private val irdBillRepository: IrdBillRepository,
    transactionRepository: TransactionRepository
) : ViewModel() {

    private val _form = MutableStateFlow<IrdBillForm?>(null)
    val form: StateFlow<IrdBillForm?> = _form.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<IrdPrizeUiState> = combine(
        transactionRepository.getTransactionsBetweenDates(
            IrdPrizeRules.PROGRAMME_START.atStartOfDay(),
            LocalDateTime.now().plusDays(1)
        ),
        irdBillRepository.getAllBills()
    ) { transactions, bills ->
        val linked = bills.mapNotNull { it.transactionId }.toSet()
        val suggestions = transactions
            .asSequence()
            .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.CREDIT }
            .filter { !it.isSample && it.id !in linked }
            .filter { IrdPrizeRules.isEligiblePurchase(it.amount, it.currency, it.dateTime) }
            .take(MAX_SUGGESTIONS)
            .toList()
        IrdPrizeUiState(
            isLoading = false,
            suggestions = suggestions,
            pending = bills.filter { IrdBillStatus.from(it.status) == IrdBillStatus.PENDING },
            uploaded = bills.filter { IrdBillStatus.from(it.status) == IrdBillStatus.UPLOADED }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IrdPrizeUiState())

    fun startNewBill() {
        _form.value = IrdBillForm()
    }

    fun startBillFromTransaction(txn: TransactionEntity) {
        _form.value = IrdBillForm(
            transactionId = txn.id,
            sellerName = txn.merchantName,
            amount = txn.amount.stripTrailingZeros().toPlainString(),
            date = txn.dateTime.toLocalDate().toString(),
            // Wallet and bank SMS mostly come from QR/online payments.
            paymentMode = if (txn.smsBody != null) IrdPaymentMode.QR else IrdPaymentMode.CASH
        )
    }

    fun editBill(bill: IrdBillEntity) {
        _form.value = IrdBillForm(
            id = bill.id,
            transactionId = bill.transactionId,
            sellerName = bill.sellerName,
            sellerPan = bill.sellerPan.orEmpty(),
            billNumber = bill.billNumber.orEmpty(),
            amount = bill.amount.stripTrailingZeros().toPlainString(),
            date = bill.purchaseDate.toLocalDate().toString(),
            paymentMode = IrdPaymentMode.from(bill.paymentMode),
            status = IrdBillStatus.from(bill.status),
            couponNumber = bill.couponNumber.orEmpty(),
            createdAt = bill.createdAt
        )
    }

    fun updateForm(transform: (IrdBillForm) -> IrdBillForm) {
        _form.value = _form.value?.let(transform)
    }

    fun dismissForm() {
        _form.value = null
    }

    fun saveForm() {
        val f = _form.value ?: return
        val amount = f.parsedAmount ?: return
        val date = f.parsedDate ?: return
        if (!f.canSave) return
        viewModelScope.launch {
            irdBillRepository.saveBill(
                IrdBillEntity(
                    id = f.id,
                    transactionId = f.transactionId,
                    sellerName = f.sellerName.trim(),
                    sellerPan = f.sellerPan.trim().ifBlank { null },
                    billNumber = f.billNumber.trim().ifBlank { null },
                    amount = amount,
                    purchaseDate = date.atStartOfDay(),
                    paymentMode = f.paymentMode.name,
                    status = f.status.name,
                    couponNumber = f.couponNumber.trim().ifBlank { null },
                    createdAt = f.createdAt ?: LocalDateTime.now()
                )
            )
            _form.value = null
            _message.value = if (f.status == IrdBillStatus.UPLOADED) "Marked as uploaded" else "Bill saved"
        }
    }

    /** The purchase had no VAT/PAN bill: stop suggesting it. */
    fun markNoBill(txn: TransactionEntity) {
        viewModelScope.launch {
            irdBillRepository.saveBill(
                IrdBillEntity(
                    transactionId = txn.id,
                    sellerName = txn.merchantName,
                    amount = txn.amount,
                    purchaseDate = txn.dateTime,
                    paymentMode = IrdPaymentMode.CASH.name,
                    status = IrdBillStatus.NO_BILL.name
                )
            )
        }
    }

    fun markUploaded(bill: IrdBillEntity) {
        viewModelScope.launch {
            irdBillRepository.saveBill(bill.copy(status = IrdBillStatus.UPLOADED.name))
            _message.value = "Marked as uploaded. Keep the original bill to claim a prize."
        }
    }

    fun deleteBillById(id: Long) {
        viewModelScope.launch {
            irdBillRepository.deleteBill(id)
            _form.value = null
        }
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        private const val MAX_SUGGESTIONS = 30
    }
}

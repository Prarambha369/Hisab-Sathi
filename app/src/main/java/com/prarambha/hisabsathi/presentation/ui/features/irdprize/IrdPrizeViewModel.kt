package com.prarambha.hisabsathi.presentation.ui.features.irdprize

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prarambha.hisabsathi.core.Constants
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import com.prarambha.hisabsathi.data.database.entity.IrdBillStatus
import com.prarambha.hisabsathi.data.database.entity.IrdPaymentMode
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.irdprize.BillScanner
import com.prarambha.hisabsathi.data.irdprize.IrdBillPhotoStore
import com.prarambha.hisabsathi.data.irdprize.IrdProfile
import com.prarambha.hisabsathi.data.irdprize.IrdProfileStore
import com.prarambha.hisabsathi.data.repository.IrdBillRepository
import com.prarambha.hisabsathi.data.repository.TransactionRepository
import com.prarambha.hisabsathi.domain.irdprize.IrdPrizeRules
import com.prarambha.hisabsathi.domain.irdprize.NepaliDate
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
    val uploaded: List<IrdBillEntity> = emptyList(),
    val profile: IrdProfile = IrdProfile()
) {
    val profileComplete: Boolean
        get() = IrdPrizeRules.isValidName(profile.name) &&
            IrdPrizeRules.isValidMobile(profile.mobile) &&
            IrdPrizeRules.isValidAddress(profile.address)
}

/** Form state for the add/edit bill dialog. */
data class IrdBillForm(
    val id: Long = 0,
    val transactionId: Long? = null,
    val sellerName: String = "",
    val sellerPan: String = "",
    val billNumber: String = "",
    val amount: String = "",
    /** AD, yyyy-mm-dd (what the portal submits). */
    val date: String = LocalDate.now().toString(),
    val paymentMode: IrdPaymentMode = IrdPaymentMode.CASH,
    val status: IrdBillStatus = IrdBillStatus.PENDING,
    val couponNumber: String = "",
    val fiscalYearCode: String = "",
    val photoPath: String? = null,
    /** Photo stored with the saved bill, so a replaced-but-unsaved photo can be cleaned up. */
    val savedPhotoPath: String? = null,
    val createdAt: LocalDateTime? = null,
    /** Shown after a scan: what was read automatically. */
    val scanNote: String? = null
) {
    val parsedAmount: BigDecimal? get() = amount.trim().toBigDecimalOrNull()
    val parsedDate: LocalDate? get() = try {
        LocalDate.parse(date.trim())
    } catch (e: DateTimeParseException) {
        null
    }
    val bsDateLabel: String? get() = parsedDate?.let { NepaliDate.toBs(it) }?.let { "$it BS" }
    val panError: Boolean get() = sellerPan.isNotEmpty() && !IrdPrizeRules.isValidPan(sellerPan)
    val billNumberError: Boolean get() = billNumber.isNotEmpty() && !IrdPrizeRules.isValidBillNumber(billNumber)
    val couponError: Boolean get() = couponNumber.isNotEmpty() && !IrdPrizeRules.isValidCoupon(couponNumber)
    val dateInFuture: Boolean get() = parsedDate?.isAfter(LocalDate.now()) == true
    val canSave: Boolean get() =
        sellerName.isNotBlank() && parsedAmount != null && parsedDate != null && !dateInFuture &&
            IrdPrizeRules.isValidPan(sellerPan) && IrdPrizeRules.isValidBillNumber(billNumber) && !couponError
    /** Purchases under Rs 100 or before Shrawan 1 2083 don't count. */
    val isEligible: Boolean get() {
        val a = parsedAmount ?: return false
        val d = parsedDate ?: return false
        return IrdPrizeRules.isEligiblePurchase(a, Constants.DEFAULT_CURRENCY, d.atStartOfDay())
    }
}

@HiltViewModel
class IrdPrizeViewModel @Inject constructor(
    private val irdBillRepository: IrdBillRepository,
    private val billScanner: BillScanner,
    private val photoStore: IrdBillPhotoStore,
    private val profileStore: IrdProfileStore,
    private val savedStateHandle: SavedStateHandle,
    transactionRepository: TransactionRepository
) : ViewModel() {

    private val _form = MutableStateFlow<IrdBillForm?>(null)
    val form: StateFlow<IrdBillForm?> = _form.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    val canReadText: Boolean get() = billScanner.canReadText

    /** Camera target waiting for the capture result; survives the app being killed behind the camera. */
    private var pendingCapturePath: String?
        get() = savedStateHandle[KEY_PENDING_CAPTURE]
        set(value) {
            savedStateHandle[KEY_PENDING_CAPTURE] = value
        }

    val uiState: StateFlow<IrdPrizeUiState> = combine(
        transactionRepository.getTransactionsBetweenDates(
            IrdPrizeRules.PROGRAMME_START.atStartOfDay(),
            LocalDateTime.now().plusDays(1)
        ),
        irdBillRepository.getAllBills(),
        profileStore.profile
    ) { transactions, bills, profile ->
        val linked = bills.mapNotNull { it.transactionId }.toSet()
        val suggestions = transactions
            .asSequence()
            .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.CREDIT }
            .filter { !it.isSample && it.id !in linked && !isNotAPurchase(it) }
            .filter { IrdPrizeRules.isEligiblePurchase(it.amount, it.currency, it.dateTime) }
            .take(MAX_SUGGESTIONS)
            .toList()
        IrdPrizeUiState(
            isLoading = false,
            suggestions = suggestions,
            pending = bills.filter { IrdBillStatus.from(it.status) == IrdBillStatus.PENDING },
            uploaded = bills.filter { IrdBillStatus.from(it.status) == IrdBillStatus.UPLOADED },
            profile = profile
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IrdPrizeUiState())

    // ---- Bill photos ----

    /** Prepares a file for the camera and returns the Uri to hand to TakePicture. */
    fun createCaptureUri(): Uri {
        val (path, uri) = photoStore.newCaptureTarget()
        pendingCapturePath = path
        return uri
    }

    fun onPhotoCaptured(success: Boolean) {
        val path = pendingCapturePath ?: return
        pendingCapturePath = null
        if (success && photoStore.hasContent(path)) {
            handleNewPhoto(path)
        } else {
            photoStore.delete(path)
        }
    }

    fun onPhotoPicked(uri: Uri?) {
        uri ?: return
        viewModelScope.launch {
            val path = photoStore.importFrom(uri)
            if (path == null) {
                _message.value = "Couldn't open that photo"
            } else {
                handleNewPhoto(path)
            }
        }
    }

    /** New photo: read it, then open (or update) the form with what was found. */
    private fun handleNewPhoto(path: String) {
        val open = _form.value
        val replaced = open?.photoPath?.takeIf { it != path }
        val base = open?.copy(photoPath = path) ?: IrdBillForm(photoPath = path)
        _form.value = base
        if (open != null && replaced != null && replaced != open.savedPhotoPath) photoStore.delete(replaced)
        if (billScanner.needsDownload()) {
            _form.value = base.copy(scanNote = "Downloading the text-reading files (5 MB, one time)…")
        }
        viewModelScope.launch {
            _scanning.value = true
            val result = try {
                billScanner.scan(Uri.fromFile(photoStore.file(path)))
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            } finally {
                _scanning.value = false
            }
            if (result == null) {
                _form.value = (_form.value ?: base).copy(scanNote = "Couldn't read the bill; type the details.")
                return@launch
            }
            val current = _form.value ?: base
            val x = result.extraction
            if (!result.textFound || !x.foundAnything) {
                _form.value = current.copy(
                    scanNote = result.problem
                        ?: "Couldn't read the bill. Try a sharper, well-lit photo, or type the details."
                )
                return@launch
            }
            // Only fill fields the user hasn't typed yet.
            _form.value = current.copy(
                sellerName = current.sellerName.ifBlank { x.sellerName.orEmpty() },
                sellerPan = current.sellerPan.ifBlank { x.sellerPan.orEmpty() },
                billNumber = current.billNumber.ifBlank { x.billNumber.orEmpty() },
                amount = current.amount.ifBlank { x.amount?.stripTrailingZeros()?.toPlainString().orEmpty() },
                date = if (current.id == 0L && current.transactionId == null && x.billDate != null) {
                    x.billDate.toString()
                } else {
                    current.date
                },
                scanNote = buildString {
                    append(if (x.usedAi) "Read on your phone (Tesseract + on-device AI)." else "Read on your phone (Tesseract).")
                    x.billDateBs?.let { append(" Bill date $it BS.") }
                    append(" Check every field against the bill before enrolling.")
                }
            )
        }
    }

    fun removePhotoFromForm() {
        val f = _form.value ?: return
        if (f.photoPath != f.savedPhotoPath) photoStore.delete(f.photoPath)
        _form.value = f.copy(photoPath = null, scanNote = null)
    }

    // ---- Form ----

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
            fiscalYearCode = bill.fiscalYearCode.orEmpty(),
            photoPath = bill.photoPath,
            savedPhotoPath = bill.photoPath,
            createdAt = bill.createdAt
        )
    }

    fun updateForm(transform: (IrdBillForm) -> IrdBillForm) {
        _form.value = _form.value?.let(transform)
    }

    fun dismissForm() {
        val f = _form.value
        // A photo taken but never saved with the bill isn't needed.
        if (f != null && f.photoPath != f.savedPhotoPath) photoStore.delete(f.photoPath)
        _form.value = null
    }

    fun saveForm() {
        val f = _form.value ?: return
        val amount = f.parsedAmount ?: return
        val date = f.parsedDate ?: return
        if (!f.canSave) return
        viewModelScope.launch {
            val previousPhoto = if (f.id != 0L) irdBillRepository.getBillById(f.id)?.photoPath else null
            irdBillRepository.saveBill(
                IrdBillEntity(
                    id = f.id,
                    transactionId = f.transactionId,
                    sellerName = f.sellerName.trim(),
                    sellerPan = f.sellerPan.trim(),
                    billNumber = f.billNumber.trim(),
                    amount = amount,
                    purchaseDate = date.atStartOfDay(),
                    paymentMode = f.paymentMode.name,
                    status = f.status.name,
                    couponNumber = f.couponNumber.trim().ifBlank { null },
                    fiscalYearCode = f.fiscalYearCode.trim().ifBlank { null },
                    photoPath = f.photoPath,
                    createdAt = f.createdAt ?: LocalDateTime.now()
                )
            )
            if (previousPhoto != null && previousPhoto != f.photoPath) photoStore.delete(previousPhoto)
            _form.value = null
            _message.value = if (f.status == IrdBillStatus.UPLOADED) "Marked as enrolled" else "Bill saved"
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
            _message.value = "Marked as enrolled. Keep the original bill to claim a prize."
        }
    }

    fun deleteBillById(id: Long) {
        viewModelScope.launch {
            val photo = irdBillRepository.getBillById(id)?.photoPath
            irdBillRepository.deleteBill(id)
            photoStore.delete(photo)
            _form.value = null
        }
    }

    // ---- Profile ----

    fun saveProfile(profile: IrdProfile) {
        viewModelScope.launch {
            profileStore.save(profile)
            _message.value = "Your details are saved on this phone"
        }
    }

    fun photoFile(path: String) = photoStore.file(path)

    fun showMessage(text: String) {
        _message.value = text
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        /** ATM cash, wallet loads and transfers move money; they never come with a VAT bill. */
        private val NOT_PURCHASE_CATEGORIES = setOf(
            "Cash Withdrawal", "Self Transfer", "Investment", "Credit Bill", "EMI", "Savings", "Lent"
        )
        private val NOT_PURCHASE_WORDS = listOf(
            "atm", "cwdr", "esewa load", "loadesewa", "khalti load", "wallet load", "fund trf",
            "fund transfer", "ibft", "connectips", "connect ips", "self transfer"
        )

        internal fun isNotAPurchase(txn: TransactionEntity): Boolean {
            if (txn.category in NOT_PURCHASE_CATEGORIES) return true
            val text = (txn.merchantName + " " + txn.smsBody.orEmpty()).lowercase()
            return NOT_PURCHASE_WORDS.any { text.contains(it) }
        }

        private const val MAX_SUGGESTIONS = 30
        private const val KEY_PENDING_CAPTURE = "ird_pending_capture"
    }
}

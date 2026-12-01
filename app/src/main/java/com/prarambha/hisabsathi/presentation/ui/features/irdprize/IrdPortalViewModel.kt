package com.prarambha.hisabsathi.presentation.ui.features.irdprize

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import com.prarambha.hisabsathi.data.database.entity.IrdBillStatus
import com.prarambha.hisabsathi.data.irdprize.IrdBillPhotoStore
import com.prarambha.hisabsathi.data.irdprize.IrdProfile
import com.prarambha.hisabsathi.data.irdprize.IrdProfileStore
import com.prarambha.hisabsathi.data.repository.IrdBillRepository
import com.prarambha.hisabsathi.domain.irdprize.FillStatus
import com.prarambha.hisabsathi.domain.irdprize.IrdPortal
import com.prarambha.hisabsathi.domain.irdprize.IrdPrizeRules
import com.prarambha.hisabsathi.domain.irdprize.NepaliDate
import com.prarambha.hisabsathi.domain.irdprize.PortalForm
import com.prarambha.hisabsathi.presentation.navigation.IrdPrizePortal
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IrdPortalUiState(
    val bill: IrdBillEntity? = null,
    val profile: IrdProfile = IrdProfile(),
    val claimMode: Boolean = false,
    /** Coupon read back from the portal after the user submitted. */
    val enrolledCoupon: String? = null,
    /** True when the portal saved a different date than the bill's. */
    val dateDiffers: Boolean = false,
    /** What the page reported after filling the form; null until the form has been filled. */
    val fillStatus: FillStatus? = null
) {
    val adDate: String? get() = bill?.purchaseDate?.toLocalDate()?.let(IrdPrizeRules::formatAd)
    val bsDate: String? get() = bill?.purchaseDate?.toLocalDate()?.let { NepaliDate.toBs(it)?.toString() }
}

@HiltViewModel
class IrdPortalViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val irdBillRepository: IrdBillRepository,
    private val profileStore: IrdProfileStore,
    private val photoStore: IrdBillPhotoStore
) : ViewModel() {

    private val route = savedStateHandle.toRoute<IrdPrizePortal>()

    private val _state = MutableStateFlow(IrdPortalUiState(claimMode = route.claim))
    val state: StateFlow<IrdPortalUiState> = _state.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            val bill = route.billId?.let { irdBillRepository.getBillById(it) }
            _state.update {
                it.copy(
                    bill = bill,
                    profile = profileStore.current(),
                    enrolledCoupon = if (!route.claim) bill?.couponNumber else null
                )
            }
        }
    }

    val portalForm: PortalForm get() = if (_state.value.claimMode) PortalForm.CLAIM else PortalForm.ENROLL

    /**
     * Script that fills the portal's form for this bill, or null when there's nothing to fill
     * (no bill, or the bill is already enrolled).
     */
    fun fillScript(force: Boolean = false): String? {
        val s = _state.value
        if (s.bill == null || (!s.claimMode && s.enrolledCoupon != null)) return null
        val fields = fillFields()
        if (fields.values.all { it.isBlank() }) return null
        return IrdPortal.fillScript(portalForm, fields, if (s.claimMode) null else s.adDate, force)
    }

    /** A new portal page is loading: what the previous page reported no longer applies. */
    fun onPageStarted() {
        if (_state.value.fillStatus != null) _state.update { it.copy(fillStatus = null) }
    }

    /** Receives the result of [IrdPortal.FILL_STATUS_SCRIPT] or of a fill script. */
    fun onFillStatus(jsResult: String?) {
        val status = FillStatus.parse(jsResult) ?: return
        if (status != _state.value.fillStatus) _state.update { it.copy(fillStatus = status) }
    }

    /** The portal's form fields to pre-fill, by their `name`. Empty when there's no bill. */
    fun fillFields(): Map<String, String> {
        val s = _state.value
        val bill = s.bill ?: return emptyMap()
        val amount = bill.amount.stripTrailingZeros().toPlainString()
        return if (s.claimMode) {
            linkedMapOf(
                "prize_coupon_number" to bill.couponNumber.orEmpty(),
                "fiscal_year_code" to bill.fiscalYearCode.orEmpty(),
                "seller_pan_no" to bill.sellerPan.orEmpty(),
                "amount" to amount,
                "name" to s.profile.name,
                "phone_number" to s.profile.mobile,
                "address" to s.profile.address
            )
        } else {
            linkedMapOf(
                "bill_number" to bill.billNumber.orEmpty(),
                "seller_pan_no" to bill.sellerPan.orEmpty(),
                "billed_total_amount" to amount,
                "name" to s.profile.name,
                "mobile_number" to s.profile.mobile,
                "address" to s.profile.address
            )
        }
    }

    /** Uri of the bill photo for the claim form's file picker. */
    fun photoUri(): Uri? = _state.value.bill?.photoPath?.let { photoStore.contentUri(it) }

    val waitingForEnrollment: Boolean
        get() = !_state.value.claimMode && _state.value.bill != null && _state.value.enrolledCoupon == null

    /**
     * Receives the result of [IrdPortal.readHistoryScript]. When the portal has saved an
     * enrollment for this bill, records the coupon and what was actually submitted.
     */
    fun onPortalHistory(jsResult: String?) {
        if (!waitingForEnrollment) return
        val bill = _state.value.bill ?: return
        val enrollments = IrdPortal.parseHistory(jsResult)
        val match = IrdPortal.findEnrollment(enrollments, bill.sellerPan.orEmpty(), bill.billNumber.orEmpty()) ?: return
        viewModelScope.launch {
            val submittedDate = runCatching { LocalDate.parse(match.billDate) }.getOrNull()
            val submittedAmount = match.amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
            val updated = bill.copy(
                status = IrdBillStatus.UPLOADED.name,
                couponNumber = match.couponNumber,
                fiscalYearCode = match.fiscalYearCode.ifBlank { null },
                // Keep what IRD has on record, not what the app intended.
                purchaseDate = submittedDate?.atStartOfDay() ?: bill.purchaseDate,
                amount = submittedAmount ?: bill.amount
            )
            irdBillRepository.saveBill(updated)
            _state.update {
                it.copy(
                    bill = updated,
                    enrolledCoupon = match.couponNumber,
                    dateDiffers = submittedDate != null && submittedDate != bill.purchaseDate.toLocalDate()
                )
            }
            _message.value = "Coupon ${match.couponNumber} saved. Keep the original bill."
        }
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun clearMessage() {
        _message.value = null
    }
}

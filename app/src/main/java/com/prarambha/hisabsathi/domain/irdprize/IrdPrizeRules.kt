package com.prarambha.hisabsathi.domain.irdprize

import com.prarambha.hisabsathi.core.Constants
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Rules of IRD's Taxpayer Incentive Gift Programme (करदाता प्रोत्साहन उपहार कार्यक्रम), FY 2083/84.
 *
 * The validation mirrors the official portal (prize.ird.gov.np) so a bill that passes here is
 * accepted there: seller PAN exactly 9 digits, bill number 1-40 of [0-9A-Za-z./_-], amount at
 * least NPR 100.00, bill date not in the future, manual enrollment for cash payments only, and
 * a 12-digit prize coupon. Prize amounts and draw dates change, so the UI links to the portal.
 */
object IrdPrizeRules {

    /** Official portal. Never link look-alike domains. */
    const val PORTAL_HOST = "prize.ird.gov.np"
    const val PORTAL_URL = "https://$PORTAL_HOST"

    /** Shrawan 1, 2083 BS: purchases from this day count. */
    val PROGRAMME_START: LocalDate = LocalDate.of(2026, 7, 17)

    /** The portal rejects bills below NPR 100.00 ("at least", not "over"). */
    val MINIMUM_AMOUNT: BigDecimal = BigDecimal("100")

    private val PAN_REGEX = Regex("^\\d{9}$")
    private val BILL_NUMBER_REGEX = Regex("^[0-9A-Za-z][0-9A-Za-z./_\\-]{0,39}$")
    private val COUPON_REGEX = Regex("^\\d{12}$")
    private val MOBILE_REGEX = Regex("^\\d{7,15}$")
    private val AD_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** True when a purchase meets the programme's amount, currency and date rules. */
    fun isEligiblePurchase(amount: BigDecimal, currency: String, date: LocalDateTime): Boolean =
        currency.equals(Constants.DEFAULT_CURRENCY, ignoreCase = true) &&
            amount >= MINIMUM_AMOUNT &&
            !date.toLocalDate().isBefore(PROGRAMME_START)

    fun isValidPan(pan: String?): Boolean = pan != null && PAN_REGEX.matches(pan.trim())

    fun isValidPanOrBlank(pan: String?): Boolean = pan.isNullOrBlank() || isValidPan(pan)

    fun isValidBillNumber(billNumber: String?): Boolean =
        billNumber != null && BILL_NUMBER_REGEX.matches(billNumber.trim())

    fun isValidCoupon(coupon: String?): Boolean = coupon != null && COUPON_REGEX.matches(coupon.trim())

    fun isValidMobile(mobile: String?): Boolean = mobile != null && MOBILE_REGEX.matches(mobile.trim())

    /** The portal's own rules for its name and address fields. */
    fun isValidName(name: String?): Boolean = name != null && name.trim().length in 2..120

    fun isValidAddress(address: String?): Boolean = address != null && address.trim().length in 5..250

    /** Keeps only digits, so "६०१ २३४ ५६७" style input and spaces still work. */
    fun normalizePan(input: String): String = BillTextParser.normalizeDigits(input).filter(Char::isDigit).take(9)

    /** Bill numbers the way the portal compares them: no spaces, upper case. */
    fun normalizeBillNumber(input: String): String = input.replace(Regex("\\s+"), "").uppercase()

    fun formatAd(date: LocalDate): String = date.format(AD_FORMAT)

    /** Text the user can paste while filling the portal form. */
    fun copyText(
        sellerName: String,
        sellerPan: String?,
        billNumber: String?,
        amount: BigDecimal,
        date: LocalDateTime
    ): String = buildString {
        appendLine("Seller: $sellerName")
        if (!sellerPan.isNullOrBlank()) appendLine("Seller PAN/VAT: $sellerPan")
        if (!billNumber.isNullOrBlank()) appendLine("Bill no: $billNumber")
        val ad = date.toLocalDate()
        val bs = NepaliDate.toBs(ad)
        appendLine("Date: ${formatAd(ad)} AD" + (bs?.let { " ($it BS)" } ?: ""))
        append("Amount: ${amount.stripTrailingZeros().toPlainString()}")
    }
}

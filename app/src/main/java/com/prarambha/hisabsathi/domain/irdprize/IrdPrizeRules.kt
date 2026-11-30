package com.prarambha.hisabsathi.domain.irdprize

import com.prarambha.hisabsathi.core.Constants
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Rules of IRD's Taxpayer Incentive Gift Programme (करदाता प्रोत्साहन उपहार कार्यक्रम) as
 * announced for FY 2083/84. Only the facts every report agrees on are hard-coded here; prize
 * amounts and draw dates change, so the UI sends people to the official portal for those.
 */
object IrdPrizeRules {

    /** Official portal. Never link look-alike domains. */
    const val PORTAL_URL = "https://prize.ird.gov.np"

    /** Shrawan 1, 2083 BS: purchases from this day count. */
    val PROGRAMME_START: LocalDate = LocalDate.of(2026, 7, 17)

    /** A single purchase must be over Rs 100. */
    val MINIMUM_AMOUNT: BigDecimal = BigDecimal("100")

    private val PAN_REGEX = Regex("^\\d{9}$")
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** True when a purchase meets the programme's amount, currency and date rules. */
    fun isEligiblePurchase(amount: BigDecimal, currency: String, date: LocalDateTime): Boolean =
        currency.equals(Constants.DEFAULT_CURRENCY, ignoreCase = true) &&
            amount > MINIMUM_AMOUNT &&
            !date.toLocalDate().isBefore(PROGRAMME_START)

    /** Nepal PAN/VAT numbers are 9 digits. Blank is allowed (the user may add it later). */
    fun isValidPanOrBlank(pan: String?): Boolean =
        pan.isNullOrBlank() || PAN_REGEX.matches(pan.trim())

    /** Keeps only digits, so "६०१ २३४ ५६७" style input and spaces still work. */
    fun normalizePan(input: String): String = buildString {
        input.forEach { c ->
            when (c) {
                in '0'..'9' -> append(c)
                in '०'..'९' -> append('0' + (c - '०'))
            }
        }
    }.take(9)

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
        appendLine("Date (AD): ${date.format(DATE_FORMAT)}")
        append("Amount: ${amount.stripTrailingZeros().toPlainString()}")
    }
}

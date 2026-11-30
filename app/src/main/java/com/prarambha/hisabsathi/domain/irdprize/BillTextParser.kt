package com.prarambha.hisabsathi.domain.irdprize

import java.math.BigDecimal
import java.time.LocalDate

/** Fields read from a bill photo. Anything null wasn't found and must be typed by the user. */
data class BillExtraction(
    val sellerName: String? = null,
    val sellerPan: String? = null,
    val billNumber: String? = null,
    /** Gregorian date (the portal's bill_date is AD). */
    val billDate: LocalDate? = null,
    /** The date as printed, when the bill used Bikram Sambat. */
    val billDateBs: BsDate? = null,
    val amount: BigDecimal? = null,
    /** True when an on-device AI model filled at least one field. */
    val usedAi: Boolean = false
) {
    val foundAnything: Boolean
        get() = sellerName != null || sellerPan != null || billNumber != null || billDate != null || amount != null

    /** Keeps this extraction's values and fills only the gaps from [other]. */
    fun fillGapsFrom(other: BillExtraction): BillExtraction = copy(
        sellerName = sellerName ?: other.sellerName,
        sellerPan = sellerPan ?: other.sellerPan,
        billNumber = billNumber ?: other.billNumber,
        billDate = billDate ?: other.billDate,
        billDateBs = if (billDate != null) billDateBs else other.billDateBs,
        amount = amount ?: other.amount
    )
}

/**
 * Reads seller, PAN, bill number, date and total from OCR text of a Nepali VAT/PAN bill.
 *
 * Deterministic and offline, so it works without any AI model; the optional on-device model
 * only fills what this misses (see [BillAiPrompt]).
 */
object BillTextParser {

    private val PAN_LABEL = Regex(
        "(?i)(\\bpan\\b|\\bvat\\b|p\\.a\\.n|v\\.a\\.t|स्थायी\\s*लेखा|स्था\\.?\\s*ले\\.?|मु\\.?\\s*अ\\.?\\s*क|मूल्य\\s*अभिवृद्धि)"
    )
    private val BUYER_LABEL = Regex(
        "(?i)(buyer|customer|purchaser|client|party|consumer|क्रेता|ग्राहक|खरिदकर्ता)"
    )
    /** 9 digits, optionally grouped 3-3-3 with spaces or dashes. */
    private val PAN_DIGITS = Regex("(?<![\\d])(\\d{3}[\\s-]?\\d{3}[\\s-]?\\d{3})(?![\\d])")

    private val BILL_NO = Regex(
        "(?i)(?:tax\\s*invoice|invoice|inv|bill|receipt|voucher|बिल|बीजक|रसिद)\\s*" +
            "(?:number|num|no|#|नम्बर|नं)\\.?\\s*[:：.\\-#]?\\s*([0-9A-Za-z][0-9A-Za-z./_\\-]{0,39})"
    )
    private val BILL_NO_SHAPE = Regex("^[0-9A-Za-z][0-9A-Za-z./_\\-]{0,39}$")

    private val DATE_LABEL = Regex("(?i)(date|dated|miti|मिति|dt\\b)")
    private val YMD = Regex("(?<!\\d)(\\d{4})\\s*[-/.]\\s*(\\d{1,2})\\s*[-/.]\\s*(\\d{1,2})(?!\\d)")
    private val DMY = Regex("(?<!\\d)(\\d{1,2})\\s*[-/.]\\s*(\\d{1,2})\\s*[-/.]\\s*(\\d{4})(?!\\d)")

    private val GRAND_TOTAL = Regex(
        "(?i)(grand\\s*total|net\\s*total|net\\s*amount|total\\s*amount|amount\\s*payable|" +
            "net\\s*payable|total\\s*payable|bill\\s*amount|कुल\\s*जम्मा|कुल\\s*रकम|जम्मा\\s*रकम|भुक्तानी\\s*रकम)"
    )
    private val TOTAL = Regex("(?i)(total|जम्मा|कुल)")
    private val NOT_TOTAL = Regex("(?i)(sub\\s*-?\\s*total|total\\s*qty|total\\s*quantity|total\\s*items?|discount|vat\\s*amount|taxable|tax\\s*amount|in\\s*words|तिर्न\\s*बाँकी)")
    private val AMOUNT = Regex("(?<![\\d.,])(\\d{1,3}(?:,\\d{2,3})+(?:\\.\\d{1,2})?|\\d+\\.\\d{1,2}|\\d{3,7})(?![\\d,])")

    private val HEADER_NOISE = Regex(
        "(?i)(tax\\s*invoice|abbreviated|invoice|estimate|bill\\s*of\\s*supply|receipt|" +
            "\\bpan\\b|\\bvat\\b|phone|\\btel\\b|mobile|email|www\\.|https?:|date|miti|copy|original|" +
            "कर\\s*बीजक|बीजक|बिल|फोन|मिति|स्थायी)"
    )

    fun parse(rawText: String, today: LocalDate = LocalDate.now()): BillExtraction {
        val text = normalizeDigits(rawText)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val (ad, bs) = findDate(lines, today)
        return BillExtraction(
            sellerName = findSellerName(lines),
            sellerPan = findSellerPan(lines),
            billNumber = findBillNumber(lines),
            billDate = ad,
            billDateBs = bs,
            amount = findTotal(lines)
        )
    }

    /** Converts Devanagari digits to ASCII so the regexes see one alphabet. */
    fun normalizeDigits(s: String): String = buildString(s.length) {
        s.forEach { c -> append(if (c in '०'..'९') '0' + (c - '०') else c) }
    }

    fun findSellerPan(lines: List<String>): String? {
        fun pansIn(line: String) = PAN_DIGITS.findAll(line).map { it.groupValues[1].filter(Char::isDigit) }

        // 1. A PAN/VAT label on a line that isn't about the buyer, number on the same or next line.
        lines.forEachIndexed { i, line ->
            if (PAN_LABEL.containsMatchIn(line) && !BUYER_LABEL.containsMatchIn(line)) {
                pansIn(line).firstOrNull()?.let { return it }
                lines.getOrNull(i + 1)?.takeIf { !BUYER_LABEL.containsMatchIn(it) }
                    ?.let { next -> pansIn(next).firstOrNull()?.let { return it } }
            }
        }
        // 2. Any standalone 9-digit number outside buyer lines (phones are 10 digits).
        return lines.asSequence()
            .filter { !BUYER_LABEL.containsMatchIn(it) }
            .flatMap { line -> PAN_DIGITS.findAll(line).map { it.groupValues[1] } }
            .firstOrNull { !it.contains(' ') && !it.contains('-') }
    }

    fun findBillNumber(lines: List<String>): String? {
        for (line in lines) {
            if (BUYER_LABEL.containsMatchIn(line) && !line.contains("invoice", ignoreCase = true)) continue
            val m = BILL_NO.find(line) ?: continue
            val candidate = m.groupValues[1].trimEnd('.', '-', '/')
            if (candidate.isNotEmpty() && BILL_NO_SHAPE.matches(candidate) && candidate.any(Char::isDigit)) {
                return candidate
            }
        }
        return null
    }

    /** Returns (AD date, BS date if the bill printed BS). Future dates are ignored. */
    fun findDate(lines: List<String>, today: LocalDate): Pair<LocalDate?, BsDate?> {
        val labelled = lines.filter { DATE_LABEL.containsMatchIn(it) }
        for (group in listOf(labelled, lines)) {
            for (line in group) {
                YMD.findAll(line).forEach { m ->
                    val (y, mo, d) = m.destructured
                    resolveDate(y.toInt(), mo.toInt(), d.toInt(), today)?.let { return it }
                }
                DMY.findAll(line).forEach { m ->
                    val (d, mo, y) = m.destructured
                    resolveDate(y.toInt(), mo.toInt(), d.toInt(), today)?.let { return it }
                }
            }
        }
        return null to null
    }

    private fun resolveDate(y: Int, m: Int, d: Int, today: LocalDate): Pair<LocalDate, BsDate?>? {
        return when (y) {
            in 2060..2099 -> {
                val ad = NepaliDate.toAd(y, m, d) ?: return null
                if (ad.isAfter(today)) null else ad to BsDate(y, m, d)
            }
            in 2000..2059 -> {
                val ad = runCatching { LocalDate.of(y, m, d) }.getOrNull() ?: return null
                if (ad.isAfter(today)) null else ad to null
            }
            else -> null
        }
    }

    fun findTotal(lines: List<String>): BigDecimal? {
        fun amountsIn(line: String): List<BigDecimal> =
            AMOUNT.findAll(line).mapNotNull { it.value.replace(",", "").toBigDecimalOrNull() }
                .filter { it > BigDecimal.ZERO }.toList()

        fun amountNear(i: Int): BigDecimal? =
            amountsIn(lines[i]).lastOrNull() ?: lines.getOrNull(i + 1)?.let { amountsIn(it).lastOrNull() }

        // Grand/net total wins; take the last such line (totals are at the bottom).
        lines.indices.reversed().forEach { i ->
            if (GRAND_TOTAL.containsMatchIn(lines[i]) && !NOT_TOTAL.containsMatchIn(lines[i])) {
                amountNear(i)?.let { return it }
            }
        }
        // Otherwise the largest plain "Total".
        val totals = lines.indices.filter { TOTAL.containsMatchIn(lines[it]) && !NOT_TOTAL.containsMatchIn(lines[it]) }
            .mapNotNull { amountNear(it) }
        return totals.maxOrNull()
    }

    fun findSellerName(lines: List<String>): String? =
        lines.take(6).firstOrNull { line ->
            line.count(Char::isLetter) >= 3 &&
                !HEADER_NOISE.containsMatchIn(line) &&
                line.count(Char::isDigit) <= 2
        }?.take(80)
}

package com.prarambha.hisabsathi.domain.irdprize

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Prompt and response handling for the optional on-device model (Qwen etc.) that fills fields
 * [BillTextParser] could not find.
 *
 * Small models hallucinate, so every value is checked against the OCR text: a PAN, bill number,
 * amount or date is accepted only if it actually appears there.
 */
object BillAiPrompt {

    /** Leaves room for the answer in the smallest (1280-token) context. */
    const val MAX_OCR_CHARS = 1800

    fun build(ocrText: String): String {
        val text = BillTextParser.normalizeDigits(ocrText).take(MAX_OCR_CHARS)
        return """
            You read text from a photo of a Nepali VAT or PAN bill. Reply with only one JSON object:
            {"seller_name": "", "seller_pan": "", "bill_number": "", "bill_date": "", "total_amount": ""}
            Rules:
            - seller_pan is the SELLER's 9-digit PAN/VAT number, not the buyer's.
            - bill_date exactly as printed, as yyyy-mm-dd (it may be Bikram Sambat, e.g. 2083-04-05).
            - total_amount is the final amount paid (grand total), digits only.
            - Use "" for anything not in the text. Do not guess.
            Bill text:
            $text
        """.trimIndent()
    }

    private fun field(json: String, key: String): String? =
        Regex("\"$key\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|[0-9][0-9.,]*)")
            .find(json)
            ?.let { m -> m.groups[2]?.value ?: m.groupValues[1] }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    /** Parses the model's reply, keeping only values that can be found in [ocrText]. */
    fun parse(response: String, ocrText: String, today: LocalDate = LocalDate.now()): BillExtraction {
        val start = response.indexOf('{')
        val end = response.lastIndexOf('}')
        if (start < 0 || end <= start) return BillExtraction()
        val json = BillTextParser.normalizeDigits(response.substring(start, end + 1))
        val text = BillTextParser.normalizeDigits(ocrText)
        val textDigits = text.filter(Char::isDigit)
        val textCompact = text.replace(Regex("\\s+"), "").uppercase()

        val pan = field(json, "seller_pan")?.filter(Char::isDigit)
            ?.takeIf { it.length == 9 && textDigits.contains(it) }

        val billNumber = field(json, "bill_number")?.replace(Regex("\\s+"), "")
            ?.takeIf { it.length in 1..40 && it.any(Char::isDigit) && textCompact.contains(it.uppercase()) }
            ?.takeIf { Regex("^[0-9A-Za-z][0-9A-Za-z./_\\-]{0,39}$").matches(it) }

        val amount = field(json, "total_amount")?.replace(",", "")?.toBigDecimalOrNull()
            ?.takeIf { it > BigDecimal.ZERO && amountInText(it, text) }

        var bs: BsDate? = null
        val date = field(json, "bill_date")?.let { raw ->
            val m = Regex("(\\d{4})\\D(\\d{1,2})\\D(\\d{1,2})").find(raw) ?: return@let null
            val (y, mo, d) = m.destructured
            if (!textDigits.contains(y)) return@let null
            val yi = y.toInt()
            if (yi in 2060..2099) {
                NepaliDate.toAd(yi, mo.toInt(), d.toInt())?.also { bs = BsDate(yi, mo.toInt(), d.toInt()) }
            } else {
                runCatching { LocalDate.of(yi, mo.toInt(), d.toInt()) }.getOrNull()
            }
        }?.takeIf { !it.isAfter(today) }

        val seller = field(json, "seller_name")?.take(80)?.takeIf { name ->
            val firstWord = name.split(Regex("\\s+")).firstOrNull { it.length >= 3 } ?: return@takeIf false
            text.contains(firstWord, ignoreCase = true)
        }

        return BillExtraction(
            sellerName = seller,
            sellerPan = pan,
            billNumber = billNumber,
            billDate = date,
            billDateBs = if (date != null) bs else null,
            amount = amount,
            usedAi = listOf(seller, pan, billNumber, date, amount).any { it != null }
        )
    }

    private fun amountInText(amount: BigDecimal, text: String): Boolean {
        val plain = amount.stripTrailingZeros().toPlainString()
        val compact = text.replace(",", "")
        return Regex("(?<![\\d.])${Regex.escape(plain)}(?:\\.0{1,2})?(?![\\d])").containsMatchIn(compact) ||
            Regex("(?<![\\d.])${Regex.escape(amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())}(?![\\d])").containsMatchIn(compact)
    }
}

package com.prarambha.hisabsathi.domain.irdprize

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BillTextParserTest {

    private val today = LocalDate.of(2026, 8, 30)

    private val vatInvoice = """
        HIMALAYAN JAVA COFFEE PVT. LTD.
        Thamel, Kathmandu
        VAT No: 601 234 567
        TAX INVOICE
        Invoice No: HJ-2083/1245
        Date: 2083/05/10
        Buyer's PAN: 309876543
        Cappuccino x2          560.00
        Sub Total              560.00
        VAT 13%                 72.80
        Grand Total            632.80
    """.trimIndent()

    @Test
    fun `reads a typical VAT invoice`() {
        val r = BillTextParser.parse(vatInvoice, today)
        assertEquals("HIMALAYAN JAVA COFFEE PVT. LTD.", r.sellerName)
        assertEquals("601234567", r.sellerPan)
        assertEquals("HJ-2083/1245", r.billNumber)
        assertEquals(BsDate(2083, 5, 10), r.billDateBs)
        assertEquals(NepaliDate.toAd(2083, 5, 10), r.billDate)
        assertEquals(BigDecimal("632.80"), r.amount)
    }

    @Test
    fun `reads Devanagari digits and labels`() {
        val text = """
            श्री राम किराना पसल
            स्थायी लेखा नं. ३०१२३४५६७
            बिल नं: १२३
            मिति: २०८३-०५-०१
            कुल जम्मा रु. १,२५०.००
        """.trimIndent()
        val r = BillTextParser.parse(text, today)
        assertEquals("श्री राम किराना पसल", r.sellerName)
        assertEquals("301234567", r.sellerPan)
        assertEquals("123", r.billNumber)
        assertEquals(BsDate(2083, 5, 1), r.billDateBs)
        assertEquals(BigDecimal("1250.00"), r.amount)
    }

    @Test
    fun `AD dates, Bill Number label and largest total`() {
        val text = """
            Bhatbhateni Supermarket
            PAN: 600012345
            Bill Number: 7788
            Date: 21/08/2026
            Total Qty 3
            Total 1,130.00
        """.trimIndent()
        val r = BillTextParser.parse(text, today)
        assertEquals("7788", r.billNumber)
        assertEquals(LocalDate.of(2026, 8, 21), r.billDate)
        assertNull(r.billDateBs)
        assertEquals(BigDecimal("1130.00"), r.amount)
    }

    @Test
    fun `ignores buyer PAN, phone numbers and future dates`() {
        val text = """
            Some Store
            Phone: 9801234567
            Customer PAN: 309876543
            Date: 2090-01-01
        """.trimIndent()
        val r = BillTextParser.parse(text, today)
        assertNull(r.sellerPan)
        assertNull(r.billDate)
    }

    @Test
    fun `AI reply is accepted only where it matches the text`() {
        val reply = """Here you go: {"seller_name": "Himalayan Java", "seller_pan": "601234567",
            "bill_number": "HJ-2083/1245", "bill_date": "2083-05-10", "total_amount": "632.80"}"""
        val r = BillAiPrompt.parse(reply, vatInvoice, today)
        assertEquals("601234567", r.sellerPan)
        assertEquals("HJ-2083/1245", r.billNumber)
        assertEquals(BigDecimal("632.80"), r.amount)
        assertEquals(BsDate(2083, 5, 10), r.billDateBs)
        assertTrue(r.usedAi)

        val made_up = """{"seller_pan": "123123123", "bill_number": "X99", "total_amount": "9999"}"""
        val bad = BillAiPrompt.parse(made_up, vatInvoice, today)
        assertNull(bad.sellerPan)
        assertNull(bad.billNumber)
        assertNull(bad.amount)
    }
}

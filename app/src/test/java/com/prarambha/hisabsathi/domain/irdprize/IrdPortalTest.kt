package com.prarambha.hisabsathi.domain.irdprize

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IrdPortalTest {

    @Test
    fun `jsString escapes quotes, backslashes, newlines and script tags`() {
        assertEquals("\"a\\\"b\\\\c\\nd\\u003c/script\\u003e\"", IrdPortal.jsString("a\"b\\c\nd</script>"))
    }

    @Test
    fun `fill script never touches the honeypot and skips blanks`() {
        val js = IrdPortal.fillScript(
            PortalForm.ENROLL,
            linkedMapOf("bill_number" to "INV-1", "company_website" to "x", "address" to "", "name" to "Ram")
        )
        assertTrue(js.contains("[\"bill_number\",\"INV-1\"]"))
        assertTrue(js.contains("[\"name\",\"Ram\"]"))
        assertFalse(js.contains("company_website"))
        assertFalse(js.contains("[\"address\""))
    }

    @Test
    fun `fill script waits for a field only its own form has`() {
        // The enroll and claim forms share seller_pan_no, name and address; the claim form is
        // only on screen after tapping Claim in the Winner list.
        val claim = IrdPortal.fillScript(PortalForm.CLAIM, mapOf("seller_pan_no" to "601234567", "name" to "Ram"))
        assertTrue(claim.contains("form:\"prize_coupon_number\""))
        val enroll = IrdPortal.fillScript(PortalForm.ENROLL, mapOf("seller_pan_no" to "601234567"))
        assertTrue(enroll.contains("form:\"bill_number\""))
    }

    @Test
    fun `fill script sets the bill date only on the enroll form`() {
        val fields = mapOf("bill_number" to "INV-1")
        assertTrue(IrdPortal.fillScript(PortalForm.ENROLL, fields, "2026-08-01").contains("date:\"2026-08-01\""))
        assertTrue(IrdPortal.fillScript(PortalForm.CLAIM, fields, "2026-08-01").contains("date:null"))
        assertTrue(IrdPortal.fillScript(PortalForm.ENROLL, fields, "01/08/2026").contains("date:null"))
        assertTrue(IrdPortal.fillScript(PortalForm.ENROLL, fields, null).contains("date:null"))
    }

    @Test
    fun `fill script with no values does not index an empty list`() {
        val js = IrdPortal.fillScript(PortalForm.ENROLL, mapOf("bill_number" to ""))
        assertTrue(js.contains("fields:[]"))
        assertFalse(js.contains("fields[0]"))
    }

    @Test
    fun `only Fill again clears the filled marker`() {
        val fields = mapOf("bill_number" to "INV-1")
        assertFalse(IrdPortal.fillScript(PortalForm.ENROLL, fields).contains("__hisabFilled=null"))
        assertTrue(IrdPortal.fillScript(PortalForm.ENROLL, fields, force = true).contains("__hisabFilled=null"))
    }

    @Test
    fun `automatic fills keep what is already typed, Fill again overwrites`() {
        val fields = mapOf("bill_number" to "INV-1")
        assertTrue(IrdPortal.fillScript(PortalForm.ENROLL, fields).contains("force:false"))
        assertTrue(IrdPortal.fillScript(PortalForm.ENROLL, fields, force = true).contains("force:true"))
        val js = IrdPortal.fillScript(PortalForm.ENROLL, fields, "2026-08-01")
        assertTrue(js.contains("if(force||!el.value)setVal(el,f[1]);"))
        // The date is only changed while the picker still shows its default (today = max).
        assertTrue(js.contains("p.value===p.max"))
    }

    @Test
    fun `fill script is valid in a raw string`() {
        val js = IrdPortal.fillScript(PortalForm.ENROLL, mapOf("bill_number" to "INV-1"), "2026-08-01")
        assertTrue(js.contains("indexOf('__reactFiber$')"))
        assertTrue(js.contains("/^\\d{4}-\\d{2}-\\d{2}$/"))
    }

    @Test
    fun `parses fill status`() {
        assertEquals(FillStatus(6, dateSet = true, dateManual = false), FillStatus.parse("\"filled:6:date-set\""))
        assertEquals(FillStatus(4, dateSet = false, dateManual = true), FillStatus.parse("filled:4:date-manual"))
        assertEquals(FillStatus(7, dateSet = false, dateManual = false), FillStatus.parse("\"filled:7:date-none\""))
        assertNull(FillStatus.parse("\"waiting\""))
        assertNull(FillStatus.parse("null"))
        assertNull(FillStatus.parse(null))
    }

    @Test
    fun `parses the portal's saved history as evaluateJavascript returns it`() {
        // Shape written by the portal (di()/qb()): newest first, amount as a number.
        val history = """{"enrollments":[{"id":"VID-7","couponNumber":"123456789012","fiscalYearCode":"2083/84",""" +
            """"sellerPan":"601234567","billNo":"INV-42","billDate":"2026-08-02","paymentAmount":632.8},""" +
            """{"couponNumber":"","billNo":"X"}],"claims":[]}"""
        // evaluateJavascript wraps the localStorage string in a JSON string literal.
        val jsResult = com.google.gson.Gson().toJson(history)
        val list = IrdPortal.parseHistory(jsResult)
        assertEquals(2, list.size)
        assertEquals(PortalEnrollment("123456789012", "2083/84", "601234567", "INV-42", "2026-08-02", "632.8"), list[0])
        assertEquals("123456789012", IrdPortal.findEnrollment(list, "601234567", "inv-42")?.couponNumber)
    }

    @Test
    fun `bad history gives no enrollments`() {
        assertTrue(IrdPortal.parseHistory(null).isEmpty())
        assertTrue(IrdPortal.parseHistory("null").isEmpty())
        assertTrue(IrdPortal.parseHistory("\"not json\"").isEmpty())
        assertTrue(IrdPortal.parseHistory("\"{\\\"claims\\\":[]}\"").isEmpty())
        assertTrue(IrdPortal.parseHistory("{").isEmpty())
    }

    @Test
    fun `finds the enrollment the way the portal compares bills`() {
        val list = listOf(
            PortalEnrollment("111111111111", "2083/84", "601234567", "OTHER", "2026-08-01", "500"),
            PortalEnrollment("222222222222", "2083/84", "601234567", "inv-42", "2026-08-02", "632.8")
        )
        assertEquals("222222222222", IrdPortal.findEnrollment(list, "601 234 567", "INV - 42")?.couponNumber)
        assertNull(IrdPortal.findEnrollment(list, "601234567", "INV-43"))
        assertNull(IrdPortal.findEnrollment(list, "", ""))
    }
}

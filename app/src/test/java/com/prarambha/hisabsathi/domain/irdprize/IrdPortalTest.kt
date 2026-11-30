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
            linkedMapOf("bill_number" to "INV-1", "company_website" to "x", "address" to "", "name" to "Ram")
        )
        assertTrue(js.contains("[\"bill_number\",\"INV-1\"]"))
        assertTrue(js.contains("[\"name\",\"Ram\"]"))
        assertFalse(js.contains("company_website"))
        assertFalse(js.contains("\"address\""))
    }

    @Test
    fun `finds the enrollment the way the portal compares bills`() {
        val list = listOf(
            PortalEnrollment("111111111111", "2083/84", "601234567", "OTHER", "2026-08-01", "500"),
            PortalEnrollment("222222222222", "2083/84", "601234567", "inv-42", "2026-08-02", "632.8")
        )
        assertEquals("222222222222", IrdPortal.findEnrollment(list, "601 234 567", "INV - 42")?.couponNumber)
        assertNull(IrdPortal.findEnrollment(list, "601234567", "INV-43"))
    }
}

package com.prarambha.parser.core.bank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class BankSupportTest {

    @Test
    fun `every parser has a support entry and every supported entry has a parser`() {
        val parserNames = BankParserFactory.getAllParsers().map { it.getBankName() }.toSet()
        val supportedNames = BankSupport.supported.map { it.name }.toSet()
        assertEquals(parserNames, supportedNames)
    }

    @Test
    fun `supported entries list at least one template, waiting ones none`() {
        BankSupport.entries.forEach { entry ->
            assertEquals(entry.isSupported, entry.templates.isNotEmpty(), entry.name)
        }
    }

    @Test
    fun `docs chart lists every entry with its status`() {
        val doc = listOf(File("../docs/BANK_SUPPORT.md"), File("docs/BANK_SUPPORT.md")).first { it.exists() }.readText()
        val chart = doc.substringAfter("<!-- support-chart:start -->").substringBefore("<!-- support-chart:end -->")
        val rows = chart.lines().filter { it.startsWith("| ") && !it.startsWith("| Institution") }
        assertEquals(BankSupport.entries.size, rows.size, "chart rows")
        BankSupport.entries.forEach { entry ->
            val row = rows.firstOrNull { it.startsWith("| ${entry.name} |") }
            assertTrue(row != null, "${entry.name} missing from docs/BANK_SUPPORT.md chart")
            assertTrue(row!!.contains(entry.status.label), "${entry.name} should be ${entry.status.label} in the chart")
        }
    }
}

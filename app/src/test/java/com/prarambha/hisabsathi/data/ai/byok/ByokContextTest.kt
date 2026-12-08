package com.prarambha.hisabsathi.data.ai.byok

import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.model.CategorySpending
import com.prarambha.hisabsathi.data.model.ChatContext
import com.prarambha.hisabsathi.data.model.MonthSummary
import com.prarambha.hisabsathi.data.model.QuickStats
import com.prarambha.hisabsathi.data.model.SubscriptionSummary
import com.prarambha.hisabsathi.data.model.TransactionSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class ByokContextTest {
    private fun tx(name: String, amount: String, category: String, type: TransactionType = TransactionType.EXPENSE, daysAgo: Int = 1) =
        TransactionSummary(name, BigDecimal(amount), category, daysAgo, transactionType = type)

    private val context = ChatContext(
        currentDate = LocalDate.of(2026, 12, 7),
        monthSummary = MonthSummary(BigDecimal("85000"), BigDecimal("123456.40"), 22, 31, 7),
        recentTransactions = listOf(
            tx("Bhatbhateni Supermarket", "2960", "Groceries"),
            tx("Bhatbhateni Supermarket", "1040", "Groceries", daysAgo = 3),
            tx("Ram Bahadur Thapa", "5000", "Transfers"),
            tx("Sita Sharma", "1200", "Miscellaneous"),
            // A person saved under a real category: not a business the app recognises.
            tx("Gita Karki", "4500", "Groceries"),
            tx("Unknown Merchant", "3500", "Shopping"),
            tx("9841234567 Load eSewa", "500", "Bills"),
            tx("Salary Mangsir 2083", "85000", "Salary", TransactionType.INCOME, 0),
            tx("Hari Prasad", "2000", "Transfers", TransactionType.TRANSFER),
        ),
        activeSubscriptions = listOf(SubscriptionSummary("WorldLink", BigDecimal("1500"), 3)),
        topCategories = listOf(CategorySpending("Groceries", BigDecimal("11100"), 28f, 4)),
        quickStats = QuickStats(BigDecimal("1795.27"), null, "Ram Bahadur Thapa", 3),
    )

    private val prompt = ByokContext.systemPrompt(context)

    @Test
    fun `totals categories and business merchants are included`() {
        assertTrue(prompt, prompt.contains("NPR 1,23,456 spent, NPR 85,000 income"))
        assertTrue(prompt.contains("- Groceries: NPR 11,100 (28%)"))
        assertTrue(prompt.contains("- Bhatbhateni Supermarket: NPR 4,000"))
        assertTrue(prompt.contains("Subscriptions: 1, NPR 1,500 a month"))
        assertTrue(prompt.contains("today: Salary +NPR 85,000"))
    }

    @Test
    fun `no payee names, transfer counterparties or phone numbers`() {
        listOf("Ram", "Sita", "Gita", "Hari", "Unknown Merchant", "9841234567", "Salary Mangsir").forEach {
            assertFalse("prompt leaks $it:\n$prompt", prompt.contains(it))
        }
    }
}

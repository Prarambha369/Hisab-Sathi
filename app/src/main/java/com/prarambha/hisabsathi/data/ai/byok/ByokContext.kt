package com.prarambha.hisabsathi.data.ai.byok

import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.model.ChatContext
import com.prarambha.hisabsathi.presentation.common.icons.CategoryMapping
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The system prompt sent to a cloud provider. Narrower than the on-device prompt: it carries the
 * month's totals, top categories, subscriptions and top merchants, but no payee names, no
 * transfer counterparties and no account details. Recent spending is listed by category, amount
 * and day only. Everything passes through [ByokProtocol.redact].
 *
 * A merchant is listed only when it was an expense in a real category (not Miscellaneous,
 * Others or a transfer) and its name matches a known Nepali business in [CategoryMapping]. A
 * name the app doesn't recognise (which could be a person saved under Groceries) is left out.
 */
object ByokContext {
    private val NOT_A_BUSINESS = setOf(
        "miscellaneous", "others", "other", "uncategorized", "transfer", "transfers", "money transfer",
        "fund transfer", "income", "salary",
    )
    private const val UNKNOWN = "unknown merchant"
    /** What [CategoryMapping.getCategory] returns for a name it doesn't recognise. */
    private const val UNRECOGNISED = "Miscellaneous"
    const val TOP_MERCHANTS = 5
    const val RECENT_ITEMS = 10

    fun systemPrompt(context: ChatContext): String {
        val m = context.monthSummary
        val merchants = context.recentTransactions
            .filter { it.transactionType == TransactionType.EXPENSE }
            .filter { it.category.lowercase() !in NOT_A_BUSINESS && it.merchantName.lowercase() != UNKNOWN }
            .filter { CategoryMapping.getCategory(it.merchantName) != UNRECOGNISED }
            .groupBy { it.merchantName.trim() }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .take(TOP_MERCHANTS)
        val subsTotal = context.activeSubscriptions.sumOf { it.amount }
        val recent = context.recentTransactions
            .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.INCOME }
            .take(RECENT_ITEMS)

        val text = buildString {
            appendLine("You are Hisab Sathi AI, a friendly assistant for a personal expense tracker in Nepal.")
            appendLine()
            appendLine("Spending summary (${context.currentDate}):")
            appendLine("- This month: ${npr(m.totalExpense)} spent, ${npr(m.totalIncome)} income, ${m.transactionCount} transactions (day ${m.currentDay} of ${m.daysInMonth})")
            appendLine("- Daily average spending: ${npr(context.quickStats.avgDailySpending)}")
            if (context.topCategories.isNotEmpty()) {
                appendLine("Top categories:")
                context.topCategories.forEach { appendLine("- ${it.category}: ${npr(it.amount)} (${it.percentage.toInt()}%)") }
            }
            if (merchants.isNotEmpty()) {
                appendLine("Top merchants (last 14 days):")
                merchants.forEach { (name, total) -> appendLine("- $name: ${npr(total)}") }
            }
            if (context.activeSubscriptions.isNotEmpty()) {
                appendLine("Subscriptions: ${context.activeSubscriptions.size}, ${npr(subsTotal)} a month")
            }
            if (recent.isNotEmpty()) {
                appendLine("Recent spending and income (no names):")
                recent.forEach {
                    val sign = if (it.transactionType == TransactionType.INCOME) "+" else "-"
                    val day = if (it.daysAgo == 0) "today" else "${it.daysAgo} days ago"
                    appendLine("- $day: ${it.category} $sign${npr(it.amount)}")
                }
            }
            appendLine()
            appendLine("Guidelines: answer from this data, be concise and non-judgemental, write amounts as NPR 1,234, plain text only (no markdown).")
        }
        return ByokProtocol.redact(text.trim())
    }

    private fun npr(amount: BigDecimal): String {
        val whole = amount.setScale(0, RoundingMode.HALF_UP).toPlainString()
        val neg = whole.startsWith("-")
        val digits = whole.removePrefix("-")
        // Nepali grouping: 1,23,456
        val grouped = if (digits.length <= 3) digits else {
            val head = digits.dropLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
        }
        return (if (neg) "-" else "") + "NPR " + grouped
    }
}

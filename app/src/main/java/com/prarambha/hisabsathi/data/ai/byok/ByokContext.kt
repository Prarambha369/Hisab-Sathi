package com.prarambha.hisabsathi.data.ai.byok

import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.model.ChatContext
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The system prompt sent to a cloud provider. Narrower than the on-device prompt: it carries the
 * month's totals, top categories, subscription count and cost, and recent amounts by category
 * and day. It sends no merchant, payee or transfer names (a saved name can't be told apart from
 * a person's reliably) and no account details. Everything passes through [ByokProtocol.redact].
 */
object ByokContext {
    const val RECENT_ITEMS = 10

    fun systemPrompt(context: ChatContext): String {
        val m = context.monthSummary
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

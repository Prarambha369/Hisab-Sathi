package com.prarambha.hisabsathi.data.ai.byok

/**
 * What the user is told before cloud chat is turned on. Kept next to the code that builds the
 * request so the two stay in step: the chat sends the system prompt from LlmRepository (this
 * month's totals, top categories, subscriptions, up to 10 recent transactions with merchant,
 * amount, category and date) plus the conversation.
 */
object ByokDisclosure {
    const val TITLE = "Send AI chat to the cloud?"

    fun body(config: ByokConfig): String = """
        Hisab Sathi normally answers with an AI model that runs on your phone. With your own API key, chat questions go to ${config.provider.label} at ${config.host} instead, using your key and your account with them.

        Sent with every chat message:
        • Your question and the earlier messages in this chat
        • A spending summary: this month's income and spending, top categories, subscriptions, and up to 10 recent transactions (merchant or payee name, amount, category, date)

        Never sent:
        • SMS text, account or card numbers, balances, or your phone number
        • Bill photos and anything outside the chat

        ${config.host} handles this data under its own privacy policy and may keep it. You can turn this off or delete the key at any time; on-device chat keeps working without it.
    """.trimIndent()

    const val ACCEPT = "Use cloud chat"
    const val DECLINE = "Keep on-device"
}

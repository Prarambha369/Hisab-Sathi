package com.prarambha.hisabsathi.data.ai.byok

/**
 * What the user is told before cloud chat is turned on. Kept next to [ByokContext], which builds
 * what is actually sent, so the two stay in step.
 */
object ByokDisclosure {
    const val TITLE = "Send AI chat to the cloud?"

    fun body(config: ByokConfig): String = """
        Hisab Sathi normally answers with an AI model that runs on your phone. With your own API key, chat questions go to ${config.provider.label} at ${config.host} instead, using your key and your account with them.

        Sent with every chat message:
        • Your question and the earlier messages in this chat, including answers the on-device model gave before (clear the chat first if they mention people)
        • A spending summary: this month's income and spending, top categories, how much your subscriptions cost, and recent amounts by category and day

        Never sent from your saved data:
        • SMS text, account or card numbers, balances, or phone numbers
        • Names of shops, people you paid or people who paid you
        • Bill photos and anything outside the chat

        What you type is sent as you wrote it, with long numbers such as phone and card numbers masked. Leave out names or details you don't want to share.

        ${config.host} handles this data under its own privacy policy and may keep it. You can turn this off or delete the key at any time; on-device chat keeps working without it.
    """.trimIndent()

    const val ACCEPT = "Use cloud chat"
    const val DECLINE = "Keep on-device"
}

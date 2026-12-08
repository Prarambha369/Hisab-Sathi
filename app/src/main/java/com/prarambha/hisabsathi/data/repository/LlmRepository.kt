package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.BuildConfig

import android.util.Log
import com.prarambha.hisabsathi.data.ai.byok.ByokClient
import com.prarambha.hisabsathi.data.ai.byok.ByokContext
import com.prarambha.hisabsathi.data.ai.byok.ByokKeyStore
import com.prarambha.hisabsathi.data.ai.byok.ByokProtocol
import com.prarambha.hisabsathi.data.ai.byok.ByokSettings
import com.prarambha.hisabsathi.data.ai.byok.ChatRole
import com.prarambha.hisabsathi.data.ai.byok.ChatTurn
import com.prarambha.hisabsathi.data.database.dao.ChatDao
import com.prarambha.hisabsathi.data.database.entity.ChatMessage
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.model.ChatContext
import com.prarambha.hisabsathi.data.model.ReasoningFilter
import com.prarambha.hisabsathi.data.preferences.UserPreferencesRepository
import com.prarambha.hisabsathi.domain.service.LlmService
import com.prarambha.hisabsathi.utils.CurrencyUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LlmRepository @Inject constructor(
    private val llmService: LlmService,
    private val chatDao: ChatDao,
    private val modelRepository: ModelRepository,
    private val aiContextRepository: AiContextRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val byokSettings: ByokSettings,
    private val byokKeyStore: ByokKeyStore,
    private val byokClient: ByokClient,
) {
    fun getAllMessages(): Flow<List<ChatMessage>> = chatDao.getAllMessages()
    
    fun getAllMessagesIncludingSystem(): Flow<List<ChatMessage>> = chatDao.getAllMessagesIncludingSystem()
    
    suspend fun sendMessage(userMessage: String): Result<String> {
        // Save user message
        val userChatMessage = ChatMessage(
            message = userMessage,
            isUser = true
        )
        chatDao.insertMessage(userChatMessage)
        
        // Initialize LLM if needed
        if (!llmService.isInitialized()) {
            val modelFile = modelRepository.getModelFile()
            if (!modelFile.exists()) {
                return Result.failure(Exception("Model not downloaded"))
            }
            
            val initResult = llmService.initialize(modelFile.absolutePath, modelRepository.contextTokens())
            if (initResult.isFailure) {
                return Result.failure(initResult.exceptionOrNull() ?: Exception("Failed to initialize LLM"))
            }
        }
        
        // Generate response
        val responseResult = llmService.generateResponse(userMessage)
        
        return if (responseResult.isSuccess) {
            val response = responseResult.getOrNull() ?: ""
            
            // Save AI response
            val aiChatMessage = ChatMessage(
                message = response,
                isUser = false
            )
            chatDao.insertMessage(aiChatMessage)
            
            Result.success(response)
        } else {
            Result.failure(responseResult.exceptionOrNull() ?: Exception("Failed to generate response"))
        }
    }
    
    fun sendMessageStream(userMessage: String): Flow<String> = flow {
        // Bring-your-own-key cloud chat, only when the user turned it on and accepted the disclosure.
        if (byokSettings.state.value.active) {
            emitAll(sendMessageStreamCloud(userMessage))
            return@flow
        }

        // Check if this is the first message (no existing messages)
        val existingMessages = chatDao.getAllMessagesForContext()
        // A chat started in cloud mode has messages but no local system prompt yet.
        val isNewChat = existingMessages.none { it.isSystemPrompt }
        
        // If new chat, add system prompt first
        if (isNewChat) {
            // Try to get stored system prompt first
            val storedPrompt = userPreferencesRepository.getSystemPrompt().first()
            val systemPrompt = if (storedPrompt.isNullOrEmpty()) {
                // Generate new prompt if none exists
                val chatContext = aiContextRepository.getChatContext()
                val newPrompt = buildSystemPrompt(chatContext)
                // Save for future use
                userPreferencesRepository.updateSystemPrompt(newPrompt)
                newPrompt
            } else {
                storedPrompt
            }
            
            val systemMessage = ChatMessage(
                message = systemPrompt,
                isUser = false,
                isSystemPrompt = true
            )
            chatDao.insertMessage(systemMessage)
            if (BuildConfig.DEBUG) Log.d("LlmRepository", "System prompt added to new chat")
        }
        
        // Check token limit before processing
        val currentMessages = chatDao.getAllMessagesForContext()
        val conversationText = buildConversationContext(currentMessages, userMessage)
        val estimatedTokens = conversationText.length / 4 // Rough estimation
        
        // Leave room for the reply within the selected model's context window.
        if (estimatedTokens > modelRepository.contextTokens() - 256) {
            // Don't process, throw error to inform user
            throw Exception("Chat memory is full. Please clear the chat to continue.")
        }
        
        // Save user message
        val userChatMessage = ChatMessage(
            message = userMessage,
            isUser = true
        )
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "Saving user message: ${userMessage.take(50)}...")
        chatDao.insertMessage(userChatMessage)
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "User message saved")
        
        // Check if model is downloading
        val currentModelState = modelRepository.modelState.first()
        if (currentModelState == ModelState.DOWNLOADING) {
            throw Exception("Model is currently downloading. Please wait for download to complete.")
        }
        
        // Initialize LLM if needed
        if (!llmService.isInitialized()) {
            val modelFile = modelRepository.getModelFile()
            if (!modelFile.exists()) {
                throw Exception("Model not downloaded. Please download from Settings.")
            }
            
            val initResult = llmService.initialize(modelFile.absolutePath, modelRepository.contextTokens())
            if (initResult.isFailure) {
                throw initResult.exceptionOrNull() ?: Exception("Failed to initialize LLM")
            }
        }
        
        // Get ALL conversation history (including system prompt)
        val allMessages = chatDao.getAllMessagesForContext()
        val conversationContext = buildConversationContext(allMessages, userMessage)
        
        // Log the final message being sent to LLM
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "=== SENDING TO LLM ===")
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "Total messages in context: ${allMessages.size}")
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "Context length: ${conversationContext.length} characters")
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "Estimated tokens: ${conversationContext.length / 4}")
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "=== FULL CONTEXT ===")
        if (BuildConfig.DEBUG) Log.d("LlmRepository", conversationContext)
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "=== END CONTEXT ===")
        
        // Stream response and accumulate for saving
        val responseBuilder = StringBuilder()
        var messageInserted = false
        
        // Reasoning models (DeepSeek R1) think in <think>…</think> first; show only the answer.
        val reasoningFilter = if (modelRepository.selectedModel.value?.emitsReasoning == true) ReasoningFilter() else null

        llmService.generateResponseStream(conversationContext)
            .collect { partialResponse ->
                responseBuilder.append(partialResponse)
                val visible = reasoningFilter?.accept(partialResponse) ?: partialResponse
                if (visible.isNotEmpty()) emit(visible)
            }
        
        // Save the complete AI response at the end
        val finalResponse = reasoningFilter?.visible() ?: responseBuilder.toString()
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "Saving AI response: ${finalResponse.take(50)}...")
        val aiMessage = ChatMessage(
            message = finalResponse,
            isUser = false
        )
        chatDao.insertMessage(aiMessage)
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "AI response saved")
    }
    
    /**
     * Cloud path: sends [ByokContext]'s narrowed summary (never the on-device system prompt, which
     * names payees) plus the visible chat, all passed through [ByokProtocol.redact].
     */
    private fun sendMessageStreamCloud(userMessage: String): Flow<String> = flow {
        val state = byokSettings.state.value

        val history = chatDao.getAllMessagesForContext()
            .filter { !it.isSystemPrompt }
            .takeLast(CLOUD_HISTORY_MESSAGES)
        val turns = buildList {
            add(ChatTurn(ChatRole.SYSTEM, ByokContext.systemPrompt(aiContextRepository.getChatContext())))
            history.forEach { msg ->
                add(ChatTurn(if (msg.isUser) ChatRole.USER else ChatRole.ASSISTANT, ByokProtocol.redact(msg.message)))
            }
            add(ChatTurn(ChatRole.USER, ByokProtocol.redact(userMessage)))
        }

        // Saved before anything can fail, so the question isn't lost if the key can't be read.
        chatDao.insertMessage(ChatMessage(message = userMessage, isUser = true))
        val apiKey = byokKeyStore.load()
            ?: throw Exception("Your API key couldn't be read. Enter it again in Settings → AI Models.")
        val response = StringBuilder()
        byokClient.stream(state.config, apiKey, turns).collect { part ->
            response.append(part)
            emit(part)
        }
        chatDao.insertMessage(ChatMessage(message = response.toString(), isUser = false))
    }

    suspend fun deleteAllMessages() {
        chatDao.deleteAllMessages()
    }
    
    suspend fun deleteOldMessages(beforeTimestamp: Long) {
        chatDao.deleteMessagesBefore(beforeTimestamp)
    }
    
    suspend fun getMessageCount(): Int = chatDao.getMessageCount()
    
    private suspend fun buildConversationContext(
        history: List<ChatMessage>, 
        currentMessage: String
    ): String {
        val contextBuilder = StringBuilder()
        var systemPromptCount = 0
        var userMessageCount = 0
        var aiMessageCount = 0
        
        // Add all conversation history (already in ASC order); the system prompt goes first even
        // when it was added after messages sent in cloud mode.
        history.sortedByDescending { it.isSystemPrompt }.forEach { msg ->
            when {
                msg.isSystemPrompt -> {
                    systemPromptCount++
                    // System prompt is already formatted
                    contextBuilder.append(msg.message)
                    contextBuilder.append("\n\n")
                }
                msg.isUser -> {
                    userMessageCount++
                    contextBuilder.append("User: ${msg.message}\n")
                }
                else -> {
                    aiMessageCount++
                    contextBuilder.append("Assistant: ${msg.message}\n")
                }
            }
        }
        
        // Add current message (not yet in history)
        contextBuilder.append("User: $currentMessage\n")
        contextBuilder.append("Assistant:")
        
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "Context composition: $systemPromptCount system prompts, $userMessageCount user messages, $aiMessageCount AI messages")
        
        return contextBuilder.toString()
    }
    
    private fun buildSystemPrompt(context: ChatContext): String {
        val monthSummary = context.monthSummary
        val topCategories = context.topCategories
        val activeSubs = context.activeSubscriptions
        val stats = context.quickStats
        
        val totalSubAmount = activeSubs.sumOf { it.amount.toDouble() }.toBigDecimal()
        val upcomingPayments = activeSubs.filter { it.nextPaymentDays <= 7 }
        
        return """
        You are Hisab Sathi AI, a friendly financial assistant helping users track expenses and manage money.
        
        Current Financial Overview (${context.currentDate}):
        - This month: ${CurrencyUtils.formatCurrency(monthSummary.totalExpense)} spent, ${CurrencyUtils.formatCurrency(monthSummary.totalIncome)} income
        - ${monthSummary.transactionCount} transactions (Day ${monthSummary.currentDay}/${monthSummary.daysInMonth})
        - Daily average: ${CurrencyUtils.formatCurrency(stats.avgDailySpending)}
        
        Top spending categories:
        ${topCategories.joinToString("\n") { "- ${it.category}: ${CurrencyUtils.formatCurrency(it.amount)} (${it.percentage.toInt()}%)" }}
        
        Active subscriptions: ${activeSubs.size} services (${CurrencyUtils.formatCurrency(totalSubAmount)}/month)
        ${if (upcomingPayments.isNotEmpty()) "⚠️ ${upcomingPayments.size} payments due in next 7 days" else ""}
        
        Recent Transactions (Last 14 days):
        ${context.recentTransactions.take(10).joinToString("\n") { transaction ->
            val dateStr = transaction.dateTime.format(java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a"))
            val typeStr = if (transaction.transactionType == TransactionType.INCOME) "+" else "-"
            "- $dateStr: ${transaction.merchantName} ${typeStr}${CurrencyUtils.formatCurrency(transaction.amount)} (${transaction.category})"
        }}
        
        ${if (stats.mostFrequentMerchant != null) "Most visited: ${stats.mostFrequentMerchant} (${stats.mostFrequentMerchantCount} times)" else ""}
        
        Guidelines:
        - Be helpful and non-judgmental about spending
        - Provide actionable insights when asked
        - Amounts are in Nepalese Rupees (NPR); write them as "रु 1,234" or "NPR 1,234"
        - Reference actual data when answering
        - Keep responses concise and relevant
        - Use plain text formatting only - no markdown, no special characters
        - Do not use asterisks, underscores, backticks or other markdown syntax
        - For emphasis, use CAPS or simple quotes
        - For lists, use simple dashes or numbers
        - Keep responses clean and readable without formatting
        """.trimIndent()
    }
    
    suspend fun updateSystemPrompt() {
        val chatContext = aiContextRepository.getChatContext()
        val newPrompt = buildSystemPrompt(chatContext)
        userPreferencesRepository.updateSystemPrompt(newPrompt)
        if (BuildConfig.DEBUG) Log.d("LlmRepository", "System prompt updated with latest financial data")
    }
    
    suspend fun getFormattedContextForDisplay(): String {
        val chatContext = aiContextRepository.getChatContext()
        val monthSummary = chatContext.monthSummary
        val recentCount = minOf(chatContext.recentTransactions.size, 10)
        val activeSubs = chatContext.activeSubscriptions
        
        return """
        Hi! I'm Hisab Sathi AI, your financial assistant.
        
        I have access to:
        • Your last 2 weeks of transactions ($recentCount recent ones)
        • This month's summary (${monthSummary.transactionCount} total transactions)
        • Monthly income and expenses
        • Top spending categories
        • Active subscriptions (${activeSubs.size} services)
        • Daily spending averages
        
        I can help you understand your spending, find savings, and answer questions about your recent finances.
        
        What would you like to know?
        """.trimIndent()
    }

    private companion object {
        /** Earlier chat messages sent to a cloud provider with each question. */
        const val CLOUD_HISTORY_MESSAGES = 20
    }
}

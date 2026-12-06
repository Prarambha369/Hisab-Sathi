package com.prarambha.hisabsathi.data.ai.byok

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Bring-your-own-key chat providers. Off unless the user turns it on and accepts the disclosure;
 * the on-device MediaPipe model stays the default.
 */
enum class ByokProvider(val label: String, val defaultBaseUrl: String, val defaultModel: String) {
    /** OpenAI, OpenRouter, Groq, Gemini's OpenAI endpoint, a local server... */
    OPENAI_COMPATIBLE("OpenAI-compatible", "https://api.openai.com/v1", "gpt-4o-mini"),
    ANTHROPIC("Anthropic", "https://api.anthropic.com/v1", "claude-opus-5-5"),
}

data class ByokConfig(
    val provider: ByokProvider,
    val baseUrl: String,
    val model: String,
) {
    /** Host shown to the user as where their data goes. */
    val host: String get() = baseUrl.substringAfter("://").substringBefore('/').substringBefore(':')
}

enum class ChatRole { SYSTEM, USER, ASSISTANT }

data class ChatTurn(val role: ChatRole, val text: String)

/** Request bodies and streaming (server-sent events) parsing; pure Kotlin so it can be unit-tested. */
object ByokProtocol {
    const val MAX_OUTPUT_TOKENS = 1024
    const val ANTHROPIC_VERSION = "2026-10-21"

    private val json = Json { ignoreUnknownKeys = true }

    fun endpoint(config: ByokConfig): String {
        val base = config.baseUrl.trimEnd('/')
        return when (config.provider) {
            ByokProvider.OPENAI_COMPATIBLE -> "$base/chat/completions"
            ByokProvider.ANTHROPIC -> "$base/messages"
        }
    }

    fun headers(config: ByokConfig, apiKey: String): Map<String, String> = when (config.provider) {
        ByokProvider.OPENAI_COMPATIBLE -> mapOf("Authorization" to "Bearer $apiKey")
        ByokProvider.ANTHROPIC -> mapOf("x-api-key" to apiKey, "anthropic-version" to ANTHROPIC_VERSION)
    }

    fun requestBody(config: ByokConfig, turns: List<ChatTurn>): String {
        val body: JsonObject = when (config.provider) {
            ByokProvider.OPENAI_COMPATIBLE -> buildJsonObject {
                put("model", config.model)
                put("stream", true)
                put("max_tokens", MAX_OUTPUT_TOKENS)
                putJsonArray("messages") {
                    turns.forEach { turn ->
                        addJsonObject {
                            put("role", turn.role.name.lowercase())
                            put("content", turn.text)
                        }
                    }
                }
            }
            ByokProvider.ANTHROPIC -> buildJsonObject {
                put("model", config.model)
                put("stream", true)
                put("max_tokens", MAX_OUTPUT_TOKENS)
                val system = turns.filter { it.role == ChatRole.SYSTEM }.joinToString("\n\n") { it.text }
                if (system.isNotEmpty()) put("system", system)
                putJsonArray("messages") {
                    turns.filter { it.role != ChatRole.SYSTEM }.forEach { turn ->
                        addJsonObject {
                            put("role", turn.role.name.lowercase())
                            put("content", turn.text)
                        }
                    }
                }
            }
        }
        return body.toString()
    }

    /**
     * Text carried by one SSE line, or null for anything else (comments, `event:` lines,
     * keep-alives, `[DONE]`, non-text events).
     */
    fun deltaText(provider: ByokProvider, line: String): String? {
        if (!line.startsWith("data:")) return null
        val data = line.removePrefix("data:").trim()
        if (data.isEmpty() || data == "[DONE]") return null
        val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        return when (provider) {
            ByokProvider.OPENAI_COMPATIBLE -> obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            ByokProvider.ANTHROPIC -> if (obj["type"]?.jsonPrimitive?.contentOrNull == "content_block_delta") {
                obj["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            } else null
        }?.takeIf { it.isNotEmpty() }
    }

    /** 7+ digits in a row (optionally split by single spaces, as card numbers are). Dates use dashes. */
    private val LONG_NUMBER = Regex("""\d(?: ?\d){6,}""")

    /**
     * Masks phone, account and card numbers that can appear in merchant or payee names (for
     * example "9841234567 Load eSewa") before text leaves the phone. Amounts like 1,23,456.00 and
     * dates keep their separators and stay readable.
     */
    fun redact(text: String): String = LONG_NUMBER.replace(text, "•••")

    /** A short, key-free message from a provider's JSON error body. */
    fun errorMessage(status: Int, body: String): String {
        val detail = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["error"]?.let { e ->
                runCatching { e.jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                    ?: e.jsonPrimitive.contentOrNull
            }
        }.getOrNull()
        val hint = when (status) {
            401, 403 -> "The API key was rejected."
            404 -> "The model or URL wasn't found."
            429 -> "The provider's rate limit or quota was reached."
            else -> "The provider returned an error ($status)."
        }
        return if (detail.isNullOrBlank()) hint else "$hint ${detail.take(200)}"
    }

    /**
     * A message to show instead of (or after) the answer when a stream line reports a failure:
     * an Anthropic `error` event, a `refusal` stop reason, or an OpenAI-style `error` object.
     */
    fun streamProblem(provider: ByokProvider, line: String): String? {
        if (!line.startsWith("data:")) return null
        val data = line.removePrefix("data:").trim()
        val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        obj["error"]?.let { e ->
            val msg = runCatching { e.jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            return "The provider stopped with an error." + (msg?.let { " ${it.take(200)}" } ?: "")
        }
        if (provider == ByokProvider.ANTHROPIC && obj["type"]?.jsonPrimitive?.contentOrNull == "message_delta") {
            val stop = runCatching { obj["delta"]?.jsonObject?.get("stop_reason")?.jsonPrimitive?.contentOrNull }.getOrNull()
            if (stop == "refusal") return "The model declined to answer this."
        }
        return null
    }
}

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
    /**
     * Host shown to the user as where their data goes: the one the request actually contacts.
     * [ByokProtocol.baseUrlProblem] rejects URLs where the two could differ (user info).
     */
    val host: String get() = runCatching { java.net.URI(baseUrl).host }.getOrNull().orEmpty()
}

enum class ChatRole { SYSTEM, USER, ASSISTANT }

data class ChatTurn(val role: ChatRole, val text: String)

/** Request bodies and streaming (server-sent events) parsing; pure Kotlin so it can be unit-tested. */
object ByokProtocol {
    const val MAX_OUTPUT_TOKENS = 1024
    const val ANTHROPIC_VERSION = "2026-10-21"

    /** Longest stream line accepted; real events are a few hundred bytes. */
    const val MAX_SSE_LINE = 1 shl 20

    /**
     * Why [url] can't be used as a provider base URL, or null if it can. It must be HTTPS with a
     * plain host and no user info, so the host the user consents to is the host that gets the key.
     */
    fun baseUrlProblem(url: String): String? {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return "That URL isn't valid"
        return when {
            !uri.scheme.equals("https", ignoreCase = true) -> "The URL must start with https://"
            uri.rawUserInfo != null -> "The URL can't contain a user name or password (user@host)"
            uri.host.isNullOrBlank() -> "The URL needs a host name"
            else -> null
        }
    }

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

    /** 7+ digits in a row, optionally split by single spaces or dashes (984-123-4567, 4111-1111-...). */
    // ISO dates are tried first at each position, so "2026-12-05 13:30" keeps its date and time.
    private val LONG_NUMBER = Regex("""(\d{4}-\d{1,2}-\d{1,2}(?!\d))|\d(?:[ -]?\d){6,}""")

    /**
     * Masks phone, account and card numbers, written plainly or with spaces or dashes (for
     * example "9841234567 Load eSewa" or "984-123-4567"), before text leaves the phone. Amounts
     * like 1,23,456.00 and dates such as 2026-12-05 stay readable.
     */
    fun redact(text: String): String =
        LONG_NUMBER.replace(text) { m -> if (m.groupValues[1].isNotEmpty()) m.value else "•••" }

    /**
     * Whether this stream line is the provider's end-of-reply event: `[DONE]` or a finish reason
     * (OpenAI-compatible), or `message_stop` (Anthropic). A stream that ends without one was cut off.
     */
    fun isCompletion(provider: ByokProvider, line: String): Boolean {
        if (!line.startsWith("data:")) return false
        val data = line.removePrefix("data:").trim()
        if (provider == ByokProvider.OPENAI_COMPATIBLE && data == "[DONE]") return true
        val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return false
        return when (provider) {
            ByokProvider.OPENAI_COMPATIBLE -> runCatching {
                obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("finish_reason")?.jsonPrimitive?.contentOrNull
            }.getOrNull() != null
            ByokProvider.ANTHROPIC -> obj["type"]?.jsonPrimitive?.contentOrNull == "message_stop"
        }
    }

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

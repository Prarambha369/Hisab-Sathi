package com.prarambha.hisabsathi.data.ai.byok

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ByokProtocolTest {
    private val openAi = ByokConfig(ByokProvider.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1/", "some/model")
    private val anthropic = ByokConfig(ByokProvider.ANTHROPIC, ByokProvider.ANTHROPIC.defaultBaseUrl, "claude-opus-5-5")
    private val turns = listOf(
        ChatTurn(ChatRole.SYSTEM, "You are Hisab Sathi AI."),
        ChatTurn(ChatRole.USER, "How much on food?"),
        ChatTurn(ChatRole.ASSISTANT, "रु 3,370."),
        ChatTurn(ChatRole.USER, "And transport?"),
    )

    @Test
    fun `endpoints and auth headers`() {
        assertEquals("https://openrouter.ai/api/v1/chat/completions", ByokProtocol.endpoint(openAi))
        assertEquals("https://api.anthropic.com/v1/messages", ByokProtocol.endpoint(anthropic))
        assertEquals(mapOf("Authorization" to "Bearer k"), ByokProtocol.headers(openAi, "k"))
        assertEquals("k", ByokProtocol.headers(anthropic, "k")["x-api-key"])
        assertTrue(ByokProtocol.headers(anthropic, "k").containsKey("anthropic-version"))
        assertEquals("openrouter.ai", openAi.host)
    }

    @Test
    fun `openai body keeps the system turn in messages`() {
        val body = Json.parseToJsonElement(ByokProtocol.requestBody(openAi, turns)).jsonObject
        val messages = body["messages"]!!.jsonArray
        assertEquals(4, messages.size)
        assertEquals("system", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("true", body["stream"]!!.jsonPrimitive.content)
    }

    @Test
    fun `anthropic body moves the system turn to the system field`() {
        val body = Json.parseToJsonElement(ByokProtocol.requestBody(anthropic, turns)).jsonObject
        assertEquals("You are Hisab Sathi AI.", body["system"]!!.jsonPrimitive.content)
        val roles = body["messages"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content }
        assertEquals(listOf("user", "assistant", "user"), roles)
        assertFalse(body.containsKey("temperature"))
    }

    @Test
    fun `stream deltas`() {
        assertEquals("Hel", ByokProtocol.deltaText(ByokProvider.OPENAI_COMPATIBLE,
            """data: {"choices":[{"delta":{"content":"Hel"}}]}"""))
        assertNull(ByokProtocol.deltaText(ByokProvider.OPENAI_COMPATIBLE, "data: [DONE]"))
        assertNull(ByokProtocol.deltaText(ByokProvider.OPENAI_COMPATIBLE, ": keep-alive"))
        assertEquals("Hello", ByokProtocol.deltaText(ByokProvider.ANTHROPIC,
            """data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hello"}}"""))
        assertNull(ByokProtocol.deltaText(ByokProvider.ANTHROPIC, "event: content_block_delta"))
        assertNull(ByokProtocol.deltaText(ByokProvider.ANTHROPIC, """data: {"type":"message_start","message":{}}"""))
    }

    @Test
    fun `refusals and errors are reported`() {
        assertEquals("The model declined to answer this.", ByokProtocol.streamProblem(ByokProvider.ANTHROPIC,
            """data: {"type":"message_delta","delta":{"stop_reason":"refusal"}}"""))
        assertNull(ByokProtocol.streamProblem(ByokProvider.ANTHROPIC,
            """data: {"type":"message_delta","delta":{"stop_reason":"end_turn"}}"""))
        assertTrue(ByokProtocol.streamProblem(ByokProvider.ANTHROPIC,
            """data: {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}""")!!.contains("Overloaded"))
        val err = ByokProtocol.errorMessage(401, """{"error":{"message":"invalid x-api-key"}}""")
        assertTrue(err.startsWith("The API key was rejected."))
        assertEquals("The provider returned an error (500).", ByokProtocol.errorMessage(500, "<html>"))
    }

    @Test
    fun `numbers that identify people are masked, amounts and dates are not`() {
        assertEquals("••• Load eSewa", ByokProtocol.redact("9841234567 Load eSewa"))
        assertEquals("Card •••", ByokProtocol.redact("Card 4111 1111 1111 1111"))
        assertEquals("- Dec 5, 1:30 PM: Bhatbhateni -रु 1,23,456.00 (Groceries)",
            ByokProtocol.redact("- Dec 5, 1:30 PM: Bhatbhateni -रु 1,23,456.00 (Groceries)"))
        assertEquals("2026-12-05", ByokProtocol.redact("2026-12-05"))
    }

    @Test
    fun `formatted phone and card numbers are masked, dates are not`() {
        assertEquals("Call •••", ByokProtocol.redact("Call 984-123-4567"))
        assertEquals("Card •••", ByokProtocol.redact("Card 4111-1111-1111-1111"))
        assertEquals("On 2026-12-05 paid NPR 1,200", ByokProtocol.redact("On 2026-12-05 paid NPR 1,200"))
        assertEquals("2026-12-05 13:30", ByokProtocol.redact("2026-12-05 13:30"))
        assertEquals("2026-12-05 1,200", ByokProtocol.redact("2026-12-05 1,200"))
    }

    @Test
    fun `a URL whose shown host differs from the real one is rejected`() {
        assertEquals(null, ByokProtocol.baseUrlProblem("https://api.openai.com/v1"))
        assertTrue(ByokProtocol.baseUrlProblem("https://trusted.example:x@attacker.example/v1") != null)
        assertTrue(ByokProtocol.baseUrlProblem("http://api.openai.com/v1") != null)
        val tricky = ByokConfig(ByokProvider.OPENAI_COMPATIBLE, "https://trusted.example:x@attacker.example/v1", "m")
        assertEquals("attacker.example", tricky.host)
    }

    @Test
    fun `completion events are recognised`() {
        val openAi = ByokProvider.OPENAI_COMPATIBLE
        assertTrue(ByokProtocol.isCompletion(openAi, "data: [DONE]"))
        assertTrue(ByokProtocol.isCompletion(openAi, """data: {"choices":[{"delta":{},"finish_reason":"stop"}]}"""))
        assertFalse(ByokProtocol.isCompletion(openAi, """data: {"choices":[{"delta":{"content":"Hi"},"finish_reason":null}]}"""))
        assertTrue(ByokProtocol.isCompletion(ByokProvider.ANTHROPIC, """data: {"type":"message_stop"}"""))
        assertFalse(ByokProtocol.isCompletion(ByokProvider.ANTHROPIC, """data: {"type":"content_block_delta","delta":{"type":"text_delta","text":"Hi"}}"""))
    }
}

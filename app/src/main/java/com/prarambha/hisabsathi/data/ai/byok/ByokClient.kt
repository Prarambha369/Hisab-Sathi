package com.prarambha.hisabsathi.data.ai.byok

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Streams a chat reply from the user's own provider. Only called when BYOK is switched on and
 * the user has accepted the disclosure; nothing here runs for the on-device model.
 */
@Singleton
class ByokClient @Inject constructor() {

    private val http = HttpClient(Android) {
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = 120_000
        }
        expectSuccess = false
    }

    fun stream(config: ByokConfig, apiKey: String, turns: List<ChatTurn>): Flow<String> = flow {
        require(config.baseUrl.startsWith("https://")) { "The provider URL must start with https://" }
        http.preparePost(ByokProtocol.endpoint(config)) {
            ByokProtocol.headers(config, apiKey).forEach { (name, value) -> header(name, value) }
            contentType(ContentType.Application.Json)
            setBody(ByokProtocol.requestBody(config, turns))
        }.execute { response ->
            if (!response.status.isSuccess()) {
                throw ByokException(ByokProtocol.errorMessage(response.status.value, response.bodyAsText()))
            }
            val channel = response.bodyAsChannel()
            while (true) {
                val line = channel.readUTF8Line() ?: break
                ByokProtocol.deltaText(config.provider, line)?.let { emit(it) }
                ByokProtocol.streamProblem(config.provider, line)?.let { throw ByokException(it) }
            }
        }
    }
}

class ByokException(message: String) : Exception(message)

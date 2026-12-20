package com.caelis.app.llm

import com.caelis.app.data.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class ChatTurn(val role: Role, val text: String)

data class GenParams(val maxTokens: Int = 2048, val temperature: Float = 0.7f)

interface LlmProvider {
    val displayName: String

    fun stream(system: String, turns: List<ChatTurn>, params: GenParams = GenParams()): Flow<String>

    suspend fun listModels(): List<String> = emptyList()
}

class ProviderException(message: String) : Exception(message)

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()
    val JSON = "application/json".toMediaType()

    fun post(url: String, body: String, headers: Map<String, String>): Request =
        Request.Builder().url(url).post(body.toRequestBody(JSON)).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()

    fun get(url: String, headers: Map<String, String>): Request =
        Request.Builder().url(url).get().apply { headers.forEach { (k, v) -> header(k, v) } }.build()

    fun sse(request: Request, onData: (event: String?, data: String) -> String?): Flow<String> = callbackFlow {
        val call: Call = client.newCall(request)
        val thread = Thread {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val err = resp.body.string().take(600)
                        close(ProviderException("HTTP ${resp.code}: ${err.ifBlank { resp.message }}"))
                        return@use
                    }
                    val source = resp.body.source()
                    var event: String? = null
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                val data = line.removePrefix("data:").trim()
                                if (data == "[DONE]") break
                                onData(event, data)?.let { if (it.isNotEmpty()) trySend(it) }
                            }
                            line.isEmpty() -> event = null
                        }
                    }
                    close()
                }
            } catch (e: Exception) {
                close(if (call.isCanceled()) null else ProviderException(e.message ?: e.javaClass.simpleName))
            }
        }
        thread.start()
        awaitClose { call.cancel() }
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)
}

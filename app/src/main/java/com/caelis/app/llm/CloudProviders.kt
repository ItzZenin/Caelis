package com.caelis.app.llm

import com.caelis.app.data.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonObject

private val json = Json { ignoreUnknownKeys = true }

internal fun normalize(turns: List<ChatTurn>): List<ChatTurn> {
    val out = mutableListOf<ChatTurn>()
    for (t in turns) {
        if (t.role == Role.SYSTEM || t.text.isBlank()) continue
        val last = out.lastOrNull()
        if (last != null && last.role == t.role) out[out.lastIndex] = ChatTurn(t.role, last.text + "\n\n" + t.text)
        else out += t
    }
    while (out.firstOrNull()?.role == Role.ASSISTANT) out.removeAt(0)
    return out
}

class AnthropicProvider(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
    override val displayName: String,
) : LlmProvider {
    private val headers get() = mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")

    override fun stream(system: String, turns: List<ChatTurn>, params: GenParams): Flow<String> {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", params.maxTokens)
            put("stream", true)
            put("system", system)
            putJsonArray("messages") {
                normalize(turns).forEach { t ->
                    addJsonObject { put("role", if (t.role == Role.USER) "user" else "assistant"); put("content", t.text) }
                }
            }
        }
        return Http.sse(Http.post("${baseUrl.trimEnd('/')}/v1/messages", body.toString(), headers)) { _, data ->
            val o = json.parseToJsonElement(data).jsonObject
            when (o["type"]?.jsonPrimitive?.contentOrNull) {
                "content_block_delta" -> o["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                "error" -> throw ProviderException(o["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull ?: data)
                else -> null
            }
        }
    }

    override suspend fun listModels(): List<String> = withContext(Dispatchers.IO) {
        Http.client.newCall(Http.get("${baseUrl.trimEnd('/')}/v1/models?limit=100", headers)).execute().use { r ->
            if (!r.isSuccessful) throw ProviderException("HTTP ${r.code}")
            json.parseToJsonElement(r.body.string()).jsonObject["data"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        }
    }
}

class OpenAICompatProvider(
    private val baseUrl: String,
    private val apiKey: String?,
    private val model: String,
    override val displayName: String,
) : LlmProvider {
    private val headers get() = buildMap {
        if (!apiKey.isNullOrBlank()) put("Authorization", "Bearer $apiKey")
        put("HTTP-Referer", "https://github.com/caelis-app")
        put("X-Title", "Caelis")
    }

    override fun stream(system: String, turns: List<ChatTurn>, params: GenParams): Flow<String> {
        val body = buildJsonObject {
            put("model", model)
            put("stream", true)
            put("max_tokens", params.maxTokens)
            put("temperature", params.temperature)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                normalize(turns).forEach { t ->
                    addJsonObject { put("role", if (t.role == Role.USER) "user" else "assistant"); put("content", t.text) }
                }
            }
        }
        return Http.sse(Http.post("${baseUrl.trimEnd('/')}/chat/completions", body.toString(), headers)) { _, data ->
            val o = json.parseToJsonElement(data).jsonObject
            o["error"]?.let { throw ProviderException((it as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: it.toString()) }
            o["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
        }
    }

    override suspend fun listModels(): List<String> = withContext(Dispatchers.IO) {
        Http.client.newCall(Http.get("${baseUrl.trimEnd('/')}/models", headers)).execute().use { r ->
            if (!r.isSuccessful) throw ProviderException("HTTP ${r.code}")
            json.parseToJsonElement(r.body.string()).jsonObject["data"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }.sorted()
        }
    }
}

class GeminiProvider(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
    override val displayName: String,
) : LlmProvider {
    private val headers get() = mapOf("x-goog-api-key" to apiKey)

    override fun stream(system: String, turns: List<ChatTurn>, params: GenParams): Flow<String> {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", system) } } }
            putJsonArray("contents") {
                normalize(turns).forEach { t ->
                    addJsonObject {
                        put("role", if (t.role == Role.USER) "user" else "model")
                        putJsonArray("parts") { addJsonObject { put("text", t.text) } }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("maxOutputTokens", params.maxTokens)
                put("temperature", params.temperature)
            }
        }
        val url = "${baseUrl.trimEnd('/')}/v1beta/models/$model:streamGenerateContent?alt=sse"
        return Http.sse(Http.post(url, body.toString(), headers)) { _, data ->
            val o = json.parseToJsonElement(data).jsonObject
            o["error"]?.let { throw ProviderException(it.jsonObject["message"]?.jsonPrimitive?.contentOrNull ?: it.toString()) }
            o["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.joinToString("") { p ->
                    val po = p.jsonObject
                    if (po["thought"]?.jsonPrimitive?.contentOrNull == "true") "" else po["text"]?.jsonPrimitive?.contentOrNull ?: ""
                }
        }
    }

    override suspend fun listModels(): List<String> = withContext(Dispatchers.IO) {
        Http.client.newCall(Http.get("${baseUrl.trimEnd('/')}/v1beta/models?pageSize=200", headers)).execute().use { r ->
            if (!r.isSuccessful) throw ProviderException("HTTP ${r.code}")
            json.parseToJsonElement(r.body.string()).jsonObject["models"]!!.jsonArray
                .filter { m -> m.jsonObject["supportedGenerationMethods"]?.jsonArray?.any { it.jsonPrimitive.content == "generateContent" } == true }
                .map { it.jsonObject["name"]!!.jsonPrimitive.content.removePrefix("models/") }
        }
    }
}

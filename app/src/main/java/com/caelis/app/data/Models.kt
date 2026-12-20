package com.caelis.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
enum class Role { USER, ASSISTANT, SYSTEM }

@Serializable
data class Message(
    val id: String = newId(),
    val channelId: String,
    val role: Role,
    val text: String,
    val time: Long = System.currentTimeMillis(),

    val via: String? = null,

    val proactive: Boolean = false,

    val actions: List<String> = emptyList(),
    val error: Boolean = false,
)

@Serializable
data class Channel(
    val id: String = newId(),
    val name: String,
    val created: Long = System.currentTimeMillis(),
) {
    companion object { const val MAIN = "main" }
}

@Serializable
enum class TaskStatus { ACTIVE, LATER, DONE }

@Serializable
data class TaskItem(
    val id: String = newId(),
    val title: String,
    val notes: String = "",
    val due: Long? = null,
    val status: TaskStatus = TaskStatus.ACTIVE,
    val created: Long = System.currentTimeMillis(),
    val reminded: Boolean = false,

    val suggested: Boolean = false,
)

@Serializable
data class MemoryItem(
    val id: String = newId(),
    val text: String,
    val created: Long = System.currentTimeMillis(),
)

@Serializable
enum class ProviderKind { ANTHROPIC, OPENAI_COMPAT, GEMINI, LOCAL }

@Serializable
data class ProviderConfig(
    val id: String = newId(),
    val kind: ProviderKind,
    val label: String,
    val baseUrl: String = "",
    val model: String = "",

    val enabled: Boolean = true,
)

@Serializable
data class LocalModelSettings(
    val path: String = "",
    val contextSize: Int = 4096,
    val threads: Int = 0,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 1024,
)

@Serializable
data class Settings(
    val providers: List<ProviderConfig> = ProviderPresets.defaults(),
    val activeProviderId: String? = null,
    val local: LocalModelSettings = LocalModelSettings(),
    val userName: String = "",
    val briefEnabled: Boolean = true,
    val briefHour: Int = 8,
    val briefMinute: Int = 30,
    val checkInsEnabled: Boolean = true,
    val checkInHours: Int = 3,
    val useCalendar: Boolean = false,
    val onboarded: Boolean = false,
)

object ProviderPresets {
    data class Preset(val kind: ProviderKind, val label: String, val baseUrl: String, val model: String, val needsKey: Boolean = true)

    val all = listOf(
        Preset(ProviderKind.ANTHROPIC, "Anthropic", "https://api.anthropic.com", "claude-opus-5-5"),
        Preset(ProviderKind.OPENAI_COMPAT, "OpenAI", "https://api.openai.com/v1", "gpt-5"),
        Preset(ProviderKind.GEMINI, "Google Gemini", "https://generativelanguage.googleapis.com", "gemini-2.5-flash"),
        Preset(ProviderKind.OPENAI_COMPAT, "OpenRouter", "https://openrouter.ai/api/v1", "anthropic/claude-sonnet-4.5"),
        Preset(ProviderKind.OPENAI_COMPAT, "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        Preset(ProviderKind.OPENAI_COMPAT, "Mistral", "https://api.mistral.ai/v1", "mistral-large-latest"),
        Preset(ProviderKind.OPENAI_COMPAT, "Ollama (LAN)", "http://192.168.1.10:11434/v1", "llama3.2", needsKey = false),
        Preset(ProviderKind.OPENAI_COMPAT, "LM Studio (LAN)", "http://192.168.1.10:1234/v1", "local-model", needsKey = false),
        Preset(ProviderKind.OPENAI_COMPAT, "Custom (OpenAI-compatible)", "https://", "", needsKey = true),
    )

    fun defaults(): List<ProviderConfig> = listOf(
        ProviderConfig(id = "local", kind = ProviderKind.LOCAL, label = "On-device (llama.cpp)"),
        ProviderConfig(id = "anthropic", kind = ProviderKind.ANTHROPIC, label = "Anthropic", baseUrl = all[0].baseUrl, model = all[0].model),
        ProviderConfig(id = "openai", kind = ProviderKind.OPENAI_COMPAT, label = "OpenAI", baseUrl = all[1].baseUrl, model = all[1].model),
        ProviderConfig(id = "gemini", kind = ProviderKind.GEMINI, label = "Google Gemini", baseUrl = all[2].baseUrl, model = all[2].model),
    )
}

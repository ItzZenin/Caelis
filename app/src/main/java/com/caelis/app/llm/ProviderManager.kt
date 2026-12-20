package com.caelis.app.llm

import android.content.Context
import com.caelis.app.data.KeyVault
import com.caelis.app.data.ProviderConfig
import com.caelis.app.data.ProviderKind
import com.caelis.app.data.Settings
import java.io.File

class ProviderManager(private val ctx: Context) {
    val vault = KeyVault(ctx)

    fun isAvailable(c: ProviderConfig, s: Settings): Boolean = c.enabled && when (c.kind) {
        ProviderKind.LOCAL -> s.local.path.isNotBlank() && File(s.local.path).exists()
        ProviderKind.OPENAI_COMPAT -> c.baseUrl.startsWith("http") && c.model.isNotBlank() &&
            (vault.has(c.id) || isLan(c.baseUrl))
        else -> c.model.isNotBlank() && vault.has(c.id)
    }

    fun available(s: Settings) = s.providers.filter { isAvailable(it, s) }

    fun activeConfig(s: Settings): ProviderConfig? {
        val avail = available(s)
        return avail.firstOrNull { it.id == s.activeProviderId } ?: avail.firstOrNull()
    }

    fun build(c: ProviderConfig, s: Settings): LlmProvider {
        val key = vault.get(c.id).orEmpty()
        val name = "${c.label} · ${c.model}"
        return when (c.kind) {
            ProviderKind.ANTHROPIC -> AnthropicProvider(c.baseUrl, key, c.model, name)
            ProviderKind.OPENAI_COMPAT -> OpenAICompatProvider(c.baseUrl, key.ifBlank { null }, c.model, name)
            ProviderKind.GEMINI -> GeminiProvider(c.baseUrl, key, c.model, name)
            ProviderKind.LOCAL -> LocalProvider(ctx, s.local)
        }
    }

    fun active(s: Settings): LlmProvider? = activeConfig(s)?.let { build(it, s) }

    private fun isLan(url: String) = Regex("""^https?://(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)""").containsMatchIn(url)
}
